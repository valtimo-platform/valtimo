#!/usr/bin/env bash
#
# Copyright 2015-2026 Ritense BV, the Netherlands.
#
# Licensed under EUPL, Version 1.2 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
# https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" basis,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
#

set -euo pipefail

PERF_DIR="$(cd "$(dirname "$0")" && pwd)"
GATLING_DIR="$PERF_DIR/gatling"
RESULTS_DIR="${PERF_RESULTS_DIR:-$PERF_DIR/results}"

DB_CONTAINER="${PERF_DB_CONTAINER:-gzac-docker-compose-gzac-database}"
RABBIT_CONTAINER="${PERF_RABBIT_CONTAINER:-gzac-docker-compose-gzac-rabbitmq}"
# The outbox publishes to these queues, which nothing consumes in the dev stack; they fill the Docker disk.
# valtimo-inbox is a stream, which cannot be purged, so it gets a size limit instead.
PURGE_QUEUES="${PERF_PURGE_QUEUES-valtimo-audit}"
CAPPED_STREAMS="${PERF_CAPPED_STREAMS-valtimo-inbox}"
APP_URL="${PERF_APP_URL:-http://localhost:8080}"
JVM_OPTS="${PERF_JVM_OPTS:--Xms2g -Xmx2g -XX:+UseG1GC}"
# The dev app logs everything at DEBUG (its logback root level is an unfilled placeholder), to the console and to the
# logging_event table, which drowns the measurement and fills the Docker disk.
APP_PROPS="${PERF_APP_PROPS:--Dlogging.level.root=WARN -Dlogging.level.com.ritense.valtimo=WARN -Dlogging.level.com.ritense.valtimo.web.logging=WARN}"

SEED_COUNT="${PERF_SEED_COUNT:-20000}"
SEED_CONCURRENCY="${PERF_SEED_CONCURRENCY:-8}"
USERS="${PERF_USERS:-1 20}"
WARMUP="${PERF_WARMUP:-30}"
DURATION="${PERF_DURATION:-120}"
ENGINES="${PERF_ENGINES:-POSTGRES OPENSEARCH}"
DEFAULT_ENGINE="${PERF_DEFAULT_ENGINE:-OPENSEARCH}"

# Search groups run once per engine; the other scenarios once, with DEFAULT_ENGINE active. Lifecycle and mixed add
# documents, so they run last.
case "${PERF_PROFILE:-full}" in
    full)
        SEARCH_GROUPS="${PERF_SEARCH_GROUPS-S1 S2 S3 S4 S5 S6 S7 S8 S9 S10}"
        OTHER="${PERF_OTHER-D1 W1 R1 L1 M1}"
        ;;
    quick)
        SEARCH_GROUPS="${PERF_SEARCH_GROUPS-S1 S3 S7 S9 S10}"
        OTHER="${PERF_OTHER-D1 W1 R1 L1}"
        ;;
    *) echo "Unknown PERF_PROFILE ${PERF_PROFILE}" >&2; exit 1 ;;
esac

APP_PID=""

log() { echo "[$(date +%H:%M:%S)] $*" >&2; }

stop_app() {
    if [[ -n "$APP_PID" ]] && kill -0 "$APP_PID" 2>/dev/null; then
        log "Stopping app (pid $APP_PID)"
        kill "$APP_PID"
        wait "$APP_PID" 2>/dev/null || true
    fi
    APP_PID=""
}
trap stop_app EXIT

psql_gzac() { docker exec "$DB_CONTAINER" psql -U gzac -d gzac -At -c "$1"; }

reset_database() {
    log "Recreating database gzac"
    docker exec "$DB_CONTAINER" psql -U gzac -d postgres -q -c 'DROP DATABASE IF EXISTS gzac WITH (FORCE);' -c 'CREATE DATABASE gzac OWNER gzac;'
    for queue in $PURGE_QUEUES; do
        log "Purging RabbitMQ queue $queue"
        docker exec "$RABBIT_CONTAINER" rabbitmqctl purge_queue "$queue" >/dev/null 2>&1 || log "Could not purge $queue"
    done
    for stream in $CAPPED_STREAMS; do
        log "Capping RabbitMQ stream $stream at 1 GB (policy perf-$stream-retention)"
        docker exec "$RABBIT_CONTAINER" rabbitmqctl set_policy "perf-$stream-retention" "^$stream\$" \
            '{"max-length-bytes":1000000000}' --apply-to queues >/dev/null 2>&1 || log "Could not cap $stream"
    done
}

build_app() {
    local worktree="$1"
    log "Building the dev app in $worktree"
    # Gradle prints some warnings to stdout even with -q; keep stdout for the war path
    (cd "$worktree" && ./gradlew -q :backend:apps:dev:bootWar) >&2
    find "$worktree/backend/apps/dev/build/libs" -name 'dev-*.war' ! -name '*-plain.war' | head -1
}

# Starts the war like bootRun does: module directory as working directory, .env.properties in the environment.
start_app() {
    local worktree="$1" war="$2" out="$3"
    local module="$worktree/backend/apps/dev"
    [[ -n "$war" && -f "$war" ]] || { echo "No executable war found for $worktree" >&2; exit 1; }
    if lsof -ti tcp:8080 -sTCP:LISTEN >/dev/null 2>&1; then
        echo "Port 8080 is in use; stop the running app first" >&2
        exit 1
    fi

    local env_args=()
    if [[ -f "$module/.env.properties" ]]; then
        while IFS= read -r -d '' assignment; do env_args+=("$assignment"); done < <(
            python3 - "$module/.env.properties" <<'PY'
import sys
# Java properties subset: key=value or key: value, # and ! comments
for raw in open(sys.argv[1], encoding="utf-8"):
    line = raw.strip()
    if not line or line[0] in "#!":
        continue
    sep = min([i for i in (line.find("="), line.find(":")) if i >= 0], default=-1)
    if sep < 0:
        continue
    sys.stdout.write(f"{line[:sep].strip()}={line[sep + 1:].strip()}\0")
PY
        )
    fi

    log "Starting $(basename "$war") ($JVM_OPTS)"
    # shellcheck disable=SC2086
    (cd "$module" && exec env ${env_args[@]+"${env_args[@]}"} java $JVM_OPTS $APP_PROPS \
        -XX:StartFlightRecording=filename="$out/app.jfr",dumponexit=true \
        -jar "$war" >"$out/app.log" 2>&1) &
    APP_PID=$!

    for _ in $(seq 1 90); do
        if [[ "$(curl -s -o /dev/null -w '%{http_code}' "$APP_URL/management/health/readiness")" == "200" ]]; then
            log "App ready"
            return
        fi
        kill -0 "$APP_PID" 2>/dev/null || { echo "App exited during startup, see $out/app.log" >&2; exit 1; }
        sleep 5
    done
    echo "App not ready after 450s, see $out/app.log" >&2
    exit 1
}

gatling() {
    local simulation="$1"; shift
    (cd "$GATLING_DIR" && ./gradlew -q --console=plain gatlingRun --simulation "com.ritense.valtimo.perf.$simulation" "$@")
}

pg_snapshot() {
    psql_gzac "select json_build_object(
        'tables', (select json_object_agg(relname, json_build_object(
            'upd', n_tup_upd, 'ins', n_tup_ins, 'del', n_tup_del, 'seq_scan', coalesce(seq_scan, 0), 'idx_scan', coalesce(idx_scan, 0)))
            from pg_stat_user_tables),
        'database', (select json_build_object('xact_commit', xact_commit, 'tup_returned', tup_returned, 'tup_fetched', tup_fetched,
            'blks_read', blks_read, 'blks_hit', blks_hit, 'temp_bytes', temp_bytes)
            from pg_stat_database where datname = 'gzac'))" >"$1"
}

write_metadata() {
    local worktree="$1" out="$2"
    {
        echo "label=$3"
        echo "commit=$(git -C "$worktree" rev-parse HEAD)"
        echo "branch=$(git -C "$worktree" rev-parse --abbrev-ref HEAD)"
        echo "date=$(date -u +%Y-%m-%dT%H:%M:%SZ)"
        echo "jvm_opts=$JVM_OPTS"
        echo "app_props=$APP_PROPS"
        echo "users=$USERS warmup=$WARMUP duration=$DURATION engines=$ENGINES default_engine=$DEFAULT_ENGINE"
        echo "seed_count=$SEED_COUNT"
        echo "java=$(java -version 2>&1 | head -1)"
        echo "os=$(uname -srm)"
        echo "cpus=$(sysctl -n hw.ncpu 2>/dev/null || nproc)"
    } >"$out/meta.txt"
}

# Runs one measured scenario and keeps its latency summary, Postgres statistics and Gatling report.
measure_scenario() {
    local out="$1" id="$2" simulation="$3" users="$4"; shift 4
    local name="$id-u$users"
    log "  $name"
    local previous_report
    previous_report="$(ls -td "$GATLING_DIR"/build/reports/gatling/*/ 2>/dev/null | head -1)"
    pg_snapshot "$out/$name.pg-before.json"
    gatling "$simulation" \
        -Dperf.users="$users" -Dperf.warmupSeconds="$WARMUP" -Dperf.durationSeconds="$DURATION" \
        -Dperf.statsFile="$out/$name.json" "$@" >"$out/$name.gatling.log" 2>&1 \
        || log "  $name FAILED, see $out/$name.gatling.log"
    pg_snapshot "$out/$name.pg-after.json"
    local report
    report="$(ls -td "$GATLING_DIR"/build/reports/gatling/*/ 2>/dev/null | head -1)"
    if [[ -n "$report" && "$report" != "$previous_report" ]]; then
        mkdir -p "$out/reports" && mv "$report" "$out/reports/$name"
    fi
}

simulation_for() {
    case "$1" in
        D1) echo DashboardSimulation ;;
        W1) echo WidgetSimulation ;;
        R1) echo ReadSimulation ;;
        L1) echo LifecycleSimulation ;;
        M1) echo MixedSimulation ;;
        *) echo "Unknown scenario $1" >&2; exit 1 ;;
    esac
}

cmd_seed() {
    local worktree label="$2"
    worktree="$(cd "$1" && pwd)"
    local out="$RESULTS_DIR/$label/seed"
    mkdir -p "$out"
    write_metadata "$worktree" "$out" "$label"
    local war; war="$(build_app "$worktree")"
    reset_database
    start_app "$worktree" "$war" "$out"
    log "Seeding $SEED_COUNT perf-case documents"
    gatling SeedSimulation -Dperf.seedCount="$SEED_COUNT" -Dperf.seedConcurrency="$SEED_CONCURRENCY" >"$out/seed.log" 2>&1 \
        || { echo "Seeding failed, see $out/seed.log" >&2; exit 1; }
    stop_app
    docker exec "$DB_CONTAINER" pg_dump -U gzac -Fc gzac >"$RESULTS_DIR/seed-$label.dump"
    log "Dumped to $RESULTS_DIR/seed-$label.dump"
}

cmd_measure() {
    local worktree label="$2" rep="$3"
    worktree="$(cd "$1" && pwd)"
    local dump="$RESULTS_DIR/seed-$label.dump"
    [[ -f "$dump" ]] || { echo "No $dump; run '$0 seed $worktree $label' first" >&2; exit 1; }
    local out="$RESULTS_DIR/$label/rep$rep"
    [[ ! -e "$out" ]] || { echo "$out already exists" >&2; exit 1; }
    mkdir -p "$out"
    write_metadata "$worktree" "$out" "$label"
    local war; war="$(build_app "$worktree")"

    reset_database
    log "Restoring $dump"
    docker exec -i "$DB_CONTAINER" pg_restore -U gzac -d gzac --no-owner <"$dump"
    # Dumps can contain log rows written while seeding; they are not part of the test data
    psql_gzac "TRUNCATE logging_event, logging_event_property, logging_event_exception CASCADE" >/dev/null
    psql_gzac "VACUUM ANALYZE" >/dev/null
    start_app "$worktree" "$war" "$out"

    for engine in $ENGINES; do
        local rebuild=()
        # The restored database comes with someone else's OpenSearch index; rebuild it before the first OpenSearch run
        [[ "$engine" == "OPENSEARCH" ]] && rebuild=(-Dperf.rebuildIndex=true)
        log "Smoke on $engine"
        gatling SearchSmokeSimulation -Dperf.engine="$engine" ${rebuild[@]+"${rebuild[@]}"} -Dperf.countsFile="$out/counts-$engine.json" \
            >"$out/smoke-$engine.log" 2>&1 || log "Smoke on $engine FAILED, see $out/smoke-$engine.log"
        for group in $SEARCH_GROUPS; do
            for users in $USERS; do
                measure_scenario "$out" "$group-$engine" SearchSimulation "$users" -Dperf.engine="$engine" -Dperf.groups="$group"
            done
        done
    done

    for id in $OTHER; do
        for users in $USERS; do
            measure_scenario "$out" "$id" "$(simulation_for "$id")" "$users" -Dperf.engine="$DEFAULT_ENGINE"
        done
    done
    stop_app
    log "Results in $out"
}

case "${1:-}" in
    seed) [[ $# -eq 3 ]] || { echo "usage: $0 seed <worktree> <label>" >&2; exit 1; }; cmd_seed "$2" "$3" ;;
    measure) [[ $# -eq 4 ]] || { echo "usage: $0 measure <worktree> <label> <rep>" >&2; exit 1; }; cmd_measure "$2" "$3" "$4" ;;
    *)
        echo "usage: $0 seed <worktree> <label>" >&2
        echo "       $0 measure <worktree> <label> <rep>" >&2
        exit 1
        ;;
esac
