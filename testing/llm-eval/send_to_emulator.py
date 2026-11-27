#!/usr/bin/env python3
"""Sends test alerts from samples.jsonl into the debug app on a running emulator or phone.

Bank samples arrive as SMS from their sender; wallet samples ("from": "app") are posted as notifications
from a test wallet. Each one goes through the real capture pipeline (Groq reader, Review rules).

  python3 testing/llm-eval/send_to_emulator.py                 # every sample
  python3 testing/llm-eval/send_to_emulator.py hbl- sada-      # ids starting with these
  python3 testing/llm-eval/send_to_emulator.py --limit 20      # the first 20
  python3 testing/llm-eval/send_to_emulator.py --text "PKR 500 spent at KFC" --sender HBL   # one message of your own

Needs: the debug build installed, adb on PATH (or ANDROID_HOME set), and Groq's free tier allows about
8 alerts a minute, so the script waits between messages (--delay, default 8 seconds).
"""
import argparse, json, os, shlex, shutil, subprocess, sys, time

PKG = "com.example.hisaab"
RECEIVER = f"{PKG}/.debug.DebugCaptureReceiver"
HERE = os.path.dirname(os.path.abspath(__file__))


def adb_path():
    found = shutil.which("adb")
    if found:
        return found
    home = os.environ.get("ANDROID_HOME") or os.path.expanduser("~/Library/Android/sdk")
    candidate = os.path.join(home, "platform-tools", "adb")
    if os.path.exists(candidate):
        return candidate
    sys.exit("adb not found: add Android platform-tools to PATH or set ANDROID_HOME")


def shell(adb, *args):
    command = " ".join(shlex.quote(a) for a in args)
    return subprocess.run([adb, "shell", command], capture_output=True, text=True)


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("prefixes", nargs="*", help="only samples whose id starts with one of these")
    p.add_argument("--limit", type=int, default=0)
    p.add_argument("--delay", type=float, default=8.0, help="seconds between messages (Groq free tier: ~8 per minute)")
    p.add_argument("--text", help="send this one message instead of the samples")
    p.add_argument("--sender", default="HBL", help="SMS sender for --text")
    p.add_argument("--wallet", action="store_true", help="send --text as a wallet notification instead of an SMS")
    a = p.parse_args()

    adb = adb_path()
    if a.text:
        samples = [{"id": "custom", "from": "app" if a.wallet else "sms", "sender": a.sender, "text": a.text}]
    else:
        with open(os.path.join(HERE, "samples.jsonl"), encoding="utf-8") as f:
            samples = [json.loads(line) for line in f if line.strip() and not line.startswith("//")]
        if a.prefixes:
            samples = [s for s in samples if any(s["id"].startswith(x) for x in a.prefixes)]
        if a.limit:
            samples = samples[: a.limit]

    # Wallet samples are posted by the app itself, so it must know that package as a test wallet.
    if any(s.get("from") == "app" for s in samples):
        shell(adb, "am", "broadcast", "-n", RECEIVER, "-a", f"{PKG}.DEBUG_TEST_SOURCES")
        time.sleep(1)

    for i, s in enumerate(samples, 1):
        if s.get("from") == "app":
            shell(adb, "am", "broadcast", "-n", RECEIVER, "-a", f"{PKG}.DEBUG_NOTIFY", "--es", "body", s["text"])
        else:
            shell(adb, "am", "broadcast", "-n", RECEIVER, "-a", f"{PKG}.DEBUG_SMS", "--es", "sender", s.get("sender") or "HBL", "--es", "body", s["text"])
        print(f"[{i}/{len(samples)}] {s['id']}: {s['text'][:70]}")
        if i < len(samples):
            time.sleep(a.delay)
    print("Done. Results: adb logcat -s HisaabCapture:D HisaabDebug:I")


if __name__ == "__main__":
    main()
