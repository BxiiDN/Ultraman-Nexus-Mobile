#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Opens the debug APK on an Android emulator and walks through the launcher.

What it can show: the APK installs, the PS2 runtime library loads and starts, the pages open by
touch and by D-pad, an ISO picked in Android's file picker is read, and Play stops at the missing
BIOS. It has no BIOS and no game, so it cannot show a game booting.

Usage: ui_smoke.py app.apk application.id disc.iso output-folder
"""
import pathlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

APK, APP, ISO, OUT = sys.argv[1], sys.argv[2], pathlib.Path(sys.argv[3]), pathlib.Path(sys.argv[4])
OUT.mkdir(parents=True, exist_ok=True)
results = []


def adb(*args, check=True, binary=False):
    r = subprocess.run(["adb", *args], capture_output=True, timeout=300)
    if check and r.returncode:
        raise RuntimeError(f"adb {' '.join(args)}: {r.stderr.decode(errors='replace')}")
    return r.stdout if binary else r.stdout.decode(errors="replace")


def shot(name):
    (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", binary=True))


def nodes():
    for _ in range(4):
        text = adb("exec-out", "uiautomator", "dump", "/dev/tty", check=False)
        m = re.search(r"<\?xml.*</hierarchy>", text, re.S)
        if m:
            return [n.attrib for n in ET.fromstring(m.group(0)).iter("node")]
        time.sleep(2)
    return []


def find(pattern, timeout=40):
    end = time.time() + timeout
    while time.time() < end:
        seen = nodes()
        # The emulator's own system apps stall on a slow runner. Their dialog is not part of the test.
        stalled = any("isn't responding" in n.get("text", "") for n in seen)
        for n in seen:
            if stalled and n.get("text") == "Wait":
                press(n)
            elif not stalled and re.search(pattern, n.get("text", "") or n.get("content-desc", "")):
                return n
        time.sleep(1)
    return None


def press(n):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", n["bounds"]))
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
    time.sleep(2)


def tap(pattern, timeout=40):
    n = find(pattern, timeout)
    if n is None:
        return False
    press(n)
    return True


def check(name, ok, detail=""):
    results.append((name, bool(ok), detail))
    print(("PASS  " if ok else "FAIL  ") + name + (f"  ({detail})" if detail else ""), flush=True)
    return ok


def key(*names):
    for n in names:
        adb("shell", "input", "keyevent", n)
        time.sleep(0.7)


def alive():
    return bool(adb("shell", "pidof", APP, check=False).strip())


def run():
    print("ABIs:", adb("shell", "getprop", "ro.product.cpu.abilist").strip())
    adb("shell", "settings", "put", "global", "hide_error_dialogs", "1", check=False)
    for _ in range(60):  # shared storage comes up some time after the boot is reported complete
        if "ready" in adb("shell", "mkdir -p /sdcard/Download && touch /sdcard/Download/.t && rm /sdcard/Download/.t && echo ready", check=False):
            break
        time.sleep(3)
    time.sleep(30)
    adb("push", str(ISO), "/sdcard/Download/" + ISO.name)
    adb("shell", "settings", "put", "secure", "immersive_mode_confirmations", "confirmed", check=False)
    out = adb("install", "-g", APK, check=False)
    if not check("APK installs", "Success" in out, out.strip()[-120:]):
        return
    adb("logcat", "-c", check=False)
    adb("shell", "am", "start", "-W", "-n", f"{APP}/com.armsx2.BootSplashActivity")
    opened = check("Launcher opens", find(r"MULAI PERMAINAN", 120))
    shot("01-launcher")
    if not opened:
        return
    check("PS2 runtime starts", find(r"RUNTIME PS2 SIAP", 180))
    shot("02-runtime-ready")

    check("Play without an ISO asks for one", tap(r"^MULAI PERMAINAN") and find(r"ISO belum dipilih", 15))
    shot("03-play-no-iso")
    check("Its button opens the ISO page", tap(r"^Pilih ISO$") and find(r"^Tambah game$", 20))
    shot("04-iso-page")

    tap(r"^Pilih file ISO$")
    time.sleep(4)
    shot("05-file-picker")
    # Whole names only: the picker also has a "Preview the file ..." button on each file.
    stem = "^" + re.escape(ISO.name) + "$"
    if not tap(stem, 8):
        tap(r"^Show roots$", 10)
        shot("05b-roots")
        tap(r"^Downloads?$", 10)
        shot("05c-downloads")
        tap(stem, 15)
    check("ISO picked in Android's file picker", find(r"SLPS-20420", 60))
    shot("06-iso-read")
    check("Title comes from the game database", find(r"^(ウルトラマンネクサス|Ultraman Nexus)$", 10))
    tap(r"^Kembali$")
    # The name, with the serial after it only where the layout has no room for a description. The size
    # is the test disc's own, so it shows that the facts on this page are read and not written in.
    check("Main page shows the ISO", find(r"^MULAI PERMAINAN", 30) and find(r"^Ultraman Nexus(  \(SLPS-20420\))?$", 30) and find(r"^3 MB$", 30))
    check("Location is read from the device", find(r"/Download/|pengelola file", 15))
    shot("07-launcher-with-iso")
    check("Play without a BIOS asks for one", tap(r"^MULAI PERMAINAN") and find(r"BIOS PS2 belum diatur", 15))
    shot("08-play-no-bios")
    check("Its button opens the BIOS page", tap(r"^Atur BIOS$") and not find(r"^MULAI PERMAINAN", 3))
    shot("09-bios-page")
    key("KEYCODE_BACK", "KEYCODE_BACK")

    for name, label, expect in (
        ("10-graphics", r"^Pengaturan Grafis$", r"Resolusi|Renderer|Upscal|Tampilan"),
        ("11-saves", r"^Save Data$", r"^Memory Card PS2$"),
        ("12-controls", r"^Pengaturan Kontrol$", r"Kontrol|Kontroler|Controller"),
        ("13-information", r"^Informasi$", r"GPU dan driver"),
    ):
        ok = find(r"^MULAI PERMAINAN", 20) and tap(label) and find(expect, 30)
        time.sleep(2)
        check(f"Page opens: {name[3:]}", ok)
        shot(name)
        if name == "11-saves":
            check("Memory card page opens", tap(r"^Kelola Memory Card$") and not find(r"^Simpan otomatis$", 3))
            shot("11b-memory-cards")
            key("KEYCODE_BACK")
        key("KEYCODE_BACK")

    find(r"^MULAI PERMAINAN", 20)
    # The first press only takes Android out of touch mode, the second lands on the first row.
    key(*["KEYCODE_DPAD_DOWN"] * 4)
    shot("14-dpad")
    key("KEYCODE_DPAD_CENTER")
    check("A D-pad opens a page", not find(r"^MULAI PERMAINAN", 4))
    shot("15-dpad-opened")
    key("KEYCODE_BACK")
    find(r"^MULAI PERMAINAN", 15)
    key("KEYCODE_BACK")
    check("Back on the launcher asks before closing", find(r"Keluar dari aplikasi", 15))
    shot("16-exit")
    check("App is still running", alive())


try:
    run()
except Exception as failure:  # the log and screenshots matter most when something breaks
    check("Script ran to the end", False, str(failure)[:300])
finally:
    log = adb("logcat", "-d", check=False)
    (OUT / "logcat.txt").write_text(log, encoding="utf-8")
    crash = re.findall(r".*(?:FATAL EXCEPTION|Fatal signal|>>> " + re.escape(APP) + r").*", log)
    check("No crash in the log", not crash, crash[0][:200] if crash else "")
    (OUT / "results.txt").write_text("\n".join(f"{'PASS' if ok else 'FAIL'}\t{n}\t{d}" for n, ok, d in results) + "\n")
sys.exit(0 if all(ok for _, ok, _ in results) else 1)
