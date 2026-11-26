"""
Slices the Sky Meadow design sheets (assets/themes/sky_meadow_chibi/*.jpg) into transparent
WebP drawables for the app, and builds the adaptive launcher icon layers.

Pure Pillow (no numpy). Run from the repo root:
    python tools/slice_theme_assets.py

Background removal: flood fill from each cell's border over "cream paper" pixels
(same tint as the sheet background, not brighter than it, not much darker). The white
sticker borders are brighter than the paper and the dark outlines are much darker, so
the fill stops at the artwork edge. The alpha edge is then softened by ~1px.
"""
from collections import deque
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "assets" / "themes" / "sky_meadow_chibi"
RES = ROOT / "app" / "src" / "main" / "res"
RES_DEBUG = ROOT / "app" / "src" / "debug" / "res"
OUT_NODPI = RES / "drawable-nodpi"

CORE_ICONS = [
    "icon_sky_phone", "icon_sky_messages", "icon_sky_camera", "icon_sky_gallery",
    "icon_sky_notes", "icon_sky_calendar", "icon_sky_clock", "icon_sky_files",
    "icon_sky_calculator", "icon_sky_settings", "icon_sky_music", "icon_sky_browser",
]
SOCIAL_ICONS = [
    "icon_sky_facebook", "icon_sky_instagram", "icon_sky_youtube", "icon_sky_tiktok",
    "icon_sky_maps", "icon_sky_mail", "icon_sky_paint", "icon_sky_weather",
    "icon_sky_wifi", "icon_sky_bluetooth", "icon_sky_brightness", "icon_sky_night",
]
STICKERS = [
    "chibi_bear_star", "chibi_cat_cloud", "chibi_bunny_daisy",
    "chibi_cloud_hug", "chibi_duckling_meadow", "chibi_planet",
]


def is_paper(p, bg):
    r, g, b = p[:3]
    br, bgc, bb = bg
    # Not brighter than paper (white sticker borders are brighter).
    if max(r - br, g - bgc, b - bb) > 5:
        return False
    m, bm = (r + g + b) / 3.0, (br + bgc + bb) / 3.0
    # Not much darker (dark outlines / colored art).
    if m < bm - 50:
        return False
    # Same tint as the paper (soft drop shadows keep the paper's warm tint).
    for c, bc in ((r, br), (g, bgc), (b, bb)):
        if abs((c - m) - (bc - bm)) > 14:
            return False
    return True


def paper_mask(img):
    """Flood-fills the paper background from the sheet border; returns (rgb, is_bg, w, h)."""
    rgb = img.convert("RGB")
    w, h = rgb.size
    px = rgb.load()
    corners = [px[3, 3], px[w - 4, 3], px[3, h - 4], px[w - 4, h - 4]]
    bg = tuple(sorted(c[i] for c in corners)[1] for i in range(3))
    is_bg = bytearray(w * h)
    q = deque()
    for x in range(w):
        q.append((x, 0)); q.append((x, h - 1))
    for y in range(h):
        q.append((0, y)); q.append((w - 1, y))
    while q:
        x, y = q.popleft()
        i = y * w + x
        if is_bg[i] or not is_paper(px[x, y], bg):
            continue
        is_bg[i] = 1
        if x > 0: q.append((x - 1, y))
        if x < w - 1: q.append((x + 1, y))
        if y > 0: q.append((x, y - 1))
        if y < h - 1: q.append((x, y + 1))
    return rgb, is_bg, w, h


def cut_sheet(img, cols, rows):
    """
    Cuts every artwork of a cols x rows sheet. Artwork may overflow its nominal grid cell
    (bunny ears, wings), so pieces are found as connected components over the WHOLE sheet
    and assigned to the cell containing their centroid.
    """
    rgb, is_bg, w, h = paper_mask(img)
    label = [0] * (w * h)
    groups = {}  # cell index -> list of component labels
    cur = 0
    for start in range(w * h):
        if is_bg[start] or label[start]:
            continue
        cur += 1
        size = sx = sy = 0
        q = deque([start])
        label[start] = cur
        while q:
            i = q.popleft()
            x, y = i % w, i // w
            size += 1; sx += x; sy += y
            for j in (i - 1 if x > 0 else -1, i + 1 if x < w - 1 else -1,
                      i - w if y > 0 else -1, i + w if y < h - 1 else -1):
                if j >= 0 and not is_bg[j] and not label[j]:
                    label[j] = cur
                    q.append(j)
        if size < 12:  # paper speckle
            continue
        cx, cy = sx / size, sy / size
        cell = min(int(cy / (h / rows)), rows - 1) * cols + min(int(cx / (w / cols)), cols - 1)
        groups.setdefault(cell, []).append((cur, size))

    results = []
    for cell in range(cols * rows):
        comps = groups.get(cell, [])
        biggest = max((sz for _, sz in comps), default=0)
        # Paper-texture specks are tiny relative to the artwork; real details (sparkles,
        # music notes, hearts) are a few hundred pixels.
        wanted = {lb for lb, sz in comps if sz >= biggest * 0.004}
        mask = Image.new("L", (w, h), 0)
        mp = mask.load()
        for i, lb in enumerate(label):
            if lb in wanted:
                mp[i % w, i // w] = 255
        # Morphological opening removes ragged paper-texture fuzz clinging to white borders.
        mask = mask.filter(ImageFilter.MinFilter(5)).filter(ImageFilter.MaxFilter(5))
        mask = mask.filter(ImageFilter.MedianFilter(3))
        bbox = mask.getbbox()
        mask = mask.crop(bbox)
        piece = rgb.crop(bbox).convert("RGBA")
        soft = mask.filter(ImageFilter.GaussianBlur(0.8))
        alpha = Image.new("L", mask.size, 0)
        alpha.paste(soft, mask=mask)
        piece.putalpha(alpha)
        results.append(piece)
    return results


def fit_square(im, side, pad_ratio=0.03):
    w, h = im.size
    inner = int(side * (1 - 2 * pad_ratio))
    scale = inner / max(w, h)
    im = im.resize((max(1, round(w * scale)), max(1, round(h * scale))), Image.LANCZOS)
    out = Image.new("RGBA", (side, side), (0, 0, 0, 0))
    out.paste(im, ((side - im.width) // 2, (side - im.height) // 2), im)
    return out


def fit_max(im, max_side):
    w, h = im.size
    scale = min(1.0, max_side / max(w, h))
    return im.resize((max(1, round(w * scale)), max(1, round(h * scale))), Image.LANCZOS)


def save_webp(im, path, quality=88):
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path, "WEBP", quality=quality, method=6)
    return path.stat().st_size


def build_launcher():
    art = Image.open(SRC / "padcraft_app_icon.jpg").convert("RGB")
    # Inner part of the painted rounded square (outside it is the cream paper + sun overhang).
    inner = art.crop((190, 175, 840, 825))
    fg = Image.new("RGBA", (432, 432), (0, 0, 0, 0))
    # 300 px > 288 px visible zone of an adaptive icon: the launcher mask always cuts
    # inside the artwork, so no edge of the crop is ever visible.
    fg_art = inner.resize((300, 300), Image.LANCZOS).convert("RGBA")
    fg.paste(fg_art, (66, 66))

    # Background: sky-to-meadow gradient sampled from the art (only visible on odd masks).
    top = inner.getpixel((inner.width // 2, 8))
    bottom = inner.getpixel((inner.width // 2, inner.height - 8))
    bg = Image.new("RGB", (432, 432))
    d = ImageDraw.Draw(bg)
    for y in range(432):
        t = y / 431
        d.line([(0, y), (431, y)], fill=tuple(round(top[i] * (1 - t) + bottom[i] * t) for i in range(3)))

    sizes = {}
    sizes["ic_launcher_foreground"] = save_webp(fg, OUT_NODPI / "ic_launcher_foreground.webp", 90)
    sizes["ic_launcher_background"] = save_webp(bg.convert("RGBA"), OUT_NODPI / "ic_launcher_background.webp", 85)

    # Debug build: same art with a "DEBUG" ribbon so both installs are easy to tell apart.
    dbg = fg.copy()
    d = ImageDraw.Draw(dbg)
    d.rectangle([66, 300, 366, 350], fill=(233, 84, 84, 235))
    try:
        font = ImageFont.load_default(size=34)
    except TypeError:
        font = ImageFont.load_default()
    tw = d.textlength("DEBUG", font=font)
    d.text(((432 - tw) / 2, 306), "DEBUG", fill=(255, 255, 255, 255), font=font)
    sizes["ic_launcher_foreground (debug)"] = save_webp(
        dbg, RES_DEBUG / "drawable-nodpi" / "ic_launcher_foreground.webp", 90)
    return sizes


WALLPAPERS = {
    "wallpaper_landscape.jpg": "wallpaper_sky_meadow_land",
    "wallpaper_portrait.jpg": "wallpaper_sky_meadow_port",
}


def build_wallpapers():
    """Designed home-screen wallpapers: re-encoded as WebP at their native size (no upscaling)."""
    sizes = {}
    for src, name in WALLPAPERS.items():
        im = Image.open(SRC / src).convert("RGB")
        sizes[name] = save_webp(im, OUT_NODPI / f"{name}.webp", 82)
    return sizes


def main():
    report = {}
    for sheet, names in (("app_icons_core_sheet.jpg", CORE_ICONS),
                         ("app_icons_social_control_sheet.jpg", SOCIAL_ICONS)):
        pieces = cut_sheet(Image.open(SRC / sheet), 4, 3)
        for name, piece in zip(names, pieces):
            report[name] = save_webp(fit_square(piece, 256), OUT_NODPI / f"{name}.webp")

    pieces = cut_sheet(Image.open(SRC / "stickers_sheet.jpg"), 3, 2)
    for name, piece in zip(STICKERS, pieces):
        report[name] = save_webp(fit_max(piece, 512), OUT_NODPI / f"{name}.webp")

    report.update(build_launcher())
    report.update(build_wallpapers())
    total = 0
    for k, v in report.items():
        total += v
        print(f"{k:34s} {v / 1024:7.1f} KB")
    print(f"{'TOTAL':34s} {total / 1024:7.1f} KB")


if __name__ == "__main__":
    main()
