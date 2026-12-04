"""Tests for tools/mark_lessons_reviewed.py (approval hash manifest)."""

from __future__ import annotations

import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[2]
if str(REPO_ROOT) not in sys.path:
    sys.path.insert(0, str(REPO_ROOT))

from tools import mark_lessons_reviewed as tool  # noqa: E402

REVIEWER = "Test Reviewer"


def lesson_payload(lesson_id: str = "test-lesson", validated: bool = True) -> dict:
    return {
        "lessonId": lesson_id,
        "activities": [],
        "educatorValidated": validated,
        "releaseStatus": "RELEASED" if validated else "DRAFT",
        "reviewedAt": "2026-08-13T21:30:00+08:00",
        "contentReview": {"reviewer": REVIEWER, "focus": ["accuracy"], "rewritten": True},
        "title": "Counting Friends",
    }


class MarkLessonsReviewedTest(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.assets = Path(self.tmp.name) / "assets"
        self.lessons = self.assets / "content-pack/month-01/lessons"
        self.lessons.mkdir(parents=True)
        self.manifest = self.assets / "content-pack/review-manifest.json"

    def write_lesson(self, name: str, payload: dict) -> Path:
        path = self.lessons / f"{name}.json"
        path.write_text(json.dumps(payload, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
        return path

    def run_cli(self, *args: str) -> subprocess.CompletedProcess:
        return subprocess.run(
            [sys.executable, str(REPO_ROOT / "tools/mark_lessons_reviewed.py"), *args],
            capture_output=True,
            text=True,
            cwd=REPO_ROOT,
        )

    def test_refuses_without_reviewer(self) -> None:
        self.write_lesson("a", lesson_payload("a"))
        result = self.run_cli("--assets-dir", str(self.assets), "--manifest", str(self.manifest), "--backfill", "--write")
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("--reviewer", result.stderr)

    def test_backfill_records_existing_approval_without_editing_lesson(self) -> None:
        path = self.write_lesson("a", lesson_payload("a"))
        before = path.read_bytes()

        result = self.run_cli(
            "--assets-dir", str(self.assets), "--manifest", str(self.manifest),
            "--backfill", "--write", "--reviewer", REVIEWER,
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(path.read_bytes(), before, "backfill must not rewrite lesson bytes")
        manifest = json.loads(self.manifest.read_text(encoding="utf-8"))
        entry = manifest["entries"]["content-pack/month-01/lessons/a.json"]
        self.assertEqual(entry["reviewedBy"], REVIEWER)
        self.assertEqual(entry["reviewedAt"], "2026-08-13T21:30:00+08:00")
        self.assertEqual(entry["reviewedHash"], tool.sha256_file(path))

    def test_backfill_preserves_recorded_reviewer(self) -> None:
        self.write_lesson("a", lesson_payload("a"))
        result = self.run_cli(
            "--assets-dir", str(self.assets), "--manifest", str(self.manifest),
            "--backfill", "--write", "--reviewer", "Operator Running Migration",
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        entry = json.loads(self.manifest.read_text(encoding="utf-8"))["entries"][
            "content-pack/month-01/lessons/a.json"
        ]
        self.assertEqual(entry["reviewedBy"], REVIEWER)

    def test_backfill_refuses_unvalidated_lesson(self) -> None:
        self.write_lesson("draft", lesson_payload("draft", validated=False))
        result = self.run_cli(
            "--assets-dir", str(self.assets), "--manifest", str(self.manifest),
            "--backfill", "--write", "--reviewer", REVIEWER,
        )
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("not marked", result.stderr)

    def test_mark_dry_run_changes_nothing(self) -> None:
        path = self.write_lesson("a", lesson_payload("a"))
        before = path.read_bytes()
        result = self.run_cli(
            "--assets-dir", str(self.assets), "--manifest", str(self.manifest),
            "--reviewer", REVIEWER, "--date", "2026-12-04T10:00:00+08:00",
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("dry run", result.stdout)
        self.assertEqual(path.read_bytes(), before)
        self.assertFalse(self.manifest.exists())

    def test_mark_write_updates_metadata_and_hashes_new_bytes(self) -> None:
        path = self.write_lesson("a", lesson_payload("a"))
        result = self.run_cli(
            "--assets-dir", str(self.assets), "--manifest", str(self.manifest),
            "--reviewer", REVIEWER, "--date", "2026-12-04T10:00:00+08:00", "--write",
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        lesson = json.loads(path.read_text(encoding="utf-8"))
        self.assertTrue(lesson["educatorValidated"])
        self.assertEqual(lesson["releaseStatus"], "RELEASED")
        self.assertEqual(lesson["reviewedAt"], "2026-12-04T10:00:00+08:00")
        self.assertEqual(lesson["contentReview"]["reviewer"], REVIEWER)
        entry = json.loads(self.manifest.read_text(encoding="utf-8"))["entries"][
            "content-pack/month-01/lessons/a.json"
        ]
        self.assertEqual(entry["reviewedHash"], tool.sha256_file(path))

    def test_editing_after_review_invalidates_hash(self) -> None:
        path = self.write_lesson("a", lesson_payload("a"))
        result = self.run_cli(
            "--assets-dir", str(self.assets), "--manifest", str(self.manifest),
            "--reviewer", REVIEWER, "--date", "2026-12-04T10:00:00+08:00", "--write",
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        recorded = json.loads(self.manifest.read_text(encoding="utf-8"))["entries"][
            "content-pack/month-01/lessons/a.json"
        ]["reviewedHash"]

        lesson = json.loads(path.read_text(encoding="utf-8"))
        lesson["title"] = "Counting Friends (edited)"
        path.write_text(json.dumps(lesson, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")

        self.assertNotEqual(tool.sha256_file(path), recorded)

    def test_manifest_is_sorted_and_atomic(self) -> None:
        self.write_lesson("b", lesson_payload("b"))
        self.write_lesson("a", lesson_payload("a"))
        result = self.run_cli(
            "--assets-dir", str(self.assets), "--manifest", str(self.manifest),
            "--backfill", "--write", "--reviewer", REVIEWER,
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        manifest = json.loads(self.manifest.read_text(encoding="utf-8"))
        keys = list(manifest["entries"])
        self.assertEqual(keys, sorted(keys))
        self.assertFalse(self.manifest.with_suffix(".json.tmp").exists())


if __name__ == "__main__":
    unittest.main()
