from __future__ import annotations

import argparse
import sys
from html import escape
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from releasing import checks, project  # noqa: E402

OUTPUT = project.REPOSITORY_ROOT / "assets" / "translations" / "progress.svg"

LANGUAGES = {
    "ar": "Arabic",
    "cs": "Czech",
    "de": "German",
    "es": "Spanish",
    "fa": "Persian",
    "fr": "French",
    "hi": "Hindi",
    "it": "Italian",
    "ja": "Japanese",
    "nl": "Dutch",
    "pl": "Polish",
    "pt-rBR": "Portuguese (Brazil)",
    "ru": "Russian",
    "tr": "Turkish",
    "uk": "Ukrainian",
    "zh-rCN": "Chinese (Simplified)",
    "zh-rTW": "Chinese (Traditional)",
}

WIDTH = 720
COLUMNS = 2
MARGIN = 28
GAP = 40
ROW_HEIGHT = 46
HEADER_HEIGHT = 84
BAR_HEIGHT = 8
SANS = "system-ui, -apple-system, Segoe UI, Roboto, Helvetica, Arial, sans-serif"
MONO = "ui-monospace, SF Mono, Menlo, Consolas, monospace"

STYLE = """
.card { fill: #ffffff; stroke: #d0d7de; }
.title { fill: #1f2328; }
.subtitle { fill: #59636e; }
.name { fill: #1f2328; }
.percent { fill: #59636e; }
.track { fill: #eaeef2; }
.fill { fill: #0969da; }
.done { fill: #1a7f37; }
@media (prefers-color-scheme: dark) {
  .card { fill: #0d1117; stroke: #30363d; }
  .title, .name { fill: #e6edf3; }
  .subtitle, .percent { fill: #9198a1; }
  .track { fill: #21262d; }
  .fill { fill: #4493f8; }
  .done { fill: #3fb950; }
}
"""


def progress(resources_root: Path) -> list[tuple[str, int]]:
    english = {key for key, (kind, _) in checks.resources(resources_root / "values").items() if kind == "translatable"}
    rows = []
    for directory in checks.locale_directories(resources_root):
        code = directory.name.removeprefix("values-")
        if code not in LANGUAGES:
            continue
        translated = english & set(checks.resources(directory))
        rows.append((LANGUAGES[code], len(translated) * 100 // len(english)))
    return sorted(rows, key=lambda row: (-row[1], row[0]))


def render(rows: list[tuple[str, int]]) -> str:
    column_width = (WIDTH - 2 * MARGIN - (COLUMNS - 1) * GAP) / COLUMNS
    per_column = -(-len(rows) // COLUMNS)
    height = HEADER_HEIGHT + per_column * ROW_HEIGHT + MARGIN - 12
    complete = sum(1 for _, percent in rows if percent == 100)
    parts = [
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{WIDTH}" height="{height}" viewBox="0 0 {WIDTH} {height}" '
        f'role="img" aria-label="MJ PDF translation progress">',
        f"<style>{STYLE}</style>",
        f'<rect class="card" x="0.5" y="0.5" width="{WIDTH - 1}" height="{height - 1}" rx="12"/>',
        f'<text class="title" font-family="{SANS}" font-size="18" font-weight="600" x="{MARGIN}" y="{MARGIN + 18}">Translation progress</text>',
        f'<text class="subtitle" font-family="{SANS}" font-size="13" x="{MARGIN}" y="{MARGIN + 40}">{len(rows) + 1} languages, '
        f"{complete + 1} complete. Help on Crowdin.</text>",
    ]
    for index, (name, percent) in enumerate(rows):
        column, row = divmod(index, per_column)
        x = MARGIN + column * (column_width + GAP)
        y = HEADER_HEIGHT + row * ROW_HEIGHT
        filled = column_width * percent / 100
        bar = "done" if percent == 100 else "fill"
        parts += [
            f'<text class="name" font-family="{SANS}" font-size="13" font-weight="500" x="{x:.1f}" y="{y + 14}">{escape(name)}</text>',
            f'<text class="percent" font-family="{MONO}" font-size="13" x="{x + column_width:.1f}" y="{y + 14}" text-anchor="end">{percent}%</text>',
            f'<rect class="track" x="{x:.1f}" y="{y + 22}" width="{column_width:.1f}" height="{BAR_HEIGHT}" '
            f'rx="{BAR_HEIGHT / 2}"/>',
        ]
        if filled:
            parts.append(f'<rect class="{bar}" x="{x:.1f}" y="{y + 22}" width="{max(filled, BAR_HEIGHT):.1f}" '
                         f'height="{BAR_HEIGHT}" rx="{BAR_HEIGHT / 2}"/>')
    parts.append("</svg>")
    return "\n".join(parts) + "\n"


def main() -> int:
    parser = argparse.ArgumentParser(description="Draw the README translation progress card from the string resources.")
    parser.add_argument("--output", type=Path, default=OUTPUT)
    arguments = parser.parse_args()
    arguments.output.parent.mkdir(parents=True, exist_ok=True)
    arguments.output.write_text(render(progress(project.RESOURCES)), encoding="utf-8")
    print(arguments.output.relative_to(project.REPOSITORY_ROOT))
    return 0


if __name__ == "__main__":
    sys.exit(main())
