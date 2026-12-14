"""Sutoor «سطور» logo concepts.

Each concept is a list of shapes in Android's 108x108 adaptive-icon viewport.
The same path data is emitted as SVG (for rendering previews) and as Android
VectorDrawable XML, so what we look at is exactly what ships.
Safe zone: everything must sit inside the r=33 circle centred on (54,54).
"""

TEAL = "#0F4C5C"
TEAL_DEEP = "#0A3A47"
AMBER = "#E09F3E"
PAPER = "#F6F1E7"
PAPER_2 = "#E9DFCB"


def fill(d, color):
    return {"d": d, "fill": color}


def stroke(d, color, w):
    return {"d": d, "stroke": color, "w": w}


def rhombus(cx, cy, rx, ry):
    """Arabic calligraphic nuqta: a pen-nib rhombus."""
    return f"M{cx},{cy - ry} L{cx + rx},{cy} L{cx},{cy + ry} L{cx - rx},{cy} Z"


# ---------------------------------------------------------------------------
# Concept A — "Paper book": filled open book, teal text lines, amber ribbon.
def concept_a():
    s = []
    s.append(fill("M54,37 C46,32 37,32 28,35.5 L28,72 C37,68.5 46,68.5 54,73 Z", PAPER))
    s.append(fill("M54,37 C62,32 71,32 80,35.5 L80,72 C71,68.5 62,68.5 54,73 Z", PAPER_2))
    # RTL text lines: right page lines start at the outer (right) edge.
    for y, x0 in ((44, 59), (51, 59), (58, 64)):
        s.append(stroke(f"M75,{y} L{x0},{y}", TEAL, 2.6))
    for y, x1 in ((44, 33), (51, 33), (58, 38)):
        s.append(stroke(f"M49,{y} L{x1},{y}", TEAL, 2.6))
    s.append(fill("M64,64 L70,64 L70,79 L67,76 L64,79 Z", AMBER))
    return {"bg": TEAL, "shapes": s}


# ---------------------------------------------------------------------------
# Concept B — "Three lines + nuqta": minimal RTL paragraph mark.
def concept_b():
    s = []
    w = 6.5
    s.append(stroke("M77,40 L31,40", PAPER, w))
    s.append(stroke("M77,54 L41,54", PAPER, w))
    # last line ends in a rising tail like the end of «ر»
    s.append(stroke("M77,68 L52,68 C44,68 40,72 35,78", PAPER, w))
    s.append(fill(rhombus(33, 54, 4.6, 4.6), AMBER))
    return {"bg": TEAL, "shapes": s}


# ---------------------------------------------------------------------------
# Concept C — "Book made of lines": the open book is drawn only with
# gull-wing text lines (سطور); an amber nuqta-rhombus floats above the spine.
def concept_c(line_w=4.4):
    s = []
    rows = (42.5, 50.5, 58.5)
    # left page: lines run from the spine (start, right) toward the outer edge;
    # the paragraph's last line is shorter, as justified Arabic text is.
    ends_left = (27.5, 27.5, 34)
    ends_right = (80.5, 80.5, 80.5)
    starts_right = (57.5, 57.5, 62.5)  # right page last line ends before spine
    for y, xl in zip(rows, ends_left):
        dy = 4.2
        s.append(stroke(f"M51,{y + 1.6} C45,{y - dy + 1.6} 37,{y - dy} {xl},{y - 1.2}", PAPER, line_w))
    for i, (y, xr) in enumerate(zip(rows, ends_right)):
        dy = 4.2
        x0 = starts_right[i]
        if i < 2:
            s.append(stroke(f"M{xr},{y - 1.2} C71,{y - dy} 63,{y - dy + 1.6} 57,{y + 1.6}", PAPER, line_w))
        else:
            s.append(stroke(f"M{xr},{y - 1.2} C74,{y - dy + 0.4} 67,{y - dy + 0.6} {x0},{y - 0.4}", PAPER, line_w))
    # cover / binding line: one continuous wing meeting at the spine
    s.append(stroke("M27.5,66 C37,62.6 46,62.8 54,68.6 C62,62.8 71,62.6 80.5,66", AMBER, line_w))
    s.append(fill(rhombus(54, 33.5, 4.4, 4.4), AMBER))
    return {"bg": TEAL, "shapes": s}


CONCEPTS = {"a_paper_book": concept_a, "b_three_lines": concept_b, "c_line_book": concept_c}


def to_svg(c, size=432, bg=True, mono=None, scale_from=108):
    out = [f'<svg xmlns="http://www.w3.org/2000/svg" width="{size}" height="{size}" viewBox="0 0 {scale_from} {scale_from}">']
    if bg:
        out.append(f'<rect width="108" height="108" fill="{c["bg"]}"/>')
    for sh in c["shapes"]:
        color = mono or sh.get("fill") or sh.get("stroke")
        if "fill" in sh:
            out.append(f'<path d="{sh["d"]}" fill="{color}"/>')
        else:
            out.append(f'<path d="{sh["d"]}" fill="none" stroke="{color}" stroke-width="{sh["w"]}" stroke-linecap="round" stroke-linejoin="round"/>')
    out.append("</svg>")
    return "\n".join(out)


def to_vector(c, mono=None, comment=""):
    out = ['<?xml version="1.0" encoding="utf-8"?>']
    if comment:
        out.append(f"<!-- {comment} -->")
    out.append('<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
               '    android:width="108dp" android:height="108dp"\n'
               '    android:viewportWidth="108" android:viewportHeight="108">')
    for sh in c["shapes"]:
        color = mono or sh.get("fill") or sh.get("stroke")
        if "fill" in sh:
            out.append(f'    <path android:fillColor="{color}"\n        android:pathData="{sh["d"]}"/>')
        else:
            out.append(f'    <path android:fillColor="#00000000" android:strokeColor="{color}"\n'
                       f'        android:strokeWidth="{sh["w"]}" android:strokeLineCap="round" android:strokeLineJoin="round"\n'
                       f'        android:pathData="{sh["d"]}"/>')
    out.append("</vector>")
    return "\n".join(out) + "\n"


def _wing_pair(y, w, color, left_end=26.5, right_end=81.5, gap=3.0, lift=4.6, short_left=0.0, short_right=0.0):
    """One row of text across both pages: two gull-wing strokes meeting at the spine."""
    s = []
    xl0, xr0 = 54 - gap, 54 + gap
    xl1 = left_end + short_left
    s.append(stroke(f"M{xl0},{y + 1.8} C{xl0 - 7},{y - lift + 1.2} {xl1 + 9},{y - lift} {xl1},{y - 1.4}", color, w))
    xr1 = right_end
    xr0b = xr0 + short_right
    s.append(stroke(f"M{xr1},{y - 1.4} C{xr1 - 9},{y - lift} {xr0b + 7},{y - lift + 1.2 + short_right * 0.12} {xr0b},{y + 1.8 - short_right * 0.12}", color, w))
    return s


def concept_c2():
    """Line-book refined: 3 rows, more air, heavier strokes, centred."""
    s, w = [], 4.8
    s += _wing_pair(43, w, PAPER)
    s += _wing_pair(52.5, w, PAPER)
    s += _wing_pair(62, w, PAPER, short_left=7, short_right=6)
    s.append(stroke("M26.5,72.5 C37,68.6 46.5,68.8 54,75 C61.5,68.8 71,68.6 81.5,72.5", AMBER, w))
    s.append(fill(rhombus(54, 32.5, 4.6, 4.6), AMBER))
    return {"bg": TEAL, "shapes": s}


def concept_c3():
    """Line-book bold: 2 rows of text + amber binding; reads at 32px."""
    s, w = [], 5.6
    s += _wing_pair(46, w, PAPER)
    s += _wing_pair(57, w, PAPER, short_left=8, short_right=0)
    s.append(stroke("M26.5,69.5 C37,65.4 46.5,65.6 54,72 C61.5,65.6 71,65.4 81.5,69.5", AMBER, w))
    s.append(fill(rhombus(54, 34, 5.0, 5.0), AMBER))
    return {"bg": TEAL, "shapes": s}


CONCEPTS.update({"c2_line_book_3rows": concept_c2, "c3_line_book_bold": concept_c3})


def _split(p, t):
    """de Casteljau: return the cubic sub-curve [0,t] of control points p."""
    lerp = lambda a, b: (a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t)
    a, b, c = lerp(p[0], p[1]), lerp(p[1], p[2]), lerp(p[2], p[3])
    d, e = lerp(a, b), lerp(b, c)
    f = lerp(d, e)
    return [p[0], a, d, f]


def _cubic(p):
    r = lambda v: f"{round(v, 2):g}"
    return "M{},{} C{},{} {},{} {},{}".format(*[r(v) for pt in p for v in pt])


def concept_d(w=5.6, half=24.0, trim=0.62, cx=54.0):
    """FINAL — «سطور» line-book.

    Two rows of Arabic text drawn as gull-wing strokes form the open book;
    the left page's second row stops short (the last line of an RTL
    paragraph), an amber binding stroke closes the book, and an amber
    pen-nib nuqta sits above the spine.
    """
    s = []
    gap, lift = 3.0, 4.8

    def row(y, color, trim_left=1.0):
        # left page: from the spine outwards (direction of Arabic writing)
        L = [(cx - gap, y + 1.8), (cx - gap - 7, y - lift + 1.2), (cx - half + 9, y - lift), (cx - half, y - 1.4)]
        R = [(cx + gap, y + 1.8), (cx + gap + 7, y - lift + 1.2), (cx + half - 9, y - lift), (cx + half, y - 1.4)]
        if trim_left < 1.0:
            L = _split(L, trim_left)
        s.append(stroke(_cubic(R), color, w))
        s.append(stroke(_cubic(L), color, w))

    row(47.5, PAPER)
    row(58.5, PAPER, trim_left=trim)
    y = 71.0
    s.append(stroke(f"M{cx - half},{y} C{cx - half + 10.5},{y - 4.1} {cx - 7.5},{y - 3.9} {cx},{y + 2.5} "
                    f"C{cx + 7.5},{y - 3.9} {cx + half - 10.5},{y - 4.1} {cx + half},{y}", AMBER, w))
    s.append(fill(rhombus(cx, 35.0, 5.0, 5.0), AMBER))
    return {"bg": TEAL, "shapes": s}


CONCEPTS.update({"d_final_line_book": concept_d})
