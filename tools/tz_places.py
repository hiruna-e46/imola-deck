#!/usr/bin/env python3
"""Builds app/src/main/res/raw/tz_places.txt for night mode's Sunset setting.

Each line is "Zone/Id<TAB>latitude<TAB>longitude": the reference place the IANA
time zone database gives for that zone, in decimal degrees. Imola Deck looks up the
unit's time zone in this table to work out sunrise and sunset without asking
for location or going online.

Source: zone.tab and tzdata.zi from the IANA time zone database (public domain),
as shipped in the system's tzdata package.

    python3 tools/tz_places.py [zoneinfo-dir]
"""
import os
import re
import sys

SRC = sys.argv[1] if len(sys.argv) > 1 else "/usr/share/zoneinfo"
OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res", "raw", "tz_places.txt")

COORD = re.compile(r"^([+-])(\d{2})(\d{2})(\d{2})?([+-])(\d{3})(\d{2})(\d{2})?$")


def degrees(sign, d, m, s):
    value = int(d) + int(m) / 60 + (int(s) / 3600 if s else 0)
    return -value if sign == "-" else value


places = {}
with open(os.path.join(SRC, "zone.tab"), encoding="utf-8") as f:
    for line in f:
        if line.startswith("#") or not line.strip():
            continue
        _, coords, zone = line.rstrip("\n").split("\t")[:3]
        m = COORD.match(coords)
        if not m:
            raise SystemExit(f"bad coordinates for {zone}: {coords}")
        places[zone] = (degrees(*m.group(1, 2, 3, 4)), degrees(*m.group(5, 6, 7, 8)))

# Old names ("Europe/Kiev", "US/Eastern") are links to a current zone.
links = {}
with open(os.path.join(SRC, "tzdata.zi"), encoding="utf-8") as f:
    for line in f:
        parts = line.split()
        if len(parts) >= 3 and parts[0] == "L":
            links[parts[2]] = parts[1]

for alias in links:
    target, hops = alias, 0
    while target not in places and target in links and hops < 8:
        target, hops = links[target], hops + 1
    if alias not in places and target in places:
        places[alias] = places[target]

with open(OUT, "w", encoding="utf-8", newline="\n") as f:
    for zone in sorted(places):
        lat, lon = places[zone]
        f.write(f"{zone}\t{lat:.2f}\t{lon:.2f}\n")

print(f"{len(places)} zones written to {os.path.normpath(OUT)}")
