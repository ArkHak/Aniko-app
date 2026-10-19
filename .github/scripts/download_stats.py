#!/usr/bin/env python3
"""Счётчик скачиваний Aniko: GitHub Releases → downloads.csv → SVG-графики и JSON для бейджа.

Запускается из `.github/workflows/download-stats.yml` раз в сутки, после публикации релиза и вручную.
Только стандартная библиотека Python.

Как приложение скачивает файлы (см. `shared/data/.../update/UpdateCoordinator.kt`):
  * обновление из приложения на Android и macOS сначала качает `SHA256SUMS.txt`, затем свой
    `aniko-vX.Y.Z-android.apk` / `aniko-vX.Y.Z-macos.dmg`;
  * на iOS обновление только открывает страницу релиза — `.ipa` всегда качают вручную;
  * ручная установка качает только файл приложения.
Поэтому по каждому опубликованному релизу (черновики не учитываются):
  обновления = min(SHA256SUMS, apk + dmg)
  установки  = max(0, apk + dmg − SHA256SUMS) + ipa
GitHub отдаёт накопленные счётчики, поэтому каждая строка CSV — итог на дату, а не прирост за день.

Погрешности (число примерное):
  * GitHub считает каждый запрос файла: повторные и оборванные загрузки, боты и зеркала тоже идут в счёт;
  * повтор обновления после сбоя снова качает `SHA256SUMS.txt` и файл — одно обновление учтётся дважды;
  * `SHA256SUMS.txt`, скачанный вручную для проверки, уменьшает «установки» и увеличивает «обновления»;
  * обновление на iOS — это ручная загрузка `.ipa`, поэтому оно попадает в «установки»;
  * один человек на нескольких устройствах или после переустановки учитывается несколько раз.
  * падение счётчика (перезалитый ассет, удалённый релиз) не показывается: итог не опускается ниже вчерашнего.

Режимы:
  --repo OWNER/NAME --out-dir DIR      обычный запуск (токен из GITHUB_TOKEN, если задан)
  --releases-json FILE                 взять список релизов из файла вместо API (для проверки)
  --render-only                        только перерисовать графики по существующему CSV
"""

from __future__ import annotations

import argparse
import csv
import datetime as dt
import json
import os
import re
import sys
import urllib.request
from dataclasses import dataclass
from pathlib import Path
from xml.sax.saxutils import escape

API_ROOT = "https://api.github.com"
CSV_NAME = "downloads.csv"
CSV_HEADER = ["date", "installs", "updates"]

CHECKSUMS_ASSET = "SHA256SUMS.txt"
OTA_SUFFIXES = ("-android.apk", "-macos.dmg")  # платформы, которые обновляются из приложения
MANUAL_SUFFIXES = ("-ios-unsigned.ipa",)  # только ручная установка

LANGS = ("ru", "en")
THEMES = ("light", "dark")

# Цвета — из палитры приложения (shared/ui/.../theme/Color.kt): Surface, OnSurface, TextSecondary 55/72,
# Outline variant, Primary (установки) и Secondary (обновления) своей темы.
PALETTE = {
    "light": {
        "bg": "#FFFFFF",
        "border": "#E5E5EA",
        "grid": "#E5E5EA",
        "text": "#0F141D",
        "muted": "#5D646F",
        "installs": "#5A43CC",
        "updates": "#BA0329",
    },
    "dark": {
        "bg": "#1C1C1E",
        "border": "#38383A",
        "grid": "#2C2C2E",
        "text": "#FFFFFF",
        "muted": "#9DA5B1",
        "installs": "#836DF0",
        "updates": "#F75C61",
    },
}
BADGE_COLOR = "8B6FF0"  # как у бейджа релиза в README

TEXTS = {
    "ru": {
        "title": "Установки Aniko",
        "total": "установок",
        "updates_total": "обновлений из приложения",
        "legend_installs": "Установки",
        "legend_updates": "Обновления",
        "updated": "обновлено",
        "badge": "установки",
        "empty": "данных пока нет",
        "months": ["янв", "фев", "мар", "апр", "мая", "июн", "июл", "авг", "сен", "окт", "ноя", "дек"],
    },
    "en": {
        "title": "Aniko installs",
        "total": "installs",
        "updates_total": "in-app updates",
        "legend_installs": "Installs",
        "legend_updates": "Updates",
        "updated": "updated",
        "badge": "installs",
        "empty": "no data yet",
        "months": ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"],
    },
}

FONT = "-apple-system, BlinkMacSystemFont, 'Segoe UI', Helvetica, Arial, sans-serif"


@dataclass(frozen=True)
class Row:
    date: dt.date
    installs: int
    updates: int


# ---------------------------------------------------------------------------------------------- данные


def fetch_releases(repo: str, token: str | None) -> list[dict]:
    """Все релизы репозитория, по 100 на страницу, по ссылкам `Link: rel="next"`."""
    url: str | None = f"{API_ROOT}/repos/{repo}/releases?per_page=100"
    releases: list[dict] = []
    while url:
        request = urllib.request.Request(url)
        request.add_header("Accept", "application/vnd.github+json")
        request.add_header("X-GitHub-Api-Version", "2022-11-28")
        request.add_header("User-Agent", "aniko-download-stats")
        if token:
            request.add_header("Authorization", f"Bearer {token}")
        with urllib.request.urlopen(request, timeout=30) as response:
            page = json.load(response)
            if not isinstance(page, list):
                raise RuntimeError(f"Неожиданный ответ API: {str(page)[:200]}")
            releases.extend(page)
            url = next_link(response.headers.get("Link"))
    return releases


def next_link(header: str | None) -> str | None:
    for part in (header or "").split(","):
        match = re.search(r'<([^>]+)>\s*;\s*rel="next"', part)
        if match:
            return match.group(1)
    return None


def count_release(release: dict) -> tuple[int, int]:
    """(установки, обновления) одного релиза по формуле из docstring модуля."""
    ota = manual = checksums = 0
    for asset in release.get("assets") or []:
        name = asset.get("name", "")
        count = int(asset.get("download_count") or 0)
        if name == CHECKSUMS_ASSET:
            checksums += count
        elif name.endswith(OTA_SUFFIXES):
            ota += count
        elif name.endswith(MANUAL_SUFFIXES):
            manual += count
    updates = min(checksums, ota)
    return ota - updates + manual, updates


def totals(releases: list[dict]) -> tuple[int, int]:
    installs = updates = 0
    for release in releases:
        if release.get("draft"):
            continue
        i, u = count_release(release)
        installs += i
        updates += u
    return installs, updates


def read_csv(path: Path) -> list[Row]:
    if not path.exists():
        return []
    with path.open(newline="", encoding="utf-8") as file:
        return [
            Row(dt.date.fromisoformat(r["date"]), int(r["installs"]), int(r["updates"]))
            for r in csv.DictReader(file)
        ]


def write_csv(path: Path, rows: list[Row]) -> None:
    with path.open("w", newline="", encoding="utf-8") as file:
        writer = csv.writer(file, lineterminator="\n")
        writer.writerow(CSV_HEADER)
        for row in rows:
            writer.writerow([row.date.isoformat(), row.installs, row.updates])


def upsert(rows: list[Row], new: Row) -> list[Row]:
    """Повторный запуск в тот же день перезаписывает строку за этот день.

    Итоги накопительные и не уменьшаются: если счётчик упал (ассет перезалили, релиз удалили), берётся
    значение предыдущего дня — иначе график и бейдж показали бы ложный провал.
    """
    earlier = [r for r in rows if r.date < new.date]
    if earlier:
        prev = earlier[-1]
        new = Row(new.date, max(new.installs, prev.installs), max(new.updates, prev.updates))
    return sorted([r for r in rows if r.date != new.date] + [new], key=lambda r: r.date)


# ---------------------------------------------------------------------------------------------- вид


def fmt_number(value: int, lang: str) -> str:
    grouped = f"{value:,}"
    return grouped.replace(",", " ") if lang == "ru" else grouped


def fmt_date(day: dt.date, lang: str, with_year: bool = False) -> str:
    month = TEXTS[lang]["months"][day.month - 1]
    if lang == "ru":
        text = f"{day.day} {month}"
        return f"{text} {day.year}" if with_year else text
    text = f"{month} {day.day}"
    return f"{text}, {day.year}" if with_year else text


def nice_max(value: int) -> tuple[int, int]:
    """Верх оси Y и шаг сетки: «круглые» значения, 4 деления."""
    if value <= 4:
        return 4, 1
    raw = value / 4
    magnitude = 10 ** (len(str(int(raw))) - 1)
    for factor in (1, 2, 2.5, 5, 10):
        step = factor * magnitude
        if step >= raw and float(step).is_integer():
            return int(step * 4), int(step)
    return int(10 * magnitude * 4), int(10 * magnitude)


def date_ticks(first: dt.date, last: dt.date, count: int = 5) -> list[dt.date]:
    span = (last - first).days
    if span == 0:
        return [first]
    count = min(count, span + 1)
    return sorted({first + dt.timedelta(days=round(span * i / (count - 1))) for i in range(count)})


def render_svg(rows: list[Row], lang: str, theme: str, updated: dt.date) -> str:
    t, c = TEXTS[lang], PALETTE[theme]
    width, height = 800, 340
    left, right, top, bottom = 72, 24, 112, 52
    plot_w, plot_h = width - left - right, height - top - bottom

    last = rows[-1] if rows else Row(updated, 0, 0)
    out: list[str] = [
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{height}" '
        f'viewBox="0 0 {width} {height}" role="img" aria-labelledby="title">',
        f"<title id=\"title\">{escape(t['title'])}: {fmt_number(last.installs, lang)} {escape(t['total'])}, "
        f"{fmt_number(last.updates, lang)} {escape(t['updates_total'])}</title>",
        f'<rect x="0.5" y="0.5" width="{width - 1}" height="{height - 1}" rx="12" '
        f'fill="{c["bg"]}" stroke="{c["border"]}"/>',
        f'<g font-family="{FONT}">',
        # Шапка: итоговое число, подпись, обновления.
        f'<text x="24" y="58" font-size="40" font-weight="700" fill="{c["text"]}">'
        f"{fmt_number(last.installs, lang)}</text>",
        f'<text x="24" y="84" font-size="15" fill="{c["muted"]}">{escape(t["total"])} · '
        f"{fmt_number(last.updates, lang)} {escape(t['updates_total'])}</text>",
    ]
    # Легенда справа сверху.
    lx = width - right - 250
    out += [
        f'<line x1="{lx}" y1="36" x2="{lx + 24}" y2="36" stroke="{c["installs"]}" stroke-width="3" '
        f'stroke-linecap="round"/>',
        f'<text x="{lx + 32}" y="41" font-size="14" fill="{c["text"]}">{escape(t["legend_installs"])}</text>',
        f'<line x1="{lx + 130}" y1="36" x2="{lx + 154}" y2="36" stroke="{c["updates"]}" stroke-width="2.5" '
        f'stroke-dasharray="6 5" stroke-linecap="round"/>',
        f'<text x="{lx + 162}" y="41" font-size="14" fill="{c["text"]}">{escape(t["legend_updates"])}</text>',
        f'<text x="{width - right}" y="84" font-size="12" text-anchor="end" fill="{c["muted"]}">'
        f"{escape(t['updated'])} {fmt_date(updated, lang, with_year=True)}</text>",
    ]

    y_max, y_step = nice_max(max([max(r.installs, r.updates) for r in rows] + [0]))

    def y_of(value: int) -> float:
        return top + plot_h - plot_h * value / y_max

    # Сетка и подписи оси Y.
    for value in range(0, y_max + 1, y_step):
        y = y_of(value)
        out.append(
            f'<line x1="{left}" y1="{y:.1f}" x2="{width - right}" y2="{y:.1f}" stroke="{c["grid"]}" '
            f'stroke-width="1"/>'
        )
        out.append(
            f'<text x="{left - 10}" y="{y + 4:.1f}" font-size="12" text-anchor="end" fill="{c["muted"]}">'
            f"{fmt_number(value, lang)}</text>"
        )

    if not rows:
        out.append(
            f'<text x="{left + plot_w / 2}" y="{top + plot_h / 2}" font-size="14" text-anchor="middle" '
            f'fill="{c["muted"]}">{escape(t["empty"])}</text>'
        )
    else:
        first_day, last_day = rows[0].date, rows[-1].date
        span = max((last_day - first_day).days, 1)

        def x_of(day: dt.date) -> float:
            if first_day == last_day:
                return left + plot_w / 2
            return left + plot_w * (day - first_day).days / span

        for tick in date_ticks(first_day, last_day):
            x = x_of(tick)
            anchor = "middle"
            if len(rows) > 1 and tick == first_day:
                anchor = "start"
            elif len(rows) > 1 and tick == last_day:
                anchor = "end"
            out.append(
                f'<text x="{x:.1f}" y="{height - bottom + 22}" font-size="12" text-anchor="{anchor}" '
                f'fill="{c["muted"]}">{fmt_date(tick, lang)}</text>'
            )

        installs = [(x_of(r.date), y_of(r.installs)) for r in rows]
        updates = [(x_of(r.date), y_of(r.updates)) for r in rows]
        base = y_of(0)
        if len(rows) == 1:
            (ix, iy), (_, uy) = installs[0], updates[0]
            out.append(f'<circle cx="{ix:.1f}" cy="{uy:.1f}" r="4" fill="{c["updates"]}"/>')
            out.append(f'<circle cx="{ix:.1f}" cy="{iy:.1f}" r="5" fill="{c["installs"]}"/>')
        else:
            line = " ".join(f"{x:.1f},{y:.1f}" for x, y in installs)
            area = f"{installs[0][0]:.1f},{base:.1f} {line} {installs[-1][0]:.1f},{base:.1f}"
            out += [
                "<defs><linearGradient id=\"fill\" x1=\"0\" y1=\"0\" x2=\"0\" y2=\"1\">"
                f'<stop offset="0" stop-color="{c["installs"]}" stop-opacity="0.32"/>'
                f'<stop offset="1" stop-color="{c["installs"]}" stop-opacity="0.02"/>'
                "</linearGradient></defs>",
                f'<polygon points="{area}" fill="url(#fill)"/>',
                f'<polyline points="{" ".join(f"{x:.1f},{y:.1f}" for x, y in updates)}" fill="none" '
                f'stroke="{c["updates"]}" stroke-width="2.5" stroke-dasharray="6 5" stroke-linejoin="round" '
                f'stroke-linecap="round"/>',
                f'<polyline points="{line}" fill="none" stroke="{c["installs"]}" stroke-width="3" '
                f'stroke-linejoin="round" stroke-linecap="round"/>',
                f'<circle cx="{installs[-1][0]:.1f}" cy="{installs[-1][1]:.1f}" r="4.5" fill="{c["installs"]}" '
                f'stroke="{c["bg"]}" stroke-width="2"/>',
            ]

    out += ["</g>", "</svg>", ""]
    return "\n".join(out)


def badge_json(rows: list[Row], lang: str) -> str:
    installs = rows[-1].installs if rows else 0
    badge = {
        "schemaVersion": 1,
        "label": TEXTS[lang]["badge"],
        "message": fmt_number(installs, lang),
        "color": BADGE_COLOR,
    }
    return json.dumps(badge, ensure_ascii=False) + "\n"


def render_all(out_dir: Path, rows: list[Row], updated: dt.date) -> None:
    for lang in LANGS:
        for theme in THEMES:
            (out_dir / f"downloads-{lang}-{theme}.svg").write_text(
                render_svg(rows, lang, theme, updated), encoding="utf-8"
            )
        (out_dir / f"badge-{lang}.json").write_text(badge_json(rows, lang), encoding="utf-8")


# ---------------------------------------------------------------------------------------------- main


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--repo", default=os.environ.get("GITHUB_REPOSITORY", "ArkHak/Aniko-app"))
    parser.add_argument("--out-dir", type=Path, required=True)
    parser.add_argument("--date", type=dt.date.fromisoformat, help="дата строки (по умолчанию — сегодня, UTC)")
    parser.add_argument("--releases-json", type=Path, help="список релизов из файла вместо API")
    parser.add_argument("--render-only", action="store_true", help="не трогать CSV, только перерисовать")
    args = parser.parse_args(argv)

    out_dir: Path = args.out_dir
    out_dir.mkdir(parents=True, exist_ok=True)
    csv_path = out_dir / CSV_NAME
    rows = read_csv(csv_path)
    today = args.date or dt.datetime.now(dt.timezone.utc).date()

    if not args.render_only:
        if args.releases_json:
            releases = json.loads(args.releases_json.read_text(encoding="utf-8"))
        else:
            releases = fetch_releases(args.repo, os.environ.get("GITHUB_TOKEN"))
        installs, updates = totals(releases)
        rows = upsert(rows, Row(today, installs, updates))
        write_csv(csv_path, rows)
        published = sum(1 for r in releases if not r.get("draft"))
        print(f"{today}: installs={installs} updates={updates} (releases: {published} published)")

    render_all(out_dir, rows, rows[-1].date if rows else today)
    return 0


if __name__ == "__main__":
    sys.exit(main())
