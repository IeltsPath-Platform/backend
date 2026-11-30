"""What grading each essay twice and combining the two would do, simulated from runs already made (no model call).

For each essay, every way to take two disjoint pairs out of the runs is compared: each pair is combined into one grade
(the lower band of each criterion, or the mean of the two), and the two combined grades are compared like two runs.
Inputs: the compare-<essay>-v3.json files of compare_runs.py (raw bands) and the JSON of the band-cap harness (the
bands after the app's caps). Usage: simulate_double_grading.py <log folder> <capped json> <model> <essay> [<essay> ...]
"""
import itertools
import json
import sys
from pathlib import Path

LOGS, CAPPED, MODEL, ESSAYS = Path(sys.argv[1]), Path(sys.argv[2]), sys.argv[3], sys.argv[4:]
REFERENCE = {"file-E01": [3, 4, 3, 3], "file-E02": [7, 7, 7, 7], "file-E03": [6, 6, 6, 6], "file-E04": [6, 5, 5, 5]}
capped = {row["file"]: row for row in json.loads(CAPPED.read_text(encoding="utf-8"))}


def overall(bands):
    return int(sum(bands) / len(bands) * 2 + 0.5) / 2


def half_down(value):
    return int(value * 2) / 2


COMBINE = {
    "one run": None,
    "lower of two": lambda a, b: [min(x, y) for x, y in zip(a, b)],
    "mean of two": lambda a, b: [half_down((x + y) / 2) for x, y in zip(a, b)],
}


def runs(essay, after_caps):
    graded = json.loads((LOGS / f"compare-{essay}-v3.json").read_text(encoding="utf-8"))[MODEL]["graded"]
    if not after_caps:
        return [g["bands"] for g in graded]
    return [capped[f"replay-{essay}-v3-{MODEL}-run{g['run']}.json"]["bands"] for g in graded]


def compare(a, b):
    return (sum(1 for x, y in zip(a, b) if x != y) / 4, overall(a) != overall(b))


for after_caps in (False, True):
    print(f"\n=== {MODEL}, {'bands after the app caps' if after_caps else 'raw model bands'} ===")
    for name, combine in COMBINE.items():
        differ, overall_differ, gaps = [], [], []
        for essay in ESSAYS:
            bands = runs(essay, after_caps)
            if combine is None:
                grades = [((i,), b) for i, b in enumerate(bands)]
                pairs = list(itertools.combinations(grades, 2))
            else:
                grades = [((i, j), combine(bands[i], bands[j])) for i, j in itertools.combinations(range(len(bands)), 2)]
                pairs = [(x, y) for x, y in itertools.combinations(grades, 2) if not set(x[0]) & set(y[0])]
            for (_, a), (_, b) in pairs:
                d, o = compare(a, b)
                differ.append(d)
                overall_differ.append(o)
            gaps += [sum(abs(x - r) for x, r in zip(b, REFERENCE[essay])) / 4 for _, b in grades]
        print(f"{name:13}: criteria with a different band {sum(differ) / len(differ):.0%}, overall band differs "
              f"{sum(overall_differ) / len(overall_differ):.0%}, gap to reference {sum(gaps) / len(gaps):.2f} band "
              f"({len(differ)} comparisons)")
