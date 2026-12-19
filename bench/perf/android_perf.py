#!/usr/bin/env python3
"""Android hız ölçümü: android-perf.json görevlerini emülatörde debug APK ile koşar.

Her görev N kez: hazırlık → BenchActivity ile görevi başlat → logcat'te TAgentBench satırını bekle →
doğrulama komutu. Çıktı: perf.json (tr-winbench ile aynı biçim, `tr-winbench compare` ile karşılaştırılır)
ve results.jsonl. Anahtar ya da kişisel veri yazılmaz.
"""
import json, re, statistics, subprocess, sys, time

PKG = "tr.tubitak.tagent"
TIMEOUT_S = 240


def sh(cmd, timeout=60):
    r = subprocess.run(["adb", "shell", cmd], capture_output=True, text=True, timeout=timeout)
    return (r.stdout + r.stderr).strip()


def wait_bench_line(since_lines, timeout):
    t0 = time.time()
    while time.time() - t0 < timeout:
        out = subprocess.run(["adb", "logcat", "-d", "-s", "TAgentBench:I"], capture_output=True, text=True).stdout
        lines = [l for l in out.splitlines() if "TAgentBench" in l and "{" in l]
        if len(lines) > since_lines:
            return json.loads(lines[-1][lines[-1].index("{"):]), time.time() - t0
        time.sleep(1)
    return None, time.time() - t0


def count_bench_lines():
    out = subprocess.run(["adb", "logcat", "-d", "-s", "TAgentBench:I"], capture_output=True, text=True).stdout
    return len([l for l in out.splitlines() if "TAgentBench" in l and "{" in l])


def main(tasks_path, out_dir, repeat, label):
    suite = json.load(open(tasks_path, encoding="utf-8"))
    results = []
    for run in range(1, repeat + 1):
        for t in suite["tasks"]:
            for c in t.get("setup", []):
                sh(c)
            sh("input keyevent KEYCODE_HOME")
            time.sleep(2)
            n = count_bench_lines()
            started = time.time()
            sh(f"am start -n {PKG}/.app.bench.BenchActivity --es goal '{t['goal']}'")
            line, waited = wait_bench_line(n, TIMEOUT_S)
            wall = time.time() - started
            if line is None:
                sh(f"am start -n {PKG}/.app.bench.BenchActivity --ez stop true")
                time.sleep(5)
            time.sleep(1.5)
            out = sh(t["check"])
            ok = bool(re.search(t["expect"], out, re.M))
            for c in t.get("teardown", []):
                sh(c)
            r = {
                "task_id": t["id"], "run": run, "success": ok,
                "agent_state": (line or {}).get("state", "TIMEOUT"),
                "self_verified": bool((line or {}).get("verified")),
                "duration_s": round(wall, 2),
                "agent_ms": (line or {}).get("duration_ms"),
                "steps": (line or {}).get("steps"),
                "summary": (line or {}).get("summary", ""),
                "check_output": out[-200:],
                "stages": (line or {}).get("stages", {}),
            }
            print(f"[{run}] {t['id']}: {'BAŞARILI' if ok else 'BAŞARISIZ'} {wall:.1f} sn, ajan={r['agent_state']} aşamalar={r['stages']}", flush=True)
            results.append(r)
            with open(f"{out_dir}/results.jsonl", "a", encoding="utf-8") as f:
                f.write(json.dumps(r, ensure_ascii=False) + "\n")

    perf = {"label": label, "tasks": [], "total_median_s": 0.0, "success": 0, "runs": 0, "stages_total_ms": {}}
    for t in suite["tasks"]:
        rs = [r for r in results if r["task_id"] == t["id"]]
        if not rs:
            continue
        d = [r["duration_s"] for r in rs]
        names = sorted({k for r in rs for k in r["stages"]})
        st = {k: statistics.median([float(r["stages"].get(k, 0)) for r in rs]) for k in names}
        for k, v in st.items():
            perf["stages_total_ms"][k] = perf["stages_total_ms"].get(k, 0.0) + v
        tp = {"task_id": t["id"], "runs": len(rs), "success": sum(r["success"] for r in rs),
              "median_s": statistics.median(d), "min_s": min(d), "max_s": max(d), "stages_median_ms": st}
        perf["tasks"].append(tp)
        perf["total_median_s"] += tp["median_s"]
        perf["success"] += tp["success"]
        perf["runs"] += tp["runs"]
    json.dump(perf, open(f"{out_dir}/perf.json", "w", encoding="utf-8"), ensure_ascii=False, indent=2)
    for tp in perf["tasks"]:
        print(f"{tp['task_id']}: medyan {tp['median_s']:.1f} sn ({tp['min_s']:.1f}-{tp['max_s']:.1f}), başarı {tp['success']}/{tp['runs']}")
    print(f"Toplam medyan {perf['total_median_s']:.1f} sn, başarı {perf['success']}/{perf['runs']}; aşamalar (ms): {perf['stages_total_ms']}")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2], int(sys.argv[3]), sys.argv[4])
