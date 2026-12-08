#!/usr/bin/env python3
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
"""Compares perf/run.sh results of two labels, e.g. next-minor (baseline) against jackson-3 (candidate).

    perf/compare.py <baseline-label> <candidate-label> [--results perf/results] [--threshold 15]

Per scenario and request it takes the median over repetitions and flags a p95 change when it is larger than the
threshold, larger than the spread between repetitions of either label, and at least --min-ms. It also compares the
search result counts and the database writes and sequential scans per request. Writes the report to stdout and to
<results>/comparison-<baseline>-vs-<candidate>.md.
"""

import argparse
import json
import statistics
from pathlib import Path

# Written by the app itself on every request or by background jobs, not by the code under test
NOISY_TABLES = {"logging_event", "logging_event_property", "logging_event_exception", "shedlock"}


def load_label(results: Path, label: str):
    reps = sorted(p for p in (results / label).glob("rep*") if p.is_dir())
    if not reps:
        raise SystemExit(f"No repetitions in {results / label}; run perf/run.sh measure first")
    runs = {}
    for rep in reps:
        for stats_file in rep.glob("*-u*.json"):
            if stats_file.name.endswith((".pg-before.json", ".pg-after.json")):
                continue
            scenario = stats_file.stem
            stats = json.loads(stats_file.read_text())
            pg = pg_delta(rep / f"{scenario}.pg-before.json", rep / f"{scenario}.pg-after.json")
            runs.setdefault(scenario, []).append({"stats": stats, "pg": pg, "rep": rep.name})
    counts = {}
    for rep in reps:
        for counts_file in rep.glob("counts-*.json"):
            counts.setdefault(counts_file.stem.removeprefix("counts-"), json.loads(counts_file.read_text()))
    return reps, runs, counts


def pg_delta(before_file: Path, after_file: Path):
    if not (before_file.exists() and after_file.exists()):
        return None
    before = json.loads(before_file.read_text())
    after = json.loads(after_file.read_text())
    tables = {}
    for table, values in (after.get("tables") or {}).items():
        old = (before.get("tables") or {}).get(table, {})
        tables[table] = {key: values[key] - old.get(key, 0) for key in values}
    return tables


def median(values):
    values = [v for v in values if v is not None]
    return statistics.median(values) if values else None


def spread_pct(values):
    """Relative spread between repetitions: (max - min) / median."""
    values = [v for v in values if v is not None]
    if len(values) < 2 or not statistics.median(values):
        return 0.0
    return (max(values) - min(values)) / statistics.median(values) * 100


def summarise(scenario_runs):
    requests = {}
    for run in scenario_runs:
        for name, stats in run["stats"]["requests"].items():
            requests.setdefault(name, []).append(stats)
    return {
        name: {
            "p50": median([s["p50"] for s in samples]),
            "p95": median([s["p95"] for s in samples]),
            "p99": median([s["p99"] for s in samples]),
            "mean": median([s["mean"] for s in samples]),
            "rps": median([s["rps"] for s in samples]),
            "ko": sum(s["ko"] for s in samples),
            "count": sum(s["count"] for s in samples),
            "p95_spread": spread_pct([s["p95"] for s in samples]),
            "reps": len(samples),
        }
        for name, samples in requests.items()
    }


def per_request(scenario_runs, metric):
    """Median over repetitions of a Postgres counter per table, divided by every request sent (warmup included)."""
    per_table = {}
    for run in scenario_runs:
        if not run["pg"]:
            continue
        sent = run["stats"]["metadata"].get("allRequests") or 0
        if not sent:
            continue
        for table, values in run["pg"].items():
            per_table.setdefault(table, []).append(values.get(metric, 0) / sent)
    return {table: statistics.median(values) for table, values in per_table.items()}


def writes_per_request(scenario_runs):
    tables = {}
    for metric in ("upd", "ins", "del"):
        for table, value in per_request(scenario_runs, metric).items():
            tables[table] = tables.get(table, 0) + value
    return tables


def pct(base, cand):
    if base is None or cand is None or base == 0:
        return None
    return (cand - base) / base * 100


def fmt(value, digits=0):
    return "-" if value is None else f"{value:.{digits}f}"


def fmt_pct(value):
    return "-" if value is None else f"{value:+.0f}%"


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("baseline")
    parser.add_argument("candidate")
    parser.add_argument("--results", type=Path, default=Path(__file__).parent / "results")
    parser.add_argument("--threshold", type=float, default=15.0, help="p95 change in percent to flag (default 15)")
    parser.add_argument("--min-ms", type=float, default=2.0, help="ignore p95 changes smaller than this (default 2)")
    args = parser.parse_args()

    base_reps, base_runs, base_counts = load_label(args.results, args.baseline)
    cand_reps, cand_runs, cand_counts = load_label(args.results, args.candidate)

    out = [f"# Perf comparison: {args.baseline} (baseline) vs {args.candidate} (candidate)", ""]
    for label, reps in ((args.baseline, base_reps), (args.candidate, cand_reps)):
        meta = dict(
            line.split("=", 1) for line in (reps[0] / "meta.txt").read_text().splitlines() if "=" in line
        ) if (reps[0] / "meta.txt").exists() else {}
        out.append(f"- **{label}**: {len(reps)} repetition(s), commit `{meta.get('commit', '?')[:10]}` "
                   f"({meta.get('branch', '?')}), {meta.get('users', '')}")
    out += ["", f"Flagged: p95 change beyond ±{args.threshold:.0f}%, beyond the repetition spread of both labels, "
                f"and at least {args.min_ms:.0f} ms. Latencies in ms, medians over repetitions.", ""]

    flagged, rows = [], []
    for scenario in sorted(set(base_runs) | set(cand_runs)):
        if scenario not in base_runs or scenario not in cand_runs:
            out.append(f"- `{scenario}` only measured for {args.baseline if scenario in base_runs else args.candidate}")
            continue
        base = summarise(base_runs[scenario])
        cand = summarise(cand_runs[scenario])
        for name in sorted(set(base) & set(cand)):
            b, c = base[name], cand[name]
            delta = pct(b["p95"], c["p95"])
            noise = max(b["p95_spread"], c["p95_spread"])
            verdict = ""
            if delta is not None and abs(delta) > args.threshold and abs(delta) > noise \
                    and abs(c["p95"] - b["p95"]) >= args.min_ms:
                verdict = "REGRESSION" if delta > 0 else "improvement"
            if b["ko"] or c["ko"]:
                verdict = (verdict + " KO").strip()
            row = (scenario, name, b, c, delta, noise, verdict)
            rows.append(row)
            if verdict:
                flagged.append(row)

    def table(title, selected):
        out.extend([f"## {title}", ""])
        if not selected:
            out.extend(["None.", ""])
            return
        out.append("| scenario | request | p50 | p95 | p99 | mean | req/s | p95 Δ | noise | KO | verdict |")
        out.append("|---|---|---|---|---|---|---|---|---|---|---|")
        for scenario, name, b, c, delta, noise, verdict in selected:
            out.append(
                f"| {scenario} | {name} | {fmt(b['p50'])} → {fmt(c['p50'])} | {fmt(b['p95'])} → {fmt(c['p95'])} "
                f"| {fmt(b['p99'])} → {fmt(c['p99'])} | {fmt(b['mean'], 1)} → {fmt(c['mean'], 1)} "
                f"| {fmt(b['rps'], 1)} → {fmt(c['rps'], 1)} | {fmt_pct(delta)} | ±{noise:.0f}% "
                f"| {b['ko']}/{c['ko']} | {verdict} |"
            )
        out.append("")

    table("Flagged", flagged)

    out.extend(["## Database writes per request", "",
                "Rows inserted, updated and deleted per request sent (warmup included), per table, where the two "
                "labels differ by more than 0.05. Excludes " + ", ".join(sorted(NOISY_TABLES)) + ".", ""])
    write_rows = []
    for scenario in sorted(set(base_runs) & set(cand_runs)):
        b = writes_per_request(base_runs[scenario])
        c = writes_per_request(cand_runs[scenario])
        for tbl in sorted(set(b) | set(c)):
            if tbl in NOISY_TABLES:
                continue
            bv, cv = b.get(tbl, 0), c.get(tbl, 0)
            if abs(cv - bv) > 0.05:
                write_rows.append(f"| {scenario} | {tbl} | {bv:.2f} | {cv:.2f} |")
    out.extend(["| scenario | table | baseline | candidate |", "|---|---|---|---|", *write_rows, ""]
               if write_rows else ["None.", ""])

    out.extend(["## Sequential scans per request", "",
                "Where the two labels differ by more than 0.05 per request, a hint that a query plan changed.", ""])
    scan_rows = []
    for scenario in sorted(set(base_runs) & set(cand_runs)):
        b = per_request(base_runs[scenario], "seq_scan")
        c = per_request(cand_runs[scenario], "seq_scan")
        for tbl in sorted(set(b) | set(c)):
            bv, cv = b.get(tbl, 0), c.get(tbl, 0)
            if abs(cv - bv) > 0.05:
                scan_rows.append(f"| {scenario} | {tbl} | {bv:.2f} | {cv:.2f} |")
    out.extend(["| scenario | table | baseline | candidate |", "|---|---|---|---|", *scan_rows, ""]
               if scan_rows else ["None.", ""])

    out.extend(["## Search result counts", "",
                "From the first smoke run per engine of each label. Every difference means the two branches "
                "answered a search differently.", ""])
    count_rows = []
    for engine in sorted(set(base_counts) | set(cand_counts)):
        b, c = base_counts.get(engine, {}), cand_counts.get(engine, {})
        for name in sorted(set(b) | set(c)):
            if b.get(name) != c.get(name):
                count_rows.append(f"| {engine} | {name} | `{json.dumps(b.get(name))[:80]}` | `{json.dumps(c.get(name))[:80]}` |")
    out.extend(["| engine | query | baseline | candidate |", "|---|---|---|---|", *count_rows, ""]
               if count_rows else ["All identical.", ""])

    table("All requests", rows)

    report = "\n".join(out)
    print(report)
    target = args.results / f"comparison-{args.baseline}-vs-{args.candidate}.md"
    target.write_text(report)
    print(f"\nWritten to {target}")


if __name__ == "__main__":
    main()
