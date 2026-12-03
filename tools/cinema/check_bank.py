#!/usr/bin/env python3
"""Checks the Cinema line bank: valid JSON, known speakers/placeholders, no old trademark names,
subtitle-length lines, no duplicates, and coverage of every voiced cutscene kind.

Usage: python3 tools/cinema/check_bank.py [path]   (exit 1 on any problem)
"""
import json, re, sys, pathlib

ROOT = pathlib.Path(__file__).resolve().parents[2]
path = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "app/src/main/assets/cinema/lines/bank_v1.json"
bank = json.loads(path.read_text())

SPEAKERS = set(bank["cast"])
PLACEHOLDERS = {"name", "villain", "partner"}
BANNED = re.compile(r"\b(herobrine|entity 303|ender|warden|golem|creeper|villager|allay|minecraft|emerald|totem|nether|sculk|steve)\b", re.I)
VOICED_KINDS = {"ambush", "killSkeleton", "killDragon", "beatTwin", "doubleTeam", "transform", "stagger", "twinDown",
                "defeat", "mvp", "escape", "golem", "warden", "creeper", "shades", "allay", "villager", "dragon",
                "skeleton", "ultimate", "rally", "ghost"}
MAX_LEN, MIN_LINES = 90, 12

problems, total = [], 0
missing = VOICED_KINDS - set(bank["beats"])
if missing:
    problems.append(f"missing kinds: {sorted(missing)}")
for kind, speakers in bank["beats"].items():
    for who, lines in speakers.items():
        if who not in SPEAKERS:
            problems.append(f"{kind}: unknown speaker {who}")
        if len(lines) < MIN_LINES:
            problems.append(f"{kind}/{who}: only {len(lines)} lines (min {MIN_LINES})")
        if len(set(lines)) != len(lines):
            problems.append(f"{kind}/{who}: duplicate lines")
        for line in lines:
            total += 1
            if len(line) > MAX_LEN:
                problems.append(f"{kind}/{who}: too long ({len(line)}): {line}")
            if BANNED.search(line):
                problems.append(f"{kind}/{who}: old name: {line}")
            for ph in re.findall(r"\{(\w+)\}", line):
                if ph not in PLACEHOLDERS:
                    problems.append(f"{kind}/{who}: unknown placeholder {{{ph}}}")
            if re.search(r"[{}]", re.sub(r"\{\w+\}", "", line)):
                problems.append(f"{kind}/{who}: stray brace: {line}")

print(f"{path.name}: {len(bank['beats'])} kinds, {sum(len(s) for s in bank['beats'].values())} beats, {total} lines")
for p in problems:
    print("PROBLEM:", p)
sys.exit(1 if problems else 0)
