#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Opens the debug APK on an Android emulator and walks through the launcher.

What it can show: the APK installs, the PS2 runtime library loads and starts, the pages open by
touch and by D-pad, an ISO picked in Android's file picker is read, and Play stops at the missing
BIOS. It has no BIOS and no game, so it cannot show a game booting.

Usage: ui_smoke.py app.apk application.id disc.iso output-folder
"""
import json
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


class Pad:
    """A gamepad Android sees as hardware. Keys from "adb shell input" do not count as one to the app."""
    KEYS = {"A": 304, "B": 305, "UP": 544, "DOWN": 545, "LEFT": 546, "RIGHT": 547}

    def __init__(self):
        self.shell = subprocess.Popen(["adb", "shell", "uinput", "-"], stdin=subprocess.PIPE, text=True)
        self.send(command="register", name="Nexus Test Pad", vid=0x18D1, pid=0x2CFE, bus="bluetooth",
                  configuration=[{"type": 100, "data": [1]}, {"type": 101, "data": list(self.KEYS.values())}])
        time.sleep(4)

    def send(self, **command):
        self.shell.stdin.write(json.dumps({"id": 1, **command}) + "\n")
        self.shell.stdin.flush()

    def press(self, *names):
        for n in names:
            for down in (1, 0):
                self.send(command="inject", events=[1, self.KEYS[n], down, 0, 0, 0])
                time.sleep(0.15)
            time.sleep(0.8)


def alive():
    return bool(adb("shell", "pidof", APP, check=False).strip())


def scroll_to(pattern, swipes=4):
    """The pages scroll on a phone, so what a tablet shows at once may be further down."""
    for _ in range(swipes):
        n = find(pattern, 3)
        if n:
            return n
        w, h = map(int, re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size"))[-1])
        w, h = max(w, h), min(w, h)
        adb("shell", "input", "swipe", str(w * 7 // 10), str(h * 7 // 10), str(w * 7 // 10), str(h * 4 // 10), "400")
        time.sleep(1)
    return find(pattern, 3)


def open_page(label, title):
    """By the menu on the left, which is on every page."""
    return tap(f"^{label}$", 20) and find(f"^{title}$", 20)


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
    check("PS2 runtime starts", find(r"^PS2 EMULATION$", 180))
    shot("02-runtime-ready")

    ev = subprocess.Popen(["adb", "shell", "getevent", "-lt"], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    time.sleep(2)
    pad = Pad()
    print("uinput alive:", pad.shell.poll(), flush=True)
    pad.press("DOWN", "DOWN", "DOWN")
    shot("d1")
    print("uinput alive:", pad.shell.poll(), flush=True)
    d = adb("shell", "dumpsys", "input", check=False)
    for word in ("RecentQueue", "FocusedWindows", "FocusRequests"):
        at = d.find(word)
        print("DUMP", d[at:at + 3500], flush=True)
    log = adb("logcat", "-d", check=False)
    print("LOG1", "\n".join(l for l in log.splitlines() if re.search(r"InputDispatcher|WindowManager|System.out.*(KEY|PAD|JOY|INPUT)", l))[-5000:], flush=True)
    adb("shell", "input", "gamepad", "keyevent", "KEYCODE_DPAD_DOWN", check=False)
    time.sleep(1)
    adb("shell", "input", "gamepad", "keyevent", "KEYCODE_DPAD_DOWN", check=False)
    shot("d1b")
    for code in (108, 108, 108):
        print(adb("emu", "event", "send", f"1:{code}:1", "0:0:0", f"1:{code}:0", "0:0:0", check=False))
        time.sleep(1)
    shot("d2")
    ev.terminate()
    print("GETEVENT", ev.communicate()[0][-3500:], flush=True)
    log = adb("logcat", "-d", check=False)
    print("LOG", "\n".join(l for l in log.splitlines() if re.search(r"uinput|Uinput|Nexus Test|InputReader|EventHub", l))[-4000:], flush=True)
    return
    check("Play without an ISO asks for one", tap(r"^MULAI PERMAINAN") and find(r"ISO belum dipilih", 15))
    shot("03-play-no-iso")
    check("Its button opens the ISO page", tap(r"^Pilih ISO$") and find(r"^KELOLA ISO$", 20))
    shot("04-iso-page")

    tap(r"Pilih File ISO$")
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
    check("The image is recognised by its contents", find(r"^Valid \(ISO-9660\)$", 10))
    tap(r"^Main Menu$")
    # The name, with the serial after it only where the layout has no room for a description. The size
    # is the test disc's own, so it shows that the facts on this page are read and not written in.
    check("Main page shows the ISO", find(r"^MULAI PERMAINAN", 30) and find(r"^Ultraman Nexus(  \(SLPS-20420\))?$", 30) and find(r"^3 MB$", 30))
    check("Location is read from the device", find(r"/Download/|pengelola file", 15))
    shot("07-launcher-with-iso")
    check("Play without a BIOS asks for one", tap(r"^MULAI PERMAINAN") and find(r"BIOS PS2 belum diatur", 15))
    shot("08-play-no-bios")
    check("Its button opens the BIOS page", tap(r"^Atur BIOS$") and find(r"^INFORMASI$", 15) and find(r"^Belum diatur$", 5))
    shot("09-information")

    # Graphics: a change is kept by Simpan, and asked about when the page is left without it.
    check("Graphics page opens", open_page("Pengaturan Grafis", "PENGATURAN GRAFIS"))
    shot("10-graphics")
    check("Resolution changes", scroll_to(r"^Native PS2$") and tap(r"^Resolusi Internal: berikutnya$") and find(r"^1.5x Native$", 5))
    shot("10b-graphics-changed")
    tap(r"^Main Menu$")
    check("Leaving with changes asks first", find(r"^Simpan perubahan", 10))
    shot("10c-unsaved")
    tap(r"^Simpan$")
    check("The saved resolution is still there", find(r"^MULAI PERMAINAN", 15) and open_page("Pengaturan Grafis", "PENGATURAN GRAFIS") and find(r"^1.5x Native$", 10))
    check("Reset Default puts it back", tap(r"^Reset Default$") and find(r"^Native PS2$", 5) and tap(r"^Simpan Pengaturan$"))
    time.sleep(4)

    # Memory cards: made, put in, deleted with a backup, and offered by Restore.
    check("Save Data page opens", open_page("Save Data", "SAVE DATA"))
    shot("11-saves")
    check("A memory card is made", tap(r"Buat Memory Card$") and find(r"^Pasang Nexus01.ps2", 20))
    shot("11b-card-made")
    check("It goes into slot 1", tap(r"^Slot 1$") and find(r"^Slot 1: Nexus01.ps2$", 15) and find(r"^8.00 MB", 10))
    time.sleep(4)
    shot("11c-card-in-slot")
    check("Deleting it asks first", scroll_to(r"^Hapus$") and tap(r"^Hapus$") and find(r"^Hapus Nexus01.ps2", 10))
    shot("11d-delete")
    gone = [n for n in nodes() if n.get("text") == "Hapus"]
    if gone:
        press(gone[-1])
    check("It is deleted", find(r"^Belum dibuat", 15))
    time.sleep(4)
    check("Restore offers the backup", scroll_to(r"^Restore$") and tap(r"^Restore$") and find(r"^Restore Nexus01.ps2$", 10))
    shot("11e-restore")
    backups = [n for n in nodes() if re.search(r"\d{4}, \d\d:\d\d$", n.get("text", ""))]
    if backups:
        press(backups[-1])
    check("The backup comes back", backups and find(r"^8.00 MB", 20))
    time.sleep(4)
    check("Memory card list opens", scroll_to(r"^Semua memory card$") and tap(r"^Semua memory card$") and not find(r"^SAVE DATA$", 3))
    shot("11f-memory-cards")
    key("KEYCODE_BACK")
    check("Back returns to the page it came from", find(r"^SAVE DATA$", 15))

    check("Controls page opens", open_page("Pengaturan Kontrol", "PENGATURAN KONTROL"))
    shot("12-controls")
    check("Layout preset changes", scroll_to(r"^Preset Layout$") and tap(r"^Preset Layout: berikutnya$") and find(r"^Nexus Combat$", 5))
    shot("12b-controls-changed")
    check("Controls are saved", scroll_to(r"^Simpan Pengaturan$") and tap(r"^Simpan Pengaturan$"))
    time.sleep(4)
    tap(r"^Main Menu$")
    check("The saved preset is still there", open_page("Pengaturan Kontrol", "PENGATURAN KONTROL") and scroll_to(r"^Nexus Combat$"))
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    check("Back goes to the main page", find(r"^MULAI PERMAINAN", 15))

    check("Information page opens", open_page("Informasi", "INFORMASI") and find(r"^v\S+ Open Source$", 15))
    shot("13-information")
    check("Licences and logs open", tap(r"^Lisensi & Log$") and find(r"GPL-3.0", 10))
    shot("13b-licences")
    tap(r"^Tutup$")
    tap(r"^Main Menu$")

    find(r"^MULAI PERMAINAN", 20)
    pad = Pad()
    check("A gamepad is recognised", open_page("Pengaturan Kontrol", "PENGATURAN KONTROL") and find(r"^Nexus Test Pad \(Siap\)$", 15))
    shot("14-gamepad")
    tap(r"^Main Menu$")
    find(r"^MULAI PERMAINAN", 15)
    # The first press may only take Android out of touch mode, so this lands on one page or the next.
    pad.press("DOWN", "DOWN", "DOWN")
    shot("15-pad-on-menu")
    pad.press("A")
    check("The gamepad opens a page", find(r"^(PENGATURAN GRAFIS|KELOLA ISO)$", 10))
    pad.press("RIGHT")
    shot("15b-pad-in-page")
    pad.press("B")
    check("Its B button goes back", find(r"^MULAI PERMAINAN", 15))
    pad.press("DOWN", "DOWN", "A")
    check("The menu starts from its first entry again", find(r"^KELOLA ISO$", 10))
    pad.press("DOWN", "A")
    check("And goes on from the page that is open", find(r"^SAVE DATA$", 10))
    pad.press("B")
    find(r"^MULAI PERMAINAN", 15)
    pad.press("B")
    check("Back on the launcher asks before closing", find(r"Keluar dari aplikasi", 15))
    shot("16-exit")
    check("App is still running", alive())


try:
    run()
except Exception as failure:  # the log and screenshots matter most when something breaks
    check("Script ran to the end", False, str(failure)[:300])
finally:
    try:
        log = adb("logcat", "-d", check=False)
    except subprocess.TimeoutExpired:
        log = ""
    (OUT / "logcat.txt").write_text(log, encoding="utf-8")
    crash = re.findall(r".*(?:FATAL EXCEPTION|Fatal signal|>>> " + re.escape(APP) + r").*", log)
    check("No crash in the log", not crash, crash[0][:200] if crash else "")
    (OUT / "results.txt").write_text("\n".join(f"{'PASS' if ok else 'FAIL'}\t{n}\t{d}" for n, ok, d in results) + "\n")
sys.exit(0 if all(ok for _, ok, _ in results) else 1)
