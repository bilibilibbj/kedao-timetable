"""Generate the bundled sample timetable image used to demo on-device OCR."""
from __future__ import annotations

from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "app" / "src" / "main" / "assets" / "sample_timetable.png"

FONT_REGULAR = r"C:\Windows\Fonts\msyh.ttc"
FONT_BOLD = r"C:\Windows\Fonts\msyhbd.ttc"

W, H = 1080, 1480
SCALE = 2  # render at 2x, then downsample for clean anti-aliasing

WEEKDAYS = ["周一", "周二", "周三", "周四", "周五", "周六", "周日"]
PERIODS = [
    ("第1-2节", "08:00-09:40"),
    ("第3-4节", "10:00-11:40"),
    ("第5-6节", "14:30-16:10"),
    ("第7-8节", "16:25-18:05"),
    ("第9-10节", "19:30-21:05"),
    ("第11节", "21:10-21:55"),
]
PALETTE = [
    ("#DCE8FF", "#2F5B9E", "#9BB8F2"),
    ("#D6F5E5", "#1F6350", "#86D6B5"),
    ("#FFE8C2", "#765112", "#F1C778"),
    ("#FFDDE5", "#7C3044", "#F4A7B7"),
    ("#EADFFF", "#4E337D", "#C3A9F1"),
    ("#D2F0F6", "#1F5F6D", "#93D5E2"),
    ("#FFE1D2", "#74402D", "#F4B49A"),
    ("#E6F2C4", "#465D1C", "#C0D78B"),
]

# (day index 0-6, big period index 0-5, title, weeks, room, teacher, palette index)
COURSES = [
    (0, 0, "高等数学", "1-16周", "教A-101", "张老师", 0),
    (0, 2, "数学分析", "1-16周", "教A-203", "李老师", 0),
    (1, 1, "大学英语", "1-16周", "文B-305", "王老师", 2),
    (1, 4, "程序设计", "1-12周", "实C-402", "陈老师", 4),
    (2, 0, "高等数学", "1-16周", "教A-101", "张老师", 0),
    (2, 1, "近现代史", "1-16周", "教B-102", "刘老师", 3),
    (2, 5, "大学体育", "1-16周", "田径场", "赵老师", 1),
    (3, 1, "大学英语", "1-16周", "文B-305", "王老师", 2),
    (3, 3, "概率统计", "2-16周", "教A-305", "周老师", 5),
    (3, 4, "程序设计", "2-16周", "实C-402", "陈老师", 4),
    (4, 0, "数学分析", "1-16周", "教A-203", "李老师", 0),
    (4, 2, "思政原理", "1-16周", "教B-201", "孙老师", 6),
    (4, 4, "心理健康", "3-12周", "教C-105", "何老师", 7),
    (5, 2, "创新实践", "5-8周", "创客空间", "吴老师", 5),
]


def font(path: str, size: int) -> ImageFont.FreeTypeFont:
    return ImageFont.truetype(path, size * SCALE)


def sc(*values: int) -> tuple[int, ...]:
    return tuple(v * SCALE for v in values)


def draw_center(draw: ImageDraw.ImageDraw, box: tuple[int, int, int, int], text: str, fnt, fill: str) -> None:
    left, top, right, bottom = box
    bbox = draw.textbbox((0, 0), text, font=fnt)
    tw, th = bbox[2] - bbox[0], bbox[3] - bbox[1]
    draw.text(
        ((left + right) // 2 - tw // 2 - bbox[0], (top + bottom) // 2 - th // 2 - bbox[1]),
        text,
        font=fnt,
        fill=fill,
    )


def wrap_two_lines(draw: ImageDraw.ImageDraw, text: str, fnt, max_width: int) -> list[str]:
    if draw.textlength(text, font=fnt) <= max_width * SCALE:
        return [text]
    if len(text) <= 4:
        return [text]
    best = None
    for split in range(1, len(text)):
        first, second = text[:split], text[split:]
        width = max(draw.textlength(first, font=fnt), draw.textlength(second, font=fnt))
        if width <= max_width * SCALE:
            if best is None or abs(len(first) - len(second)) < abs(len(best[0]) - len(best[1])):
                best = (first, second)
    return list(best) if best else [text]


def main() -> None:
    OUT.parent.mkdir(parents=True, exist_ok=True)
    image = Image.new("RGB", (W * SCALE, H * SCALE), "#F5FAF6")
    d = ImageDraw.Draw(image)

    title_font = font(FONT_BOLD, 40)
    subtitle_font = font(FONT_REGULAR, 23)
    small_font = font(FONT_REGULAR, 20)
    header_font = font(FONT_BOLD, 23)
    period_font = font(FONT_BOLD, 22)
    time_font = font(FONT_REGULAR, 18)
    course_font = font(FONT_BOLD, 22)
    detail_font = font(FONT_REGULAR, 18)

    # Header block
    d.rectangle(sc(0, 0, W, 28), fill="#0B5D57")
    draw_center(d, sc(0, 50, W, 118), "2026—2027 学年第一学期 · 学生课表", title_font, "#17312C")
    draw_center(d, sc(0, 124, W, 162), "数学与统计学院 · 2024 级 · 示例课表（仅供课岛识别体验）", subtitle_font, "#5C6F69")

    table_left, table_right = 30, W - 30
    table_top = 196
    header_h = 76
    row_h = 190
    time_left = table_left
    time_right = table_left + 130
    day_left = time_right
    day_w = (table_right - day_left) / 7.0
    table_bottom = table_top + header_h + row_h * 6

    # Table background
    d.rounded_rectangle(sc(table_left - 2, table_top - 2, table_right + 2, table_bottom + 2), radius=18 * SCALE, fill="#FFFFFF", outline="#D4E1DA", width=2 * SCALE)
    d.rounded_rectangle(sc(table_left, table_top, table_right, table_top + header_h), radius=14 * SCALE, fill="#E7F4EE")
    d.rectangle(sc(table_left, table_top + header_h - 20, table_left + 16, table_top + header_h), fill="#E7F4EE")

    # Header labels
    draw_center(d, sc(time_left, table_top, time_right, table_top + header_h), "节次 / 时间", header_font, "#26443E")
    for i, weekday in enumerate(WEEKDAYS):
        x0 = int(day_left + i * day_w)
        x1 = int(day_left + (i + 1) * day_w)
        draw_center(d, sc(x0, table_top, x1, table_top + header_h), weekday, header_font, "#26443E")

    # Body grid
    for row in range(6):
        top = table_top + header_h + row * row_h
        if row % 2 == 1:
            d.rectangle(sc(time_left, top, table_right, top + row_h), fill="#FAFCFA")
        if row > 0:
            d.line(sc(time_left, top, table_right, top), fill="#DDE8E1", width=2 * SCALE)
        label, time_label = PERIODS[row]
        draw_center(d, sc(time_left, top + 28, time_right, top + 78), label, period_font, "#22423B")
        draw_center(d, sc(time_left, top + 80, time_right, top + 114), time_label, time_font, "#71827D")

    # Vertical lines
    d.line(sc(time_right, table_top, time_right, table_bottom), fill="#DDE8E1", width=2 * SCALE)
    for i in range(1, 7):
        x = int(day_left + i * day_w)
        d.line(sc(x, table_top, x, table_bottom), fill="#DDE8E1", width=2 * SCALE)
    d.line(sc(table_left, table_top, table_right, table_top), fill="#DDE8E1", width=2 * SCALE)
    d.line(sc(table_left, table_top + header_h, table_right, table_top + header_h), fill="#DDE8E1", width=2 * SCALE)

    # Courses
    for day, period, title, weeks, room, teacher, palette_idx in COURSES:
        bg, ink, accent = PALETTE[palette_idx]
        x0 = int(day_left + day * day_w) + 6
        x1 = int(day_left + (day + 1) * day_w) - 6
        y0 = table_top + header_h + period * row_h + 10
        y1 = table_top + header_h + (period + 1) * row_h - 10
        d.rounded_rectangle(sc(x0, y0, x1, y1), radius=16 * SCALE, fill=bg, outline=accent, width=2 * SCALE)

        inner_width = x1 - x0 - 12
        title_lines = wrap_two_lines(d, title, course_font, inner_width)
        text_top = y0 + 24 if len(title_lines) == 1 else y0 + 16
        line_h = 32
        for idx, line in enumerate(title_lines):
            draw_center(d, sc(x0 + 8, text_top + idx * line_h, x1 - 8, text_top + idx * line_h + 34), line, course_font, ink)
        detail_top = text_top + len(title_lines) * line_h + 4
        for idx, text in enumerate((weeks, room, teacher)):
            draw_center(d, sc(x0 + 8, detail_top + idx * 29, x1 - 8, detail_top + idx * 29 + 31), text, detail_font, ink)

    # Footer-ish note inside the free margin, left aligned so it never looks like a course cell.
    d.text(sc(44, 1438), "课岛 · 示例课表", font=font(FONT_REGULAR, 17), fill="#8A9A95")

    image = image.resize((W, H), Image.Resampling.LANCZOS)
    image.save(OUT, "PNG", optimize=True)
    print("wrote", OUT, OUT.stat().st_size, "bytes")


if __name__ == "__main__":
    main()

