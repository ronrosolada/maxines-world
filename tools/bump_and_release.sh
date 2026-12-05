#!/usr/bin/env bash
# Retired 2026-12-05 (WP11): versionCode came from the commit count and the
# tag was created after the build. The only supported sign-and-publish path is
# tools/release-local.sh, which releases an existing tag after its gate passed.
echo "use tools/release-local.sh" >&2
exit 1