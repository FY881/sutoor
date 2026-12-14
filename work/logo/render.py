"""Render concept sheets / final preview with cairosvg + Pillow."""
import io, sys
import cairosvg
from PIL import Image, ImageDraw, ImageFont, ImageFilter
sys.path.insert(0, __file__.rsplit("/", 1)[0])
import concepts as C


def full_png(c, px, mono=None, bg=True):
    """Full 108dp adaptive canvas rendered to px x px."""
    return Image.open(io.BytesIO(cairosvg.svg2png(bytestring=C.to_svg(c, px, bg=bg, mono=mono).encode(),
                                                  output_width=px, output_height=px))).convert("RGBA")


def visible(c, px, shape="circle", mono_colors=None):
    """What a launcher shows: inner 72dp of the 108dp canvas, masked."""
    big = int(px * 108 / 72)
    if mono_colors:
        bgc, fgc = mono_colors
        cc = dict(c, bg=bgc)
        im = full_png(cc, big, mono=fgc)
    else:
        im = full_png(c, big)
    off = (big - px) // 2
    im = im.crop((off, off, off + px, off + px))
    ss = 4
    m = Image.new("L", (px * ss, px * ss), 0)
    d = ImageDraw.Draw(m)
    W = px * ss
    if shape == "none":
        d.rectangle((0, 0, W, W), fill=255)
    elif shape == "circle":
        d.ellipse((0, 0, W - 1, W - 1), fill=255)
    elif shape == "squircle":
        d.rounded_rectangle((0, 0, W - 1, W - 1), radius=int(W * 0.30), fill=255)
    elif shape == "rounded":
        d.rounded_rectangle((0, 0, W - 1, W - 1), radius=int(W * 0.18), fill=255)
    elif shape == "teardrop":
        d.rounded_rectangle((0, 0, W - 1, W - 1), radius=int(W * 0.5), fill=255)
        d.rectangle((W // 2, W // 2, W - 1, W - 1), fill=255)
    m = m.resize((px, px), Image.LANCZOS)
    out = Image.new("RGBA", (px, px), (0, 0, 0, 0))
    out.paste(im, (0, 0), m)
    return out


def font(sz):
    for p in ("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",):
        try:
            return ImageFont.truetype(p, sz)
        except Exception:
            pass
    return ImageFont.load_default()


def concept_sheet(path):
    names = list(C.CONCEPTS)
    W, H = 1500, 300 * len(names) + 40
    sheet = Image.new("RGB", (W, H), "#DDD8CE")
    d = ImageDraw.Draw(sheet)
    for i, n in enumerate(names):
        c = C.CONCEPTS[n]()
        y = 20 + i * 300
        d.text((20, y), n, fill="#222", font=font(22))
        x = 20
        full = full_png(c, 240)
        # draw safe-zone circle on the raw canvas
        dd = ImageDraw.Draw(full)
        r = 33 * 240 / 108
        dd.ellipse((120 - r, 120 - r, 120 + r, 120 + r), outline=(255, 0, 0, 160), width=1)
        sheet.paste(full, (x, y + 35), full); x += 260
        for shp in ("circle", "squircle"):
            v = visible(c, 192, shp); sheet.paste(v, (x, y + 60), v); x += 210
        v = visible(c, 192, "circle", ("#D7E8EC", "#0B3540")); sheet.paste(v, (x, y + 60), v); x += 210
        for s in (96, 48, 32):
            v = visible(c, s, "circle"); sheet.paste(v, (x, y + 60 + (96 - s) // 2), v); x += s + 24
    sheet.save(path)


if __name__ == "__main__":
    concept_sheet(sys.argv[1] if len(sys.argv) > 1 else "concepts.png")
