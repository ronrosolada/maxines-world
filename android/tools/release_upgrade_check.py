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
import hashlib
import json
import os
import re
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


def run(
    cmd: list[str], check: bool = True, timeout: float = 120
) -> subprocess.CompletedProcess:
    result = subprocess.run(cmd, text=True, capture_output=True, timeout=timeout)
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
        if not self.serial.startswith("emulator-"):
            raise PreconditionError(
                "only a fresh disposable emulator is supported: the archived "
                "release APK is not debuggable and the harness clears app data"
            )
        state = run(
            ["adb", "-s", self.serial, "get-state"], check=False
        ).stdout.strip()
        if state != "device":
            raise PreconditionError(f"{self.serial} is not ready ({state or 'offline'})")
        qemu = run(
            ["adb", "-s", self.serial, "shell", "getprop", "ro.kernel.qemu"],
            check=False,
        ).stdout.strip()
        if qemu != "1":
            raise PreconditionError(
                f"{self.serial} is not an emulator (ro.kernel.qemu={qemu or 'unset'})"
            )
        root = run(["adb", "-s", self.serial, "root"], check=False)
        run(["adb", "-s", self.serial, "wait-for-device"])
        if "cannot run as root" in (root.stdout + root.stderr).lower():
            raise PreconditionError("emulator is not userdebug; adb root unavailable")
        uid = self.shell("id -u")
        if uid != "0":
            raise PreconditionError(f"adb root did not yield uid 0 (got {uid!r})")
        installed = self.shell(f"pm path {PACKAGE}", check=False).strip()
        if installed:
            raise PreconditionError(
                f"{PACKAGE} is already installed on {self.serial}; "
                "remove it manually before a clean rehearsal"
            )
        self.api = int(self.shell("getprop ro.build.version.sdk"))

    def install(self, apk: Path, keep_data: bool) -> None:
        if not keep_data:
            installed = self.shell(f"pm path {PACKAGE}", check=False).strip()
            if installed:
                raise PreconditionError(
                    f"{PACKAGE} is already installed; refusing to uninstall it"
                )
        args = ["install", "-r"]
        result = self.adb(*args, str(apk), check=False)
        if result.returncode != 0:
            raise RuntimeError(f"install failed for {apk}:\n{result.stdout}\n{result.stderr}")

    def apk_identity(self, apk: Path) -> dict:
        aapt = Path(
            os.environ.get(
                "AAPT2", "/home/ron/android-sdk/build-tools/36.0.0/aapt2"
            )
        )
        if not aapt.exists():
            raise PreconditionError(f"aapt2 not found at {aapt}")
        out = run([str(aapt), "dump", "badging", str(apk)]).stdout
        package = version_name = ""
        version_code = 0
        for line in out.splitlines():
            if not line.startswith("package:"):
                continue
            for token in line.split():
                if token.startswith("name="):
                    package = token.split("=", 1)[1].strip("'")
                elif token.startswith("versionName="):
                    version_name = token.split("=", 1)[1].strip("'")
                elif token.startswith("versionCode="):
                    version_code = int(token.split("=", 1)[1].strip("'"))
        if not package or not version_code:
            raise RuntimeError(f"cannot parse package/versionCode from {apk}")
        match = re.search(r"-g([0-9a-f]{7,40})", version_name)
        return {
            "apk": str(apk),
            "sha256": hashlib.sha256(apk.read_bytes()).hexdigest(),
            "package": package,
            "versionName": version_name,
            "versionCode": version_code,
            "embeddedSourceSha": match.group(1) if match else None,
        }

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
            members = tar.getmembers()
            for member in members:
                target = (dest / member.name).resolve()
                if not str(target).startswith(str(dest.resolve()) + os.sep):
                    raise RuntimeError(f"unsafe tar member: {member.name}")
            tar.extractall(dest, members=members, filter="data")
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
        out["files"] = {}
        if files.exists():
            for path in sorted(p for p in files.rglob("*") if p.is_file()):
                rel = str(path.relative_to(directory))
                out["files"][rel] = {
                    "sha256": hashlib.sha256(path.read_bytes()).hexdigest(),
                    "size": path.stat().st_size,
                }
        return out

    def seed(self) -> None:
        self.adb("shell", "am", "force-stop", PACKAGE)
        script = self.workdir / "seed.sql"
        script.write_text(
            ".bail on\n.timeout 5000\nBEGIN;\n"
            + ";\n".join(SEED_SQL)
            + ";\nCOMMIT;\n"
        )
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

    def compare(self, before: dict, after: dict, expect_version: int | None = None) -> None:
        if expect_version is not None:
            if before["user_version"] >= expect_version:
                self.failures.append(
                    f"old database is already at {before['user_version']}, "
                    f"expected a version below {expect_version}"
                )
            if after["user_version"] != expect_version:
                self.failures.append(
                    f"database version is {after['user_version']}, "
                    f"expected exactly {expect_version}"
                )
        elif after["user_version"] <= before["user_version"]:
            self.failures.append(
                f"database version did not advance: {before['user_version']} -> {after['user_version']}"
            )
        for table, rows_before in before["tables"].items():
            rows_after = after["tables"].get(table)
            if rows_after is None:
                self.failures.append(f"table lost in upgrade: {table}")
                continue
            # Each old row must still exist, including a NULL column that the
            # candidate may not silently drop. Count duplicates so collapsing
            # two identical rows into one fails.
            signatures = {}
            for row in rows_before:
                signature = json.dumps(row, sort_keys=True, default=str)
                signatures.setdefault(signature, [0, row])[0] += 1
            for signature, (needed, sample) in signatures.items():
                wanted = json.loads(signature)
                present = sum(
                    1
                    for candidate in rows_after
                    if all(
                        key in candidate and candidate[key] == value
                        for key, value in wanted.items()
                    )
                )
                if present < needed:
                    self.failures.append(
                        f"row changed or lost in {table} "
                        f"({present}/{needed}): {sample}"
                    )
        for table, expected in EXPECT.items():
            rows = after["tables"].get(table, [])
            for row in rows:
                if all(row.get(k) == v for k, v in expected.items()):
                    break
            else:
                self.failures.append(f"expected row not found in {table}: {expected}")
        before_files = before.get("files", {})
        if isinstance(before_files, list):
            before_files = {path: None for path in before_files}
        for path, identity in before_files.items():
            if path not in after.get("files", {}):
                self.failures.append(f"file lost after upgrade: {path}")
                continue
            after_identity = after["files"][path]
            if (
                isinstance(identity, dict)
                and identity.get("sha256") != after_identity.get("sha256")
                and (
                    path.startswith("files/maxines-media/")
                    or path.startswith("files/journal/")
                )
            ):
                self.failures.append(f"file content changed after upgrade: {path}")
        if "files/maxines-media/catalog.json" not in after.get("files", {}):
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

    def run(
        self,
        old_apk: Path,
        new_apk: Path,
        report: Path,
        expect_version: int,
        source_sha: str | None = None,
        expect_version_name: str | None = None,
    ) -> int:
        report.parent.mkdir(parents=True, exist_ok=True)
        if report.exists():
            report.unlink()
        self.preconditions()
        old = self.apk_identity(old_apk)
        new = self.apk_identity(new_apk)
        if old["package"] != PACKAGE or new["package"] != PACKAGE:
            raise PreconditionError(
                f"APKs must be {PACKAGE}: old={old['package']} new={new['package']}"
            )
        if new["versionCode"] <= old["versionCode"]:
            raise PreconditionError(
                f"candidate versionCode {new['versionCode']} must exceed shipped {old['versionCode']}"
            )
        if expect_version_name and new["versionName"] != expect_version_name:
            raise PreconditionError(
                f"candidate versionName is {new['versionName']!r}, "
                f"expected {expect_version_name!r}"
            )
        if source_sha:
            embedded = new.get("embeddedSourceSha")
            if embedded:
                if not (source_sha.startswith(embedded) or embedded.startswith(source_sha)):
                    raise PreconditionError(
                        f"candidate was built from {embedded}, not requested {source_sha}"
                    )
            else:
                repo = Path(__file__).resolve().parents[2]
                head = run(["git", "-C", str(repo), "rev-parse", "HEAD"]).stdout.strip()
                dirty = run(
                    ["git", "-C", str(repo), "status", "--porcelain"]
                ).stdout.strip()
                if not (head.startswith(source_sha) or source_sha.startswith(head)):
                    raise PreconditionError(
                        f"candidate has no embedded source; worktree HEAD is {head[:8]}, "
                        f"not {source_sha[:8]}"
                    )
                if dirty:
                    raise PreconditionError(
                        "candidate has no embedded source and the worktree is dirty"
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

        self.compare(before_snap, after_snap, expect_version=expect_version)
        result = {
            "status": "passed" if not self.failures else "failed",
            "package": PACKAGE,
            "serial": self.serial,
            "api": self.api,
            "sourceSha": source_sha,
            "sourceProvenance": (
                "embedded" if new.get("embeddedSourceSha") else
                ("git-head-clean" if source_sha else None)
            ),
            "old": old,
            "new": new,
            "expectedDatabaseVersion": expect_version,
            "database": {
                "before": before_snap["user_version"],
                "after": after_snap["user_version"],
            },
            "tables": {t: len(r) for t, r in after_snap["tables"].items()},
            "fileCount": len(after_snap["files"]),
            "failures": self.failures,
        }
        report.write_text(json.dumps(result, indent=2) + "\n")
        return 0 if not self.failures else 1


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--old", "--old-apk", dest="old_apk", required=True, type=Path)
    parser.add_argument("--new", "--new-apk", dest="new_apk", required=True, type=Path)
    parser.add_argument("--serial", default="emulator-5554")
    parser.add_argument("--expect-version", required=True, type=int)
    parser.add_argument("--expect-version-name")
    parser.add_argument("--source-sha")
    parser.add_argument(
        "--report",
        type=Path,
        default=Path.home() / ".hermes/cache/scratch/wp9/upgrade-check.json",
    )
    args = parser.parse_args()
    work = Path(tempfile.mkdtemp(prefix="wp9-upgrade-"))

    def write_error(status: str, exc: Exception) -> None:
        args.report.parent.mkdir(parents=True, exist_ok=True)
        args.report.write_text(
            json.dumps(
                {
                    "status": status,
                    "errorType": type(exc).__name__,
                    "error": str(exc),
                },
                indent=2,
            )
            + "\n"
        )

    try:
        rehearsal = Rehearsal(args.serial, work)
        return rehearsal.run(
            args.old_apk,
            args.new_apk,
            args.report,
            args.expect_version,
            args.source_sha,
            args.expect_version_name,
        )
    except PreconditionError as exc:
        write_error("precondition", exc)
        print(f"PRECONDITION: {exc}", file=sys.stderr)
        return 2
    except Exception as exc:  # noqa: BLE001 - CLI boundary
        write_error("error", exc)
        print(f"REHEARSAL ERROR: {exc}", file=sys.stderr)
        return 1
    finally:
        shutil.rmtree(work, ignore_errors=True)


if __name__ == "__main__":
    raise SystemExit(main())