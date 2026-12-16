#!/usr/bin/env python3
"""Generate a shields-style SVG badge from a JaCoCo jacoco.csv report."""
import csv
import sys
from pathlib import Path


def main() -> int:
    if len(sys.argv) != 3:
        print(f"usage: {sys.argv[0]} <jacoco.csv> <output.svg>", file=sys.stderr)
        return 2

    source = Path(sys.argv[1])
    target = Path(sys.argv[2])

    covered = 0
    missed = 0
    with source.open(newline="", encoding="utf-8") as handle:
        for row in csv.DictReader(handle):
            covered += int(row["LINE_COVERED"])
            missed += int(row["LINE_MISSED"])

    total = covered + missed
    percentage = (100.0 * covered / total) if total else 0.0
    value = f"{percentage:.1f}%"

    if percentage >= 80:
        color = "#4c1"
    elif percentage >= 70:
        color = "#97ca00"
    elif percentage >= 60:
        color = "#a4a61d"
    elif percentage >= 50:
        color = "#dfb317"
    else:
        color = "#e05d44"

    label = "JaCoCo lines"
    label_width = 86
    value_width = 48
    width = label_width + value_width

    svg = f"""<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="20" role="img" aria-label="{label}: {value}">
  <title>{label}: {value}</title>
  <linearGradient id="s" x2="0" y2="100%">
    <stop offset="0" stop-color="#bbb" stop-opacity=".1"/>
    <stop offset="1" stop-opacity=".1"/>
  </linearGradient>
  <clipPath id="r">
    <rect width="{width}" height="20" rx="3" fill="#fff"/>
  </clipPath>
  <g clip-path="url(#r)">
    <rect width="{label_width}" height="20" fill="#555"/>
    <rect x="{label_width}" width="{value_width}" height="20" fill="{color}"/>
    <rect width="{width}" height="20" fill="url(#s)"/>
  </g>
  <g fill="#fff" text-anchor="middle" font-family="Verdana,Geneva,DejaVu Sans,sans-serif" text-rendering="geometricPrecision" font-size="110">
    <text x="{label_width * 5}" y="150" fill="#010101" fill-opacity=".3" transform="scale(.1)" textLength="{(label_width - 12) * 10}">{label}</text>
    <text x="{label_width * 5}" y="140" transform="scale(.1)" textLength="{(label_width - 12) * 10}">{label}</text>
    <text x="{(label_width + value_width / 2) * 10:.0f}" y="150" fill="#010101" fill-opacity=".3" transform="scale(.1)" textLength="{(value_width - 12) * 10}">{value}</text>
    <text x="{(label_width + value_width / 2) * 10:.0f}" y="140" transform="scale(.1)" textLength="{(value_width - 12) * 10}">{value}</text>
  </g>
</svg>
"""
    target.write_text(svg, encoding="utf-8")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
