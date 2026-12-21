"""Fail closed on known, unmasked app credentials in our APK or desktop app modules.

Run on an APK or a packaged desktop directory (e.g. the app copied from a DMG).
Only reads the configured identity. Never reports matches or their offsets.
"""
import argparse
import base64
import os
from pathlib import Path
import re
import sys
import zipfile


def identity():
    keys = ("BAMBOO_API_ID", "BAMBOO_API_HASH")
    values = [os.getenv(k, "").strip() for k in keys]
    if not any(values):
        properties = Path(__file__).resolve().parents[1] / "local.properties"
        lines = properties.read_text(encoding="utf-8").splitlines()
        pairs = dict(re.findall(r"^\s*(BAMBOO_API_ID|BAMBOO_API_HASH)\s*[:=]\s*(\S+)\s*$",
                                "\n".join(lines), re.M))
        values = [pairs.get(k, "") for k in keys]
    number, app_hash = values
    if not (re.fullmatch(r"[0-9]{1,10}", number) and 0 < int(number) < 2**31
            and re.fullmatch(r"[\da-fA-F]{32}", app_hash, re.ASCII)):
        raise ValueError("Missing or invalid identity")
    return str(int(number)), app_hash


def patterns(number, app_hash):
    text = {bytes.fromhex(app_hash)}
    for token in (number, app_hash, app_hash.upper(), app_hash.lower()):
        text.update(token.encode(encoding) for encoding in ("ascii", "utf-16le", "utf-16be"))
        text.add(base64.b64encode(token.encode("ascii")))
    binary = {int(number).to_bytes(4, order) for order in ("little", "big")}
    return text, binary


def check(archive, needles, extension, expect_binding=False):
    text, binary = needles
    count = 0
    found = False
    with zipfile.ZipFile(archive) as package:
        bindings = [f for f in package.infolist() if f.filename == "bambooedisk/app.bin"]
        binding_ok = (len(bindings) == 1 and bindings[0].file_size == 32) if expect_binding else not bindings
        for info in package.infolist():
            if info.is_dir():
                continue
            code = info.filename.endswith(extension)
            if not code and not info.filename.endswith((".xml", ".json", ".properties", ".txt",
                                                         ".cfg", ".bin", ".arsc", ".kt")):
                continue
            data = package.read(info)
            count += int(code)
            found |= any(token in data for token in (text | binary if code else text))
    if not count:
        raise ValueError("Empty package")
    if not found and not binding_ok:
        raise ValueError("Invalid app binding")
    return not found


def verify(path, needles):
    if path.is_file() and path.suffix.lower() == ".apk":
        return check(path, needles, ".dex", expect_binding=True)
    if not path.is_dir():
        raise ValueError("Expected APK or desktop directory")
    jars = list(path.rglob("*.jar"))
    modules = []
    for name in ("shared-desktop", "ui-desktop", "desktop"):
        candidates = [p for p in jars if re.fullmatch(name + r"(?:-[a-f0-9]{16,32})?\.jar", p.name)]
        if len(candidates) != 1:
            raise ValueError("Expected one packaged copy of each application module")
        modules.extend(candidates)
    return all(check(p, needles, ".class", expect_binding=p == modules[-1]) for p in modules)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("package", type=Path)
    args = parser.parse_args()
    try:
        ok = verify(args.package, patterns(*identity()))
    except (OSError, ValueError, RuntimeError, zipfile.BadZipFile):
        print("Check incomplete. Review local settings and package type.", file=sys.stderr)
        return 2
    print("No literal app identity found." if ok else "Plaintext identity found. Do not distribute.")
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
