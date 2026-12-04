#!/usr/bin/env python3
"""Tests for the arithmetic fact checker (T1.5)."""
from __future__ import annotations

import unittest

from arithmetic_fact_check import check_item


def item(prompt: str, options: dict[str, str], key: str) -> dict:
    return {
        "prompt": prompt,
        "options": [{"id": oid, "text": text} for oid, text in options.items()],
        "correctOptionIds": [key],
    }


class ArithmeticFactCheckTest(unittest.TestCase):
    def test_even_item_with_correct_key_passes(self):
        errors, matched = check_item(
            item("Which number is even: 41, 43, 45, or 42?", {"a": "41", "b": "43", "c": "45", "d": "42"}, "d"),
            "even-ok",
        )
        self.assertTrue(matched)
        self.assertEqual([], errors)

    def test_even_item_keyed_to_an_odd_number_fails(self):
        errors, matched = check_item(
            item("Which number is even: 41, 43, 45, or 42?", {"a": "41", "b": "43", "c": "45", "d": "42"}, "a"),
            "even-bad",
        )
        self.assertTrue(matched)
        self.assertTrue(errors)

    def test_even_item_with_two_even_candidates_fails(self):
        errors, _ = check_item(
            item("Which number is even: 41, 42, 44, or 45?", {"a": "41", "b": "42", "c": "44", "d": "45"}, "b"),
            "even-ambiguous",
        )
        self.assertTrue(errors)

    def test_rounding_item_passes(self):
        errors, matched = check_item(
            item("What is 47 rounded to the nearest ten?", {"a": "40", "b": "50", "c": "47", "d": "60"}, "b"),
            "round-ok",
        )
        self.assertTrue(matched)
        self.assertEqual([], errors)

    def test_rounding_item_with_wrong_key_fails(self):
        errors, _ = check_item(
            item("What is 47 rounded to the nearest ten?", {"a": "40", "b": "50", "c": "47", "d": "60"}, "a"),
            "round-bad",
        )
        self.assertTrue(errors)

    def test_rounding_ambiguity_fails(self):
        errors, _ = check_item(
            item("What is 47 rounded to the nearest ten?", {"a": "50", "b": "50", "c": "47", "d": "60"}, "a"),
            "round-dup",
        )
        self.assertTrue(errors)

    def test_place_value_passes(self):
        errors, matched = check_item(
            item("What is the value of the 4 in 1,432?", {"a": "4", "b": "40", "c": "400", "d": "4000"}, "c"),
            "value-ok",
        )
        self.assertTrue(matched)
        self.assertEqual([], errors)

    def test_place_value_wrong_key_fails(self):
        errors, _ = check_item(
            item("What is the value of the 4 in 1,432?", {"a": "4", "b": "40", "c": "400", "d": "4000"}, "a"),
            "value-bad",
        )
        self.assertTrue(errors)

    def test_repeated_digit_prompt_is_ambiguous(self):
        errors, _ = check_item(
            item("What is the value of the 1 in 1,110?", {"a": "1", "b": "10", "c": "100", "d": "1000"}, "b"),
            "value-ambiguous",
        )
        self.assertTrue(errors)

    def test_arithmetic_passes(self):
        errors, matched = check_item(
            item("What is 28 + 3?", {"a": "30", "b": "31", "c": "32", "d": "33"}, "b"),
            "sum-ok",
        )
        self.assertTrue(matched)
        self.assertEqual([], errors)

    def test_arithmetic_wrong_key_fails(self):
        errors, _ = check_item(
            item("What is 28 + 3?", {"a": "30", "b": "31", "c": "32", "d": "33"}, "a"),
            "sum-bad",
        )
        self.assertTrue(errors)

    def test_multiplication_and_division_pass(self):
        for prompt, options, key in [
            ("What is 49 x 8?", {"a": "392", "b": "3920", "c": "49", "d": "57"}, "a"),
            ("What is 84 ÷ 4?", {"a": "20", "b": "21", "c": "22", "d": "24"}, "b"),
        ]:
            errors, matched = check_item(item(prompt, options, key), prompt)
            self.assertTrue(matched, prompt)
            self.assertEqual([], errors, prompt)

    def test_non_math_prompt_is_ignored(self):
        errors, matched = check_item(
            item("Which animal lives in a pond?", {"a": "Frog", "b": "Cat", "c": "Dog", "d": "Bird"}, "a"),
            "not-math",
        )
        self.assertFalse(matched)
        self.assertEqual([], errors)


if __name__ == "__main__":
    unittest.main()
