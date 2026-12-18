#!/usr/bin/env python3
"""Version helper for the build workflow. No third-party modules.

The app's version lives in gradle.properties as appVersion, written 0.2.0 or 0.2.0-beta.1.
Android's internal version code is worked out from it (app/build.gradle.kts does the same sum):

    major * 1,000,000 + minor * 10,000 + patch * 100 + (beta number, or 99 for a full release)

so 0.2.0-beta.1 is 20001 and 0.2.0 is 20099: a beta sorts below its release and above everything
before it, and a unit never sees an update as a downgrade.

    version.py current                 print appVersion from gradle.properties
    version.py code VERSION            print the version code
    version.py is-beta VERSION         print true or false
    version.py check-newer VERSION     read release tags on stdin (one per line); fail unless VERSION is newer than all
    version.py notes VERSION FILE      print the CHANGELOG section for VERSION (betas fall back to Unreleased)
"""
import re
import sys
from pathlib import Path

PATTERN = re.compile(r"^(\d+)\.(\d+)\.(\d+)(?:-beta\.(\d+))?$", re.ASCII)
# Android allows version codes up to 2,100,000,000.
MAX_MAJOR = 2099


def parse(version):
    m = PATTERN.match(version.strip(" \t\r\n"))
    if not m or any(len(g) > 6 for g in m.groups() if g):
        raise ValueError(f"version must look like 0.2.0 or 0.2.0-beta.1, got '{version}'")
    major, minor, patch = int(m[1]), int(m[2]), int(m[3])
    beta = int(m[4]) if m[4] is not None else None
    if major > MAX_MAJOR or minor > 99 or patch > 99 or (beta is not None and not 1 <= beta <= 98):
        raise ValueError(f"'{version}' is out of range: major goes up to {MAX_MAJOR}, minor and patch to 99, beta from 1 to 98")
    return major, minor, patch, beta


def code(version):
    major, minor, patch, beta = parse(version)
    return major * 1_000_000 + minor * 10_000 + patch * 100 + (99 if beta is None else beta)


def current(root=Path(__file__).resolve().parent.parent):
    for line in (root / "gradle.properties").read_text().splitlines():
        if line.startswith("appVersion="):
            return line.split("=", 1)[1].strip()
    raise ValueError("appVersion is missing from gradle.properties")


def check_newer(version, tags):
    mine = code(version)
    for tag in tags:
        tag = tag.strip()
        if not tag:
            continue
        try:
            theirs = code(tag[1:] if tag.startswith("v") else tag)
        except ValueError:
            # Shown as a warning on the workflow run if the tag looks like it was meant to be a version.
            kind = "::warning::" if re.match(r"^[vV]?\d", tag) else "note: "
            print(f"{kind}skipping tag '{tag}', not a version this project uses", file=sys.stderr)
            continue
        if theirs >= mine:
            raise ValueError(f"{version} (code {mine}) is not newer than the existing release {tag} (code {theirs})")


def notes(version, text):
    def section(title):
        out, inside = [], False
        for line in text.splitlines():
            if line.startswith("## "):
                if inside:
                    break
                heading = line[3:].strip()
                inside = heading == title or heading.startswith(title + " ")
                continue
            if inside:
                out.append(line)
        return "\n".join(out).strip()

    found = section(version)
    if not found and parse(version)[3] is not None:
        found = section("Unreleased")
    if not found:
        raise ValueError(f"CHANGELOG has no notes for {version}: add a '## {version}' section")
    return found


def main(argv):
    try:
        cmd = argv[1] if len(argv) > 1 else ""
        if cmd == "current" and len(argv) == 2:
            print(current())
        elif cmd == "code" and len(argv) == 3:
            print(code(argv[2]))
        elif cmd == "is-beta" and len(argv) == 3:
            print("true" if parse(argv[2])[3] is not None else "false")
        elif cmd == "check-newer" and len(argv) == 3:
            check_newer(argv[2], sys.stdin.read().splitlines())
        elif cmd == "notes" and len(argv) == 4:
            print(notes(argv[2], Path(argv[3]).read_text()))
        else:
            print(__doc__, file=sys.stderr)
            return 2
    except ValueError as e:
        print(f"error: {e}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
