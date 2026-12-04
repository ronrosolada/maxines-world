#!/usr/bin/env python3
"""Bulk-review Maxine's World lessons and keep the approval hash manifest in sync.

An educator approval is only meaningful for the exact content that was reviewed.
This tool therefore ties each approval to a SHA-256 of the lesson file's bytes:

  * marking a lesson reviewed rewrites the lesson's approval fields and records
    the hash of the resulting bytes in content-pack/review-manifest.json;
  * editing an approved lesson after the fact invalidates the hash, and
    `:app:verifyPlayableContent` refuses to build until a human reviews the new
    content and re-runs this tool.

`--backfill` records approvals that already exist in lesson metadata (reviewer
and reviewedAt) without touching lesson content. Each entry keeps the reviewer
recorded in the lesson itself; `--reviewer` names the operator performing the
migration and is still mandatory, so recording approval hashes is never an
anonymous bulk action.

Without `--write` every mode is a dry run.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import sys
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Iterable

REPO_ROOT = Path(__file__).resolve().parent.parent
DEFAULT_ASSETS = REPO_ROOT / "android/app/src/main/assets"
DEFAULT_MANIFEST = DEFAULT_ASSETS / "content-pack/review-manifest.json"
MANIFEST_SCHEMA_VERSION = 1
HEX_LENGTH = 64


def is_lesson(data: Any) -> bool:
    return isinstance(data, dict) and isinstance(data.get("activities"), list)


def lesson_files(assets_dir: Path) -> list[Path]:
    found: list[Path] = []
    for path in assets_dir.rglob("*.json"):
        if "mini-games" in path.parts:
            continue
        if is_lesson(_loads(path)):
            found.append(path)
    return sorted(found)


def _loads(path: Path) -> Any:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return None


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def manifest_key(path: Path, assets_dir: Path) -> str:
    return path.resolve().relative_to(assets_dir.resolve()).as_posix()


def load_manifest(path: Path) -> dict[str, Any]:
    if not path.exists():
        return {
            "schemaVersion": MANIFEST_SCHEMA_VERSION,
            "algorithm": "sha256",
            "entries": {},
        }
    data = json.loads(path.read_text(encoding="utf-8"))
    if not isinstance(data, dict) or not isinstance(data.get("entries"), dict):
        raise SystemExit(f"Refusing to use malformed manifest: {path}")
    return data


def write_manifest(path: Path, manifest: dict[str, Any]) -> None:
    payload = json.dumps(manifest, ensure_ascii=False, indent=2, sort_keys=True) + "\n"
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_suffix(path.suffix + ".tmp")
    tmp.write_text(payload, encoding="utf-8")
    os.replace(tmp, path)


def approval_of(lesson: dict[str, Any]) -> tuple[str, str] | None:
    review = lesson.get("contentReview")
    reviewer = review.get("reviewer") if isinstance(review, dict) else None
    reviewed_at = lesson.get("reviewedAt")
    if isinstance(reviewer, str) and reviewer.strip() and isinstance(reviewed_at, str) and reviewed_at.strip():
        return reviewer.strip(), reviewed_at.strip()
    return None


def mark_lesson(lesson: dict[str, Any], reviewer: str, reviewed_at: str) -> None:
    lesson["educatorValidated"] = True
    lesson["releaseStatus"] = "RELEASED"
    lesson["reviewedAt"] = reviewed_at
    review = lesson.get("contentReview")
    if not isinstance(review, dict):
        review = {}
        lesson["contentReview"] = review
    review["reviewer"] = reviewer


def default_timestamp() -> str:
    return datetime.now(timezone.utc).replace(microsecond=0).isoformat()


def resolve_targets(assets_dir: Path, paths: Iterable[str]) -> list[Path]:
    selected = list(paths)
    if not selected:
        return lesson_files(assets_dir)
    targets: list[Path] = []
    for raw in selected:
        candidate = Path(raw)
        if not candidate.is_absolute():
            candidate = (Path.cwd() / candidate).resolve()
        if candidate.is_dir():
            targets.extend(lesson_files(candidate))
        elif candidate.is_file():
            targets.append(candidate)
        else:
            raise SystemExit(f"No such lesson or directory: {raw}")
    unique = sorted({path.resolve() for path in targets})
    outside = [str(p) for p in unique if not str(p).startswith(str(assets_dir.resolve()))]
    if outside:
        raise SystemExit(f"Refusing to review files outside {assets_dir}: {outside[:3]}")
    return unique


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("paths", nargs="*", help="lesson files or directories (default: every lesson)")
    parser.add_argument("--reviewer", required=True, help="name of the human/educator approving the content")
    parser.add_argument("--date", default=None, help="ISO-8601 review timestamp (default: now, UTC)")
    parser.add_argument("--assets-dir", default=str(DEFAULT_ASSETS))
    parser.add_argument("--manifest", default=str(DEFAULT_MANIFEST))
    parser.add_argument("--backfill", action="store_true", help="record existing approvals without editing lessons")
    parser.add_argument("--write", action="store_true", help="apply changes (default is a dry run)")
    args = parser.parse_args(argv)

    reviewer = args.reviewer.strip()
    if not reviewer:
        parser.error("--reviewer must not be blank")

    assets_dir = Path(args.assets_dir).resolve()
    manifest_path = Path(args.manifest).resolve()
    if not assets_dir.is_dir():
        raise SystemExit(f"Assets directory not found: {assets_dir}")

    targets = resolve_targets(assets_dir, args.paths)
    if not targets:
        raise SystemExit("No lessons found to review")

    reviewed_at = (args.date or default_timestamp()).strip()
    mode = "backfill" if args.backfill else "review"

    if not args.write:
        print(f"{mode}: dry run — {len(targets)} lessons would be recorded, {manifest_path} not written")
        return 0

    manifest = load_manifest(manifest_path)
    entries: dict[str, Any] = manifest["entries"]
    changed = 0
    for path in targets:
        lesson = json.loads(path.read_text(encoding="utf-8"))
        if not is_lesson(lesson):
            raise SystemExit(f"Not a lesson (no activities list): {path}")

        if args.backfill:
            existing = approval_of(lesson)
            if lesson.get("educatorValidated") is not True or lesson.get("releaseStatus") != "RELEASED":
                raise SystemExit(f"Backfill refused: {path} is not marked educatorValidated=RELEASED")
            if existing is None:
                raise SystemExit(f"Backfill refused: {path} has no recorded reviewer/reviewedAt")
            recorded_reviewer, recorded_at = existing
            reviewed_at_for_entry = recorded_at
            reviewer_for_entry = recorded_reviewer
        else:
            mark_lesson(lesson, reviewer, reviewed_at)
            path.write_text(json.dumps(lesson, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
            changed += 1
            reviewed_at_for_entry = reviewed_at
            reviewer_for_entry = reviewer

        entries[manifest_key(path, assets_dir)] = {
            "reviewedBy": reviewer_for_entry,
            "reviewedAt": reviewed_at_for_entry,
            "reviewedHash": sha256_file(path),
        }

    manifest["schemaVersion"] = MANIFEST_SCHEMA_VERSION
    manifest["algorithm"] = "sha256"
    manifest["entries"] = dict(sorted(entries.items()))
    write_manifest(manifest_path, manifest)
    target_keys = {manifest_key(p, assets_dir) for p in targets}
    untouched = len(entries) - len(target_keys)
    print(
        f"{mode}: recorded {len(targets)} approvals in {manifest_path} "
        f"({changed} lesson files rewritten, {untouched} other approvals kept)"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
