#!/usr/bin/env python3
"""
Generate a dumpster-themed 1080x2340 bootanimation.zip for Dumpuseros (begonia).

Features a Nothing-inspired dot-matrix backdrop, an animated hinged dumpster
whose lid pops open with rising ember/code sparks, and crisp monochrome + red
accent typography, packed uncompressed (-0) as required by Android's bootanimation.
"""

import argparse
import math
import os
import pathlib
import random
import shutil
import subprocess
from PIL import Image, ImageDraw, ImageFont


W, H = 1080, 2340

FONT_CANDIDATES_BOLD = [
    "/usr/share/fonts/TTF/DejaVuSans-Bold.ttf",
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
    "/usr/share/fonts/Adwaita/AdwaitaMono-Bold.ttf",
]
FONT_CANDIDATES_MONO = [
    "/usr/share/fonts/TTF/DejaVuSansMono-Bold.ttf",
    "/usr/share/fonts/Adwaita/AdwaitaMono-Bold.ttf",
    "/usr/share/fonts/TTF/DejaVuSans-Bold.ttf",
]


def load_font(candidates, size):
    for path in candidates:
        if os.path.exists(path):
            return ImageFont.truetype(path, size)
    return ImageFont.load_default()


def rotate_pt(px, py, ox, oy, angle_rad):
    dx, dy = px - ox, py - oy
    ca, sa = math.cos(angle_rad), math.sin(angle_rad)
    return (ox + dx * ca - dy * sa, oy + dx * sa + dy * ca)


def draw_frame(
    out_path: pathlib.Path,
    font_title,
    font_sub,
    alpha: float,
    lid_open: float,
    pulse: float,
    phase: float,
    sparks: list,
    version_label: str,
):
    img = Image.new("RGB", (W, H), (0, 0, 0))
    draw = ImageDraw.Draw(img)
    cx, cy = W // 2, H // 2 - 90

    # 1. Subtle Nothing-style dot-matrix halo behind the dumpster
    dot_max = int(42 * alpha)
    for dx in range(-320, 321, 36):
        for dy in range(-320, 321, 36):
            dist = math.hypot(dx, dy)
            if 130 < dist < 310:
                fade = 1.0 - (dist - 130) / 180.0
                c = int(dot_max * fade * (0.75 + 0.25 * pulse))
                if c > 4:
                    draw.ellipse((cx + dx - 3, cy + dy - 3, cx + dx + 3, cy + dy + 3), fill=(c, c, c))

    # 2. Rising sparks / embers emerging from the open dumpster
    for sx_off, speed, radius, phase_off, is_red in sparks:
        t = (phase + phase_off) % 1.0
        rise = t * 230.0 * lid_open
        if lid_open > 0.15 and rise > 8:
            fade = (1.0 - t) * alpha * lid_open
            sx = cx + sx_off + math.sin(t * 7.0 + phase_off * 10.0) * 14.0
            sy = (cy - 70) - rise
            if is_red:
                col = (int(235 * fade), int(35 * fade), int(45 * fade))
            else:
                col = (int(74 * fade), int(222 * fade), int(128 * fade))
            draw.ellipse((sx - radius, sy - radius, sx + radius, sy + radius), fill=col)

    # 3. Dumpster body (sleek industrial trapezoid)
    top_w, bot_w, body_h = 270, 224, 210
    top_y = cy - 45
    bot_y = top_y + body_h
    body_pts = [
        (cx - top_w // 2, top_y),
        (cx + top_w // 2, top_y),
        (cx + bot_w // 2, bot_y),
        (cx - bot_w // 2, bot_y),
    ]
    fill_col = (int(22 * alpha), int(34 * alpha), int(28 * alpha))
    edge_g = int((185 + 50 * pulse) * alpha)
    edge_col = (int(48 * alpha), edge_g, int(105 * alpha))
    draw.polygon(body_pts, fill=fill_col, outline=edge_col, width=5)

    # Upper rim lip & side fork-lift pockets
    draw.rounded_rectangle(
        (cx - top_w // 2 - 12, top_y - 8, cx + top_w // 2 + 12, top_y + 16),
        radius=6,
        fill=(int(30 * alpha), int(48 * alpha), int(38 * alpha)),
        outline=edge_col,
        width=3,
    )
    for side in (-1, 1):
        px0 = cx + side * (top_w // 2 - 8)
        px1 = px0 + side * 26
        x0, x1 = min(px0, px1), max(px0, px1)
        draw.rectangle((x0, top_y + 36, x1, top_y + 76), fill=fill_col, outline=edge_col, width=3)

    # Vertical dumpster ribs
    rib_col = (int(36 * alpha), int(115 * alpha), int(72 * alpha))
    for rx in (-68, 0, 68):
        draw.line((cx + rx, top_y + 30, cx + int(rx * 0.85), bot_y - 22), fill=rib_col, width=4)

    # Recycling-style / "D" badge centered on the dumpster front
    badge_c = (int(240 * alpha), int(240 * alpha), int(240 * alpha))
    draw.text((cx, top_y + body_h // 2 + 6), "D", fill=badge_c, font=font_title, anchor="mm")

    # Caster wheels
    wheel_col = (int(120 * alpha), int(125 * alpha), int(130 * alpha))
    for wx in (-bot_w // 2 + 34, bot_w // 2 - 34):
        draw.ellipse((cx + wx - 16, bot_y - 2, cx + wx + 16, bot_y + 30), fill=(int(24 * alpha),) * 3, outline=wheel_col, width=4)

    # 4. Hinged dumpster lid (hinged at left-top edge)
    hinge_x, hinge_y = cx - top_w // 2 - 10, top_y - 10
    lid_angle = -0.62 * lid_open  # radians counter-clockwise (flips open!)
    lid_raw = [
        (hinge_x, hinge_y - 24),
        (cx + top_w // 2 + 10, hinge_y - 24),
        (cx + top_w // 2 + 10, hinge_y),
        (hinge_x, hinge_y),
    ]
    lid_pts = [rotate_pt(x, y, hinge_x, hinge_y, lid_angle) for (x, y) in lid_raw]
    lid_fill = (int(32 * alpha), int(50 * alpha), int(40 * alpha))
    draw.polygon(lid_pts, fill=lid_fill, outline=edge_col, width=4)

    # Red Nothing-style status dot on the lid latch
    dot_x, dot_y = rotate_pt(cx + top_w // 2 - 16, hinge_y - 12, hinge_x, hinge_y, lid_angle)
    red_c = int((215 + 35 * pulse) * alpha)
    draw.ellipse((dot_x - 6, dot_y - 6, dot_x + 6, dot_y + 6), fill=(red_c, int(25 * alpha), int(32 * alpha)))

    # 5. Typography
    ty = bot_y + 120
    title_c = int(245 * alpha)
    draw.text((cx, ty), "DUMPUSEROS", fill=(title_c, title_c, title_c), font=font_title, anchor="mm")

    sub_c = int((145 + 45 * pulse) * alpha)
    draw.text((cx, ty + 76), f"{version_label} // FORGED FOR BEGONIA", fill=(sub_c, sub_c, sub_c), font=font_sub, anchor="mm")

    img.save(out_path, "PNG", optimize=True)


def main():
    parser = argparse.ArgumentParser(description="Build uncompressed Dumpuseros dumpster bootanimation.zip")
    parser.add_argument("--work-dir", default="/home/harshit/rom_repack/bootanim_src")
    parser.add_argument("--output", default="/home/harshit/rom_repack/bootanimation.zip")
    parser.add_argument("--version", default="V1.1")
    args = parser.parse_args()

    work = pathlib.Path(args.work_dir).resolve()
    if work.exists():
        shutil.rmtree(work)
    part0 = work / "part0"
    part1 = work / "part1"
    part0.mkdir(parents=True)
    part1.mkdir(parents=True)

    font_title = load_font(FONT_CANDIDATES_BOLD, 74)
    font_sub = load_font(FONT_CANDIDATES_MONO, 24)

    rng = random.Random(3432)
    sparks = [
        (rng.randint(-95, 95), rng.uniform(0.7, 1.35), rng.randint(4, 8), rng.random(), i % 3 == 0)
        for i in range(18)
    ]

    print("Rendering part0 (30 frames)...")
    for i in range(30):
        t = i / 29.0
        ease = 1.0 - (1.0 - t) ** 3
        lid = max(0.0, min(1.0, (t - 0.18) / 0.65))
        lid_eased = 1.0 - (1.0 - lid) ** 2
        draw_frame(part0 / f"{i:04d}.png", font_title, font_sub, ease, lid_eased, 0.5, t * 0.5, sparks, args.version)

    print("Rendering part1 (36 loop frames)...")
    for i in range(36):
        t = i / 36.0
        pulse = 0.5 + 0.5 * math.sin(2.0 * math.pi * t)
        lid_bounce = 0.96 + 0.06 * math.sin(2.0 * math.pi * t)
        draw_frame(part1 / f"{i:04d}.png", font_title, font_sub, 1.0, lid_bounce, pulse, 0.5 + t, sparks, args.version)

    (work / "desc.txt").write_text(f"{W} {H} 30\nc 1 0 part0\nc 0 0 part1\n")

    out_zip = pathlib.Path(args.output).resolve()
    out_zip.parent.mkdir(parents=True, exist_ok=True)
    out_zip.unlink(missing_ok=True)
    # Android bootanimation requires uncompressed (-0) ZIP entries
    subprocess.check_call(["zip", "-0", "-r", "-q", str(out_zip), "desc.txt", "part0", "part1"], cwd=work)
    print(f"Created {out_zip} ({out_zip.stat().st_size / (1024 * 1024):.2f} MiB)")


if __name__ == "__main__":
    main()
