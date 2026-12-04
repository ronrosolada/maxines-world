#!/usr/bin/env python3
"""Fail if a shipped Room schema was edited, deleted, or newly invented.

`schemas/<N>.json` at or below the @Database version recorded at the base ref
is a historical record: it must have been present there and match it
byte-for-byte. Versions added since the base ref are this change's new
schemas and may be new, but the schema for the current version must already
be tracked, otherwise a release could ship without its migration record.
"""
from __future__ import annotations

import argparse
import re
import subprocess
import sys
from pathlib import Path

DATABASE_FILE = "android/core-database/src/main/java/com/maxinesworld/coredatabase/MaxinesDatabase.kt"
SCHEMAS_DIR = "android/core-database/schemas/com.maxinesworld.coredatabase.MaxinesDatabase"


def git(repo: Path, *args: str) -> str:
    return subprocess.run(
        ["git", *args],
        cwd=repo,
        check=True,
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        text=True,
    ).stdout


def _database_version(text: str, source: str) -> int:
    match = re.search(r"@Database\(.*?version\s*=\s*(\d+)", text, re.DOTALL)
    if not match:
        raise SystemExit(f"could not read @Database version from {source}")
    return int(match.group(1))


def current_database_version(repo: Path) -> int:
    return _database_version((repo / DATABASE_FILE).read_text(encoding="utf-8"), DATABASE_FILE)


def base_database_version(repo: Path, base_ref: str) -> int:
    text = git(repo, "show", f"{base_ref}:{DATABASE_FILE}")
    return _database_version(text, f"{base_ref}:{DATABASE_FILE}")


def schema_versions(directory: Path, limit: int) -> dict[int, Path]:
    """Local schema files at or below `limit` (the version shipped at base)."""
    found: dict[int, Path] = {}
    for path in directory.glob("*.json"):
        match = re.fullmatch(r"(\d+)\.json", path.name)
        if not match:
            continue
        version = int(match.group(1))
        if version <= limit:
            found[version] = path
    return found


def base_schema_versions(repo: Path, base_ref: str, limit: int) -> dict[int, str]:
    paths = git(repo, "ls-tree", "-r", "--name-only", base_ref, "--", SCHEMAS_DIR).splitlines()
    found: dict[int, str] = {}
    for rel in paths:
        match = re.fullmatch(re.escape(SCHEMAS_DIR) + r"/(\d+)\.json", rel)
        if match and int(match.group(1)) <= limit:
            found[int(match.group(1))] = rel
    return found


def is_tracked(repo: Path, rel: str) -> bool:
    result = subprocess.run(
        ["git", "ls-files", "--error-unmatch", "--", rel],
        cwd=repo,
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        text=True,
    )
    return result.returncode == 0


def check(repo: Path, base_ref: str) -> list[str]:
    current = current_database_version(repo)
    base_version = base_database_version(repo, base_ref)
    directory = repo / SCHEMAS_DIR
    local = schema_versions(directory, base_version)
    base = base_schema_versions(repo, base_ref, base_version)

    errors: list[str] = []
    for version in sorted(set(base) - set(local)):
        errors.append(f"schema {version}.json was deleted; shipped schemas are immutable")
    for version in sorted(set(local) - set(base)):
        errors.append(f"schema {version}.json is below the base version v{base_version} but missing from {base_ref}")
    for version in sorted(set(local) & set(base)):
        rel = f"{SCHEMAS_DIR}/{version}.json"
        if (repo / rel).read_bytes() != git(repo, "show", f"{base_ref}:{rel}").encode():
            errors.append(f"schema {version}.json differs from {base_ref}; add v{base_version + 1} instead")

    current_rel = f"{SCHEMAS_DIR}/{current}.json"
    if not is_tracked(repo, current_rel):
        errors.append(f"schema {current}.json for the current v{current} is untracked; commit it")
    return errors


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--repo", type=Path, default=Path(__file__).resolve().parents[2])
    parser.add_argument("--base-ref", default="origin/main")
    args = parser.parse_args()

    try:
        errors = check(args.repo, args.base_ref)
    except subprocess.CalledProcessError as exc:
        print(f"git error: {exc.stderr.strip()}", file=sys.stderr)
        return 2
    except (OSError, SystemExit) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 2

    if errors:
        print("\n".join(f"ERROR: {error}" for error in errors), file=sys.stderr)
        return 1
    print(f"Shipped schemas match {args.base_ref}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
