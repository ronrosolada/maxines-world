#!/usr/bin/env python3
"""Clear and verify AGP XML outputs for the requested connected debug tasks."""
import argparse
from pathlib import Path
import re
import shutil
import xml.etree.ElementTree as ET


def report_dir(module: str) -> Path:
    return Path(*module.split(":")) / "build/outputs/androidTest-results/connected"


def tally(directory: Path) -> tuple[int, int, int]:
    reports = sorted(directory.rglob("TEST-*.xml"))
    if not reports:
        raise ValueError("missing fresh connected test XML")
    tests = failures = skipped = 0
    for report in reports:
        try:
            root = ET.parse(report).getroot()
            suites = [root] if root.tag == "testsuite" else list(root.findall("testsuite"))
            if not suites or root.tag not in ("testsuite", "testsuites"):
                raise ValueError("expected JUnit testsuite XML")
            for suite in suites:
                total = int(suite.attrib["tests"])
                failed = int(suite.attrib["failures"])
                errors = int(suite.get("errors", "0"))
                ignored = int(suite.get("skipped", "0"))
                if min(total, failed, errors, ignored) < 0 or failed + errors + ignored > total:
                    raise ValueError("inconsistent test counts")
                tests += total
                failures += failed + errors
                skipped += ignored
        except (ET.ParseError, KeyError, ValueError) as error:
            raise ValueError(f"{report}: {error}") from error
    return tests, failures, skipped


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=("clean", "verify"))
    parser.add_argument("tasks", nargs="+")
    args = parser.parse_args()
    modules = []
    for task in args.tasks:
        match = re.fullmatch(r":([\w-]+(?::[\w-]+)*):connectedDebugAndroidTest", task, re.ASCII)
        if not match:
            parser.error(f"expected a module's connectedDebugAndroidTest task, got {task!r}")
        modules.append(match[1])

    status = 0
    for module in dict.fromkeys(modules):
        directory = report_dir(module)
        try:
            if args.mode == "clean":
                # Delete only the requested tasks' result trees before Gradle so
                # a skipped task cannot pass on artifacts left by a prior run.
                if directory.exists() or directory.is_symlink():
                    shutil.rmtree(directory)
                continue
            tests, failures, skipped = tally(directory)
            passed = tests > skipped and failures == 0
            print(f"ci-connected: module={module} tests={tests} failures={failures} "
                  f"skipped={skipped} {'PASS' if passed else 'FAIL'}")
            if not passed:
                status = 1
        except (OSError, ValueError) as error:
            print(f"ci-connected: module={module} FAIL ({error})")
            status = 1
    return status


if __name__ == "__main__":
    raise SystemExit(main())
