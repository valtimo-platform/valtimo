# Perf comparison

Gatling load tests that compare two Valtimo checkouts. They run against the dev app (`backend/apps/dev`) on the same
machine and Docker stack, so the measurements are relative: they show whether a branch is slower or faster than its
baseline, not how fast Valtimo is in production.

## What is measured

All scenarios use the `perf-case` case definition in `perf-case/`. The seed creates documents with known
distributions (see `PerfData.kt`), so every branch is tested on identical data.

| Id | Scenario | Simulation |
|---|---|---|
| S1 | Case list as the UI opens it | `SearchSimulation -Dperf.groups=S1` |
| S2 | Case list sorted on document fields, deep pages | `S2` |
| S3 | Exact filters, high and low selectivity | `S3` |
| S4 | Like, ranges, combined AND/OR filters | `S4` |
| S5 | Global search | `S5` |
| S6 | Status, tag and assignee filters | `S6` |
| S7 | Document search (whole documents), including open ranges, single date, multiple and `doc:` sort | `S7` |
| S8 | Generic `/document-search` | `S8` |
| S9 | Task lists and case task search | `S9` |
| S10 | S1, S3, S7 and S9 as `user`, filtered by permissions | `S10` |
| D1 | Dashboard widgets (group by, counts, `${null}` conditions) | `DashboardSimulation` |
| W1 | Widget tab, widget data groups and header widget | `WidgetSimulation` |
| R1 | Document reads and a 404 | `ReadSimulation` |
| L1 | Create a case, open the task form, submit it | `LifecycleSimulation` |
| M1 | Weighted mix of all of the above | `MixedSimulation` |

The search groups run on both search engines: `POSTGRES` (Hibernate criteria queries) and `OPENSEARCH`.

Each measured run starts with a warmup. Requests sent during the warmup are named `warmup: ...` and are left out of
the results. Each scenario runs at 1 user (latency without contention) and at 20 users (contention).

## Running a comparison

Prerequisites:

- The docker-compose stack of the dev app is running.
- Nothing listens on port 8080.
- The baseline is checked out in a second worktree, for example `git worktree add ../valtimo-baseline next-minor`.

**Warning:** `run.sh` changes the local stack:

- It drops and recreates the local `gzac` database.
- It empties the RabbitMQ queue `valtimo-audit`.
- It limits the stream `valtimo-inbox` to 1 GB with the policy `perf-valtimo-inbox-retention`. To remove the limit, run `rabbitmqctl clear_policy perf-valtimo-inbox-retention`.

Nothing in the dev stack reads these queues. Without this, a run's outbox events pile up and fill the Docker disk.

```bash
# Seed once per checkout (about 15 minutes for 20,000 documents); keeps results/seed-<label>.dump
perf/run.sh seed ../valtimo-baseline next-minor
perf/run.sh seed .                   jackson-3

# Alternate repetitions to spread out machine noise; each one restores the dump first
perf/run.sh measure ../valtimo-baseline next-minor 1
perf/run.sh measure .                   jackson-3  1
perf/run.sh measure ../valtimo-baseline next-minor 2
perf/run.sh measure .                   jackson-3  2

perf/compare.py next-minor jackson-3
```

`compare.py` writes `results/comparison-<baseline>-vs-<candidate>.md`, which contains:

- Flagged p95 changes. A change is flagged only when it exceeds the threshold, is larger than the spread between
  repetitions, and is at least `--min-ms`.
- Database writes and sequential scans per request, per table.
- Search result counts that differ between the branches.
- Every request.

Make results reliable before trusting them:

- Close the IDE and other heavy processes.
- Keep the laptop on power.
- Use at least two repetitions per branch.
- If the noise column is larger than the changes, increase `PERF_DURATION`.

## Settings

All settings are environment variables of `run.sh`:

| Variable | Default | |
|---|---|---|
| `PERF_PROFILE` | `full` | `quick` runs S1, S3, S7, S9, S10, D1, W1, R1 and L1 |
| `PERF_USERS` | `1 20` | Concurrent users per scenario, one run each |
| `PERF_WARMUP` / `PERF_DURATION` | `30` / `120` | Seconds per run |
| `PERF_ENGINES` | `POSTGRES OPENSEARCH` | Engines for the search groups |
| `PERF_DEFAULT_ENGINE` | `OPENSEARCH` | Engine during D1, W1, R1, L1 and M1 |
| `PERF_SEARCH_GROUPS` / `PERF_OTHER` | per profile | Override the scenario list |
| `PERF_PURGE_QUEUES` | `valtimo-audit` | RabbitMQ queues to empty on every reset |
| `PERF_CAPPED_STREAMS` | `valtimo-inbox` | RabbitMQ streams to limit to 1 GB; streams cannot be emptied |
| `PERF_SEED_COUNT` | `20000` | Documents to seed |
| `PERF_JVM_OPTS` | `-Xms2g -Xmx2g -XX:+UseG1GC` | App JVM options. A JFR recording is always written to `app.jfr` |
| `PERF_APP_PROPS` | log levels WARN | App properties. By default the dev app logs at DEBUG level to the console and the database. That drowns the measurement and fills the Docker disk |

A full run takes about 25 scenario runs × 2 user levels × (warmup + duration), roughly two hours per repetition with
the defaults. `PERF_PROFILE=quick PERF_USERS=20` takes about 20 minutes.

## Results

`results/<label>/rep<n>/` contains:

| File | Contents |
|---|---|
| `<scenario>-u<users>.json` | Latency summary per request: count, KO, mean, p50, p75, p95, p99, max, req/s |
| `<scenario>-u<users>.pg-before.json`, `.pg-after.json` | Postgres table and database statistics |
| `reports/<scenario>-u<users>/` | Gatling HTML report |
| `counts-<engine>.json` | Search result counts and dashboard data from the smoke run |
| `app.jfr`, `app.log` | Flight recording and log of the app |
| `meta.txt` | Commit, settings, JVM and machine |

## Running a single simulation

Against a running app (for example started with `bootRun`):

```bash
cd perf/gatling
./gradlew gatlingRun --simulation com.ritense.valtimo.perf.SeedSimulation -Dperf.seedCount=200
./gradlew gatlingRun --simulation com.ritense.valtimo.perf.SearchSmokeSimulation -Dperf.engine=POSTGRES
./gradlew gatlingRun --simulation com.ritense.valtimo.perf.SearchSimulation -Dperf.groups=S3 -Dperf.users=5
```

All `-Dperf.*` properties are listed in `Config.kt`. If you switch to OpenSearch after seeding, rebuild the index
with `-Dperf.rebuildIndex=true`. The search simulations refuse to run when OpenSearch sees a different number of
documents than the database.
