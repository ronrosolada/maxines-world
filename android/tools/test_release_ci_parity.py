import unittest

from tools import release_ci_parity as parity

SHA = "a" * 40
RUN = {
    "id": 42,
    "head_sha": SHA,
    "event": "push",
    "head_branch": "main",
    "path": ".github/workflows/ci.yml",
    "status": "completed",
    "conclusion": "success",
    "created_at": "2026-12-05T00:00:00Z",
    "run_attempt": 1,
}
JOBS = [{"name": name, "status": "completed", "conclusion": "success"}
        for name in parity.REQUIRED_JOBS]
JOBS.append({"name": "Connected tests (emulator, API 34)",
             "status": "completed", "conclusion": "success"})


class Fake:
    def __init__(self, runs=None, jobs=None):
        self.runs = [RUN] if runs is None else runs
        self.jobs = JOBS if jobs is None else jobs

    def __call__(self, url, token, timeout=30):
        if "/actions/workflows/" in url:
            return {"workflow_runs": self.runs}
        if "/actions/runs/" in url:
            return {"jobs": self.jobs}
        raise AssertionError(url)


class ReleaseCiParityTest(unittest.TestCase):
    def check(self, fake):
        return parity.check("owner/repo", SHA, "token", fetch=fake)

    def test_one_complete_green_push_run_passes(self):
        self.assertEqual([], self.check(Fake()))

    def test_no_run_fails(self):
        problems = self.check(Fake(runs=[]))
        self.assertTrue(any("no completed" in problem for problem in problems))

    def test_wrong_head_sha_fails(self):
        run = dict(RUN, head_sha="b" * 40)
        self.assertTrue(self.check(Fake(runs=[run])))

    def test_manual_or_tag_run_fails(self):
        for field in ("event", "head_branch"):
            run = dict(RUN, **{field: "workflow_dispatch" if field == "event" else "tag"})
            self.assertTrue(self.check(Fake(runs=[run])), field)

    def test_failed_run_fails(self):
        run = dict(RUN, conclusion="failure")
        problems = self.check(Fake(runs=[run]))
        self.assertTrue(any("concluded failure" in problem for problem in problems))

    def test_older_failed_run_does_not_override_newest_success(self):
        failed = dict(RUN, id=41, conclusion="failure", created_at="2026-12-04T00:00:00Z")
        self.assertEqual([], self.check(Fake(runs=[failed, RUN])))

    def test_failed_required_job_fails(self):
        jobs = [dict(job) for job in JOBS]
        jobs[0]["conclusion"] = "failure"
        problems = self.check(Fake(jobs=jobs))
        self.assertIn("Content integrity: failure", problems)

    def test_missing_required_job_fails(self):
        problems = self.check(Fake(jobs=JOBS[1:]))
        self.assertTrue(any("Content integrity: missing" in p for p in problems))

    def test_missing_connected_job_fails(self):
        jobs = [job for job in JOBS if not job["name"].startswith(parity.CONNECTED_PREFIX)]
        problems = self.check(Fake(jobs=jobs))
        self.assertTrue(any("Connected tests" in p for p in problems))

    def test_invalid_sha_rejected_before_api(self):
        self.assertTrue(parity.check("owner/repo", "abc", "token", fetch=Fake()))


if __name__ == "__main__":
    unittest.main()