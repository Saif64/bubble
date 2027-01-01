"""Records what the phone does while Bubble opens (Perfetto), so the waiting can be explained and not guessed."""
import gzip
import os
import re
import shutil
import subprocess
import sys
import time

import measure as m

CONFIG = """
buffers { size_kb: 131072 fill_policy: DISCARD }
buffers { size_kb: 8192 fill_policy: DISCARD }
data_sources { config { name: "linux.ftrace" target_buffer: 0 ftrace_config {
  ftrace_events: "sched/sched_switch"
  ftrace_events: "sched/sched_waking"
  ftrace_events: "sched/sched_blocked_reason"
  ftrace_events: "task/task_newtask"
  ftrace_events: "task/task_rename"
  atrace_categories: "am" atrace_categories: "wm" atrace_categories: "view" atrace_categories: "gfx"
  atrace_categories: "dalvik" atrace_categories: "binder_driver" atrace_categories: "res" atrace_categories: "ss"
  atrace_apps: "io.github.saif64.bubble"
  buffer_size_kb: 16384 drain_period_ms: 250
} } }
data_sources { config { name: "linux.process_stats" target_buffer: 1 process_stats_config { scan_all_processes_on_start: true } } }
data_sources { config { name: "android.surfaceflinger.frametimeline" target_buffer: 1 } }
%s
duration_ms: 7000
"""
SAMPLES = """data_sources { config { name: "linux.perf" target_buffer: 0 perf_event_config {
  timebase { counter: SW_CPU_CLOCK frequency: 400 timestamp_clock: PERF_CLOCK_MONOTONIC }
  callstack_sampling { scope { target_cmdline: "io.github.saif64.bubble" } kernel_frames: false }
} } }"""


def trace(apk, name, samples):
    m.sh(f"am force-stop {m.PKG}")
    m.sh("input keyevent HOME")
    time.sleep(3)
    with open("/tmp/config.txt", "w") as f:
        f.write(CONFIG % (SAMPLES if samples else ""))
    m.adb("push", "/tmp/config.txt", "/data/misc/perfetto-configs/open.txt")
    path = f"/data/misc/perfetto-traces/{apk}-{name}.pftrace"
    p = subprocess.Popen(["adb", "shell", f"perfetto --txt -c /data/misc/perfetto-configs/open.txt -o {path}"], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    time.sleep(1.5)
    out = m.sh(f"am start -W -n {m.ACT} -a android.intent.action.MAIN -c android.intent.category.LAUNCHER")
    print(apk, name, re.findall(r"TotalTime: \d+", out), p.communicate(timeout=60)[0][-300:], "fully", m.drawn(), flush=True)
    m.adb("pull", path, f"/tmp/{apk}-{name}.pftrace")
    with open(f"/tmp/{apk}-{name}.pftrace", "rb") as a, gzip.open(f"{m.OUT}/{apk}-{name}.pftrace.gz", "wb") as b:
        shutil.copyfileobj(a, b)


def film(apk):
    m.sh(f"am force-stop {m.PKG}")
    m.sh("input keyevent HOME")
    time.sleep(2)
    rec = subprocess.Popen(["adb", "shell", "screenrecord --size 540x1200 --bit-rate 8000000 --time-limit 8 /sdcard/start.mp4"])
    time.sleep(1.2)
    m.sh(f"am start -n {m.ACT} -a android.intent.action.MAIN -c android.intent.category.LAUNCHER")
    rec.wait(timeout=30)
    time.sleep(1)
    m.adb("pull", "/sdcard/start.mp4", f"/tmp/{apk}.mp4")
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-ss", "2.0", "-i", f"/tmp/{apk}.mp4", "-vf", "fps=20,scale=150:-1,tile=16x6", "-frames:v", "1",
                    f"{m.OUT}/{apk}-film.png"], check=False)


def main():
    m.root()
    m.sh("settings put system screen_off_timeout 1800000; svc power stayon true; wm dismiss-keyguard")
    m.seed()
    m.root()
    m.sh("svc power stayon true; wm dismiss-keyguard; input keyevent WAKEUP; input keyevent MENU; setprop persist.traced_perf.enable 1")
    m.contacts()
    names = [n[:-4] for n in sorted(os.listdir(m.APKS)) if n.endswith(".apk")]
    for apk in names:
        try:
            m.install(apk, "speed-profile")
            m.sh(f"am start -W -n {m.ACT}")
            time.sleep(45)
            m.sh(f"am force-stop {m.PKG}")
            print("compile again", m.sh(f"cmd package compile -m speed-profile -f {m.PKG}", timeout=300))
            print(m.sh(f"dumpsys package dexopt | grep -A6 '\\[{m.PKG}\\]'"))
            for _ in range(2):
                m.start_once("cold", apk)
            trace(apk, "open1", False)
            trace(apk, "open2", False)
            trace(apk, "stacks1", True)
            trace(apk, "stacks2", True)
            film(apk)
            m.shot(f"{apk}-end")
        except Exception as e:
            print("!! failed", apk, repr(e), flush=True)
    print(m.sh("nproc; cat /proc/loadavg; top -b -n 1 -m 15"))


if __name__ == "__main__":
    main()
