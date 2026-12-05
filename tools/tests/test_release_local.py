#!/usr/bin/env python3
"""Refusal and publish tests for tools/release-local.sh.

Every external command the script uses is a PATH stub: the tests never touch
the network, the Android SDK, or the live NAS. The stub call log is the proof
that a refused run made zero publish calls.

The defaults the script ships with (content host and NAS target) are exercised
through the stubs as well; the stubs intercept any URL or host string.
"""

import hashlib
import json
import os
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SCRIPT = ROOT / "tools" / "release-local.sh"

TAG = "v0.84.0"
VERSION = "0.84.0"
HEAD = "1a2b3c4d5e6f708192a3b4c5d6e7f8091a2b3c4d"
OTHER = "ffeeddccbbaa99887766554433221100ffeeddcc"
CERT = "ab" * 32
SIGNED_CODE = "8400"
SERVED_CODE = "8300"
RUN_ID = "47600000001"

GADLEW_STUB = """\
#!/usr/bin/env bash
printf 'gradlew|%s\\n' "$*" >> "$STUB_LOG"
mkdir -p app/build/outputs/apk/release
printf 'package=com.maxinesworld.app\\nversionCode=__CODE__\\nversionName=__VERSION__\\n' \\
  > app/build/outputs/apk/release/app-release.apk
"""

GIT_STUB = """\
#!/usr/bin/env bash
printf 'git|%s\\n' "$*" >> "$STUB_LOG"
case "$*" in
  *"rev-parse --verify --quiet"*)
    if [ "${GIT_TAG_MISSING:-0}" = "1" ]; then exit 1; fi
    printf '%s\\n' "${GIT_TAG_SHA:?}"
    ;;
  *"rev-parse HEAD"*)
    printf '%s\\n' "${GIT_HEAD_SHA:?}"
    ;;
  *"status --porcelain"*)
    if [ "${GIT_DIRTY:-0}" = "1" ]; then
      printf ' M android/app/build.gradle.kts\\n'
    fi
    ;;
esac
exit 0
"""

GH_STUB = """\
#!/usr/bin/env bash
printf 'gh|%s\\n' "$*" >> "$STUB_LOG"
if [ -n "${GATE_JSON_FILE:-}" ] && [ -f "$GATE_JSON_FILE" ]; then
  cat "$GATE_JSON_FILE"
fi
exit 0
"""

APKSIGNER_STUB = """\
#!/usr/bin/env bash
printf 'apksigner|%s\\n' "$*" >> "$STUB_LOG"
if [ -n "${SIGNER_CERT_FILE:-}" ] && [ -f "$SIGNER_CERT_FILE" ]; then
  cat "$SIGNER_CERT_FILE"
fi
exit 0
"""

AAPT2_STUB = """\
#!/usr/bin/env bash
printf 'aapt2|%s\\n' "$*" >> "$STUB_LOG"
file=""
for arg in "$@"; do file="$arg"; done
if [ "${AAPT2_SERVED_UNREADABLE:-0}" = "1" ] && grep -q '^served=1' "$file" 2>/dev/null; then
  exit 1
fi
code="$(sed -n 's/^versionCode=//p' "$file" 2>/dev/null | head -1)"
name="$(sed -n 's/^versionName=//p' "$file" 2>/dev/null | head -1)"
package="$(sed -n 's/^package=//p' "$file" 2>/dev/null | head -1)"
printf "package: name='%s' versionCode='%s' versionName='%s'\\n" \\
  "${package:-com.maxinesworld.app}" "${code:-0}" "${name:-0.0.0}"
"""

CURL_STUB = """\
#!/usr/bin/env bash
printf 'curl|%s\\n' "$*" >> "$STUB_LOG"
url=""
out=""
prev=""
for arg in "$@"; do
  if [ "$prev" = "-o" ]; then out="$arg"; fi
  case "$arg" in
    http://*|https://*) url="$arg" ;;
  esac
  prev="$arg"
done
case "$url" in
  *.sha256)
    if [ "${CURL_SIDECAR_FAIL:-0}" = "1" ]; then exit 22; fi
    if [ -n "${NEW_APK:-}" ] && [ -f "$NEW_APK" ]; then
      printf '%s  app-release.apk\\n' "$(sha256sum "$NEW_APK" | awk '{print $1}')"
    else
      exit 22
    fi
    ;;
  *app-release.apk)
    if [ "${CURL_SERVED_FAIL:-0}" = "1" ] && [ -n "$out" ]; then exit 22; fi
    if [ -n "$out" ]; then
      printf 'served=1\\nversionCode=%s\\nversionName=0.83.0\\npackage=com.maxinesworld.app\\n' \\
        "${STUB_SERVED_CODE:-8300}" > "$out"
    else
      cat "${NEW_APK:?}"
    fi
    ;;
  *)
    exit 22
    ;;
esac
"""

SSH_STUB = """\
#!/usr/bin/env bash
printf 'ssh|%s\\n' "$*" >> "$STUB_LOG"
if [ "${SSH_REMOTE_SHA_MISMATCH:-0}" = "1" ]; then
  case "$*" in
    *"sha256sum -c"*) printf 'app-release.apk: FAILED\\n'; exit 1 ;;
  esac
fi
exit 0
"""

SCP_STUB = """\
#!/usr/bin/env bash
printf 'scp|%s\\n' "$*" >> "$STUB_LOG"
exit 0
"""


class ReleaseLocalTest(unittest.TestCase):
    maxDiff = None

    def setUp(self):
        self.tmp = Path(tempfile.mkdtemp(prefix="release-local-test-"))
        self.addCleanup(shutil.rmtree, self.tmp, True)

        (self.tmp / "home").mkdir()
        (self.tmp / "tmp").mkdir()
        self.repo = self.tmp / "repo"
        (self.repo / "tools").mkdir(parents=True)
        shutil.copy2(SCRIPT, self.repo / "tools" / "release-local.sh")

        build_dir = self.repo / "android/app/build/outputs/apk/release"
        build_dir.mkdir(parents=True)
        self.apk = build_dir / "app-release.apk"
        self.apk.write_bytes(b"fake apk bytes")

        self.gradlew = self.repo / "android" / "gradlew"
        self._write(
            self.gradlew,
            GADLEW_STUB.replace("__CODE__", SIGNED_CODE).replace("__VERSION__", VERSION),
        )

        self.bin = self.tmp / "bin"
        self.bin.mkdir()
        self._write(self.bin / "git", GIT_STUB)
        self._write(self.bin / "gh", GH_STUB)
        self._write(self.bin / "apksigner", APKSIGNER_STUB)
        self._write(self.bin / "aapt2", AAPT2_STUB)
        self._write(self.bin / "curl", CURL_STUB)
        self._write(self.bin / "ssh", SSH_STUB)
        self._write(self.bin / "scp", SCP_STUB)

        self.log = self.tmp / "calls.log"
        self.gate_json = self.tmp / "gate.json"
        self.cert_file = self.tmp / "certs.txt"
        self.write_gate()
        self.write_certs()

    @staticmethod
    def _write(path, body):
        path.write_text(body)
        path.chmod(0o755)

    def write_gate(self, runs=None):
        if runs is None:
            runs = [
                {
                    "databaseId": int(RUN_ID),
                    "headSha": HEAD,
                    "status": "completed",
                    "conclusion": "success",
                    "event": "push",
                }
            ]
        self.gate_json.write_text(json.dumps(runs))

    def write_certs(self, signers=1):
        lines = []
        for number in range(1, signers + 1):
            digest = CERT if number == 1 else "cd" * 32
            lines.append("Signer #%d certificate DN: CN=Maxine's World" % number)
            lines.append("Signer #%d certificate SHA-256 digest: %s" % (number, digest))
            lines.append("Signer #%d certificate SHA-1 digest: %040d" % (number, number))
        self.cert_file.write_text("\n".join(lines) + "\n")

    def base_env(self):
        return {
            "PATH": "%s:%s" % (self.bin, os.environ["PATH"]),
            "HOME": str(self.tmp / "home"),
            "TMPDIR": str(self.tmp / "tmp"),
            "STUB_LOG": str(self.log),
            "GIT_HEAD_SHA": HEAD,
            "GIT_TAG_SHA": HEAD,
            "GATE_JSON_FILE": str(self.gate_json),
            "SIGNER_CERT_FILE": str(self.cert_file),
            "NEW_APK": str(self.apk),
            "CONTENT_HOST": "content.test",
            "NAS_HOST": "nas.test",
            "CONTENT_DIR": "/srv/content",
            "EXPECTED_CERT_SHA256": CERT,
            "STUB_SERVED_CODE": SERVED_CODE,
        }

    def run_script(self, *args, **overrides):
        env = self.base_env()
        env.update(overrides)
        return subprocess.run(
            ["bash", str(self.repo / "tools" / "release-local.sh"), *args],
            capture_output=True,
            text=True,
            env=env,
            cwd=str(self.repo),
        )

    def calls(self):
        if not self.log.exists():
            return []
        return self.log.read_text().splitlines()

    def publish_calls(self):
        return [line for line in self.calls() if line.startswith(("ssh|", "scp|"))]

    def assert_refused(self, proc, needle):
        self.assertNotEqual(proc.returncode, 0, proc.stdout + proc.stderr)
        message = proc.stdout + proc.stderr
        self.assertIn(needle, message)
        self.assertEqual(self.publish_calls(), [], "a refused run must not publish")

    # ── refusals ─────────────────────────────────────────────────────────────

    def test_malformed_expected_cert_fingerprint_is_refused(self):
        proc = self.run_script(TAG, EXPECTED_CERT_SHA256="not-a-digest")
        self.assert_refused(proc, "EXPECTED_CERT_SHA256")
        self.assertFalse([line for line in self.calls() if line.startswith("git|")])

    def test_dirty_tree_is_refused(self):
        proc = self.run_script(TAG, GIT_DIRTY="1")
        self.assert_refused(proc, "dirty")
        self.assertFalse([line for line in self.calls() if line.startswith("gh|")])

    def test_untagged_head_is_refused(self):
        proc = self.run_script(TAG, GIT_TAG_MISSING="1")
        self.assert_refused(proc, "does not exist")
        self.assertFalse([line for line in self.calls() if line.startswith("gh|")])

    def test_head_not_at_tag_commit_is_refused(self):
        proc = self.run_script(TAG, GIT_HEAD_SHA=OTHER)
        self.assert_refused(proc, "is not the tagged commit")
        self.assertFalse([line for line in self.calls() if line.startswith("gh|")])

    def test_failed_release_gate_run_is_refused(self):
        self.write_gate(
            [
                {
                    "databaseId": int(RUN_ID),
                    "headSha": HEAD,
                    "status": "completed",
                    "conclusion": "failure",
                    "event": "push",
                }
            ]
        )
        proc = self.run_script(TAG)
        self.assert_refused(proc, "no successful release-gate")
        self.assertFalse([line for line in self.calls() if line.startswith("gradlew|")])

    def test_two_signers_are_refused(self):
        self.write_certs(signers=2)
        proc = self.run_script(TAG)
        self.assert_refused(proc, "exactly one signer")

    def test_accepts_build_tools_37_v2_and_v3_signer_output(self):
        self.cert_file.write_text(
            "V2 Signer: certificate DN: CN=Maxine's World\n"
            + "V2 Signer: certificate SHA-256 digest: %s\n" % CERT
            + "V3 Signer: certificate SHA-256 digest: %s\n" % CERT
        )
        proc = self.run_script(TAG)
        self.assertEqual(proc.returncode, 0, proc.stdout + proc.stderr)
        self.assertIn("signer certificate sha256: " + CERT, proc.stdout)
        scp_calls = [line for line in self.calls() if line.startswith("scp|")]
        self.assertEqual(len(scp_calls), 2)

    def test_rejects_build_tools_37_multiple_distinct_signers(self):
        self.cert_file.write_text(
            "V2 Signer: certificate SHA-256 digest: %s\n" % CERT
            + "V3 Signer: certificate SHA-256 digest: %s\n" % ("cd" * 32)
        )
        proc = self.run_script(TAG)
        self.assert_refused(proc, "exactly one signer")
        self.assertIn("found 2", proc.stdout + proc.stderr)

    def test_unreadable_served_version_is_refused(self):
        proc = self.run_script(TAG, CURL_SERVED_FAIL="1")
        self.assert_refused(proc, "--first-install")

    def test_unparseable_served_version_is_refused(self):
        proc = self.run_script(TAG, AAPT2_SERVED_UNREADABLE="1")
        self.assert_refused(proc, "--first-install")

    def test_served_version_not_older_is_refused(self):
        proc = self.run_script(TAG, STUB_SERVED_CODE="8400")
        self.assert_refused(proc, "is not newer")

    def test_remote_sidecar_mismatch_stops_before_switching_links(self):
        proc = self.run_script(TAG, SSH_REMOTE_SHA_MISMATCH="1")
        self.assertNotEqual(proc.returncode, 0, proc.stdout + proc.stderr)
        self.assertIn("does not match its sidecar", proc.stdout + proc.stderr)
        self.assertEqual(
            len([line for line in self.calls() if line.startswith("scp|")]), 2
        )
        self.assertFalse([line for line in self.calls() if "ln -sfn" in line])

    # ── acceptance ───────────────────────────────────────────────────────────

    def test_first_install_bypasses_an_unreadable_served_version(self):
        proc = self.run_script(TAG, "--first-install", CURL_SERVED_FAIL="1")
        self.assertEqual(proc.returncode, 0, proc.stdout + proc.stderr)
        self.assertIn("first install", proc.stdout.lower())
        self.assertEqual(len([line for line in self.calls() if line.startswith("scp|")]), 2)
        self.assertTrue([line for line in self.calls() if "ln -sfn" in line])

    def test_success_stages_the_release_switches_links_and_verifies(self):
        proc = self.run_script(TAG)
        self.assertEqual(proc.returncode, 0, proc.stdout + proc.stderr)

        scp = [line for line in self.calls() if line.startswith("scp|")]
        self.assertEqual(len(scp), 2, scp)
        self.assertTrue(all("releases/v0.84.0/app-release.apk" in line for line in scp))

        ssh = "\n".join(line for line in self.calls() if line.startswith("ssh|"))
        self.assertIn("sha256sum -c app-release.apk.sha256", ssh)
        self.assertIn("ln -sfn 'releases/v0.84.0/app-release.apk'", ssh)
        self.assertIn("ln -sfn '../releases/v0.84.0/app-release.apk'", ssh)
        self.assertIn("mv -T", ssh)

        curl = "\n".join(line for line in self.calls() if line.startswith("curl|"))
        self.assertIn("http://content.test/app-release.apk", curl)
        self.assertIn("http://content.test/media/app-release.apk", curl)

        sidecar = self.apk.with_name("app-release.apk.sha256")
        self.assertEqual(sidecar.read_text().split()[0], hashlib.sha256(self.apk.read_bytes()).hexdigest())

        self.assertIn("release record", proc.stdout)
        self.assertIn("tag: v0.84.0", proc.stdout)
        self.assertIn("source: " + HEAD, proc.stdout)
        self.assertIn("release-gate run: " + RUN_ID, proc.stdout)
        self.assertIn("signed apk sha256: " + hashlib.sha256(self.apk.read_bytes()).hexdigest(), proc.stdout)
        self.assertIn("signer certificate sha256: " + CERT, proc.stdout)

        self.assertFalse([line for line in self.calls() if "tag -a" in line])
        self.assertFalse([line for line in self.calls() if line.startswith("git|") and " push " in line])


if __name__ == "__main__":
    unittest.main()