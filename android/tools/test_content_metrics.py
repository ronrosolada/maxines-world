#!/usr/bin/env python3
"""Tests for shared content metrics (T1.5)."""
from __future__ import annotations

import unittest

from content_metrics import length_bias


def item(options: dict[str, str], key: str) -> dict:
    return {
        "options": [{"id": oid, "text": text} for oid, text in options.items()],
        "correctOptionIds": [key],
    }


class LengthBiasTest(unittest.TestCase):
    def test_longest_correct_option_counts(self):
        hits, scored, share = length_bias(
            [item({"a": "short", "b": "the much longer correct answer", "c": "mid", "d": "x"}, "b")]
        )
        self.assertEqual((1, 1, 1.0), (hits, scored, share))

    def test_longest_distractor_does_not_count(self):
        hits, scored, share = length_bias(
            [item({"a": "short", "b": "correct", "c": "a very long distractor here", "d": "x"}, "b")]
        )
        self.assertEqual((0, 1, 0.0), (hits, scored, share))

    def test_tied_longest_is_not_a_cue(self):
        hits, scored, _ = length_bias(
            [item({"a": "same length", "b": "same length", "c": "tiny", "d": "x"}, "a")]
        )
        self.assertEqual((0, 1), (hits, scored))

    def test_multi_key_items_are_skipped(self):
        multi = {
            "options": [{"id": "a", "text": "one"}, {"id": "b", "text": "longer text"}],
            "correctOptionIds": ["a", "b"],
        }
        self.assertEqual((0, 0, 0.0), length_bias([multi]))


if __name__ == "__main__":
    unittest.main()
