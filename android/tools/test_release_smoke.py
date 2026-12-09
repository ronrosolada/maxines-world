import contextlib
import io
import subprocess
import unittest
from unittest.mock import Mock, call, patch
import xml.etree.ElementTree as ET

from release_smoke import Smoke, main


class ReleaseSmokeTest(unittest.TestCase):
    def setUp(self):
        self.smoke = Smoke("test.package")
        self.adb = Mock()
        self.smoke.adb = self.adb

    def test_missing_sdcard_dump_uses_shell_owned_path_and_transfer(self):
        def fake_adb(*args):
            if args[0] == "pull" and args[1] == "/sdcard/window.xml":
                raise subprocess.CalledProcessError(1, args, "remote object does not exist")
            if args[:3] == ("shell", "uiautomator", "dump"):
                return f"UI hierchary dumped to: {args[3]}\n"
            if args[:2] == ("shell", "test"):
                return ""
            if args[:2] == ("shell", "cat"):
                return '<hierarchy><node text="Welcome" bounds="[0,0][20,20]" /></hierarchy>'
            if args[:3] == ("shell", "rm", "-f"):
                return ""
            self.fail(f"unexpected adb command: {args}")

        self.adb.side_effect = fake_adb
        self.assertEqual(self.smoke.find(text="Welcome"), (10, 10))
        clear, dump, exists, read, cleanup = [entry.args for entry in self.adb.call_args_list]
        remote = dump[-1]
        self.assertTrue(remote.startswith("/data/local/tmp/"))
        self.assertEqual(clear, ("shell", "rm", "-f", remote))
        self.assertEqual(exists, ("shell", "test", "-s", remote))
        self.assertEqual(read, ("shell", "cat", remote))
        self.assertEqual(cleanup, clear)

    def test_zero_exit_null_root_retries_with_fresh_capture(self):
        def fake_adb(*args):
            if args[:3] == ("shell", "uiautomator", "dump"):
                outputs = (
                    "ERROR: null root node returned by UiTestAutomationBridge.\n",
                    f"UI hierchary dumped to: {args[-1]}\n",
                )
                return outputs[len([c for c in self.adb.call_args_list
                                    if c.args[:3] == args[:3]]) - 1]
            if args[:2] == ("shell", "cat"):
                return "<hierarchy><node /></hierarchy>"
            if args[0] == "pull":
                raise subprocess.CalledProcessError(1, args)
            return ""

        self.adb.side_effect = fake_adb
        with patch("release_smoke.time.sleep"):
            self.assertEqual(self.smoke.dump().tag, "hierarchy")
        captures = [c.args[-1] for c in self.adb.call_args_list
                    if c.args[:3] == ("shell", "uiautomator", "dump")]
        self.assertEqual(len(set(captures)), 2)
        self.assertEqual([c.args[-1] for c in self.adb.call_args_list
                          if c.args[:2] == ("shell", "cat")], captures[1:])

    def test_success_banner_without_file_fails_at_creation_not_transfer(self):
        def fake_adb(*args):
            if args[:3] == ("shell", "uiautomator", "dump"):
                return f"UI hierchary dumped to: {args[-1]}\n"
            if args[:2] == ("shell", "test") or args[0] == "pull":
                raise subprocess.CalledProcessError(1, args)
            if args[:2] == ("shell", "cat"):
                self.fail("must not read a missing file")
            return ""

        self.adb.side_effect = fake_adb
        with self.assertRaisesRegex(AssertionError, "creation.*missing or empty"):
            self.smoke.dump()

    def test_bad_transferred_xml_never_yields_a_node(self):
        def fake_adb(*args):
            if args[:3] == ("shell", "uiautomator", "dump"):
                return f"UI hierchary dumped to: {args[-1]}\n"
            if args[:2] == ("shell", "cat"):
                return '<hierarchy><node text="Welcome" bounds="[0,0][20,20]" />'
            if args[0] == "pull":
                raise subprocess.CalledProcessError(1, args)
            return ""

        self.adb.side_effect = fake_adb
        with self.assertRaisesRegex(AssertionError, "invalid hierarchy XML"):
            self.smoke.find(text="Welcome")

    def test_density_from_wm(self):
        for output, expected in (
            ("Physical density: 160\r\n", 160),
            ("Physical density: 160\nOverride density: 240\n", 240),
            ("Override density: 240\n", 240),
            ("Physical density: 160\nOverride density: unknown\n", 160),
        ):
            with self.subTest(output=output):
                self.adb.return_value = output
                self.assertEqual(self.smoke.density(), expected)

    def test_unparseable_density_fails_closed(self):
        for output in ("", "Error: display 0 not found", "Physical density: 0\n"):
            with self.subTest(output=output), self.assertRaisesRegex(AssertionError, "density"):
                self.adb.return_value = output
                self.smoke.density()

    def test_touch_height_at_effective_density(self):
        self.adb.return_value = "Physical density: 160\nOverride density: 240\n"
        self.smoke.dump = Mock(side_effect=[ET.fromstring(
            f'<hierarchy><node clickable="true" bounds="[0,0][100,{height}]">'
            '<node text="Take quiz" bounds="[2,2][90,40]" /></node></hierarchy>'
        ) for height in (50, 72)])
        with self.assertRaisesRegex(AssertionError, "50px tall, below 72px"):
            self.smoke.assert_touch_target("Take quiz", text="Take quiz")
        self.smoke.assert_touch_target("Take quiz", text="Take quiz")

    def test_expected_density_is_checked_before_launch(self):
        def fake_adb(*args):
            if args == ("shell", "wm", "density"):
                return "Physical density: 160\n"
            raise AssertionError(f"unexpected adb: {args}")

        with (patch.dict("os.environ", {"SMOKE_EXPECT_DENSITY": "240"}),
              patch("sys.argv", ["release_smoke.py"]),
              patch.object(Smoke, "adb", side_effect=fake_adb) as adb,
              contextlib.redirect_stdout(io.StringIO()) as stdout,
              contextlib.redirect_stderr(io.StringIO()) as stderr):
            self.assertEqual(main(), 1)
        self.assertEqual(adb.call_args_list[0], call("shell", "wm", "density"))
        self.assertNotIn("RELEASE SMOKE PASSED", stdout.getvalue())
        self.assertIn("RELEASE SMOKE FAILED: display density is 160dpi, expected 240dpi", stderr.getvalue())

    def test_wrong_density_cannot_produce_touch_receipt(self):
        with patch.dict("os.environ", {"SMOKE_EXPECT_DENSITY": "240"}):
            smoke = Smoke("test.package")
        smoke.adb = Mock(side_effect=["Physical density: 160\nOverride density: 240\n",
                                      "Physical density: 160\n"])
        smoke.node_bounds = Mock(return_value=(100, 84))
        with contextlib.redirect_stdout(io.StringIO()) as output:
            smoke.assert_touch_target("Take quiz", text="Take quiz")
            with self.assertRaisesRegex(AssertionError, "display density is 160dpi, expected 240dpi"):
                smoke.assert_touch_target("Listen chip", text="Pakinggan")
        self.assertIn("Take quiz PASS (height=84px min=72px density=240dpi)", output.getvalue())
        self.assertNotIn("Listen chip PASS", output.getvalue())

    def test_onboarding_requires_welcome_and_never_accepts_existing_home(self):
        self.adb.return_value = "Success\n"
        self.smoke.wait_any = Mock(return_value="Who's learning today?")
        self.smoke.find = Mock(return_value=None)
        wait = Mock(side_effect=AssertionError("welcome missing on existing home"))
        self.smoke.wait = wait
        tap = Mock()
        self.smoke.tap = tap
        with contextlib.redirect_stdout(io.StringIO()) as output:
            with self.assertRaisesRegex(AssertionError, "welcome missing"):
                self.smoke.run()
        wait.assert_called_once_with(text="Welcome to Maxine's World!")
        tap.assert_not_called()
        self.assertEqual(output.getvalue(), "")

    def test_onboarding_requires_pin_confirmation_and_child_selection(self):
        self.smoke.wait = Mock()
        self.smoke.tap = Mock()
        self.smoke.type_child_name = Mock()
        with contextlib.redirect_stdout(io.StringIO()) as output:
            self.smoke.onboard()
        self.assertEqual(self.smoke.wait.call_args_list, [call(text=text) for text in (
            "Welcome to Maxine's World!", "Choose a 6-digit PIN", "Re-enter your PIN",
            "Create Child Profile", "Who's learning today?", "Smoke",
        )])
        self.assertEqual(self.smoke.tap.call_args_list,
                         [call(text="1")] * 12 + [call(text="Start Learning!"), call(text="Smoke")])
        self.smoke.type_child_name.assert_called_once_with("Smoke")
        for stage in ("welcome", "pin", "create-child"):
            self.assertIn(f"stage: onboarding {stage} PASS", output.getvalue())
