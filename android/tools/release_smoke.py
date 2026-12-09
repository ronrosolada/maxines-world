#!/usr/bin/env python3
"""Smoke the minified releaseSmoke APK through the child-critical screens.

Runs against a freshly installed package with cleared data. Uses uiautomator
rather than coordinates so it survives different emulator densities.
Set SMOKE_EXPECT_DENSITY to require a specific effective density in dpi.
"""
import argparse
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

BOUNDS = re.compile(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]")


class Smoke:
    def __init__(self, package: str, pin: str = "111111", child_name: str = "Smoke"):
        self.package = package
        self.pin = pin
        self.child_name = child_name
        self.expected_density = os.environ.get("SMOKE_EXPECT_DENSITY")

    def adb(self, *args: str) -> str:
        return subprocess.check_output(["adb", *args], text=True, stderr=subprocess.STDOUT, timeout=45)

    def dump(self) -> ET.Element:
        self.adb("shell", "uiautomator", "dump", "/sdcard/window.xml")
        self.adb("pull", "/sdcard/window.xml", "/tmp/release-smoke-window.xml")
        return ET.parse("/tmp/release-smoke-window.xml").getroot()

    def find(self, text=None, desc=None, prefix=False):
        for node in self.dump().iter("node"):
            value = node.get("text") if text is not None else node.get("content-desc")
            wanted = text if text is not None else desc
            if not value or not wanted:
                continue
            if (prefix and value.startswith(wanted)) or (not prefix and value == wanted):
                match = BOUNDS.match(node.get("bounds", ""))
                if match:
                    x = (int(match[1]) + int(match[3])) // 2
                    y = (int(match[2]) + int(match[4])) // 2
                    return x, y
        return None

    def tap(self, text=None, desc=None, prefix=False):
        point = self.find(text, desc, prefix)
        if not point:
            raise AssertionError(f"not on screen: text={text!r} desc={desc!r}")
        self.adb("shell", "input", "tap", str(point[0]), str(point[1]))
        time.sleep(0.5)

    def node_bounds(self, text=None, desc=None, prefix=False):
        root = self.dump()
        parents = {child: parent for parent in root.iter() for child in parent}
        for node in root.iter("node"):
            value = node.get("text") if text is not None else node.get("content-desc")
            wanted = text if text is not None else desc
            if value and wanted and ((prefix and value.startswith(wanted)) or value == wanted):
                target = node
                while target is not None and target.get("clickable") != "true":
                    target = parents.get(target)
                match = BOUNDS.match((target if target is not None else node).get("bounds", ""))
                if match:
                    return (
                        int(match[3]) - int(match[1]),
                        int(match[4]) - int(match[2]),
                    )
        return None

    def density(self) -> int:
        out = self.adb("shell", "wm", "density")
        for kind in ("Override", "Physical"):
            match = re.search(rf"^{kind} density:[ \t]*([0-9]+)[ \t]*\r?$", out, re.MULTILINE)
            if match and int(match[1]) > 0:
                return int(match[1])
        raise AssertionError(f"could not read display density from wm: {out.strip()!r}")

    def checked_density(self) -> int:
        dpi = self.density()
        expected = self.expected_density
        if expected is not None:
            if not re.fullmatch(r"[1-9][0-9]*", expected):
                raise AssertionError(f"invalid SMOKE_EXPECT_DENSITY: {expected!r}")
            if dpi != int(expected):
                raise AssertionError(f"display density is {dpi}dpi, expected {expected}dpi")
        return dpi

    def assert_touch_target(self, label, text=None, desc=None):
        size = self.node_bounds(text=text, desc=desc)
        if not size:
            raise AssertionError(f"touch target not on screen: {label}")
        dpi = self.checked_density()
        minimum = (48 * dpi + 159) // 160
        if size[1] < minimum:
            raise AssertionError(f"{label} is {size[1]}px tall, below {minimum}px (48dp)")
        print(f"stage: touch target {label} PASS (height={size[1]}px min={minimum}px density={dpi}dpi)")

    def wait(self, text=None, desc=None, prefix=False, timeout=25):
        deadline = time.time() + timeout
        while time.time() < deadline:
            if self.find(text, desc, prefix):
                return
            time.sleep(0.7)
        raise AssertionError(f"timed out waiting for text={text!r} desc={desc!r}")

    def wait_any(self, texts, timeout=25):
        deadline = time.time() + timeout
        while time.time() < deadline:
            for text in texts:
                if self.find(text=text):
                    return text
            time.sleep(0.7)
        raise AssertionError(f"timed out waiting for any of {texts}")

    def type_child_name(self, name: str):
        for node in self.dump().iter("node"):
            if node.get("class") == "android.widget.EditText":
                match = BOUNDS.match(node.get("bounds", ""))
                x = (int(match[1]) + int(match[3])) // 2
                y = (int(match[2]) + int(match[4])) // 2
                self.adb("shell", "input", "tap", str(x), str(y))
                time.sleep(0.3)
                self.adb("shell", "input", "text", name.replace(" ", "%s"))
                time.sleep(0.3)
                self.adb("shell", "input", "keyevent", "4")
                time.sleep(0.3)
                return
        raise AssertionError("no child-name field")

    def onboard(self):
        self.wait(text="Welcome to Maxine's World!")
        print("stage: onboarding welcome PASS")
        self.wait(text="Choose a 6-digit PIN")
        for digit in self.pin:
            self.tap(text=digit)
        self.wait(text="Re-enter your PIN")
        for digit in self.pin:
            self.tap(text=digit)
        self.wait(text="Create Child Profile")
        print("stage: onboarding pin PASS (confirmed)")
        self.type_child_name(self.child_name)
        self.tap(text="Start Learning!")
        self.wait(text="Who's learning today?")
        self.wait(text=self.child_name)
        print("stage: onboarding create-child PASS (profile listed)")
        self.tap(text=self.child_name)

    def run(self):
        if self.expected_density is not None:
            dpi = self.checked_density()
            print(f"stage: display density PASS (density={dpi}dpi expected={self.expected_density}dpi)")
        self.adb("shell", "am", "force-stop", self.package)
        cleared = self.adb("shell", "pm", "clear", self.package).strip()
        if cleared != "Success":
            raise AssertionError(f"could not clear {self.package}: {cleared!r}")
        self.adb("logcat", "-c")
        self.adb("shell", "am", "start", "-W", "-n", f"{self.package}/com.maxinesworld.app.MainActivity")
        self.onboard()

        print("stage: home")
        self.wait(text="Assessment Arena")
        # Quick Bits (the video explorer).
        print("stage: quick bits")
        self.tap(desc="Quick Bits video explorer", prefix=True)
        self.wait_any(["Quick Bits", "All Shorts", "No videos yet"])
        self.adb("shell", "input", "keyevent", "4")
        self.wait(text="Assessment Arena")

        # Assessment Arena: open a subject, start a pack, land on Q1.
        print("stage: arena")
        self.tap(desc="Grade 3 Assessment Arena", prefix=True)
        # The arena opens on Mathematics; the smoke asserts the Filipino pack.
        self.wait(desc="Filipino")
        self.tap(desc="Filipino")
        self.wait(text="Grade 3 Filipino", prefix=True)
        self.wait(text="Take quiz")
        self.assert_touch_target("Take quiz", text="Take quiz")
        self.tap(text="Take quiz")
        self.wait(text="Tanong 1 sa 10")
        if not self.find(text="Tingnan ang Sagot"):
            raise AssertionError("Filipino pack did not render Filipino arena copy")
        if self.find(text="Check Answer"):
            raise AssertionError("Filipino pack fell back to English arena copy")
        self.assert_touch_target("Listen chip", text="Pakinggan")
        self.assert_touch_target("Hint chip", text="Pahiwatig")
        # Submit an answer and require a non-colour correctness cue.
        self.tap(text="A")
        self.tap(text="Tingnan ang Sagot")
        self.wait(text="Susunod na tanong")
        # The Milo panel renders the localized correctness header as a text live
        # region; it no longer draws a separate check/close icon, so the
        # non-colour cue to require is that header string (correct vs clue).
        # Colour-only feedback would show neither.
        if not (self.find(text="Tama! Napakagaling!") or self.find(text="Pahiwatig:")):
            raise AssertionError("answer feedback had no textual correctness cue, only colour")
        print("stage: arena q1")

        print("stage: relaunch home")
        self.adb("shell", "am", "force-stop", self.package)
        self.adb("shell", "am", "start", "-W", "-n", f"{self.package}/com.maxinesworld.app.MainActivity")
        self.wait_any(["Who's learning today?", "Assessment Arena", "Hi, "])
        if self.find(text="Who's learning today?"):
            self.tap(text=self.child_name)
        self.wait(text="Assessment Arena")

        # Parent gate.
        point = self.find(desc="Parents, locked")
        if point:
            self.adb("shell", "input", "tap", str(point[0]), str(point[1]))
        else:
            self.tap(text="Parents")
        self.wait_any(["Parent Access", "Enter Parent PIN"])
        print("stage: parent gate")

        if not self.adb("shell", "pidof", self.package).strip():
            raise AssertionError("app process died during smoke run")
        self.check_crash_log()

    def check_crash_log(self):
        log = self.adb("logcat", "-d", "-v", "threadtime")
        for match in re.finditer(r"FATAL EXCEPTION", log):
            tail = log[match.start(): match.start() + 2500]
            if self.package in tail:
                raise AssertionError("app crash in logcat:\n" + tail)
        for term in ("ClassNotFoundException", "NoSuchMethodError", "NoClassDefFoundError"):
            for match in re.finditer(term, log):
                nearby = log[max(0, match.start() - 2000): match.start() + 500]
                if self.package in nearby:
                    raise AssertionError(f"{term} near the app in logcat")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--package", default="com.maxinesworld.app.releasesmoke")
    args = parser.parse_args()
    smoke = Smoke(args.package)
    try:
        smoke.run()
    except Exception as error:
        print(f"RELEASE SMOKE FAILED: {error}", file=sys.stderr)
        try:
            smoke.adb("shell", "uiautomator", "dump", "/sdcard/failure.xml")
            smoke.adb("pull", "/sdcard/failure.xml", "/tmp/release-smoke-failure.xml")
            print("UI dump: /tmp/release-smoke-failure.xml", file=sys.stderr)
            print(smoke.adb("logcat", "-d", "-t", "200"), file=sys.stderr)
        except Exception:
            pass
        return 1
    print("RELEASE SMOKE PASSED: onboarding, child home, Quick Bits, Arena Q1, parent gate")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
