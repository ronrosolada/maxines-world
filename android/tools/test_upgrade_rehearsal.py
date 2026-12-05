import unittest

from tools.upgrade_rehearsal import database_files, classify


class ClassifyTest(unittest.TestCase):
    def testCleanStartupHasNoFailures(self):
        lines = [
            "I/ActivityTaskManager: Displayed com.maxinesworld.app/.MainActivity: +512ms",
            "I/SQLiteLog: (1) database opened",
        ]
        self.assertEqual([], classify(lines))

    def testFatalExceptionForOurProcessFails(self):
        lines = [
            "E/AndroidRuntime: FATAL EXCEPTION: main",
            "    Process: com.maxinesworld.app, PID: 1234",
        ]
        self.assertTrue(classify(lines))

    def testFatalExceptionForAnotherProcessIsNotOurs(self):
        lines = ["E/AndroidRuntime: FATAL EXCEPTION: main com.other.app"]
        self.assertEqual([], classify(lines))

    def testAnrAndCorruptionFail(self):
        self.assertTrue(classify(["E/ActivityManager: ANR in com.maxinesworld.app (com.maxinesworld.app/.MainActivity)"]))
        self.assertTrue(classify(["E/SQLiteLog: (11) database disk image is malformed"]))
        self.assertTrue(classify(["E/SQLiteDatabase: SQLiteDatabaseCorruptException: file is not a database"]))

    def testCustomPackageUsedForFatalAndAnr(self):
        self.assertTrue(classify(["FATAL EXCEPTION: main com.example.child"], "com.example.child"))
        self.assertTrue(classify(["ANR in com.example.child"], "com.example.child"))


class DatabaseFilesTest(unittest.TestCase):
    def testRealDatabaseIsFound(self):
        listing = (
            "-rw-rw---- 1 u0_a123 u0_a123 28672 2026-12-05 00:00 maxines.db\n"
            "-rw-rw---- 1 u0_a123 u0_a123 0 2026-12-05 00:00 empty.db\n"
            "-rw-rw---- 1 u0_a123 u0_a123 4312 2026-12-05 00:00 maxines.db-wal\n"
            "-rw-rw---- 1 u0_a123 u0_a123 0 2026-12-05 00:00 maxines.db-journal\n"
        )
        found = database_files(listing)
        self.assertEqual([("maxines.db", 28672), ("empty.db", 0)], found)

    def testDirectoryListingIsNotADatabase(self):
        self.assertEqual([], database_files("total 0\n"))


if __name__ == "__main__":
    unittest.main()