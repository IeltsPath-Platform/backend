"""Compares repeated gradings of one essay: how far two runs of the same model differ, and how two models compare.

Reads the raw replies saved by replay_writing_grade.py with REPLAY_RUN (replay-<essay>-<template>-<model>-run<n>.json)
and, for time and tokens, the console output of each run (<model>-run<n>.log in the log folder).
The answer key (code, kind, phrase) is the one of E01 in the Bai_test sheet; the matching rule is the sheet's own: an error
is caught when a correction's excerpt holds its phrase, and a data error also needs a T1_DATA_MISREPORTED correction or a
WRONG data check holding the phrase.

Usage: compare_runs.py <log folder> <essay prefix, e.g. file-E01> <template> <model> [<model> ...]
"""
import itertools
import json
import re
import statistics
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
LOGS, ESSAY, TEMPLATE, MODELS = Path(sys.argv[1]), sys.argv[2], sys.argv[3], sys.argv[4:]
# (code, kind, phrase) of the 22 known errors of E01, from the Bai_test sheet.
KEY = [("K01", "G", "talking about"), ("K02", "G", "people going to library"), ("K03", "G", "in year"),
       ("K04", "G", "it have"), ("K05", "G", "peoples visit"), ("K06", "G", "young people is going"),
       ("K07", "D", "young people is going"), ("K08", "G", "many visit"), ("K09", "G", "all group is increase"),
       ("K10", "D", "all group is increase"), ("K11", "T", "become more popular"), ("K12", "G", "is have"),
       ("K13", "G", "only 6 visit"), ("K14", "G", "this mean"), ("K15", "D", "increase very big"),
       ("K16", "D", "higher than children"), ("K17", "G", "is 5 visit"), ("K18", "G", "it become 4"),
       ("K19", "G", "was go"), ("K20", "G", "have 11 visit"), ("K21", "D", "going down"), ("K22", "T", "should going")]
# Prices per million tokens at peak and the off-peak factor (Cau_hinh_cham, checked against DeepSeek on 2026-11-29).
PRICES = {"deepseek-flash": (0.30, 0.006, 1.20, 0.5), "deepseek-v4-pro": (1.32, 0.044, 3.96, 0.5)}
CRITERIA = ["TA", "CC", "LR", "GRA"]
# Bands the test essays were written or estimated for (Cau_hinh_cham, Trần band part 3), set by the developers.
REFERENCE = {"file-E01": [3, 4, 3, 3], "file-E02": [7, 7, 7, 7], "file-E03": [6, 6, 6, 6], "file-E04": [6, 5, 5, 5]}
HAS_KEY = ESSAY == "file-E01"  # only E01 has an answer key of known errors


def prices(model):
    """A variant such as deepseek-flash-thinking-enabled is billed as its model."""
    return next(value for name, value in PRICES.items() if model.startswith(name))


def overall(bands):
    return int(sum(bands) / len(bands) * 2 + 0.5) / 2  # the IELTS rule of the Lan_cham sheet


def load(model, run):
    reply = (HERE / f"replay-{ESSAY}-{TEMPLATE}-{model}-run{run}.json").read_text(encoding="utf-8")
    grade = json.loads(reply[reply.find("{"):reply.rfind("}") + 1])
    named = LOGS / f"{ESSAY.removeprefix('file-')}-{model}-run{run}.log"
    log = (named if named.exists() else LOGS / f"{model}-run{run}.log").read_text(encoding="utf-8")
    seconds = float(re.search(r"seconds=([\d.]+)", log).group(1))
    usage = json.loads(re.search(r"usage=(\{.*\})", log).group(1))
    corrections = grade.get("corrections") or []
    checks = (grade.get("taskChecks") or {}).get("dataChecks") or []
    excerpts = [(c.get("excerpt") or "").lower() for c in corrections]
    data_excerpts = [(c.get("excerpt") or "").lower() for c in corrections if c.get("errorCode") == "T1_DATA_MISREPORTED"]
    wrong_checks = [(d.get("excerpt") or "").lower() for d in checks if d.get("verdict") == "WRONG"]
    caught = set()
    for code, kind, phrase in KEY if HAS_KEY else []:
        pool = data_excerpts + wrong_checks if kind == "D" else excerpts
        if any(phrase in text for text in pool):
            caught.add(code)
    bands = {c.get("code"): c.get("band") for c in grade.get("criteria") or []}
    suggestions = [c.get("suggestion") for c in corrections if c.get("suggestion")]
    miss, hit = usage.get("prompt_cache_miss_tokens", 0), usage.get("prompt_cache_hit_tokens", 0)
    out = usage.get("completion_tokens", 0)
    p_miss, p_hit, p_out, factor = prices(model)
    return {
        "run": run, "seconds": seconds, "miss": miss, "hit": hit, "out": out,
        "reasoning": (usage.get("completion_tokens_details") or {}).get("reasoning_tokens"),
        "cost_peak": (miss * p_miss + hit * p_hit + out * p_out) / 1e6,
        "bands": [bands.get(c) for c in CRITERIA], "overall": overall([bands.get(c) for c in CRITERIA]),
        "reference_gap": sum(abs(b - r) for b, r in zip([bands.get(c) for c in CRITERIA], REFERENCE[ESSAY])) / 4
        if ESSAY in REFERENCE else None,
        "corrections": len(corrections), "caught": caught,
        "data_caught": {k for k, kind, _ in KEY if kind == "D" and k in caught},
        "excerpts": excerpts, "checks": {(d.get("excerpt") or "").lower(): d.get("verdict") for d in checks},
        "repeated_fix": len(suggestions) - len(set(suggestions)),
        "impedes": sum(1 for c in corrections if c.get("impedesMeaning") is True),
    }


def same_excerpt(a, b):
    return a and b and (a in b or b in a)


def pair_stats(a, b):
    band_diff = [abs(x - y) for x, y in zip(a["bands"], b["bands"])]
    shared_a = sum(1 for e in a["excerpts"] if any(same_excerpt(e, f) for f in b["excerpts"]))
    shared_b = sum(1 for f in b["excerpts"] if any(same_excerpt(f, e) for e in a["excerpts"]))
    union = a["caught"] | b["caught"]
    common_checks = [k for k in a["checks"] if k in b["checks"]]
    return {
        "criteria_differ": sum(1 for d in band_diff if d > 0) / 4, "abs_diff": sum(band_diff) / 4,
        "max_diff": max(band_diff), "overall_differ": a["overall"] != b["overall"],
        "overall_diff": abs(a["overall"] - b["overall"]),
        "caught_same": len(a["caught"] & b["caught"]) / len(union) if union else 1.0,
        "corrections_shared": (shared_a / max(1, len(a["excerpts"])) + shared_b / max(1, len(b["excerpts"]))) / 2,
        "checks_same": (sum(1 for k in common_checks if a["checks"][k] == b["checks"][k]) / len(common_checks)
                        if common_checks else None),
    }


def mean(values):
    values = [v for v in values if v is not None]
    return statistics.mean(values) if values else None


def spread(values):
    return (min(values), max(values), statistics.pstdev(values)) if values else None


report = {}
for model in MODELS:
    runs = sorted(int(m.group(1)) for p in HERE.glob(f"replay-{ESSAY}-{TEMPLATE}-{model}-run*.json")
                  if (m := re.search(r"-run(\d+)\.json$", p.name)))
    graded = []
    for run in runs:
        try:
            graded.append(load(model, run))
        except Exception as error:  # an unreadable reply is an INVALID_GRADE: counted, not compared
            print(f"{model} run{run}: not usable ({type(error).__name__}: {error})")
    pairs = [pair_stats(a, b) for a, b in itertools.combinations(graded, 2)]
    report[model] = {"runs": len(runs), "graded": graded, "pairs": pairs}

    print(f"\n=== {model}: {len(graded)}/{len(runs)} usable runs, {len(pairs)} pairs ===")
    for g in graded:
        print(f"run{g['run']}: {g['seconds']:.1f}s bands {g['bands']} overall {g['overall']} corrections {g['corrections']} "
              f"caught {len(g['caught'])}/22 data {len(g['data_caught'])}/5 tokens miss/hit/out {g['miss']}/{g['hit']}/{g['out']} "
              f"reasoning {g['reasoning']} cost peak ${g['cost_peak']:.4f} repeated fixes {g['repeated_fix']} impedes {g['impedes']}")
    if pairs:
        print(f"pairs: criteria with a different band {mean([p['criteria_differ'] for p in pairs]):.0%}, "
              f"mean band difference {mean([p['abs_diff'] for p in pairs]):.2f}, "
              f"pairs with a 1-band gap {sum(1 for p in pairs if p['max_diff'] >= 1) / len(pairs):.0%}, "
              f"overall band differs {sum(1 for p in pairs if p['overall_differ']) / len(pairs):.0%}, "
              f"caught errors in common {mean([p['caught_same'] for p in pairs]):.0%}, "
              f"corrections in common {mean([p['corrections_shared'] for p in pairs]):.0%}, "
              f"data verdicts the same {mean([p['checks_same'] for p in pairs]) or 0:.0%}")
    if graded:
        secs = [g["seconds"] for g in graded]
        recall = f"{mean([len(g['caught']) / 22 for g in graded]):.0%}" if HAS_KEY else "n/a (no answer key)"
        print(f"time min/max/sd {spread(secs)}, over 25 s: {sum(1 for s in secs if s > 25)}/{len(secs)}; "
              f"recall mean {recall}; overall range {spread([g['overall'] for g in graded])}; "
              f"gap to reference {mean([g['reference_gap'] for g in graded])}; "
              f"cost per essay peak ${mean([g['cost_peak'] for g in graded]):.4f}, off-peak "
              f"${mean([g['cost_peak'] for g in graded]) * prices(model)[3]:.4f}")
        if HAS_KEY:
            missed = {k for k, _, _ in KEY} - set.intersection(*[g["caught"] for g in graded])
            print("errors missed at least once:", sorted(missed))

out = LOGS / f"compare-{ESSAY}-{TEMPLATE}.json"
out.write_text(json.dumps(report, default=lambda v: sorted(v) if isinstance(v, set) else str(v), ensure_ascii=False,
                          indent=1), encoding="utf-8")
print("\nsaved", out)
