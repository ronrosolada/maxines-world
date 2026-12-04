#!/usr/bin/env python3
"""Run the seeded-data upgrade rehearsal for a shipped APK on a disposable emulator.

The old APK is installed with its data directory cleared, onboarded through the
UI (PIN + child), then five feature rows are seeded. A before-snapshot of every
Room table is taken, the candidate APK is installed over it with ``adb install
-r``, and the same tables are compared after migration.

Why SQL seeding below: the archived release APK is not debuggable, so the
``run-as`` recipe is unavailable, and the app has no UI automation hooks for
video quizzes, completed Arena packs, phrases, treats, or journal photos. The
rows are inserted only on a disposable test emulator, after the app has created
a real database through onboarding. The migration path, Room schema, file
storage, and process restart are all the real ones.

Exit codes: 0 rehearsal passed, 1 rehearsal failed, 2 precondition failure.
"""

from __future__ import annotations

import argparse
import json
import os
import shutil
import sqlite3
import subprocess
import sys
import tarfile
import tempfile
import time
from pathlib import Path

PACKAGE = "com.maxinesworld.app"
ACTIVITY = f"{PACKAGE}/com.maxinesworld.app.MainActivity"
PIN = "246824"
CHILD = "Test Kid"

SEED_SQL = [
    "INSERT OR REPLACE INTO video_watch_ledger(id,childId,mediaId,subjectId,"
    "accreditedSeconds,quizPassed,bestQuizScore,firstPassedAtEpochMillis,"
    "lastWatchedAtEpochMillis) SELECT 'wp9-video',id,'wp9-media','math',600,1,"
    "87,1700000000000,1700000000000 FROM child_profiles LIMIT 1",
    "INSERT OR REPLACE INTO mini_game_results(sessionId,idempotencyKey,"
    "rewardBreakId,childId,gameId,startedAtEpochMillis,endedAtEpochMillis,"
    "roundsCompleted,successfulActions,pawTokensEarned,collectibleId) SELECT "
    "'wp9-arena','wp9-arena-key','wp9-reward-break',id,'arena-pack',"
    "1700000000000,1700000060000,10,8,15,'wp9-collectible' FROM child_profiles LIMIT 1",
    "INSERT OR REPLACE INTO inventory(id,childId,itemId,acquiredAtEpochMillis) "
    "SELECT 'wp9-treat',id,'treat-carrot',1700000000000 FROM child_profiles LIMIT 1",
    "INSERT OR REPLACE INTO progress_events(id,childId,skillId,lessonId,"
    "activityId,eventType,accuracy,attempts,hintsUsed,responseTimeMs,timestamp,"
    "syncStatus) SELECT 'wp9-phrase',id,'filipino-greeting','wp9-lesson',"
    "'wp9-phrase','PHRASE_COMPLETE',0.9,1,0,1200,1700000000000,'PENDING' "
    "FROM child_profiles LIMIT 1",
    "INSERT OR REPLACE INTO reward_ledger(id,childId,amount,sourceKey,"
    "occurredAtEpochMillis) SELECT 'wp9-reward',id,1,'wp9-quiz',1700000000000 "
    "FROM child_profiles LIMIT 1",
    "INSERT OR REPLACE INTO rewards(id,childId,type,subject,amount,earnedAt,"
    "metadata) SELECT 'wp9-reward-row',id,'STARS','math',5,1700000000000,'{}' "
    "FROM child_profiles LIMIT 1",
    "INSERT OR REPLACE INTO collected_badges(id,childId,badgeId,biome,"
    "earnedDate,earnedAtEpochMillis) SELECT 'wp9-badge',id,'wp9-badge',"
    "'grassland','2026-12-05',1700000000000 FROM child_profiles LIMIT 1",
    "INSERT OR REPLACE INTO daily_quest_completions(id,childId,dayKey,questId,"
    "completionEventId,completedAtEpochMillis) SELECT 'wp9-quest',id,"
    "'2026-12-05','wp9-quest','wp9-quest-event',1700000000000 "
    "FROM child_profiles LIMIT 1",
]

EXPECT = {
    "child_profiles": {"name": CHILD},
    "video_watch_ledger": {"id": "wp9-video", "quizPassed": 1, "bestQuizScore": 87.0},
    "mini_game_results": {"sessionId": "wp9-arena", "roundsCompleted": 10},
    "inventory": {"id": "wp9-treat"},
    "progress_events": {"id": "wp9-phrase", "eventType": "PHRASE_COMPLETE"},
    "reward_ledger": {"id": "wp9-reward"},
    "rewards": {"id": "wp9-reward-row", "amount": 5},
    "collected_badges": {"id": "wp9-badge", "badgeId": "wp9-badge"},
    "daily_quest_completions": {"id": "wp9-quest", "questId": "wp9-quest"},
}


class PreconditionError(RuntimeError):
    pass


def run(cmd: list[str], check: bool = True) -> subprocess.CompletedProcess:
    result = subprocess.run(cmd, text=True, capture_output=True)
    if check and result.returncode != 0:
        raise RuntimeError(
            f"command failed ({result.returncode}): {' '.join(cmd)}\n"
            f"{result.stdout}\n{result.stderr}"
        )
    return result


class Rehearsal:
    def __init__(self, serial: str, workdir: Path, disposable: bool = False):
        self.serial = serial
        self.workdir = workdir
        self.disposable = disposable
        self.failures: list[str] = []

    def adb(self, *args: str, check: bool = True) -> subprocess.CompletedProcess:
        return run(["adb", "-s", self.serial, *args], check=check)

    def shell(self, command: str, check: bool = True) -> str:
        return self.adb("shell", command, check=check).stdout.strip()

    def preconditions(self) -> None:
        if not self.serial.startswith("emulator-") and not self.disposable:
            raise PreconditionError(
                "refusing a physical device without --i-am-on-a-disposable-device: "
                "the archived release APK is not debuggable and snapshotting needs root"
            )
        state = run(["adb", "-s", self.serial, "get-state"], check=False).stdout.strip()
        if state != "device":
            raise PreconditionError(f"{self.serial} is not ready ({state or 'offline'})")
        root = run(["adb", "-s", self.serial, "root"], check=False)
        run(["adb", "-s", self.serial, "wait-for-device"])
        if "cannot run as root" in (root.stdout + root.stderr).lower():
            raise PreconditionError("emulator is not userdebug; adb root unavailable")
        self.api = int(self.shell("getprop ro.build.version.sdk"))

    def install(self, apk: Path, keep_data: bool) -> None:
        if not keep_data:
            self.shell(f"pm uninstall {PACKAGE}", check=False)
            self.adb("uninstall", PACKAGE, check=False)
        args = ["install", "-r"]
        result = self.adb(*args, str(apk), check=False)
        if result.returncode != 0:
            raise RuntimeError(f"install failed for {apk}:\n{result.stdout}\n{result.stderr}")

    def version_code(self, apk: Path) -> int:
        aapt = Path(
            os.environ.get(
                "AAPT2", "/home/ron/android-sdk/build-tools/36.0.0/aapt2"
            )
        )
        if not aapt.exists():
            raise PreconditionError(f"aapt2 not found at {aapt}")
        out = run([str(aapt), "dump", "badging", str(apk)]).stdout
        for line in out.splitlines():
            if line.startswith("package:"):
                for token in line.split():
                    if token.startswith("versionCode="):
                        return int(token.split("=", 1)[1].strip("'"))
        raise RuntimeError(f"no versionCode in {apk}")

    # ---- UI onboarding -------------------------------------------------
    def dump(self) -> str:
        self.adb("shell", "uiautomator", "dump", "/sdcard/wp9.xml")
        return self.adb("pull", "/sdcard/wp9.xml", str(self.workdir / "ui.xml")).stdout

    def texts(self) -> set[str]:
        self.dump()
        import xml.etree.ElementTree as ET

        root = ET.parse(self.workdir / "ui.xml").getroot()
        return {
            (node.get("text") or node.get("content-desc") or "").strip()
            for node in root.iter("node")
            if node.get("text") or node.get("content-desc")
        }

    def tap_text(self, text: str) -> bool:
        self.dump()
        import xml.etree.ElementTree as ET

        root = ET.parse(self.workdir / "ui.xml").getroot()
        for node in root.iter("node"):
            label = (node.get("text") or node.get("content-desc") or "").strip()
            if label == text:
                bounds = node.get("bounds", "")
                nums = [int(v) for v in bounds.replace("][", ",").strip("[]").split(",")]
                x, y = (nums[0] + nums[2]) // 2, (nums[1] + nums[3]) // 2
                self.adb("shell", "input", "tap", str(x), str(y))
                return True
        return False

    def wait_text(self, text: str, timeout: float = 25) -> None:
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            if text in self.texts():
                return
            time.sleep(0.5)
        raise PreconditionError(f"timed out waiting for {text!r}")

    def onboard(self) -> None:
        self.adb("logcat", "-c")
        self.adb("shell", "am", "start", "-W", "-n", ACTIVITY)
        self.wait_text("Choose a 6-digit PIN", 60)
        for digit in PIN:
            self.tap_text(digit)
        self.wait_text("Re-enter your PIN")
        for digit in PIN:
            self.tap_text(digit)
        if "Create Child Profile" in self.texts():
            self.dump()
            # The name field is the first editable input on the screen.
            import xml.etree.ElementTree as ET

            root = ET.parse(self.workdir / "ui.xml").getroot()
            field = next(
                (n for n in root.iter("node") if n.get("class", "").endswith("EditText")),
                None,
            )
            if field is None:
                raise PreconditionError("child name field not found")
            nums = [
                int(v)
                for v in field.get("bounds", "")
                .replace("][", ",")
                .strip("[]")
                .split(",")
            ]
            self.adb(
                "shell",
                "input",
                "tap",
                str((nums[0] + nums[2]) // 2),
                str((nums[1] + nums[3]) // 2),
            )
            self.adb("shell", "input", "text", CHILD.replace(" ", "%s"))
            self.tap_text("Start Learning!")
            self.wait_text("Who's learning today?")
            self.tap_text(CHILD)
        self.wait_text("Home")

    # ---- snapshots -----------------------------------------------------
    def database_path(self) -> str:
        return f"/data/data/{PACKAGE}/databases/maxines_world.db"

    def pull_state(self, name: str) -> Path:
        self.adb("shell", "am", "force-stop", PACKAGE)
        self.shell(
            f"cd /data/data/{PACKAGE} && tar cf /sdcard/wp9-state.tar databases files"
        )
        dest = self.workdir / name
        if dest.exists():
            shutil.rmtree(dest)
        dest.mkdir(parents=True)
        self.adb("pull", "/sdcard/wp9-state.tar", str(self.workdir / f"{name}.tar"))
        with tarfile.open(self.workdir / f"{name}.tar") as tar:
            tar.extractall(dest)
        return dest

    @staticmethod
    def snapshot(directory: Path) -> dict:
        db_file = directory / "databases" / "maxines_world.db"
        if not db_file.exists():
            raise RuntimeError(f"no database in snapshot {directory}")
        db = sqlite3.connect(f"file:{db_file}?mode=ro", uri=True)
        db.row_factory = sqlite3.Row
        tables = [
            r[0]
            for r in db.execute(
                "SELECT name FROM sqlite_master WHERE type='table' "
                "AND name NOT LIKE 'sqlite_%' ORDER BY name"
            )
        ]
        tables = [t for t in tables if t != "room_master_table"]
        out = {"user_version": db.execute("PRAGMA user_version").fetchone()[0], "tables": {}}
        for table in tables:
            rows = [dict(r) for r in db.execute(f'SELECT * FROM "{table}"')]
            out["tables"][table] = rows
        db.close()
        files = directory / "files"
        out["files"] = sorted(
            str(p.relative_to(directory))
            for p in files.rglob("*")
            if p.is_file()
        ) if files.exists() else []
        return out

    def seed(self) -> None:
        script = self.workdir / "seed.sql"
        script.write_text("BEGIN;\n" + ";\n".join(SEED_SQL) + ";\nCOMMIT;\n")
        self.adb("push", str(script), "/sdcard/wp9-seed.sql")
        self.shell(
            f"sqlite3 {self.database_path()} < /sdcard/wp9-seed.sql"
        )
        counts = self.shell(
            f'sqlite3 {self.database_path()} "'
            "SELECT (SELECT COUNT(*) FROM video_watch_ledger WHERE id='wp9-video'),"
            "(SELECT COUNT(*) FROM mini_game_results WHERE sessionId='wp9-arena'),"
            "(SELECT COUNT(*) FROM inventory WHERE id='wp9-treat'),"
            "(SELECT COUNT(*) FROM progress_events WHERE id='wp9-phrase'),"
            "(SELECT COUNT(*) FROM reward_ledger WHERE id='wp9-reward'),"
            "(SELECT COUNT(*) FROM rewards WHERE id='wp9-reward-row'),"
            "(SELECT COUNT(*) FROM collected_badges WHERE id='wp9-badge'),"
            "(SELECT COUNT(*) FROM daily_quest_completions WHERE id='wp9-quest');\""
        )
        if counts.replace("|", ",") != "1,1,1,1,1,1,1,1":
            raise RuntimeError(f"seed rows missing: {counts}")

    def compare(self, before: dict, after: dict) -> None:
        if after["user_version"] <= before["user_version"]:
            self.failures.append(
                f"database version did not advance: {before['user_version']} -> {after['user_version']}"
            )
        for table, rows_before in before["tables"].items():
            rows_after = after["tables"].get(table)
            if rows_after is None:
                self.failures.append(f"table lost in upgrade: {table}")
                continue
            for row in rows_before:
                if not any(
                    all(candidate.get(k) == v for k, v in row.items())
                    for candidate in rows_after
                ):
                    self.failures.append(f"row changed or lost in {table}: {row}")
        for table, expected in EXPECT.items():
            rows = after["tables"].get(table, [])
            for row in rows:
                if all(row.get(k) == v for k, v in expected.items()):
                    break
            else:
                self.failures.append(f"expected row not found in {table}: {expected}")
        if "files/maxines-media/catalog.json" not in after["files"]:
            self.failures.append("media catalog file missing after upgrade")

    def app_started(self) -> None:
        self.adb("shell", "am", "start", "-W", "-n", ACTIVITY)
        deadline = time.monotonic() + 60
        while time.monotonic() < deadline:
            if self.shell(f"pidof {PACKAGE}", check=False):
                break
            time.sleep(1)
        else:
            self.failures.append("candidate app process never started")
            return
        time.sleep(5)
        resumed = self.shell("dumpsys activity activities | grep -m1 ResumedActivity")
        if "MainActivity" not in resumed:
            self.failures.append(f"candidate did not resume MainActivity: {resumed}")
        crash = self.shell(
            f"logcat -d -v brief | grep -E 'FATAL EXCEPTION|ANR in {PACKAGE}' | tail -5",
            check=False,
        )
        if crash:
            self.failures.append(f"crash/ANR markers after upgrade:\n{crash}")

    def run(self, old_apk: Path, new_apk: Path, report: Path) -> int:
        self.preconditions()
        old_code = self.version_code(old_apk)
        new_code = self.version_code(new_apk)
        if new_code <= old_code:
            raise PreconditionError(
                f"candidate versionCode {new_code} must exceed shipped {old_code}"
            )

        self.install(old_apk, keep_data=False)
        self.onboard()
        self.seed()

        before = self.pull_state("before")
        before_snap = self.snapshot(before)

        self.install(new_apk, keep_data=True)
        self.app_started()
        # A real reboot proves the migrated database opens on a fresh boot too.
        self.adb("reboot")
        self.adb("wait-for-device")
        deadline = time.monotonic() + 180
        while time.monotonic() < deadline:
            booted = self.shell("getprop sys.boot_completed", check=False)
            if booted.strip() == "1":
                break
            time.sleep(2)
        else:
            self.failures.append("emulator did not finish booting after reboot")
        self.adb("root", check=False)
        self.adb("wait-for-device")
        time.sleep(2)
        self.app_started()
        after = self.pull_state("after")
        after_snap = self.snapshot(after)

        self.compare(before_snap, after_snap)
        result = {
            "package": PACKAGE,
            "serial": self.serial,
            "api": self.api,
            "old": {"apk": str(old_apk), "versionCode": old_code},
            "new": {"apk": str(new_apk), "versionCode": new_code},
            "database": {
                "before": before_snap["user_version"],
                "after": after_snap["user_version"],
            },
            "tables": {t: len(r) for t, r in after_snap["tables"].items()},
            "failures": self.failures,
        }
        report.parent.mkdir(parents=True, exist_ok=True)
        report.write_text(json.dumps(result, indent=2) + "\n")
        return 0 if not self.failures else 1


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--old", "--old-apk", dest="old_apk", required=True, type=Path)
    parser.add_argument("--new", "--new-apk", dest="new_apk", required=True, type=Path)
    parser.add_argument("--serial", default="emulator-5554")
    parser.add_argument("--i-am-on-a-disposable-device", action="store_true")
    parser.add_argument(
        "--report",
        type=Path,
        default=Path.home() / ".hermes/cache/scratch/wp9/upgrade-check.json",
    )
    args = parser.parse_args()
    work = Path(tempfile.mkdtemp(prefix="wp9-upgrade-"))
    try:
        rehearsal = Rehearsal(args.serial, work, args.i_am_on_a_disposable_device)
        return rehearsal.run(args.old_apk, args.new_apk, args.report)
    except PreconditionError as exc:
        print(f"PRECONDITION: {exc}", file=sys.stderr)
        return 2
    except Exception as exc:  # noqa: BLE001 - CLI boundary
        print(f"REHEARSAL ERROR: {exc}", file=sys.stderr)
        return 1
    finally:
        shutil.rmtree(work, ignore_errors=True)


if __name__ == "__main__":
    raise SystemExit(main())