#!/usr/bin/env python3
import argparse
import re
from pathlib import Path


def bump_version(root, increment):
    build_path = root / "build.gradle"
    readme_path = root / "README.md"
    build = build_path.read_text(encoding="utf-8")
    readme = readme_path.read_text(encoding="utf-8")

    matches = list(re.finditer(r"(?m)^version = '([0-9]+\.[0-9]+\.[0-9]+)'$", build))
    if len(matches) != 1:
        raise ValueError("Expected exactly one semantic project version in build.gradle")
    old = matches[0].group(1)
    major, minor, patch = map(int, old.split("."))
    if increment == "major":
        major, minor, patch = major + 1, 0, 0
    elif increment == "minor":
        minor, patch = minor + 1, 0
    elif increment == "patch":
        patch += 1
    else:
        raise ValueError("Unknown version increment")
    new = f"{major}.{minor}.{patch}"

    maven = f"<version>{old}</version>"
    gradle = f"pl.maciejkopec:offline-mode-spring-boot-starter:{old}"
    if readme.count(maven) != 1 or readme.count(gradle) != 1:
        raise ValueError("README dependency examples do not match the project version")

    build = build[:matches[0].start(1)] + new + build[matches[0].end(1):]
    readme = readme.replace(maven, f"<version>{new}</version>")
    readme = readme.replace(gradle, f"pl.maciejkopec:offline-mode-spring-boot-starter:{new}")
    build_path.write_text(build, encoding="utf-8", newline="")
    readme_path.write_text(readme, encoding="utf-8", newline="")
    print(f"Version: {old} -> {new}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("increment", choices=("patch", "minor", "major"))
    args = parser.parse_args()
    bump_version(Path.cwd(), args.increment)