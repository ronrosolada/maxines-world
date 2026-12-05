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
import json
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


def git_bytes(repo: Path, *args: str) -> bytes:
    return subprocess.run(
        ["git", *args],
        cwd=repo,
        check=True,
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
    ).stdout


def resolve_commit(repo: Path, ref: str) -> str:
    return git(repo, "rev-parse", "--verify", f"{ref}^{{commit}}").strip()


def is_ancestor(repo: Path, ancestor: str, descendant: str) -> bool:
    result = subprocess.run(
        ["git", "merge-base", "--is-ancestor", ancestor, descendant],
        cwd=repo,
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
    )
    if result.returncode not in (0, 1):
        raise subprocess.CalledProcessError(
            result.returncode, ["git", "merge-base", "--is-ancestor"], stderr=result.stderr
        )
    return result.returncode == 0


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


def check(
    repo: Path,
    base_ref: str,
    target_ref: str = "HEAD",
    require_release_tag: bool = False,
) -> list[str]:
    """Return immutable/schema-integrity errors for one release transition."""
    errors: list[str] = []
    base_commit = resolve_commit(repo, base_ref)
    target_commit = resolve_commit(repo, target_ref)

    if base_commit == target_commit:
        errors.append(
            f"base ref {base_ref} resolves to the target itself; "
            "a release must compare against its predecessor"
        )
    elif not is_ancestor(repo, base_commit, target_commit):
        errors.append(f"base ref {base_ref} is not an ancestor of {target_ref}")
    if require_release_tag:
        if not re.fullmatch(r"v\d+\.\d+\.\d+", base_ref):
            errors.append(f"base ref {base_ref} is not a vMAJOR.MINOR.PATCH release tag")
        else:
            exact = git(
                repo, "describe", "--tags", "--exact-match", base_commit
            ).strip()
            if exact != base_ref:
                errors.append(
                    f"base ref {base_ref} does not name its own commit (got {exact!r})"
                )

    current = current_database_version(repo)
    base_version = base_database_version(repo, base_commit)
    if current < base_version:
        errors.append(
            f"database version regressed from v{base_version} at {base_ref} to v{current}"
        )
    elif current == base_version:
        errors.append(
            f"database version did not advance past v{base_version} at {base_ref}; "
            "a schema change needs a new export"
        )

    directory = repo / SCHEMAS_DIR
    local = schema_versions(directory, 10**9)
    for path in sorted(directory.glob("*.json")):
        if re.fullmatch(r"\d+\.json", path.name) is None:
            errors.append(f"{path.name} is not a canonical <version>.json schema name")
    for version in sorted(v for v in local if v > current):
        errors.append(
            f"schema {version}.json is above the current v{current}; bump @Database first"
        )
    base = base_schema_versions(repo, base_commit, base_version)
    if base_version not in base:
        errors.append(
            f"baseline {base_ref} is at v{base_version} but has no {base_version}.json"
        )
    shipped_local = {version: path for version, path in local.items() if version <= base_version}
    for version in sorted(set(base) - set(shipped_local)):
        errors.append(f"schema {version}.json was deleted; shipped schemas are immutable")
    for version in sorted(set(shipped_local) - set(base)):
        errors.append(
            f"schema {version}.json is below the base version v{base_version} "
            f"but missing from {base_ref}"
        )
    for version in sorted(set(shipped_local) & set(base)):
        rel = f"{SCHEMAS_DIR}/{version}.json"
        if (repo / rel).read_bytes() != git_bytes(repo, "cat-file", "blob", f"{base_commit}:{rel}"):
            errors.append(
                f"schema {version}.json differs from {base_ref}; add v{base_version + 1} instead"
            )

    current_rel = f"{SCHEMAS_DIR}/{current}.json"
    current_path = repo / current_rel
    if not current_path.exists():
        errors.append(f"schema {current}.json for the current v{current} is missing; commit it")
    elif not is_tracked(repo, current_rel):
        errors.append(f"schema {current}.json for the current v{current} is untracked; commit it")
    else:
        try:
            json.loads(current_path.read_text(encoding="utf-8"))
        except (OSError, ValueError) as exc:
            errors.append(f"schema {current}.json is malformed: {exc}")
    return errors


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--repo", type=Path, default=Path(__file__).resolve().parents[2])
    parser.add_argument("--base-ref", required=True)
    parser.add_argument("--target-ref", default="HEAD")
    parser.add_argument("--require-release-tag", action="store_true")
    args = parser.parse_args()

    try:
        errors = check(
            args.repo,
            args.base_ref,
            args.target_ref,
            args.require_release_tag,
        )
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
