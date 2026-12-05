#!/usr/bin/env python3
"""Require one complete, qualifying CI push run before release artifacts.

This checker talks to the GitHub Actions API, not the Checks API. The release
gate must be able to name the single `ci.yml` push run on `main` whose head SHA
is the release commit, and every job in that run must have succeeded.
"""

from __future__ import annotations

import argparse
import json
import os
import sys
import urllib.error
import urllib.parse
import urllib.request

REQUIRED_JOBS = [
    "Content integrity",
    "Content schema + asset references",
    "Content semantic audit",
    "Content tooling tests",
    "Educator approval metadata consistency",
    "GitHub Actions workflow lint",
    "Assemble, lint + unit tests",
]
CONNECTED_PREFIX = "Connected tests (emulator, API "


class ApiError(RuntimeError):
    pass


def fetch_json(url: str, token: str, timeout: int = 30) -> dict:
    request = urllib.request.Request(
        url,
        headers={
            "Authorization": f"Bearer {token}",
            "Accept": "application/vnd.github+json",
            "X-GitHub-Api-Version": "2022-11-28",
        },
    )
    try:
        with urllib.request.urlopen(request, timeout=timeout) as response:
            return json.load(response)
    except (urllib.error.URLError, TimeoutError, ValueError) as exc:
        raise ApiError(f"GitHub API request failed: {url}: {exc}") from exc


def paged_values(
    url: str, token: str, key: str, fetch=fetch_json
) -> list[dict]:
    values: list[dict] = []
    while url:
        payload = fetch(url, token)
        values.extend(payload.get(key, []))
        link = payload.get("_link") or ""
        next_url = None
        for part in link.split(","):
            if 'rel="next"' in part:
                next_url = part.split(";")[0].strip().strip("<>")
        url = next_url if isinstance(next_url, str) else ""
    return values


def check(
    repo: str,
    sha: str,
    token: str,
    fetch=fetch_json,
) -> list[str]:
    if not repo or not sha or len(sha) != 40:
        return ["repo and full 40-character SHA are required"]
    if not token:
        return ["GH_TOKEN is required to read workflow evidence"]

    base = f"https://api.github.com/repos/{repo}"
    workflow = urllib.parse.quote("ci.yml", safe="")
    runs_url = (
        f"{base}/actions/workflows/{workflow}/runs"
        f"?head_sha={sha}&branch=main&event=push&per_page=100"
    )
    try:
        runs = fetch(runs_url, token).get("workflow_runs", [])
    except ApiError as exc:
        return [str(exc)]

    qualifying = [
        run
        for run in runs
        if run.get("head_sha") == sha
        and run.get("event") == "push"
        and run.get("head_branch") == "main"
        and str(run.get("path", "")).endswith("/ci.yml")
        and run.get("status") == "completed"
    ]
    if not qualifying:
        return [f"no completed ci.yml push run on main for {sha}"]

    run = max(qualifying, key=lambda item: item.get("created_at", ""))
    if run.get("conclusion") != "success":
        return [
            f"ci.yml push run {run.get('id')} for {sha} concluded "
            f"{run.get('conclusion') or run.get('status')}"
        ]

    run_id = run.get("id")
    try:
        jobs = paged_values(
            f"{base}/actions/runs/{run_id}/jobs?per_page=100", token, "jobs", fetch=fetch
        )
    except ApiError as exc:
        return [str(exc)]
    by_name = {job.get("name", ""): job for job in jobs}
    problems: list[str] = []
    for name in REQUIRED_JOBS:
        if name not in by_name:
            problems.append(f"{name}: missing from ci.yml run {run_id}")
            continue
        conclusion = by_name[name].get("conclusion")
        if conclusion != "success":
            problems.append(f"{name}: {conclusion or by_name[name].get('status')}")
    connected = [job for name, job in by_name.items() if name.startswith(CONNECTED_PREFIX)]
    if not connected:
        problems.append(f"{CONNECTED_PREFIX}...: missing from ci.yml run {run_id}")
    for job in connected:
        if job.get("conclusion") != "success":
            problems.append(
                f"{job.get('name')}: {job.get('conclusion') or job.get('status')}"
            )
    if problems:
        return problems

    print(f"CI evidence: ci.yml run {run_id} attempt {run.get('run_attempt')} on {sha}")
    for name in REQUIRED_JOBS:
        print(f"  - {name}: success")
    print(f"  - {connected[0].get('name')}: success")
    return []


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--repo", default=os.environ.get("REPO"))
    parser.add_argument("--sha", default=os.environ.get("SHA"))
    parser.add_argument("--token", default=os.environ.get("GH_TOKEN"))
    args = parser.parse_args()
    problems = check(args.repo or "", args.sha or "", args.token or "")
    if problems:
        print("::error::Release blocked; no single complete green ci.yml push run")
        for problem in problems:
            print(f"  * {problem}")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())