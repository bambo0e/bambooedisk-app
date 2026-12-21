"""Hermetic packaging checks. No Gradle invocation, mounted volumes or user profile."""

import importlib.util
from pathlib import Path
import plistlib
import tempfile
import unittest
from unittest.mock import Mock, patch


ROOT = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location("macos", ROOT / "build-macos.py")
mac = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mac)
HOSTED_ARM64 = dict(GITHUB_ACTIONS="true", RUNNER_ENVIRONMENT="github-hosted",
                    RUNNER_OS="macOS", RUNNER_ARCH="ARM64")


class PackagingTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory(prefix="test macos ")
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)

    def test_window_probe_uses_only_app_pids(self):
        executable = self.root / "example.app/Contents/MacOS/example"
        with patch.dict(mac.os.environ, BAMBOO_WINDOW_CHECK="/tmp/probe"), \
                patch.object(mac, "mounted_app_pids", return_value=[211]) as pids, \
                patch.object(mac.subprocess, "run", return_value=Mock(returncode=0)) as run:
            mac.check_visible_window(executable)
            pids.assert_called_once_with(executable)
            self.assertEqual(run.call_args.args[0], ["/tmp/probe", "211"])
            self.assertEqual(run.call_args.kwargs["env"], {"PATH": "/usr/bin:/bin"})

    def test_window_probe_detects_no_window(self):
        with patch.dict(mac.os.environ, BAMBOO_WINDOW_CHECK="/tmp/probe"), \
                patch.object(mac.time, "monotonic", side_effect=[0, 0, 21]), \
                patch.object(mac.time, "sleep"), \
                patch.object(mac, "mounted_app_pids", return_value=[]), \
                patch.object(mac.subprocess, "run") as run, self.assertRaises(RuntimeError):
            mac.check_visible_window(self.root / "app")
        run.assert_not_called()

    def test_preview_wrapper(self):
        with patch.object(mac, "jdk_home", return_value="/Test JDK"), patch.object(mac.subprocess, "run") as run, \
                patch.dict(mac.os.environ, BAMBOO_API_ID="synthetic", BAMBOO_API_HASH="synthetic"):
            mac.build("check", "preview")
        command = run.call_args.args[0]
        self.assertIn("-PbambooMode=preview", command)
        self.assertIn(":desktop:packageDmg", command)
        self.assertNotIn("\r", command[2])
        self.assertEqual(command[3], str(ROOT / "gradlew"))
        self.assertIn("--no-build-cache", command)
        self.assertNotIn("BAMBOO_API_ID", run.call_args.kwargs["env"])
        self.assertNotIn("BAMBOO_API_HASH", run.call_args.kwargs["env"])

    def test_reject_intel_jdk(self):
        (self.root / "release").write_text('JAVA_VERSION="21.0.2"\nOS_ARCH="x86_64"')
        (self.root / "bin").mkdir()
        (self.root / "bin/jpackage").touch()
        with patch.object(mac.sys, "platform", "darwin"), patch.object(mac.platform, "machine", return_value="arm64"), \
                patch.dict(mac.os.environ, JAVA_HOME=str(self.root)), self.assertRaises(RuntimeError):
            mac.jdk_home()

    def test_connected_never_launches_locally(self):
        with patch.dict(mac.os.environ, HOSTED_ARM64, clear=True), patch.object(mac.sys, "platform", "win32"), \
                self.assertRaises(RuntimeError):
            mac.check_image("connected", launch=True)

    def test_connected_cli_rejects_self_hosted_before_build(self):
        with patch.dict(mac.os.environ, dict(HOSTED_ARM64, RUNNER_ENVIRONMENT="self-hosted"), clear=True), \
                patch.object(mac.sys, "platform", "darwin"), patch.object(mac.platform, "machine", return_value="arm64"), \
                patch.object(mac.sys, "argv", ["build-macos.py", "check", "--mode", "connected"]), \
                patch.object(mac, "build") as build, self.assertRaises(RuntimeError):
            mac.main()
        build.assert_not_called()

    def test_wrong_version_or_mode(self):
        (self.root / "bambooedisk Preview-0.0.0.dmg").touch()
        (self.root / f"bambooedisk-{mac.package_version()}.dmg").touch()
        with patch.object(mac, "DMGS", self.root), patch.object(mac.subprocess, "run") as run, \
                self.assertRaises(RuntimeError):
            mac.check_image("preview", launch=True)
        run.assert_not_called()

    def test_unmount_on_error(self):
        (self.root / f"bambooedisk Preview-{mac.package_version()}.dmg").touch()
        with patch.object(mac, "DMGS", self.root), patch.object(mac.subprocess, "run") as run, \
                patch.object(mac, "inspect_app", side_effect=RuntimeError), self.assertRaises(RuntimeError):
            mac.check_image("preview", launch=True)
        self.assertEqual([call.args[0][1] for call in run.call_args_list], ["verify", "attach", "detach"])

    def test_bundle_and_vlc(self):
        info = dict(CFBundleIdentifier="app.bambooedisk.client.macos.preview", CFBundleShortVersionString="1.2.3",
                    CFBundleExecutable="bambooedisk Preview", CFBundleIconFile="icon.icns")
        (self.root / "Info.plist").write_bytes(plistlib.dumps(info))
        (self.root / "Resources").mkdir()
        (self.root / "Resources/icon.icns").write_bytes((ROOT / "desktop/icons/bambooedisk.icns").read_bytes())
        vlc = self.root / "app/resources/vlc"
        (vlc / "lib").mkdir(parents=True)
        (vlc / "lib/libvlc.dylib").touch()
        with patch.object(mac.subprocess, "run") as run:
            with self.assertRaises(RuntimeError):
                mac.inspect_app(self.root, "preview", "1.2.3")
            (vlc / "plugins").mkdir()
            (vlc / "plugins/libcodec.dylib").touch()
            mac.inspect_app(self.root, "preview", "1.2.3")
            self.assertEqual(run.call_count, 2)
            with self.assertRaises(RuntimeError):
                mac.inspect_app(self.root, "connected", "1.2.3")

    def test_preview_signals(self):
        files = self.root / "Library/Application Support/bambooedisk Preview/files"
        files.mkdir(parents=True)
        (files / "app.lock").touch()
        process = Mock()
        process.poll.return_value = None
        with patch.object(mac.time, "sleep", side_effect=lambda _: (files / "show.request").unlink()) as sleep:
            mac.wait_for_app(process, files.parent)
            self.assertEqual(sleep.call_count, 2)
        process.poll.return_value = 0
        with self.assertRaises(RuntimeError):
            mac.wait_for_app(process, files.parent)

    def test_launchservices_targets_mounted_bundle_and_isolated_profile(self):
        app = self.root / "mount/bambooedisk Preview.app"
        launcher = app / "Contents/MacOS/bambooedisk Preview"
        process = Mock()
        with patch.object(mac.tempfile, "TemporaryDirectory", return_value=MockTemporary(self.root)), \
                patch.object(mac.subprocess, "Popen", return_value=process) as popen, \
                patch.object(mac, "wait_for_app", side_effect=RuntimeError), \
                patch.object(mac, "stop_app") as stop, self.assertRaises(RuntimeError):
            mac.smoke_test(launcher, "preview")
        command = popen.call_args.args[0]
        self.assertEqual(command[:3], ["/usr/bin/open", "-n", "-W"])
        self.assertEqual(command[-1], app)
        self.assertIn(f"JAVA_TOOL_OPTIONS=-Duser.home={self.root}", command)
        stop.assert_called_once_with(process, launcher)

    def test_shutdown_only_signals_pid_of_mounted_executable(self):
        launcher = self.root / "Contents/MacOS/bambooedisk Preview"
        process = Mock()
        process.poll.return_value = 0
        with patch.object(mac, "mounted_app_pids", side_effect=[[123], []]) as pids, \
                patch.object(mac.os, "kill") as kill, patch.object(mac.signal, "SIGKILL", 9, create=True):
            mac.stop_app(process, launcher)
        self.assertEqual([call.args for call in pids.call_args_list], [(launcher,), (launcher,)])
        kill.assert_called_once_with(123, mac.signal.SIGTERM)
        process.kill.assert_not_called()

    def test_failed_launch_does_not_export_artifact_path(self):
        output = self.root / "output"
        with patch.object(mac, "build"), patch.object(mac, "check_image", side_effect=RuntimeError), \
                patch.object(mac.sys, "argv", ["build-macos.py", "check", "--github-output", str(output)]), \
                self.assertRaises(RuntimeError):
            mac.main()
        self.assertFalse(output.exists())

    def test_only_checked_image_is_exported(self):
        output = self.root / "output"
        image = mac.DMGS / "bambooedisk Preview-1.2.3.dmg"
        with patch.object(mac, "build"), patch.object(mac, "check_image", return_value=image) as check, \
                patch.object(mac.sys, "argv", ["build-macos.py", "check", "--github-output", str(output)]):
            mac.main()
        check.assert_called_once_with("preview", launch=True)
        self.assertEqual(output.read_text(encoding="utf-8").strip(), f"dmg={image.relative_to(ROOT).as_posix()}")

    def test_connected_cli_exports_checked_connected_image_on_hosted_arm64(self):
        output = self.root / "output"
        image = mac.DMGS / "bambooedisk-1.2.3.dmg"
        with patch.dict(mac.os.environ, HOSTED_ARM64, clear=True), patch.object(mac.sys, "platform", "darwin"), \
                patch.object(mac.platform, "machine", return_value="arm64"), patch.object(mac, "build") as build, \
                patch.object(mac, "check_image", return_value=image) as check, \
                patch.object(mac.sys, "argv", ["build-macos.py", "check", "--mode", "connected", "--github-output", str(output)]):
            mac.main()
        build.assert_called_once_with("check", "connected")
        check.assert_called_once_with("connected", launch=True)
        self.assertEqual(output.read_text(encoding="utf-8").strip(), f"dmg={image.relative_to(ROOT).as_posix()}")

    def test_connected_uses_empty_home_and_does_not_pass_build_credentials(self):
        launcher = self.root / "mount/bambooedisk.app/Contents/MacOS/bambooedisk"
        profile = self.root / "Library/Application Support/bambooedisk"
        env = dict(HOSTED_ARM64, BAMBOO_API_ID="synthetic", BAMBOO_API_HASH="synthetic")
        with patch.dict(mac.os.environ, env, clear=True), patch.object(mac.sys, "platform", "darwin"), \
                patch.object(mac.platform, "machine", return_value="arm64"), \
                patch.object(mac.tempfile, "TemporaryDirectory", return_value=MockTemporary(self.root)), \
                patch.object(mac.subprocess, "Popen") as popen, patch.object(mac, "wait_for_app") as wait, \
                patch.object(mac, "stop_app"):
            mac.smoke_test(launcher, "connected")
            wait.assert_called_once_with(popen.return_value, profile)
            self.assertEqual(popen.call_args.kwargs["env"], {"HOME": str(self.root), "PATH": "/usr/bin:/bin"})
            profile.mkdir(parents=True)
            with self.assertRaises(RuntimeError):
                mac.smoke_test(launcher, "connected")
            popen.assert_called_once()


class MockTemporary:
    def __init__(self, path):
        self.path = str(path)

    def __enter__(self):
        return self.path

    def __exit__(self, *exc):
        return False


if __name__ == "__main__":
    unittest.main()
