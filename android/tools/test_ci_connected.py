import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest


TOOLS = Path(__file__).resolve().parent
TASKS = ':app:connectedDebugAndroidTest :feature-auth:connectedDebugAndroidTest'
REPORT = '<testsuite tests="1" failures="0" skipped="0"/>'


class ConnectedGateTest(unittest.TestCase):
    def run_gate(self, second_report, gradle_status=0, reject_reapply=False):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            for file in ('ci-connected.sh', 'connected_test_receipts.py'):
                source = TOOLS / file
                if source.exists():
                    (root / 'tools').mkdir(exist_ok=True)
                    shutil.copy(source, root / 'tools' / file)
            (root / 'tools/release_smoke.py').write_text(
                'import os\nfrom pathlib import Path\n'
                'dpi = Path("override-density").read_text().strip() or "160"\n'
                'print(f"fake smoke ran: density={dpi}, expected={os.getenv(\'SMOKE_EXPECT_DENSITY\')}")\n'
            )
            (root / 'override-density').write_text('')
            adb = root / 'adb'
            adb.write_text('#!/bin/sh\ncase "$*" in\n'
                           '"shell wm size") echo "Physical size: 1600x2560";;\n'
                           '"shell wm density")\n'
                           '  echo "Physical density: 160"\n'
                           '  read -r dpi < override-density || :\n'
                           '  if [ -n "$dpi" ]; then printf "Override density: %s\\r\\n" "$dpi"; fi;;\n'
                           '"shell wm density "[0-9]*)\n'
                           '  if [ ! -f refuse-density ]; then printf "%s\\n" "$4" > override-density; fi;;\n'
                           '"install -r "*) :;;\n'
                           '*) exit 97;;\nesac\n')
            adb.chmod(0o755)
            gradle = root / 'gradlew'
            refuse_density = ': > refuse-density\n' if reject_reapply else ''
            gradle.write_text('#!/bin/sh\n'
                              'for module in app feature-auth; do\n'
                              '  dir="$module/build/outputs/androidTest-results/connected/debug"\n'
                              '  mkdir -p "$dir"\n'
                              '  if [ -f "$module.xml" ]; then cp "$module.xml" "$dir/TEST-emulator.xml"; fi\n'
                              'done\n'
                              ': > override-density\n'  # An instrumentation test resets the override.
                              f'{refuse_density}'
                              f'exit {gradle_status}\n')
            gradle.chmod(0o755)
            (root / 'app.xml').write_text('<testsuite tests="2" failures="0" errors="0" skipped="1"/>')
            if second_report is not None:
                (root / 'feature-auth.xml').write_text(second_report)
            # A skipped task must not borrow a stale result from a previous run.
            stale = root / 'feature-auth/build/outputs/androidTest-results/connected/debug/TEST-old.xml'
            stale.parent.mkdir(parents=True)
            shutil.copy(root / 'app.xml', stale)
            return subprocess.run(['bash', 'tools/ci-connected.sh'], cwd=root,
                                  env={**os.environ, 'CI_MODULES': TASKS, 'WM_SIZE': '1600x2560',
                                       'WM_DENSITY': '240', 'SMOKE_EXPECT_DENSITY': '160',
                                       'PATH': f'{root}:{os.environ["PATH"]}'},
                                  capture_output=True, text=True, check=False, timeout=10)

    def test_gradle_density_reset_is_reapplied_before_smoke(self):
        run = self.run_gate(REPORT)
        self.assertEqual(run.returncode, 0, run.stdout + run.stderr)
        self.assertIn('fake smoke ran: density=240, expected=240', run.stdout)
        self.assertIn('ci-connected: PASS', run.stdout)

    def test_silent_density_write_failure_cannot_run_smoke_or_pass(self):
        run = self.run_gate(REPORT, reject_reapply=True)
        self.assertNotEqual(run.returncode, 0, run.stdout + run.stderr)
        self.assertIn('density override is not 240 dpi', run.stdout)
        self.assertIn('module=feature-auth tests=1', run.stdout)
        self.assertNotIn('fake smoke ran', run.stdout)
        self.assertNotIn('ci-connected: PASS', run.stdout)

    def test_receipts_report_each_fresh_module(self):
        run = self.run_gate('<testsuite tests="3" failures="0" errors="0" skipped="0"/>')
        self.assertEqual(run.returncode, 0, run.stdout + run.stderr)
        self.assertIn('module=app tests=2 failures=0 skipped=1', run.stdout)
        self.assertIn('module=feature-auth tests=3 failures=0 skipped=0', run.stdout)
        self.assertIn('ci-connected: PASS', run.stdout)

    def test_missing_module_cannot_use_stale_xml(self):
        run = self.run_gate(None)
        self.assertNotEqual(run.returncode, 0, run.stdout + run.stderr)
        self.assertIn('module=feature-auth', run.stdout)
        self.assertIn('missing', run.stdout)
        self.assertIn('fake smoke ran', run.stdout)
        self.assertNotIn('ci-connected: PASS', run.stdout)

    def test_nonexecuting_or_failed_report_is_red(self):
        for report in ('<testsuite tests="0" failures="0" skipped="0"/>',
                       '<testsuite tests="1" failures="0" skipped="1"/>',
                       '<testsuite tests="1" failures="1" skipped="0"/>',
                       '<malformed>'):
            with self.subTest(report=report):
                run = self.run_gate(report)
                self.assertNotEqual(run.returncode, 0, run.stdout + run.stderr)
                self.assertIn('module=feature-auth', run.stdout)
                self.assertIn('fake smoke ran', run.stdout)

    def test_gradle_failure_still_runs_smoke(self):
        run = self.run_gate('<testsuite tests="1" failures="0" skipped="0"/>', gradle_status=1)
        self.assertNotEqual(run.returncode, 0)
        self.assertIn('fake smoke ran', run.stdout)
        self.assertIn('gradle=1', run.stdout)
