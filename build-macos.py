#!/usr/bin/env python3
"""Build bambooedisk on Apple Silicon. See docs/Apple-macOS.ru.md."""

import argparse
import os
from pathlib import Path
import platform
import plistlib
import re
import signal
import subprocess
import sys
import tempfile
import time


ROOT = Path(__file__).resolve().parent
DMGS = ROOT / "desktop/build/compose/binaries/main/dmg"


def jdk_home():
    if sys.platform != "darwin" or platform.machine() != "arm64":
        raise RuntimeError("Нужны macOS и Apple Silicon. Запустите Python arm64 без Rosetta.")
    home = os.environ.get("JAVA_HOME") or subprocess.check_output(
        ["/usr/libexec/java_home", "-v", "21"], text=True
    ).strip()
    release = (Path(home) / "release").read_text(encoding="utf-8")
    if not (re.search(r'^JAVA_VERSION="21[."]', release, re.M)
            and re.search(r'^OS_ARCH="(aarch64|arm64)"', release, re.M)
            and (Path(home) / "bin/jpackage").is_file()):
        raise RuntimeError("Укажите в JAVA_HOME полный JDK 21 arm64 с jpackage.")
    return home


def package_version():
    # Match the three components used by nativeDistributions, including zero padding.
    catalog = (ROOT / "gradle/libs.versions.toml").read_text(encoding="utf-8")
    match = re.search(r'^appVersion\s*=\s*"([0-9]+(?:\.[0-9]+)*)"', catalog, re.M)
    if not match:
        raise RuntimeError("Ожидалась числовая appVersion в gradle/libs.versions.toml.")
    return ".".join((match[1].split(".") + ["0", "0"])[:3])


def build(action, mode):
    java = jdk_home()
    wrapper = ROOT / "gradlew"
    # read_text normalizes CRLF in a Windows checkout. sh uses $0 to locate the wrapper JAR.
    task = ":desktop:run" if action == "run" else ":desktop:packageDmg"
    env = dict(os.environ, JAVA_HOME=java)
    if mode == "preview":
        for key in ("BAMBOO_API_ID", "BAMBOO_API_HASH"):
            env.pop(key, None)
    subprocess.run([
        "/bin/sh", "-c", wrapper.read_text(encoding="utf-8"), str(wrapper),
        "--no-daemon", "--no-configuration-cache", "--no-build-cache", "--max-workers=2",
        "-Dorg.gradle.jvmargs=-Xmx3500m -Dfile.encoding=UTF-8",
        f"-Dorg.gradle.java.home={java}", f"-PdesktopJavaHome={java}",
        f"-PbambooMode={mode}", task,
    ], cwd=ROOT, env=env, check=True)


def inspect_app(contents, mode, version):
    info = plistlib.loads((contents / "Info.plist").read_bytes())
    bundle_id = "app.bambooedisk.client.macos" + (".preview" if mode == "preview" else "")
    if info.get("CFBundleIdentifier") != bundle_id or info.get("CFBundleShortVersionString") != version:
        raise RuntimeError("Идентификатор приложения или версия в DMG не совпадают со сборкой.")
    launcher = contents / "MacOS" / info["CFBundleExecutable"]
    icon = contents / "Resources" / info["CFBundleIconFile"]
    if icon.with_suffix(".icns").read_bytes() != (ROOT / "desktop/icons/bambooedisk.icns").read_bytes():
        raise RuntimeError("В приложении отсутствует фирменная иконка.")
    vlc = next(contents.rglob("vlc/lib/libvlc.dylib"), None)
    if vlc is None or not any((vlc.parents[1] / "plugins").rglob("*.dylib")):
        raise RuntimeError("В DMG отсутствуют libvlc.dylib или плагины VLC.")
    for binary in (launcher, vlc):
        subprocess.run(["/usr/bin/lipo", binary, "-verify_arch", "arm64"], check=True)
    return launcher


def app_name(mode):
    return "bambooedisk Preview" if mode == "preview" else "bambooedisk"


def require_launch_environment(mode):
    if mode == "connected" and not (
        sys.platform == "darwin" and platform.machine() == "arm64"
        and os.environ.get("GITHUB_ACTIONS") == "true"
        and os.environ.get("RUNNER_ENVIRONMENT") == "github-hosted"
        and os.environ.get("RUNNER_OS") == "macOS"
        and os.environ.get("RUNNER_ARCH") == "ARM64"
    ):
        raise RuntimeError("Пробный запуск Connected доступен только на macOS arm64 GitHub-hosted runner.")


def wait_for_app(process, profile):
    # Main.kt collects showRequests() inside the Compose application. Two requests
    # distinguish an active collector from the initial cleanup of a stale file.
    files = profile / "files"
    deadline = time.monotonic() + 60

    def wait_until(predicate):
        while process.poll() is None:
            if predicate():
                return
            if time.monotonic() >= deadline:
                raise RuntimeError("Приложение не ответило на запрос показа окна за 60 секунд.")
            time.sleep(0.2)
        raise RuntimeError(f"LaunchServices завершил ожидание до ответа приложения (код {process.returncode}).")

    wait_until((files / "app.lock").is_file)
    request = files / "show.request"
    for _ in range(2):
        request.write_text(str(int(time.time() * 1000)), encoding="ascii")
        wait_until(lambda: not request.exists())


def mounted_app_pids(launcher):
    # Match the mapped executable on our unique mount point, not the bundle ID
    # or process name. An installed copy can be running in the same session.
    result = subprocess.run(
        ["/usr/sbin/lsof", "-w", "-nP", "-t", "-a", "-u", str(os.getuid()), "-d", "txt", "--", launcher],
        capture_output=True, text=True, timeout=5,
    )
    if result.returncode not in (0, 1) or result.stderr.strip():
        raise RuntimeError("Не удалось определить процесс приложения на смонтированном томе.")
    return [int(line) for line in result.stdout.splitlines() if line.isdecimal()]


def stop_app(process, launcher):
    try:
        for sig in (signal.SIGTERM, signal.SIGKILL):
            for pid in mounted_app_pids(launcher):
                try:
                    os.kill(pid, sig)
                except ProcessLookupError:
                    pass
            try:
                # The exact mapped executable is the cleanup criterion. open
                # may already have exited on its own or after a launch error.
                process.wait(timeout=5)
            except subprocess.TimeoutExpired:
                continue
            if not mounted_app_pids(launcher):
                return
        raise RuntimeError("Приложение не завершилось после остановки процесса на тестовом томе.")
    finally:
        if process.poll() is None:
            process.kill()
            process.wait(timeout=5)


def check_visible_window(launcher):
    checker = os.environ.get("BAMBOO_WINDOW_CHECK")
    if not checker:
        return
    deadline = time.monotonic() + 20
    while time.monotonic() < deadline:
        pids = mounted_app_pids(launcher)
        if pids and subprocess.run([checker, *map(str, pids)], timeout=5,
                                   env={"PATH": "/usr/bin:/bin"}).returncode == 0:
            return
        time.sleep(0.5)
    raise RuntimeError("macOS не обнаружила видимое окно проверяемого приложения.")


def smoke_test(launcher, mode):
    require_launch_environment(mode)
    with tempfile.TemporaryDirectory(prefix="bambooedisk-", dir="/tmp") as tmp:
        profile = Path(tmp) / "Library/Application Support" / app_name(mode)
        if os.path.lexists(profile) or any(Path(tmp).iterdir()):
            raise RuntimeError("Временный HOME уже содержит данные приложения или другие файлы.")
        bundle = launcher.parents[2]
        process = subprocess.Popen([
            "/usr/bin/open", "-n", "-W", "-F",
            "--env", f"HOME={tmp}",
            "--env", f"JAVA_TOOL_OPTIONS=-Duser.home={tmp}",
            bundle,
        ], cwd=tmp, env={"PATH": "/usr/bin:/bin", "HOME": tmp})
        try:
            wait_for_app(process, profile)
            check_visible_window(launcher)
        finally:
            stop_app(process, launcher)
        print(f"LaunchServices запустил {app_name(mode)}. Получены два ответа на запрос показа окна.")


def check_image(mode, launch):
    if launch:
        require_launch_environment(mode)
    name = app_name(mode)
    version = package_version()
    image = DMGS / f"{name}-{version}.dmg"
    if not image.is_file():
        raise RuntimeError(f"Нет образа требуемой версии и режима: {image}")
    hdiutil = "/usr/bin/hdiutil"
    subprocess.run([hdiutil, "verify", image], check=True)
    mount = Path(tempfile.mkdtemp(prefix="bambooedisk-mount-"))
    try:
        subprocess.run([hdiutil, "attach", image, "-readonly", "-nobrowse",
                        "-mountpoint", mount], check=True, stdin=subprocess.DEVNULL)
        try:
            launcher = inspect_app(mount / f"{name}.app/Contents", mode, version)
            if launch:
                print("Проверка запуска с образа")
                smoke_test(launcher, mode)
                if mode == "connected":
                    with tempfile.TemporaryDirectory(prefix="bambooedisk-copy-", dir="/tmp") as tmp:
                        copy = Path(tmp) / "Applications" / f"{name}.app"
                        copy.parent.mkdir()
                        subprocess.run(["/usr/bin/ditto", launcher.parents[2], copy], check=True)
                        print("Проверка запуска копии приложения в папке Applications")
                        smoke_test(inspect_app(copy / "Contents", mode, version), mode)
        finally:
            subprocess.run([hdiutil, "detach", mount], check=True)
    finally:
        # Never recursively remove a mount point, even when hdiutil fails.
        if not os.path.ismount(mount) and mount.exists():
            mount.rmdir()
    print(f"Проверен локальный DMG без подписи Developer ID: {image}")
    return image


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=("run", "dmg", "check"))
    parser.add_argument("--mode", choices=("preview", "connected"), default="preview")
    parser.add_argument("--github-output", type=Path, help="Записать путь проверенного DMG в вывод шага CI")
    args = parser.parse_args()
    if args.action == "check":
        require_launch_environment(args.mode)
    if args.github_output and args.action != "check":
        parser.error("--github-output требует check")
    build(args.action, args.mode)
    if args.action != "run":
        image = check_image(args.mode, launch=args.action == "check")
        if args.github_output:
            with args.github_output.open("a", encoding="utf-8") as output:
                output.write(f"dmg={image.relative_to(ROOT).as_posix()}\n")


if __name__ == "__main__":
    try:
        main()
    except (OSError, RuntimeError, subprocess.SubprocessError, plistlib.InvalidFileException, KeyError) as error:
        # A failed sh -c invocation includes the whole Gradle wrapper in its command.
        if isinstance(error, subprocess.CalledProcessError):
            sys.exit(f"{error.cmd[0]} завершился с кодом {error.returncode}.")
        sys.exit(str(error))
