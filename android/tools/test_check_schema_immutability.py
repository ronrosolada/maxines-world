import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).with_name("check_schema_immutability.py")
DATABASE = "android/core-database/src/main/java/com/maxinesworld/coredatabase/MaxinesDatabase.kt"
SCHEMAS = "android/core-database/schemas/com.maxinesworld.coredatabase.MaxinesDatabase"


class CheckSchemaImmutabilityTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.repo = Path(self.temp.name)
        (self.repo / DATABASE).parent.mkdir(parents=True)
        (self.repo / DATABASE).write_text(
            "@Database(\n    entities = [A::class, B::class],\n    version = 2,\n)\n",
            encoding="utf-8",
        )
        (self.repo / SCHEMAS).mkdir(parents=True)
        (self.repo / SCHEMAS / "1.json").write_text('{"version": 1}\n')
        (self.repo / SCHEMAS / "2.json").write_text('{"version": 2}\n')
        self.git("init", "-q")
        self.git("config", "user.email", "test@example.com")
        self.git("config", "user.name", "Test")
        self.git("add", ".")
        self.git("commit", "-q", "-m", "base")

    def tearDown(self):
        self.temp.cleanup()

    def git(self, *args):
        subprocess.run(["git", *args], cwd=self.repo, check=True, capture_output=True)

    def bump_version(self, version):
        (self.repo / DATABASE).write_text(
            "@Database(\n    entities = [A::class, B::class],\n    version = %d,\n)\n" % version,
            encoding="utf-8",
        )

    def add_schema(self, version):
        (self.repo / SCHEMAS / f"{version}.json").write_text('{"version": %d}\n' % version)

    def run_check(self):
        return subprocess.run(
            [sys.executable, str(SCRIPT), "--repo", str(self.repo), "--base-ref", "HEAD"],
            capture_output=True,
            text=True,
        )

    def testUnchangedShippedSchemaPasses(self):
        result = self.run_check()
        self.assertEqual(0, result.returncode, result.stderr)

    def testEditingShippedSchemaFails(self):
        (self.repo / SCHEMAS / "1.json").write_text('{"version": 1, "changed": true}\n')
        result = self.run_check()
        self.assertEqual(1, result.returncode)
        self.assertIn("schema 1.json differs", result.stderr)

    def testEditingTheSchemaThatShippedAtBaseFails(self):
        (self.repo / SCHEMAS / "2.json").write_text('{"version": 2, "changed": true}\n')
        result = self.run_check()
        self.assertEqual(1, result.returncode)
        self.assertIn("differs from HEAD", result.stderr)

    def testANewSchemaAboveTheBaseVersionMustBeTracked(self):
        self.bump_version(3)
        (self.repo / SCHEMAS / "3.json").write_text('{"version": 3}\n')
        result = self.run_check()
        self.assertEqual(1, result.returncode)
        self.assertIn("untracked", result.stderr)

        self.git("add", SCHEMAS + "/3.json")
        result = self.run_check()
        self.assertEqual(0, result.returncode, result.stderr)

    def testChangingTheVersionWithoutItsSchemaFails(self):
        self.bump_version(3)
        result = self.run_check()
        self.assertEqual(1, result.returncode)
        self.assertIn("schema 3.json for the current v3 is untracked", result.stderr)

    def testDeletingShippedSchemaFails(self):
        (self.repo / SCHEMAS / "1.json").unlink()
        result = self.run_check()
        self.assertEqual(1, result.returncode)
        self.assertIn("was deleted", result.stderr)

    def testAddingAnOldSchemaFails(self):
        (self.repo / SCHEMAS / "0.json").write_text('{"version": 0}\n')
        result = self.run_check()
        self.assertEqual(1, result.returncode)
        self.assertIn("missing from HEAD", result.stderr)


if __name__ == "__main__":
    unittest.main()
