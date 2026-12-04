#!/usr/bin/env python3
"""Reject duplicate assessment prompt banks and weak explanations."""
from __future__ import annotations

import argparse
import json
import re
import unicodedata
from pathlib import Path

from content_metrics import length_bias

DEFAULT_SOURCE = Path("android/app/src/main/assets/content-pack/media-assessments.json")
EXPECTED_ITEM_COUNT = 1185
TEMPLATE_EXPLANATION_PATTERNS = (
    re.compile(r"tumutugon\s+sa\s+konseptong\s+sinusukat\s+ng\s+tanong", re.I),
    re.compile(r"matches?\s+the\s+concept\s+(?:being\s+)?(?:asked|measured|tested)", re.I),
    re.compile(r"apply\s+the\s+rule\s+or\s+calculation\s+shown", re.I),
    re.compile(r"(?:the\s+)?correct\s+answer\s+is\b", re.I),
    # Filipino tautologies: "Ang "X" ang wastong sagot" (T1.5).
    re.compile(r"^ang\s+[\"'\u201c\u201d\u2018\u2019].+[\"'\u201c\u201d\u2018\u2019]\s+ang\s+wastong\s+sagot", re.I),
    re.compile(r"^ang\s+wastong\s+sagot\s+ay\b", re.I),
)
PROMPT_PREFIX = re.compile(r"^\[[^\]]*\]\s*")


def normalize(text: object) -> str:
    value = unicodedata.normalize("NFKC", str(text)).casefold()
    return " ".join(re.findall(r"[\w]+", value, flags=re.UNICODE))


def normalize_prompt(text: object) -> str:
    """Group prompts ignoring the "[Subject Qn Epn: title]" prefix and quotes."""
    return normalize(PROMPT_PREFIX.sub("", str(text)))


def correct_text(item: dict) -> str:
    ids = item.get("correctOptionIds")
    if not isinstance(ids, list) or len(ids) != 1:
        return ""
    for option in item.get("options", []):
        if isinstance(option, dict) and str(option.get("id")) == str(ids[0]):
            return str(option.get("text", ""))
    return ""


def audit_assessments(data: dict, expected_item_count: int | None = EXPECTED_ITEM_COUNT) -> list[str]:
    errors: list[str] = []
    media = data.get("media", [])
    if not isinstance(media, list):
        return ["top-level media must be a list"]

    seen_groups: dict[tuple[str, ...], str] = {}
    item_count = 0
    for row in media:
        media_id = str(row.get("mediaId", "<missing-media-id>"))
        items = row.get("items", [])
        if not isinstance(items, list):
            errors.append(f"{media_id}: items must be a list")
            continue
        item_count += len(items)
        group = tuple(sorted(normalize_prompt(item.get("prompt", "")) for item in items))
        if group in seen_groups:
            errors.append(f"{media_id}: duplicate prompt group with {seen_groups[group]}")
        else:
            seen_groups[group] = media_id

        for index, item in enumerate(items, 1):
            item_id = str(item.get("itemId", f"{media_id} item {index}"))
            explanation = str(item.get("explanation", "")).strip()
            if not explanation:
                errors.append(f"{item_id}: blank explanation")
            elif any(pattern.search(explanation) for pattern in TEMPLATE_EXPLANATION_PATTERNS):
                errors.append(f"{item_id}: template explanation")
            else:
                answer = correct_text(item)
                if answer and normalize(explanation) == normalize(answer):
                    errors.append(f"{item_id}: explanation only repeats the answer")

    if expected_item_count is not None and item_count != expected_item_count:
        errors.append(f"expected {expected_item_count} assessment items, found {item_count}")
    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path, nargs="?", default=DEFAULT_SOURCE)
    parser.add_argument("--expected-items", type=int, default=EXPECTED_ITEM_COUNT)
    parser.add_argument(
        "--max-length-bias",
        type=float,
        default=0.35,
        help="Fail when the key is the uniquely longest option in more than this share of items (default 0.35).",
    )
    # Temporary ratchets until T1.6 rewrites the templated video quizzes.
    # Defaults stay at 0 so a clean corpus is the goal; CI passes the current
    # measured counts with a TODO(T1.6).
    parser.add_argument("--max-duplicate-groups", type=int, default=0)
    parser.add_argument("--max-template-explanations", type=int, default=0)
    args = parser.parse_args()
    data = json.loads(args.source.read_text(encoding="utf-8"))
    errors = audit_assessments(data, expected_item_count=args.expected_items)
    duplicate_errors = [e for e in errors if "duplicate prompt group" in e]
    template_errors = [e for e in errors if "template explanation" in e or "only repeats the answer" in e]
    if len(duplicate_errors) <= args.max_duplicate_groups:
        errors = [e for e in errors if e not in duplicate_errors]
    if len(template_errors) <= args.max_template_explanations:
        errors = [e for e in errors if e not in template_errors]
    if duplicate_errors or template_errors:
        print(
            f"Budget: {len(duplicate_errors)} duplicate-group errors "
            f"(max {args.max_duplicate_groups}), "
            f"{len(template_errors)} weak-explanation errors "
            f"(max {args.max_template_explanations}) — TODO(T1.6)"
        )
    items = [item for row in data.get("media", []) for item in row.get("items", [])]
    hits, scored, share = length_bias(items)
    if share > args.max_length_bias:
        errors.append(
            f"length bias {hits}/{scored} = {share:.1%} exceeds {args.max_length_bias:.0%}"
        )
    if errors:
        print("Media assessment uniqueness audit failed:")
        for error in errors:
            print(f"- {error}")
        return 1
    print(
        f"Media assessment uniqueness audit passed: {args.expected_items} items, "
        f"{len(duplicate_errors)} duplicate prompt groups (budget {args.max_duplicate_groups}), "
        f"{len(template_errors)} weak explanations (budget {args.max_template_explanations}), "
        f"length bias {share:.1%}"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
