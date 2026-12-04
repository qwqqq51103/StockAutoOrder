#!/usr/bin/env python3
"""Conservative static audit for StockMainAction Swing source files.

The checker intentionally reports review signals instead of pretending to be a
Java parser. It is useful before and after a focused UI change; it does not
replace compilation, tests, or native visual inspection.
"""

from __future__ import annotations

import argparse
import re
import sys
from dataclasses import dataclass
from pathlib import Path


EXCLUDED_PARTS = {"target", "logs", "lib", ".git"}


@dataclass(frozen=True)
class Finding:
    severity: str
    rule: str
    path: Path
    line: int
    message: str


RULES = (
    ("P1", "null-layout", re.compile(r"\bsetLayout\s*\(\s*null\s*\)"),
     "null layout prevents reliable resize, DPI, and font adaptation"),
    ("P1", "invoke-and-wait", re.compile(r"\binvokeAndWait\s*\("),
     "invokeAndWait can deadlock when the caller may already be on the EDT"),
    ("P1", "edt-sleep", re.compile(r"\b(?:Thread|TimeUnit)\.sleep\s*\("),
     "sleep in or near UI code needs an explicit non-EDT justification"),
    ("P2", "absolute-bounds", re.compile(r"\.setBounds\s*\("),
     "absolute bounds need review; custom LayoutManager2 code may be intentional"),
    ("P2", "window-set-size", re.compile(r"\.setSize\s*\("),
     "window sizing should respect usable screen bounds and minimum size"),
    ("P3", "preferred-size", re.compile(r"\.setPreferredSize\s*\("),
     "fixed preferred size needs a semantic reason or a shared token"),
    ("P3", "minimum-size", re.compile(r"\.setMinimumSize\s*\("),
     "minimum size needs a documented usability or layout constraint"),
    ("P3", "maximum-size", re.compile(r"\.setMaximumSize\s*\("),
     "maximum size can fight the parent layout and needs an explicit reason"),
    ("P3", "hardcoded-color", re.compile(
        r"(?:setBackground|setForeground|setBorder|setPaint)\s*\([^;]*\bnew\s+Color\s*\("),
     "prefer UiTokens or a documented chart semantic color"),
    ("P3", "hardcoded-font", re.compile(
        r"(?:setFont|new\s+Font)\s*\([^;]*\bnew\s+Font\s*\("),
     "prefer shared typography tokens"),
)


def is_excluded(path: Path) -> bool:
    return any(part in EXCLUDED_PARTS for part in path.parts)


def collect_java_paths(raw_paths: list[str]) -> list[Path]:
    paths: set[Path] = set()
    for raw in raw_paths:
        candidate = Path(raw)
        if candidate.is_file() and candidate.suffix == ".java":
            paths.add(candidate)
        elif candidate.is_dir():
            for path in candidate.rglob("*.java"):
                if not is_excluded(path):
                    paths.add(path)
        else:
            print(f"WARN: path not found or not Java: {raw}", file=sys.stderr)
    return sorted(paths, key=lambda path: str(path).lower())


def relative_path(path: Path) -> str:
    try:
        return str(path.resolve().relative_to(Path.cwd().resolve()))
    except ValueError:
        return str(path)


def scan_file(path: Path) -> list[Finding]:
    try:
        lines = path.read_text(encoding="utf-8").splitlines()
    except UnicodeDecodeError:
        return [Finding("P1", "encoding", path, 1,
                        "file is not valid UTF-8; inspect encoding before editing")]
    except OSError as exc:
        return [Finding("P1", "read", path, 1, f"cannot read file: {exc}")]

    findings: list[Finding] = []
    for line_number, line in enumerate(lines, start=1):
        stripped = line.strip()
        if stripped.startswith("//") or stripped.startswith("*"):
            continue
        suppressions = {
            item.strip()
            for item in re.findall(r"swing-ui-checker:\s*allow\s+([^;]+)", line)
            for item in item.split(",")
        }
        for severity, rule, pattern, message in RULES:
            if rule not in suppressions and pattern.search(line):
                findings.append(Finding(severity, rule, path, line_number, message))

    if len(lines) > 800:
        findings.append(Finding(
            "P2", "large-ui-class", path, 1,
            f"file has {len(lines)} lines; check whether view, state, and commands can stay bounded",
        ))
    return findings


def severity_rank(value: str) -> int:
    return int(value[1:])


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("paths", nargs="+", help="Java files or directories to scan")
    parser.add_argument(
        "--fail-on",
        choices=("P0", "P1", "P2", "P3", "never"),
        default="P0",
        help="exit non-zero when a finding reaches this severity (default: P0)",
    )
    args = parser.parse_args()

    java_paths = collect_java_paths(args.paths)
    if not java_paths:
        print("No Java files to scan.")
        return 0

    findings = [finding for path in java_paths for finding in scan_file(path)]
    findings.sort(key=lambda item: (severity_rank(item.severity), str(item.path), item.line))

    print(f"Swing UI audit: {len(java_paths)} Java file(s), {len(findings)} finding(s)")
    for finding in findings:
        print(
            f"{finding.severity} {finding.rule} "
            f"{relative_path(finding.path)}:{finding.line} - {finding.message}"
        )

    if args.fail_on == "never":
        return 0
    threshold = severity_rank(args.fail_on)
    return 1 if any(severity_rank(item.severity) <= threshold for item in findings) else 0


if __name__ == "__main__":
    raise SystemExit(main())
