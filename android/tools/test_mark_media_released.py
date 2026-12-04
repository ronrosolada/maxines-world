#!/usr/bin/env python3
"""Regression tests for the mark_media_released write gate.

The tool is content-mutating, so the default invocation must never touch the
catalog. These tests exercise the real CLI (subprocess) rather than importing
main(), because the gate lives in argparse + main() together.
"""
from __future__ import annotations

import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).with_name("mark_media_released.py")


def _catalog() -> dict:
    return {
        "media": [
            {
                "mediaId": "assessed-grade3",
                "gradeLevel": 3,
                "releaseStatus": "DRAFT",
                "assessment": {"items": []},
            },
            {
                "mediaId": "unassessed-grade3",
                "gradeLevel": 3,
                "releaseStatus": "DRAFT",
            },
            {
                "mediaId": "already-released",
                "gradeLevel": 3,
                "releaseStatus": "RELEASED",
                "assessment": {"items": []},
            },
        ]
    }


class MarkMediaReleasedGateTest(unittest.TestCase):
    def _run(self, catalog: Path, *extra: str) -> subprocess.CompletedProcess[str]:
        return subprocess.run(
            [sys.executable, str(SCRIPT), "--catalog", str(catalog), "--all", *extra],
            capture_output=True,
            text=True,
            timeout=60,
        )

    def test_default_is_dry_run_and_does_not_touch_the_catalog(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            catalog = Path(tmp) / "catalog.json"
            original = json.dumps(_catalog(), indent=2) + "\n"
            catalog.write_text(original, encoding="utf-8")

            result = self._run(catalog)

            self.assertEqual(result.returncode, 0, result.stderr)
            self.assertIn("newly_released=1", result.stdout)
            self.assertIn("dry run", result.stdout)
            self.assertEqual(catalog.read_text(encoding="utf-8"), original)
            self.assertFalse(catalog.with_suffix(".json.bak").exists())

    def test_write_releases_and_creates_backup(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            catalog = Path(tmp) / "catalog.json"
            catalog.write_text(json.dumps(_catalog()), encoding="utf-8")

            result = self._run(catalog, "--write")

            self.assertEqual(result.returncode, 0, result.stderr)
            self.assertTrue(catalog.with_suffix(".json.bak").exists())
            data = json.loads(catalog.read_text(encoding="utf-8"))
            by_id = {item["mediaId"]: item for item in data["media"]}
            self.assertEqual(by_id["assessed-grade3"]["releaseStatus"], "RELEASED")
            self.assertIn("reviewedAt", by_id["assessed-grade3"])
            self.assertEqual(by_id["unassessed-grade3"]["releaseStatus"], "DRAFT")

    def test_write_and_dry_run_are_mutually_exclusive(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            catalog = Path(tmp) / "catalog.json"
            catalog.write_text(json.dumps(_catalog()), encoding="utf-8")

            result = self._run(catalog, "--write", "--dry-run")

            self.assertEqual(result.returncode, 2)
            self.assertIn("mutually exclusive", result.stderr)


if __name__ == "__main__":
    unittest.main()
