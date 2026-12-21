#!/usr/bin/env python3
# (c) Copyright 2025 by Muczynski
"""Read a library export and print the language each music title would get.

The same rules run in Java (com.muczynski.library.domain.MusicLanguage) when
the app starts. This script does not write to a database.

Rules, in order:
1. The first "Language:" or "Languages:" line. Known language names are kept,
   in the order they appear. Notes in square brackets are dropped. A line that
   names no known language leaves the title unset.
2. A GregoBase description: the words before the first period, when GregoBase
   appears soon after that period. "Latin hymn" is Latin. Short codes such as
   "en" and "pt, la" map to language names.
3. A Choral Public Domain Library description: a known language at the end of
   the second line. A genre word such as Masses or Motets is not a language.
4. Anything else stays unset. Gregorian chant without a language line is unset.
"""

from __future__ import annotations

import json
import re
import sys
from collections import Counter
from pathlib import Path

# Longer phrases first so "Ancient Greek" is not stored as Greek.
PHRASES = [
    ("galician-portuguese", "Galician-Portuguese"),
    ("ancient greek", "Ancient Greek"),
    ("old english", "Old English"),
    ("middle english", "Middle English"),
    ("church slavonic", "Church Slavonic"),
    ("mexican creole", "Creole"),
    ("latino", "Latin"),
    ("lating", "Latin"),
    ("latin", "Latin"),
    ("english", "English"),
    ("italian", "Italian"),
    ("french", "French"),
    ("spanish", "Spanish"),
    ("german", "German"),
    ("polish", "Polish"),
    ("portuguese", "Portuguese"),
    ("greek", "Greek"),
    ("dutch", "Dutch"),
    ("russian", "Russian"),
    ("czech", "Czech"),
    ("hungarian", "Hungarian"),
    ("catalan", "Catalan"),
    ("swedish", "Swedish"),
    ("hebrew", "Hebrew"),
    ("arabic", "Arabic"),
    ("welsh", "Welsh"),
    ("irish", "Irish"),
    ("romanian", "Romanian"),
    ("croatian", "Croatian"),
    ("finnish", "Finnish"),
    ("danish", "Danish"),
    ("norwegian", "Norwegian"),
    ("ukrainian", "Ukrainian"),
    ("korean", "Korean"),
    ("japanese", "Japanese"),
    ("esperanto", "Esperanto"),
    ("basque", "Basque"),
    ("occitan", "Occitan"),
    ("slavonic", "Slavonic"),
    ("nahuatl", "Nahuatl"),
    ("latvian", "Latvian"),
    ("galician", "Galician"),
    ("flemish", "Flemish"),
    ("vietnamese", "Vietnamese"),
    ("chinese", "Chinese"),
    ("bahnar", "Bahnar"),
    ("creole", "Creole"),
    ("sardinian", "Sardinian"),
    ("quechua", "Quechua"),
    ("friulian", "Friulian"),
    ("georgian", "Georgian"),
]

CODES = {
    "la": "Latin",
    "en": "English",
    "vi": "Vietnamese",
    "el": "Greek",
    "pl": "Polish",
    "es": "Spanish",
    "pt": "Portuguese",
    "fr": "French",
    "it": "Italian",
    "zh": "Chinese",
    "ang": "Old English",
    "bdq": "Bahnar",
    "de": "German",
    "grc": "Ancient Greek",
    "nl": "Dutch",
    "ru": "Russian",
    "cs": "Czech",
    "hu": "Hungarian",
    "ca": "Catalan",
    "sv": "Swedish",
    "he": "Hebrew",
    "ar": "Arabic",
    "cy": "Welsh",
    "ga": "Irish",
    "ro": "Romanian",
    "hr": "Croatian",
    "fi": "Finnish",
    "da": "Danish",
    "no": "Norwegian",
    "uk": "Ukrainian",
    "ko": "Korean",
    "ja": "Japanese",
    "eo": "Esperanto",
    "eu": "Basque",
    "oc": "Occitan",
    "cu": "Church Slavonic",
    "sla": "Slavonic",
    "nah": "Nahuatl",
    "lv": "Latvian",
    "gl": "Galician",
    "enm": "Middle English",
}

NAME_BY_LOWER = {phrase: name for phrase, name in PHRASES}
TRAILING = sorted(NAME_BY_LOWER, key=len, reverse=True)
MARKER = re.compile(r"(?i)languages?\s*:")
GREGOBASE = re.compile(r"GregoBase", re.IGNORECASE)
COMMENT = re.compile(r"<!--.*?-->", re.DOTALL)
BRACKETS = re.compile(r"\[[^\]]*]")


def from_description(text: str | None) -> str | None:
    """Normalized languages joined by ', ', or None when the text does not say."""
    if not text or not text.strip():
        return None
    marked = language_line(text)
    if marked is not None:
        found = scan(marked)
        return ", ".join(found) if found else None
    gregobase = gregobase_language(text)
    if gregobase is not None:
        return gregobase
    return cpdl_language(text)


def language_line(text: str) -> str | None:
    match = MARKER.search(text)
    if not match:
        return None
    rest = text[match.end():]
    line = rest.splitlines()[0] if rest else ""
    line = COMMENT.sub(" ", line)
    line = BRACKETS.sub(" ", line)
    return line.strip()


def scan(text: str) -> list[str]:
    found: list[str] = []
    lower = text.lower()
    i = 0
    while i < len(text):
        if not text[i].isalpha():
            i += 1
            continue
        matched = None
        for phrase in TRAILING:
            end = i + len(phrase)
            if end <= len(lower) and lower[i:end] == phrase and boundary(text, i, end):
                matched = NAME_BY_LOWER[phrase]
                i = end
                break
        if matched:
            if matched not in found:
                found.append(matched)
            continue
        while i < len(text) and (text[i].isalpha() or text[i] in "-'"):
            i += 1
    return found


def boundary(text: str, start: int, end: int) -> bool:
    if start > 0 and (text[start - 1].isalpha() or text[start - 1] in "-'"):
        return False
    if end < len(text) and (text[end].isalpha() or text[end] in "-'"):
        return False
    return True


def gregobase_language(text: str) -> str | None:
    dot = text.find(".")
    if dot < 0:
        return None
    window = text[dot:dot + 240]
    if not GREGOBASE.search(window):
        return None
    prefix = text[:dot].strip()
    if not prefix:
        return None
    found: list[str] = []
    for raw in prefix.split(","):
        token = raw.strip()
        if not token:
            continue
        name = prefix_token(token)
        if name and name not in found:
            found.append(name)
    return ", ".join(found) if found else None


def prefix_token(token: str) -> str | None:
    lower = token.lower()
    if lower in CODES:
        return CODES[lower]
    if lower.endswith(" hymn"):
        return prefix_token(lower[: -len(" hymn")].strip())
    if lower in NAME_BY_LOWER:
        return NAME_BY_LOWER[lower]
    return None


def cpdl_language(text: str) -> str | None:
    lines = [line.strip() for line in text.splitlines() if line.strip()]
    if len(lines) < 2:
        return None
    if not lines[0].lower().startswith("choral public domain library"):
        return None
    line = lines[1].rstrip(".").strip()
    lower = line.lower()
    for phrase in TRAILING:
        if phrase == "lating":
            continue
        if ends_with_phrase(lower, phrase):
            return NAME_BY_LOWER[phrase]
    return None


def ends_with_phrase(lower_line: str, phrase: str) -> bool:
    if not lower_line.endswith(phrase):
        return False
    start = len(lower_line) - len(phrase)
    return boundary(lower_line, start, len(lower_line))


def main() -> None:
    if len(sys.argv) > 1:
        path = Path(sys.argv[1])
    else:
        matches = sorted(Path("/home/johnstosh").glob("2026*.json"))
        if not matches:
            print("Pass the export JSON path.", file=sys.stderr)
            sys.exit(1)
        path = matches[-1]
    data = json.loads(path.read_text(encoding="utf-8"))
    books = data["books"]
    music = [book for book in books if (book.get("itemType") or "literature") == "music"]
    counts: Counter[str] = Counter()
    rules: Counter[str] = Counter()
    unset_sources: Counter[str] = Counter()
    for book in music:
        text = book.get("detailedDescription") or ""
        language = from_description(text)
        if language:
            counts[language] += 1
            if MARKER.search(text):
                rules["Language:"] += 1
            elif "gregobase" in text.lower() and text.find(".") >= 0 and GREGOBASE.search(text[text.find("."):text.find(".") + 240]):
                rules["GregoBase"] += 1
            else:
                rules["CPDL"] += 1
        else:
            counts["(unset)"] += 1
            rules["unset"] += 1
            first = text.strip().split(".", 1)[0][:60]
            unset_sources[first] += 1
    print(f"file: {path.name}")
    print(f"music: {len(music)}")
    print("rules:", dict(rules))
    print("languages:")
    for name, count in counts.most_common(40):
        print(f"  {count:6d}  {name}")
    print("unset prefixes:")
    for name, count in unset_sources.most_common(15):
        print(f"  {count:6d}  {name}")


if __name__ == "__main__":
    main()
