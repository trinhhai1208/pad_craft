"""
Slices the Sky Meadow design sheets (assets/themes/sky_meadow_chibi/*.jpg) and the sticker
sheets of the other built-in themes (strawberry_picnic, starry_dream, sakura_breeze) into
transparent WebP drawables for the app, and builds the adaptive launcher icon layers.

Pure Pillow (no numpy). Run from the repo root:
    python tools/slice_theme_assets.py
    python tools/slice_theme_assets.py --theme-stickers   # only the 3 newer sticker sheets
    python tools/slice_theme_assets.py --single-icons     # only extra 2x2 sheet + icon_zalo.jpg
    python tools/slice_theme_assets.py --theme-wallpapers # only the 3 newer theme wallpapers

Background removal: flood fill from the sheet border over "cream paper" pixels using a
local border-interpolated paper color (compensating for radial sheet vignette). The pure-white
sticker borders are cooler/brighter than warm paper and dark outlines are much darker, so the
fill stops cleanly right at the sticker edge without leaving ragged paper teeth.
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
# 2x2 extra icon sheet, reading order.
EXTRA_ICONS = ["icon_sky_threads", "icon_sky_google", "icon_sky_letter", "icon_sky_netflix"]

# Standalone icon artworks (one icon per file) in SRC -> drawable name.
SINGLE_ICONS = {
    "icon_zalo.jpg": "icon_sky_zalo",
}

STICKERS = [
    "chibi_bear_star", "chibi_cat_cloud", "chibi_bunny_daisy",
    "chibi_cloud_hug", "chibi_duckling_meadow", "chibi_planet",
]


def median_rgb(samples):
    return tuple(sorted(c[i] for c in samples)[len(samples) // 2] for i in range(3))


def build_local_bg_grid(px, w, h, gx=8, gy=6):
    """
    Estimates local paper RGB on a coarse (gx+1) x (gy+1) grid from border strips so radial
    sheet vignette (darker corners vs brighter center-top paper) never tricks is_paper().
    """
    top_samples = [median_rgb([px[min(w - 1, max(0, int(x * (w - 1) / gx) + dx)), 3]
                               for dx in (-4, 0, 4)]) for x in range(gx + 1)]
    bot_samples = [median_rgb([px[min(w - 1, max(0, int(x * (w - 1) / gx) + dx)), h - 4]
                               for dx in (-4, 0, 4)]) for x in range(gx + 1)]
    left_samples = [median_rgb([px[3, min(h - 1, max(0, int(y * (h - 1) / gy) + dy))]
                                for dy in (-4, 0, 4)]) for y in range(gy + 1)]
    right_samples = [median_rgb([px[w - 4, min(h - 1, max(0, int(y * (h - 1) / gy) + dy))]
                                 for dy in (-4, 0, 4)]) for y in range(gy + 1)]

    corners_avg = median_rgb([top_samples[0], top_samples[-1], bot_samples[0], bot_samples[-1]])
    grid = []
    for iy in range(gy + 1):
        ty = iy / gy
        row = []
        for ix in range(gx + 1):
            tx = ix / gx
            horiz = tuple((1 - ty) * top_samples[ix][c] + ty * bot_samples[ix][c] for c in range(3))
            vert = tuple((1 - tx) * left_samples[iy][c] + tx * right_samples[iy][c] for c in range(3))
            # Coons-style blend of top/bottom and left/right edge profiles
            est = tuple(round(0.5 * (horiz[c] + vert[c])) for c in range(3))
            # Slight interior lift (+2) where studio lighting peaks near sheet center
            lift = round(2.5 * (1 - abs(2 * tx - 1)) * (1 - abs(2 * ty - 1)))
            row.append(tuple(min(255, est[c] + lift) for c in range(3)) if corners_avg[0] < 252 else est)
        grid.append(row)
    return grid, gx, gy


def local_bg(grid, gx, gy, x, y, w, h):
    ix = min(gx, round(x * gx / max(1, w - 1)))
    iy = min(gy, round(y * gy / max(1, h - 1)))
    return grid[iy][ix]


def is_paper(p, bg):
    r, g, b = p[:3]
    br, bgc, bb = bg
    warm_sheet = (br - bb) >= 9
    # Pure neutral white sticker borders (high blue, low R-B spread) are NEVER paper on warm sheets.
    if warm_sheet and min(r, g, b) >= 246 and (max(r, g, b) - min(r, g, b)) <= 7:
        return False
    bright_tol = 8 if warm_sheet else 5
    if max(r - br, g - bgc, b - bb) > bright_tol:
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
    grid, gx, gy = build_local_bg_grid(px, w, h)
    is_bg = bytearray(w * h)
    q = deque()
    for x in range(w):
        q.append((x, 0)); q.append((x, h - 1))
    for y in range(h):
        q.append((0, y)); q.append((w - 1, y))
    while q:
        x, y = q.popleft()
        i = y * w + x
        if is_bg[i] or not is_paper(px[x, y], local_bg(grid, gx, gy, x, y, w, h)):
            continue
        is_bg[i] = 1
        if x > 0: q.append((x - 1, y))
        if x < w - 1: q.append((x + 1, y))
        if y > 0: q.append((x, y - 1))
        if y < h - 1: q.append((x, y + 1))
    return rgb, is_bg, w, h


def cut_sheet(img, cols, rows, single_component=False):
    """
    Cuts every artwork of a cols x rows sheet. Artwork may overflow its nominal grid cell
    (bunny ears, wings), so pieces are found as connected components over the WHOLE sheet
    and assigned to the cell containing their centroid.
    When single_component=True (self-contained 1x1 app icons), only the main icon body is
    kept per cell, eliminating any chance of detached paper speckles.
    """
    rgb, is_bg, w, h = paper_mask(img)
    px = rgb.load()
    label = [0] * (w * h)
    groups = {}  # cell index -> list of (label, size, min_luma)
    cur = 0
    for start in range(w * h):
        if is_bg[start] or label[start]:
            continue
        cur += 1
        size = sx = sy = 0
        min_luma = 255.0
        q = deque([start])
        label[start] = cur
        while q:
            i = q.popleft()
            x, y = i % w, i // w
            r, g, b = px[x, y]
            luma = (r + g + b) / 3.0
            if luma < min_luma:
                min_luma = luma
            size += 1; sx += x; sy += y
            for j in (i - 1 if x > 0 else -1, i + 1 if x < w - 1 else -1,
                      i - w if y > 0 else -1, i + w if y < h - 1 else -1):
                if j >= 0 and not is_bg[j] and not label[j]:
                    label[j] = cur
                    q.append(j)
        if size < 16:  # tiny paper speckle
            continue
        cx, cy = sx / size, sy / size
        cell = min(int(cy / (h / rows)), rows - 1) * cols + min(int(cx / (w / cols)), cols - 1)
        groups.setdefault(cell, []).append((cur, size, min_luma))

    results = []
    for cell in range(cols * rows):
        comps = groups.get(cell, [])
        if not comps:
            results.append(Image.new("RGBA", (64, 64), (0, 0, 0, 0)))
            continue
        main_lb, biggest, _ = max(comps, key=lambda t: t[1])
        if single_component:
            wanted = {main_lb}
        else:
            # Real floating sticker details (sparkles, petals, hearts) always have dark outline
            # or saturated ink (min_luma < 215); pale paper-grain islands have min_luma > 225.
            wanted = {
                lb for lb, sz, min_luma in comps
                if lb == main_lb or (sz >= biggest * 0.004 and min_luma < 215)
            }
        mask = Image.new("L", (w, h), 0)
        mp = mask.load()
        for i, lb in enumerate(label):
            if lb in wanted:
                mp[i % w, i // w] = 255
        # Morphological opening + closing smooths any remaining paper-grain fuzz along white borders.
        mask = mask.filter(ImageFilter.MinFilter(5)).filter(ImageFilter.MaxFilter(5))
        mask = mask.filter(ImageFilter.MedianFilter(5))
        bbox = mask.getbbox()
        mask = mask.crop(bbox)
        piece = rgb.crop(bbox).convert("RGBA")
        soft = mask.filter(ImageFilter.GaussianBlur(0.9))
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
    # Tight crop strictly inside the painted rounded square so the 4 cream-paper outer corners
    # never appear on squircle/rounded-square adaptive icon masks.
    inner = art.crop((208, 193, 822, 807))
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


# Sticker sheets of the other built-in themes (docs §6.1). `crop` keeps only the cream card the
# stickers are printed on (starry/sakura are photographed on a wall), so the paper flood fill
# starts from the card's own color. Names follow the sheet's reading order (3 x 2).
THEME_STICKERS = {
    "strawberry_picnic": {
        "crop": None,
        "names": ["picnic_bear_strawberry", "picnic_bunny_cake", "picnic_cloud_berry",
                  "picnic_milk_carton", "picnic_basket", "picnic_sun"],
    },
    "starry_dream": {
        # The photographed card has a lighting gradient, so each sticker is cut from its own
        # box (local paper color) instead of one flood fill over the whole card.
        "crop": None,
        "boxes": [(100, 85, 460, 435), (465, 120, 840, 420), (845, 100, 1170, 400),
                  (100, 470, 450, 750), (465, 465, 840, 760), (880, 440, 1170, 775)],
        "names": ["starry_cat_star", "starry_sheep_cloud", "starry_moon",
                  "starry_cloud_sleepy", "starry_planet", "starry_star_jar"],
    },
    "sakura_breeze": {
        "crop": (181, 108, 1102, 742),
        "names": ["sakura_shiba", "sakura_cat_matcha", "sakura_mochi",
                  "sakura_cloud_petals", "sakura_teapot", "sakura_bird_branch"],
    },
}


def build_theme_stickers():
    sizes = {}
    for theme, cfg in THEME_STICKERS.items():
        sheet = Image.open(ROOT / "assets" / "themes" / theme / "stickers_sheet.jpg")
        if cfg.get("boxes"):
            pieces = [cut_sheet(sheet.crop(b), 1, 1)[0] for b in cfg["boxes"]]
        else:
            if cfg["crop"]:
                sheet = sheet.crop(cfg["crop"])
            pieces = cut_sheet(sheet, 3, 2)
        for name, piece in zip(cfg["names"], pieces):
            sizes[name] = save_webp(fit_max(piece, 512), OUT_NODPI / f"{name}.webp")
    return sizes


WALLPAPERS = {
    "wallpaper_landscape.jpg": "wallpaper_sky_meadow_land",
    "wallpaper_portrait.jpg": "wallpaper_sky_meadow_port",
}


def build_single_icons():
    sizes = {}
    pieces = cut_sheet(Image.open(SRC / "app_icons_extra_sheet.jpg"), 2, 2, single_component=True)
    for name, piece in zip(EXTRA_ICONS, pieces):
        sizes[name] = save_webp(fit_square(piece, 256), OUT_NODPI / f"{name}.webp")
    for src, name in SINGLE_ICONS.items():
        piece = cut_sheet(Image.open(SRC / src), 1, 1, single_component=True)[0]
        sizes[name] = save_webp(fit_square(piece, 256), OUT_NODPI / f"{name}.webp")
    return sizes


# Landscape wallpapers of the other built-in themes (theme & background picker, guide §3).
THEME_WALLPAPERS = {
    "strawberry_picnic": "wallpaper_strawberry_picnic_land",
    "starry_dream": "wallpaper_starry_dream_land",
    "sakura_breeze": "wallpaper_sakura_breeze_land",
}


def build_wallpapers():
    """Designed home-screen wallpapers: re-encoded as WebP at their native size (no upscaling)."""
    sizes = {}
    for src, name in WALLPAPERS.items():
        im = Image.open(SRC / src).convert("RGB")
        sizes[name] = save_webp(im, OUT_NODPI / f"{name}.webp", 82)
    sizes.update(build_theme_wallpapers())
    return sizes


def build_theme_wallpapers():
    sizes = {}
    for theme, name in THEME_WALLPAPERS.items():
        im = Image.open(ROOT / "assets" / "themes" / theme / "wallpaper_landscape.jpg").convert("RGB")
        sizes[name] = save_webp(im, OUT_NODPI / f"{name}.webp", 82)
    return sizes


def main():
    import sys
    if "--theme-stickers" in sys.argv:
        # Only (re)cut the strawberry / starry / sakura sticker sheets.
        report = build_theme_stickers()
        for k, v in report.items():
            print(f"{k:34s} {v / 1024:7.1f} KB")
        return
    if "--theme-wallpapers" in sys.argv:
        # Only (re)encode the strawberry / starry / sakura landscape wallpapers.
        for k, v in build_theme_wallpapers().items():
            print(f"{k:34s} {v / 1024:7.1f} KB")
        return
    if "--single-icons" in sys.argv:
        # Only (re)cut the standalone icon artworks (e.g. icon_zalo.jpg).
        for k, v in build_single_icons().items():
            print(f"{k:34s} {v / 1024:7.1f} KB")
        return
    report = {}
    for sheet, names in (("app_icons_core_sheet.jpg", CORE_ICONS),
                         ("app_icons_social_control_sheet.jpg", SOCIAL_ICONS)):
        pieces = cut_sheet(Image.open(SRC / sheet), 4, 3, single_component=True)
        for name, piece in zip(names, pieces):
            report[name] = save_webp(fit_square(piece, 256), OUT_NODPI / f"{name}.webp")

    pieces = cut_sheet(Image.open(SRC / "stickers_sheet.jpg"), 3, 2)
    for name, piece in zip(STICKERS, pieces):
        report[name] = save_webp(fit_max(piece, 512), OUT_NODPI / f"{name}.webp")

    report.update(build_single_icons())
    report.update(build_theme_stickers())
    report.update(build_launcher())
    report.update(build_wallpapers())
    total = 0
    for k, v in report.items():
        total += v
        print(f"{k:34s} {v / 1024:7.1f} KB")
    print(f"{'TOTAL':34s} {total / 1024:7.1f} KB")


if __name__ == "__main__":
    main()
