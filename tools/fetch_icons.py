"""Fetch the Material Symbols used by Kedao (课岛) and convert them to Android vectors.

Material Symbols are licensed under Apache-2.0.
Source: https://github.com/google/material-design-icons
"""
from __future__ import annotations

import concurrent.futures
import re
import sys
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DRAWABLE = ROOT / "app" / "src" / "main" / "res" / "drawable"
BASE = (
    "https://cdn.jsdelivr.net/gh/google/material-design-icons@master/"
    "symbols/web/{name}/materialsymbolsrounded/{file}"
)
STYLES = {
    "outline": "{name}_24px.svg",
    "filled": "{name}_fill1_24px.svg",
}

OUTLINE_ICONS = [
    "calendar_month", "today", "settings", "upload_file", "photo_library",
    "school", "edit", "delete", "add", "close", "arrow_back", "chevron_left",
    "chevron_right", "expand_more", "check", "check_circle", "notifications",
    "notifications_active", "notifications_off", "alarm", "schedule", "location_on",
    "person", "error", "info", "palette", "refresh", "more_vert", "upload",
    "add_photo_alternate", "language", "open_in_new", "cloud_off", "shield",
    "auto_awesome", "timer", "document_scanner", "edit_note", "brightness_auto",
    "storage", "folder_open", "send", "calendar_today", "event_note", "wb_sunny",
    "celebration", "tune", "download", "done_all", "phone_android", "image",
    "light_mode", "dark_mode", "warning", "lock", "delete_sweep", "keyboard",
]
FILLED_ICONS = ["calendar_month", "today", "settings", "check_circle"]


def fetch(url: str) -> bytes:
    req = urllib.request.Request(url, headers={"User-Agent": "kedao-icon-fetcher"})
    with urllib.request.urlopen(req, timeout=45) as response:
        return response.read()


def svg_to_vector(svg: bytes, width: str = "24dp", height: str = "24dp",
                  color: str = "#FF000000", scale: float | None = None,
                  translate: tuple[float, float] = (0.0, 0.0)) -> str:
    root = ET.fromstring(svg)
    view_box = [float(v) for v in root.attrib.get("viewBox", "0 0 24 24").split()]
    _, vb_y, vb_w, vb_h = view_box
    paths: list[str] = []
    for elem in root.iter():
        tag = elem.tag.rsplit("}", 1)[-1]
        if tag != "path":
            continue
        d = elem.attrib.get("d", "").strip()
        fill = elem.attrib.get("fill", "").lower()
        if not d or fill == "none":
            continue
        fill_type = elem.attrib.get("fill-rule", "")
        line = (
            '        <path android:fillColor="%s" android:pathData="%s"%s />'
            % (
                color,
                d.replace('"', "&quot;"),
                ' android:fillType="evenOdd"' if fill_type == "evenOdd" else "",
            )
        )
        paths.append(line)

    if not paths:
        raise ValueError("SVG has no usable paths")

    if scale is not None:
        # Adaptive icon canvas: scale and centre the 960-unit symbol in a 108dp viewport.
        body = [
            '    <group android:translateX="%s" android:translateY="%s" android:scaleX="%s" android:scaleY="%s">'
            % (translate[0], translate[1], scale, scale),
            '        <group android:translateY="%s">' % (-vb_y,),
            *["    " + p for p in paths],
            "        </group>",
            "    </group>",
        ]
        viewport_w, viewport_h = 108.0, 108.0
        width, height = "108dp", "108dp"
    else:
        body = []
        if vb_y:
            body.append('    <group android:translateY="%s">' % (-vb_y,))
            body.extend(["    " + p for p in paths])
            body.append("    </group>")
        else:
            body.extend(paths)
        viewport_w, viewport_h = vb_w, vb_h
    return (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:width="%s"\n    android:height="%s"\n'
        '    android:viewportWidth="%s"\n    android:viewportHeight="%s">\n%s\n</vector>\n'
        % (width, height, viewport_w, viewport_h, "\n".join(body))
    )


def main() -> int:
    DRAWABLE.mkdir(parents=True, exist_ok=True)
    jobs: list[tuple[str, str, Path]] = []
    for style, names in (("outline", OUTLINE_ICONS), ("filled", FILLED_ICONS)):
        for name in names:
            suffix = "" if style == "outline" else "_filled"
            jobs.append((name, style, DRAWABLE / f"ic_{name}{suffix}.xml"))

    failures: list[str] = []

    def run(job):
        name, style, dest = job
        url = BASE.format(name=name, file=STYLES[style].format(name=name))
        try:
            data = fetch(url)
            dest.write_text(svg_to_vector(data), encoding="utf-8")
            return None
        except Exception as exc:  # noqa: BLE001 - report every missing symbol
            return f"{name} ({style}): {exc}"

    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
        for result in pool.map(run, jobs):
            if result:
                failures.append(result)

    # Adaptive launcher foreground, monochrome layer and notification icon.
    try:
        calendar = fetch(BASE.format(name="calendar_month", file=STYLES["filled"].format(name="calendar_month")))
        fg = svg_to_vector(calendar, color="#FFF8F4E8", scale=0.05, translate=(30, 30))
        # Coral "island" dot adds a small piece of the brand to the launcher icon.
        fg = fg.replace(
            "\n</vector>",
            '\n    <path android:fillColor="#FFFF8A65" android:pathData="M 80,30 m -4.5,0 a 4.5,4.5 0 1,0 9,0 a 4.5,4.5 0 1,0 -9,0" />\n</vector>',
        )
        (DRAWABLE / "ic_launcher_foreground.xml").write_text(fg, encoding="utf-8")
        (DRAWABLE / "ic_launcher_monochrome.xml").write_text(
            svg_to_vector(calendar, color="#FFFFFFFF", scale=0.05, translate=(30, 30)),
            encoding="utf-8",
        )
        school = fetch(BASE.format(name="school", file=STYLES["filled"].format(name="school")))
        (DRAWABLE / "ic_notification_class.xml").write_text(
            svg_to_vector(school, color="#FFFFFFFF"), encoding="utf-8"
        )
    except Exception as exc:  # noqa: BLE001
        failures.append(f"derived icons: {exc}")

    try:
        license_text = fetch(
            "https://cdn.jsdelivr.net/gh/google/material-design-icons@master/LICENSE"
        ).decode("utf-8")
        (ROOT / "app" / "src" / "main" / "assets" / "LICENSE_MaterialSymbols.txt").write_text(
            license_text, encoding="utf-8"
        )
    except Exception as exc:  # noqa: BLE001
        failures.append(f"license: {exc}")

    if failures:
        print("Some icons failed:")
        for failure in failures:
            print("  -", failure)
        return 1
    print(f"Generated {len(jobs) + 3} vector drawables.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
