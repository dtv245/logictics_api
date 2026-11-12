#!/usr/bin/env python3
"""Copy CI diagnostics with credentials, tokens and PII redacted.

The sanitizer is intentionally allow-list based for file types and refuses to
copy files it cannot decode as UTF-8 text. Output is safe to upload as a CI
artifact.
"""

from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

ALLOWED_SUFFIXES = {".log", ".txt", ".json", ".xml", ".properties"}
MAX_BYTES = 20 * 1024 * 1024

REDACTIONS = [
    # Authorization headers and bearer tokens.
    (re.compile(r"(?i)\b(Bearer)\s+[A-Za-z0-9._~+/=-]{8,}"), r"\1 <redacted>"),
    (re.compile(r"(?i)\b(authorization|proxy-authorization)\b\s*[:=]\s*[^\s\"']+"), r"\1=<redacted>"),
    # Secret-looking assignments and JSON fields.
    (re.compile(
        r"(?i)\b([A-Za-z0-9_.-]*(?:password|passwd|secret|token|api[_-]?key|"
        r"encryption[_-]?key|index[_-]?key|jwt)[A-Za-z0-9_.-]*)\b"
        r"(\s*[\"']?\s*[:=]\s*[\"']?)([^\s\"',}]+)"),
        r"\1\2<redacted>"),
    # JDBC URLs may contain host, database and credentials.
    (re.compile(r"(?i)jdbc:postgresql://[^\s\"'<>]+"), "jdbc:postgresql://<redacted>"),
    (re.compile(r"(?i)\bpostgres(?:ql)?://[^\s\"'<>]+"), "postgresql://<redacted>"),
    # Lark app identifiers and JWT-shaped values.
    (re.compile(r"\bcli_[A-Za-z0-9]{6,}\b"), "cli_<redacted>"),
    (re.compile(r"\beyJ[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\b"), "<jwt>"),
    # Email addresses are the most common PII in application logs.
    (re.compile(r"\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b"), "<email>"),
]


def sanitize_text(text: str) -> str:
    for pattern, replacement in REDACTIONS:
        text = pattern.sub(replacement, text)
    return text


def sanitize_file(source: Path, destination: Path) -> bool:
    if source.suffix.lower() not in ALLOWED_SUFFIXES:
        return False
    try:
        if source.stat().st_size > MAX_BYTES:
            return False
        text = source.read_text(encoding="utf-8")
    except (UnicodeDecodeError, OSError):
        return False
    destination.parent.mkdir(parents=True, exist_ok=True)
    destination.write_text(sanitize_text(text), encoding="utf-8")
    return True


def collect(inputs: list[str], output: Path) -> list[Path]:
    written: list[Path] = []
    for raw in inputs:
        path = Path(raw)
        candidates = sorted(path.rglob("*")) if path.is_dir() else [path]
        for candidate in candidates:
            if not candidate.is_file():
                continue
            destination = output / candidate.name
            if destination in written:
                destination = output / f"{candidate.parent.name}-{candidate.name}"
            if sanitize_file(candidate, destination):
                written.append(destination)
    return written


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("inputs", nargs="+", help="files or directories to sanitize")
    parser.add_argument("--output", required=True, help="directory for sanitized copies")
    args = parser.parse_args(argv)
    written = collect(args.inputs, Path(args.output))
    print(f"Sanitized {len(written)} diagnostic file(s) into {args.output}")
    return 0 if written else 1


if __name__ == "__main__":
    sys.exit(main())
