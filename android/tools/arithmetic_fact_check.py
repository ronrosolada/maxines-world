#!/usr/bin/env python3
"""Verify arithmetic answer keys in Maxine's World quiz content (T1.5).

Recognised prompt families:
  - "Which number is even/odd: a, b, c, or d?"
  - "What is N rounded to the nearest ten/hundred/thousand?"
  - "What is the value of the D in N?"
  - "What is A + B?" (also -, x/×, ÷)

The checker fails when the key is wrong, when more than one option is a
correct answer, or when the prompt itself is ambiguous (a repeated digit whose
value several options could claim). It exits 1 on any failure so CI can gate on
it. Items that do not match a recognised family are ignored.
"""
from __future__ import annotations

import argparse
import json
import re
import sys
from decimal import Decimal, ROUND_HALF_UP
from pathlib import Path

DEFAULT_SOURCES = (
    Path("android/app/src/main/assets/content-pack/media-assessments.json"),
    Path("android/app/src/main/assets/content-pack/video-checkpoints.json"),
    Path("android/app/src/main/assets/assessment-packs"),
)

PREFIX = re.compile(r"^\[[^\]]*\]\s*")
EVEN_ODD = re.compile(r"^Which number is (even|odd):\s*(.+?)\s*\?$", re.I)
ROUNDED = re.compile(
    r"^What is ([\d,]+) rounded to the nearest (ten|hundred|thousand)\?$", re.I
)
PLACE_VALUE = re.compile(r"^What is the value of the (\d) in ([\d,]+)\?$", re.I)
ARITHMETIC = re.compile(
    r"^(?:What is|Ano ang)\s+([\d,]+)\s*([+\-\u2212×xX*÷/])\s*([\d,]+)\s*\?$", re.I
)

UNITS = {"ten": 10, "hundred": 100, "thousand": 1000}


def strip_prefix(prompt: str) -> str:
    return PREFIX.sub("", prompt).strip()


def number(text: str) -> int | None:
    match = re.search(r"-?\d[\d,]*", str(text))
    if not match:
        return None
    return int(match.group(0).replace(",", ""))


def option_texts(item: dict) -> dict[str, str]:
    return {
        str(opt.get("id")): str(opt.get("text", "")).strip()
        for opt in item.get("options", [])
        if isinstance(opt, dict)
    }


def correct_ids(item: dict) -> list[str]:
    ids = item.get("correctOptionIds")
    if isinstance(ids, list):
        return [str(i) for i in ids]
    single = item.get("correctOptionId")
    return [str(single)] if single else []


def check_item(item: dict, label: str) -> tuple[list[str], bool]:
    """Return (errors, recognised)."""
    prompt = strip_prefix(str(item.get("prompt", "")))
    texts = option_texts(item)
    keys = correct_ids(item)

    match = EVEN_ODD.match(prompt)
    if match:
        parity = match.group(1).lower()
        candidates = [c.strip() for c in re.split(r",\s*(?:or\s*)?", match.group(2)) if c.strip()]
        parsed = [number(c) for c in candidates]
        if any(v is None for v in parsed):
            return [f"{label}: could not parse even/odd candidates {candidates}"], True
        values = [v for v in parsed if v is not None]
        wanted = [
            v for v in values if (v % 2 == 0) == (parity == "even")
        ]
        errors: list[str] = []
        if len(wanted) != 1:
            errors.append(
                f"{label}: {len(wanted)} candidates are {parity} in {candidates}"
            )
            return errors, True
        expected = wanted[0]
        if len(keys) != 1 or number(texts.get(keys[0], "")) != expected:
            errors.append(
                f"{label}: key {keys} does not match the {parity} number {expected}"
            )
        matches = [oid for oid, text in texts.items() if number(text) == expected]
        if len(matches) != 1:
            errors.append(f"{label}: {len(matches)} options equal {expected}")
        return errors, True

    match = ROUNDED.match(prompt)
    if match:
        value = number(match.group(1))
        unit = UNITS[match.group(2).lower()]
        if value is None:
            return [f"{label}: could not parse {match.group(1)}"], True
        expected = int(
            (Decimal(value) / Decimal(unit)).quantize(Decimal(1), rounding=ROUND_HALF_UP)
        ) * unit
        errors = []
        if len(keys) != 1 or number(texts.get(keys[0], "")) != expected:
            errors.append(f"{label}: key {keys} should be {expected}")
        matches = [oid for oid, text in texts.items() if number(text) == expected]
        if len(matches) != 1:
            errors.append(f"{label}: {len(matches)} options equal {expected}")
        return errors, True

    match = PLACE_VALUE.match(prompt)
    if match:
        digit = match.group(1)
        digits = str(match.group(2)).replace(",", "")
        occurrences = digits.count(digit)
        errors = []
        if occurrences == 0:
            return [f"{label}: digit {digit} is not in {match.group(2)}"], True
        if occurrences > 1:
            errors.append(
                f"{label}: digit {digit} repeats in {match.group(2)}, so the prompt is ambiguous"
            )
        position = digits.rfind(digit)
        expected = int(digit) * 10 ** (len(digits) - 1 - position)
        if len(keys) != 1 or number(texts.get(keys[0], "")) != expected:
            errors.append(f"{label}: key {keys} should be {expected}")
        matches = [oid for oid, text in texts.items() if number(text) == expected]
        if len(matches) != 1:
            errors.append(f"{label}: {len(matches)} options equal {expected}")
        return errors, True

    match = ARITHMETIC.match(prompt)
    if match:
        left = number(match.group(1))
        right = number(match.group(3))
        op = match.group(2)
        if left is None or right is None:
            return [f"{label}: could not parse arithmetic operands"], True
        if op == "+":
            expected = left + right
        elif op in ("-", "\u2212"):
            expected = left - right
        elif op in ("×", "x", "X", "*"):
            expected = left * right
        else:
            if right == 0:
                return [f"{label}: division by zero"], True
            if left % right != 0:
                return [f"{label}: {left} / {right} is not a whole number"], True
            expected = left // right
        errors = []
        if len(keys) != 1 or number(texts.get(keys[0], "")) != expected:
            errors.append(f"{label}: key {keys} should be {expected}")
        matches = [oid for oid, text in texts.items() if number(text) == expected]
        if len(matches) != 1:
            errors.append(f"{label}: {len(matches)} options equal {expected}")
        return errors, True

    return [], False


def items_from_source(path: Path):
    data = json.loads(path.read_text(encoding="utf-8"))
    if isinstance(data, dict) and isinstance(data.get("media"), list):
        for row in data["media"]:
            media_id = str(row.get("mediaId", path.name))
            if isinstance(row.get("items"), list):
                for item in row["items"]:
                    yield f"{media_id}/{item.get('itemId', '?')}", item
            for item in row.get("checkpoints", []) or []:
                yield f"{media_id}/{item.get('checkpointId', '?')}", item
    elif isinstance(data, dict) and isinstance(data.get("items"), list):
        for item in data["items"]:
            yield f"{path.name}#{item.get('sequence', '?')}", item
    elif isinstance(data, dict) and isinstance(data.get("checkpoints"), list):
        for row in data.get("checkpoints", []):
            yield f"{path.name}/{row.get('checkpointId', '?')}", row
    elif isinstance(data, list):
        for index, item in enumerate(data, 1):
            yield f"{path.name}#{index}", item


def expand_sources(paths: list[Path]) -> list[Path]:
    files: list[Path] = []
    for path in paths:
        if path.is_dir():
            files.extend(sorted(p for p in path.glob("*.json") if p.name != "catalog.json"))
        else:
            files.append(path)
    return files


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("sources", nargs="*", type=Path, default=list(DEFAULT_SOURCES))
    args = parser.parse_args()

    files = expand_sources(args.sources)
    errors: list[str] = []
    recognised = 0
    scanned = 0
    for path in files:
        if not path.exists():
            errors.append(f"missing source {path}")
            continue
        for label, item in items_from_source(path):
            scanned += 1
            item_errors, matched = check_item(item, label)
            if matched:
                recognised += 1
            errors.extend(item_errors)

    if errors:
        print(f"FAIL: {len(errors)} arithmetic answer-key problems ({recognised} math items checked)")
        for error in errors:
            print(f"  - {error}")
        return 1
    print(
        f"PASS: {recognised} arithmetic items verified across {len(files)} files "
        f"({scanned} items scanned, 0 errors)"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
