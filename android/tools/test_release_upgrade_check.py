import json
import sqlite3
import tempfile
import unittest
from pathlib import Path

from tools.release_upgrade_check import PreconditionError, Rehearsal


def snap(version=13, rows=None):
    return {
        "user_version": version,
        "tables": rows if rows is not None else {"child_profiles": [{"id": "c1", "name": "Test Kid"}]},
        "files": ["files/maxines-media/catalog.json"],
    }


class UpgradeCheckTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.rehearsal = Rehearsal("emulator-5554", Path(self.tmp.name))

    def tearDown(self):
        self.tmp.cleanup()

    def test_clean_upgrade_with_new_column_passes(self):
        before = snap()
        after = snap(
            14,
            {
                "child_profiles": [
                    {"id": "c1", "name": "Test Kid", "filipinoProficiency": "BEGINNER"}
                ],
                "video_watch_ledger": [
                    {"id": "wp9-video", "quizPassed": 1, "bestQuizScore": 87.0}
                ],
                "mini_game_results": [{"sessionId": "wp9-arena", "roundsCompleted": 10}],
                "inventory": [{"id": "wp9-treat"}],
                "progress_events": [{"id": "wp9-phrase", "eventType": "PHRASE_COMPLETE"}],
                "reward_ledger": [{"id": "wp9-reward"}],
                "rewards": [{"id": "wp9-reward-row", "amount": 5}],
                "collected_badges": [{"id": "wp9-badge", "badgeId": "wp9-badge"}],
                "daily_quest_completions": [
                    {"id": "wp9-quest", "questId": "wp9-quest"}
                ],
            },
        )
        self.rehearsal.compare(before, after)
        self.assertEqual([], self.rehearsal.failures)

    def test_lost_row_fails(self):
        before = snap(rows={"inventory": [{"id": "treat", "childId": "c1"}]})
        after = snap(14, {"inventory": []})
        self.rehearsal.compare(before, after)
        self.assertTrue(any("inventory" in failure for failure in self.rehearsal.failures))

    def test_database_version_must_advance(self):
        self.rehearsal.compare(snap(13), snap(13))
        self.assertTrue(any("did not advance" in failure for failure in self.rehearsal.failures))

    def test_expected_marker_missing_fails(self):
        after = snap(14, {"video_watch_ledger": []})
        after["tables"].setdefault("child_profiles", [{"name": "Test Kid"}])
        self.rehearsal.compare(snap(13, {"child_profiles": [{"name": "Test Kid"}]}), after)
        self.assertTrue(any("video_watch_ledger" in failure for failure in self.rehearsal.failures))

    def test_physical_device_is_refused(self):
        rehearsal = Rehearsal("R5CT12345", Path(self.tmp.name))
        with self.assertRaises(PreconditionError):
            rehearsal.preconditions()

    def test_snapshot_reads_real_database(self):
        state = Path(self.tmp.name) / "state"
        (state / "databases").mkdir(parents=True)
        (state / "files" / "maxines-media").mkdir(parents=True)
        (state / "files" / "maxines-media" / "catalog.json").write_text("{}")
        db = sqlite3.connect(state / "databases" / "maxines_world.db")
        db.execute("CREATE TABLE child_profiles (id TEXT PRIMARY KEY, name TEXT)")
        db.execute("INSERT INTO child_profiles VALUES ('c1', 'Test Kid')")
        db.execute("PRAGMA user_version = 13")
        db.commit()
        db.close()

        result = Rehearsal.snapshot(state)
        self.assertEqual(13, result["user_version"])
        self.assertEqual([{"id": "c1", "name": "Test Kid"}], result["tables"]["child_profiles"])
        self.assertIn("files/maxines-media/catalog.json", result["files"])


if __name__ == "__main__":
    unittest.main()