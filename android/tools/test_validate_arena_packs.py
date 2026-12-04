#!/usr/bin/env python3
"""Unit tests for validate_arena_packs.py."""
import sys
import unittest
import json
import shutil
import tempfile
from pathlib import Path

# Ensure android root is in python path for tools imports
ANDROID_ROOT = Path(__file__).resolve().parents[1]
if str(ANDROID_ROOT) not in sys.path:
    sys.path.insert(0, str(ANDROID_ROOT))

from tools.validate_arena_packs import validate_arena


class TestValidateArenaPacks(unittest.TestCase):
    def setUp(self):
        self.packs_dir = ANDROID_ROOT / "app/src/main/assets/assessment-packs"

    def test_live_assessment_packs_are_valid(self):
        is_valid, errors, metrics = validate_arena(self.packs_dir)
        self.assertTrue(is_valid, f"Validation failed with errors: {errors}")
        self.assertEqual(len(errors), 0)
        self.assertEqual(metrics.get("total_packs"), 18)
        self.assertEqual(metrics.get("total_questions"), 180)
        self.assertIn("catalog.json", [p.name for p in self.packs_dir.glob("*.json")])

    def test_all_18_packs_have_10_questions(self):
        _, _, metrics = validate_arena(self.packs_dir)
        pack_stats = metrics.get("pack_stats", {})
        self.assertEqual(len(pack_stats), 18)
        for pid, stats in pack_stats.items():
            self.assertEqual(stats["total_items"], 10, f"Pack {pid} does not have 10 items")

    def test_every_live_pack_declares_matching_language(self):
        catalog = json.loads((self.packs_dir / "catalog.json").read_text(encoding="utf-8"))
        self.assertEqual(len(catalog["packs"]), 18)
        for meta in catalog["packs"]:
            with self.subTest(pack=meta["id"]):
                self.assertIn(meta.get("language"), {"en", "fil"})
                pack_path = self.packs_dir / Path(meta["file"]).name
                pack = json.loads(pack_path.read_text(encoding="utf-8"))
                self.assertEqual(pack.get("language"), meta["language"])

    def _copy_packs(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        target = Path(tmp.name) / "assessment-packs"
        shutil.copytree(self.packs_dir, target)
        return target

    def test_catalog_language_is_required(self):
        target = self._copy_packs()
        catalog_path = target / "catalog.json"
        catalog = json.loads(catalog_path.read_text(encoding="utf-8"))
        del catalog["packs"][0]["language"]
        catalog_path.write_text(json.dumps(catalog, ensure_ascii=False, indent=2), encoding="utf-8")

        is_valid, errors, _ = validate_arena(target)
        self.assertFalse(is_valid)
        self.assertTrue(any("invalid language" in error for error in errors), errors)

    def test_pack_language_must_match_catalog(self):
        target = self._copy_packs()
        catalog = json.loads((target / "catalog.json").read_text(encoding="utf-8"))
        meta = catalog["packs"][0]
        self.assertEqual(meta["language"], "fil")
        pack_path = target / Path(meta["file"]).name
        pack = json.loads(pack_path.read_text(encoding="utf-8"))
        pack["language"] = "en"
        pack_path.write_text(json.dumps(pack, ensure_ascii=False, indent=2), encoding="utf-8")

        is_valid, errors, _ = validate_arena(target)
        self.assertFalse(is_valid)
        self.assertTrue(any("does not match catalog language" in error for error in errors), errors)


if __name__ == "__main__":
    unittest.main()
