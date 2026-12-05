#!/usr/bin/env python3
"""Upgrade rehearsal: prove a real shipped APK survives its first cold start.

Run on the MwApi34 emulator before cutting a release:

    python3 android/tools/upgrade_rehearsal.py --apk /path/to/v0.83.0.apk \
        --expect-old-version 0.83.0 --minutes 10

The rehearsal is deliberately about the *old* app, not the candidate. It
installs the archived APK over nothing (a true upgrade starts from a device
that ran it), launches once, lets onboarding create the real database, and
then watches for ten minutes. A crash, an ANR, a native SQLite corruption
message, a crash dialog, or a process restart all fail the rehearsal. At the
end the on-disk database must exist and be non-empty; that is the file the
next APK's migrations will touch.
"""
from __future__ import annotations

import argparse
import json
import re
import subprocess
import sys
import time
from dataclasses import dataclass, field

DEFAULT_PACKAGE = "com.maxinesworld.app"
FAIL_PATTERNS = (
    ("fatal", re.compile(r"FATAL EXCEPTION")),
    ("anr", re.compile(r"ANR in " + re.escape(DEFAULT_PACKAGE))),
    ("sqlite", re.compile(r"SQLiteDatabaseCorruptException|database disk image is malformed|file is not a database")),
    ("native-sqlite", re.compile(r"E SQLiteLog.*(corrupt|malformed|not a database)", re.IGNORECASE)),
    ("room-open", re.compile(r"E Room.*(failed to open|corrupt)", re.IGNORECASE)),
)
DIALOG_MARKERS = ("Application Not Responding", "has stopped", "keeps stopping")


def run(args: list[str], serial: str | None = None, check: bool = True, timeout: int = 120) -> subprocess.CompletedProcess[str]:
    command = ["adb"]
    if serial:
        command += ["-s", serial]
    command += args
    result = subprocess.run(command, capture_output=True, text=True, timeout=timeout)
    if check and result.returncode != 0:
        raise RuntimeError(f"{' '.join(command)} failed ({result.returncode}): {result.stderr.strip()}")
    return result


def shell(*args: str, serial: str | None = None, check: bool = True) -> str:
    return run(["shell", *args], serial=serial, check=check).stdout


def wait_for_boot(serial: str | None, timeout: int = 180) -> None:
    run(["wait-for-device"], serial=serial, timeout=timeout)
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        if shell("getprop", "sys.boot_completed", serial=serial, check=False).strip() == "1":
            return
        time.sleep(2)
    raise RuntimeError("emulator did not finish booting")


def device_api(serial: str | None) -> int:
    raw = shell("getprop", "ro.build.version.sdk", serial=serial).strip()
    return int(raw)


def package_version(serial: str | None, package: str) -> str:
    dump = shell("dumpsys", "package", package, serial=serial, check=False)
    match = re.search(r"versionName=([^\s]+)", dump)
    return match.group(1) if match else ""


def install_apk(serial: str | None, package: str, apk: str) -> None:
    shell("pm", "uninstall", package, serial=serial, check=False)
    result = run(["install", "-r", "-d", apk], serial=serial)
    if "Success" not in result.stdout:
        raise RuntimeError(f"install failed: {result.stdout.strip()} {result.stderr.strip()}")


def cold_launch(serial: str | None, package: str) -> None:
    shell("am", "force-stop", package, serial=serial, check=False)
    shell("logcat", "-c", serial=serial, check=False)
    result = shell(
        "monkey", "-p", package, "-c", "android.intent.category.LAUNCHER", "1",
        serial=serial, check=False,
    )
    if "No activities found" in result:
        raise RuntimeError(f"{package} has no launcher activity")


def process_pid(serial: str | None, package: str) -> str:
    return shell("pidof", package, serial=serial, check=False).strip()


def resumed_with_package(serial: str | None, package: str) -> bool:
    dump = shell("dumpsys", "activity", "activities", serial=serial, check=False)
    return any(package in line and ("ResumedActivity" in line or "mResumed" in line) for line in dump.splitlines())


def crash_dialog_visible(serial: str | None) -> bool:
    dump = shell("dumpsys", "window", "windows", serial=serial, check=False)
    focus = "\n".join(line for line in dump.splitlines() if "mCurrentFocus" in line)
    return any(marker in focus for marker in DIALOG_MARKERS)


def classify(lines: list[str], package: str = DEFAULT_PACKAGE) -> list[str]:
    """Pure classifier so the polling rules are testable without an emulator."""
    failures: list[str] = []
    patterns = [
        ("anr", re.compile(r"ANR in " + re.escape(package))),
        *FAIL_PATTERNS[2:],
    ]
    for index, line in enumerate(lines):
        # AndroidRuntime splits the crash header: "FATAL EXCEPTION: main"
        # is followed by "Process: <package>, PID: ...".
        if "FATAL EXCEPTION" in line:
            nearby = "\n".join(lines[index:index + 6])
            if re.search(r"FATAL EXCEPTION.*" + re.escape(package), line) or f"Process: {package}," in nearby:
                failures.append(f"fatal: {line.strip()}")
        for name, pattern in patterns:
            if pattern.search(line):
                failures.append(f"{name}: {line.strip()}")
    return failures


def database_files(listing: str) -> list[tuple[str, int]]:
    """Parse `ls -l` output for real database files, ignoring journals and WALs."""
    found: list[tuple[str, int]] = []
    for line in listing.splitlines():
        parts = line.split()
        if len(parts) < 8 or not parts[-1].endswith(".db"):
            continue
        try:
            size = int(parts[4])
        except ValueError:
            continue
        found.append((parts[-1], size))
    return found


@dataclass
class Rehearsal:
    apk: str
    package: str = DEFAULT_PACKAGE
    minutes: float = 10.0
    serial: str | None = None
    expect_old_version: str = ""
    log: list[str] = field(default_factory=list)
    failures: list[str] = field(default_factory=list)
    pid_deaths: int = 0
    saw_ui: bool = False

    def observe(self) -> None:
        if not self.expect_old_version:
            raise RuntimeError("--expect-old-version is required")
        if device_api(self.serial) < 34:
            raise RuntimeError("upgrade rehearsal requires the API 34 emulator")
        install_apk(self.serial, self.package, self.apk)
        version = package_version(self.serial, self.package)
        if version != self.expect_old_version:
            raise RuntimeError(f"installed version {version!r} != expected {self.expect_old_version!r}")

        cold_launch(self.serial, self.package)
        started = time.monotonic()
        deadline = started + self.minutes * 60
        pid = process_pid(self.serial, self.package)
        give_up = time.monotonic() + 60
        while not pid and time.monotonic() < give_up:
            time.sleep(2)
            pid = process_pid(self.serial, self.package)
        if not pid:
            self.failures.append("app process never started after launch")
        offset = 0
        while time.monotonic() < deadline:
            chunk = shell("logcat", "-d", "-v", "brief", serial=self.serial, check=False)
            lines = chunk.splitlines()
            if len(lines) > offset:
                new = lines[offset:]
                offset = len(lines)
                self.log.extend(new)
                self.failures.extend(classify(new, self.package))
            current = process_pid(self.serial, self.package)
            if pid and current != pid:
                self.pid_deaths += 1
                self.failures.append(f"process restarted during rehearsal: {pid} -> {current or 'gone'}")
                pid = current
            if current and resumed_with_package(self.serial, self.package):
                self.saw_ui = True
            if crash_dialog_visible(self.serial):
                self.failures.append("crash/ANR dialog visible")
                break
            time.sleep(10)

        if not self.saw_ui:
            self.failures.append("app never reached the foreground")
        if process_pid(self.serial, self.package) == "":
            self.failures.append("app process is not alive at the end of the window")

        run(["root"], serial=self.serial, check=False)
        time.sleep(1)
        run(["wait-for-device"], serial=self.serial, check=False)
        listing = shell("ls", "-l", f"/data/data/{self.package}/databases", serial=self.serial, check=False)
        dbs = database_files(listing)
        if not dbs:
            self.failures.append(f"no app database file under /data/data/{self.package}/databases")
        self.failures.extend(f"database {name} is empty" for name, size in dbs if size == 0)

    def report(self) -> dict:
        return {
            "apk": self.apk,
            "package": self.package,
            "expected_version": self.expect_old_version,
            "minutes": self.minutes,
            "saw_ui": self.saw_ui,
            "pid_deaths": self.pid_deaths,
            "failures": self.failures,
        }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--apk", required=True)
    parser.add_argument("--package", default=DEFAULT_PACKAGE)
    parser.add_argument("--minutes", type=float, default=10.0)
    parser.add_argument("--serial")
    parser.add_argument("--expect-old-version", required=True)
    parser.add_argument("--report")
    args = parser.parse_args()

    rehearsal = Rehearsal(
        apk=args.apk,
        package=args.package,
        minutes=args.minutes,
        serial=args.serial,
        expect_old_version=args.expect_old_version,
    )
    try:
        wait_for_boot(args.serial)
        rehearsal.observe()
    except (RuntimeError, subprocess.TimeoutExpired) as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 2

    report = rehearsal.report()
    if args.report:
        with open(args.report, "w", encoding="utf-8") as handle:
            json.dump(report, handle, indent=2)
            handle.write("\n")
    if report["failures"]:
        for failure in report["failures"]:
            print(f"FAIL: {failure}", file=sys.stderr)
        return 1
    print(f"Upgrade rehearsal passed: {rehearsal.package} {rehearsal.expect_old_version} stayed up for {rehearsal.minutes:g} minutes with a non-empty database")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())