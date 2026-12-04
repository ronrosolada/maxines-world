#!/usr/bin/env python3
"""Shared content metrics for the Maxine's World content gates.

Keeping the length-bias definition in one place means the video-quiz audit,
the Arena validator and the Kotlin test all measure the same thing.
"""
from __future__ import annotations

from typing import Any, Iterable


def _correct_ids(item: dict[str, Any]) -> list[str]:
    ids = item.get("correctOptionIds")
    if isinstance(ids, list):
        return [str(i) for i in ids]
    single = item.get("correctOptionId")
    return [str(single)] if single else []


def length_bias(items: Iterable[dict[str, Any]]) -> tuple[int, int, float]:
    """Return (items where the key is the uniquely longest option, scored items, share)."""
    hits = 0
    scored = 0
    for item in items:
        options = item.get("options") or []
        texts = {
            str(opt.get("id")): str(opt.get("text", "")).strip()
            for opt in options
            if isinstance(opt, dict)
        }
        correct = _correct_ids(item)
        if len(correct) != 1 or correct[0] not in texts:
            continue
        lengths = {oid: len(text) for oid, text in texts.items()}
        if not lengths:
            continue
        longest = max(lengths.values())
        winners = [oid for oid, size in lengths.items() if size == longest]
        scored += 1
        if lengths[correct[0]] == longest and len(winners) == 1:
            hits += 1
    share = (hits / scored) if scored else 0.0
    return hits, scored, share
