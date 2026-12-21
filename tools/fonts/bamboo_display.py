"""Generate the two UI masters. Run with Python 3, fonttools 4.69.1 and skia-pathops 0.9.2.
The original Bambo0e Display stays untouched for the wordmark. See NOTICE.
"""
from math import hypot
from pathlib import Path

import pathops
from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.ttLib import TTFont

FONTS = Path(__file__).resolve().parents[2] / "ui/src/commonMain/composeResources/font"
SOURCE = TTFont(FONTS / "bamboo_display.ttf")
CAP, X = 740, 550


def shape(start, *points):
    p = pathops.Path()
    p.moveTo(*start)
    for pt in points:
        (p.lineTo if len(pt) == 2 else p.quadTo)(*pt)
    p.close()
    return p


def rect(l, b, r, t):
    return shape((l, b), (l, t), (r, t), (r, b))


def join(first, *parts):
    for part in parts:
        first = pathops.op(first, part, pathops.PathOp.UNION)
    return first


def cut(p, hole):
    return pathops.op(p, hole, pathops.PathOp.DIFFERENCE)


def flip(p, width):
    return p.transform(scaleX=-1, translateX=width)


def round_rect(l, b, r, t, radius):
    a = min(radius, (r-l)/2, (t-b)/2)
    return shape((l, t-a), (l, t, l+a, t), (r-a, t), (r, t, r, t-a),
                 (r, b+a), (r, b, r-a, b), (l+a, b), (l, b, l, b+a))


def normal(a, b):
    dx, dy = b[0]-a[0], b[1]-a[1]
    d = hypot(dx, dy)
    return dy/d, -dx/d


def from_source(c, height, stem, bar):
    """Inset clockwise outlines and open the counters. Preserve quadratic joins.
    Adjust the two axes separately for the shorter lowercase Cyrillic forms.
    """
    g = SOURCE["glyf"][SOURCE.getBestCmap()[ord(c)]]
    sx = 1.17 if height == CAP else 1.12
    dx = (145 - stem/sx)/2
    dy = (130 - 800*bar/height) / (2 - 2*bar/height)
    sy = height/(800-2*dy)
    path = pathops.Path()
    start = 0
    for end in g.endPtsOfContours:
        points = g.coordinates[start:end+1]
        flags = g.flags[start:end+1]
        shifted = []
        for i, b in enumerate(points):
            u, v = normal(points[i-1], b)
            x, y = normal(b, points[(i+1) % len(points)])
            denom = max(.085, 1 + u*x + v*y)
            # At the waist the two curves must still meet outside the counter.
            inset = (u+x)/denom
            if c in "ВB8З3" and b[1] == 415:
                inset = max(-1, min(1, inset))
            shifted.append(((b[0]+dx*inset)*sx, (b[1]+dy*(v+y)/denom-dy)*sy))
        path.moveTo(*shifted[0])
        for i in range(1, len(points)):
            if not flags[i]:
                path.quadTo(*shifted[i], *shifted[(i+1) % len(points)])
            elif flags[i-1]:
                path.lineTo(*shifted[i])
        path.close()
        start = end+1
    return path


def draw(heavy):
    stem, bar = (116, 100) if heavy else (88, 78)
    glyphs = {}

    def add(chars, path, side=46, right=None):
        for c in chars:
            glyphs[c] = (path, side, side if right is None else right)

    for c in 'ABCDEFGHIJKLMNOPQRSTUVWXYZАБВГДЕЖЗИКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ0123456789?₽':
        side = 26 if c in 'АТЖХУAVTWXY' else 43
        add(c, from_source(c, CAP, stem, bar), side)
    for c in 'вгджзиклмнптцчшщъыьэюя':
        add(c, from_source(c.upper(), X, stem, bar), 34 if c in 'джт' else 46)
    # Curves overshoot the baseline and x-height. Open up the small counters.
    w, s, h = (374, 111, 92) if heavy else (348, 86, 74)
    mid = w/2

    def bowl(width=w, bottom=-9, top=X+9):
        return cut(round_rect(0, bottom, width, top, width/2),
                   round_rect(s, bottom+h, width-s, top-h, width/2-s))

    o = bowl()
    add("oо", o)
    add("cс", cut(o, rect(mid, 198, w+2, 352)))
    add("eе", join(cut(o, rect(mid, 166, w+2, 250)), rect(s-5, 245, w, 245+h)))
    add("aа", cut(shape((0, 390), (0, X+9, mid, X+9), (w, X+9, w, 384), (w, 0), (w-s+8, 0),
                  (w-s+3, 49), (w-s-25, -9, 130, -9), (0, -9, 0, 134), (0, 157),
                  (0, 274, 128, 309), (w-s, 343), (w-s, 388),
                  (w-s, X+9-h, mid, X+9-h), (s, X+9-h, s, 390)),
            shape((w-s, 269), (s+53, 239), (s, 220, s, 157), (s, 137),
                  (s, h-9, mid-10, h-9), (w-s, h-9, w-s, 171))))
    # Shoulders for Latin and Cyrillic letters with ascenders and descenders.
    def shoulder(height, depth):
        return join(rect(0, depth, s, height), cut(
            shape((s-34, 400), (s-25, X+9, w-134, X+9), (w, X+9, w, 397),
                  (w, 153), (w, -9, w-134, -9), (s-25, -9, s-34, 150)),
            round_rect(s, h-9, w-s, X+9-h, 90)))

    b = shoulder(CAP, 0)
    p = shoulder(X, -191)
    add("b", b)
    add("d", flip(b, w))
    add("pр", p)
    add("q", flip(p, w))
    add("g", join(cut(flip(p, w), rect(0, -200, w+1, 0)),
                  shape((w, 3), (w, -40), (w, -200, mid, -200),
                        (15, -200, 8, -61), (s+2, -61), (s+5, h-200, mid, h-200),
                        (w-s, h-200, w-s, -37), (w-s, 3))))
    add("б", join(bowl(top=500),
                  shape((0, 315), (0, 470), (0, 686, 167, 715), (w-12, 755),
                        (w-12, 755-h-5), (184, 710-h), (s, 615, s, 465), (s, 315))))
    fw = 2*w-s-24
    add("ф", join(bowl(fw, 22, X-22), rect((fw-s)/2, -191, (fw+s)/2, CAP)))
    for c, ht in (("И", CAP), ("и", X)):
        # Keep the diagonal continuous at both junctions.
        width = w+18
        t = s-5
        add(c, join(rect(0, 0, t, ht), rect(width-t, 0, width, ht),
                    shape((0, 0), (width-t, ht), (width, ht), (t, 0))))
    add("N", flip(glyphs["И"][0], w+18))
    for chars, ht in (("MМ", CAP), ("м", X)):
        total = w+176 if ht == CAP else w+146
        m, t = total/2, s-7
        add(chars, shape((0, 0), (0, ht), (t+52, ht), (m, ht*.27), (total-t-52, ht),
                         (total, ht), (total, 0), (total-t, 0), (total-t, ht*.73),
                         (m+t/2, 0), (m-t/2, 0), (t, ht*.73), (t, 0)))
    for c, base, ht in (("ё", "е", X), ("Ё", "Е", CAP), ("й", "и", X), ("Й", "И", CAP)):
        path = glyphs[base][0]
        x = (path.bounds[0]+path.bounds[2])/2
        y = ht+68
        if c in "ёЁ":
            dot = s-2
            marks = join(rect(x-40-dot, y, x-40, y+dot), rect(x+40, y, x+40+dot, y+dot))
        else:
            marks = shape((x-150, y+108), (x-78, y+108), (x-72, y+44, x, y+44),
                          (x+72, y+44, x+78, y+108), (x+150, y+108),
                          (x+144, y-18, x, y-18), (x-144, y-18, x-150, y+108))
        add(c, join(path, marks))

    # Rebuild small junctions where a simple inset would leave a hairline.
    for c, ht in (("Л", CAP), ("л", X)):
        r = w+82
        add(c, shape((0, 0), (0, h), (80, h, 84, 192), (109, ht), (r, ht),
                     (r, 0), (r-s, 0), (r-s, ht-h), (109+s, ht-h),
                     (84+s, 188), (s+78, 0, 0, 0)), 31, 46)
    six = join(bowl(top=458),
               shape((0, 218), (0, 558), (0, 750, mid, 750), (w, 750, w, 571),
                     (w, 546), (w-s, 546), (w-s, 580), (w-s, 750-h, mid, 750-h),
                     (s, 750-h, s, 559), (s, 218)))
    add("6", six)
    add("9", six.transform(-1, 0, 0, -1, w, CAP))
    add("5", join(cut(bowl(top=475), rect(-1, 238, mid, 325)),
                  shape((0, 310), (16, CAP), (w-6, CAP), (w-6, CAP-h),
                        (s+13, CAP-h), (s, 310))))
    add("G", join(cut(bowl(top=750), rect(mid, 363, w+1, 485)),
                  rect(mid, 314, w, 314+h), rect(w-s, 0, w, 317)))
    # Additional Latin forms for mixed labels such as "Войти через Telegram".
    for c in "svwxz":
        add(c, from_source(c.upper(), X, s, h), 30 if c in "vwx" else 42)
    add("х", glyphs['x'][0], 30)
    add("k", join(glyphs['к'][0], rect(glyphs['к'][0].bounds[0], 0,
                                         glyphs['к'][0].bounds[0]+stem, CAP)))
    dot = rect(0, 632, s, 632+s)
    add("i", join(rect(0, 0, s, X), dot), 53)
    add("l", rect(0, 0, s, CAP), 53)
    add("j", join(dot, shape((0, X), (s, X), (s, -42), (s, -191, -48, -191),
                             (-82, -191), (-82, h-191), (-53, h-191), (0, h-191, 0, -42))), 6, 53)
    add("f", join(shape((62, 0), (62, 601), (62, CAP, 217, CAP), (277, CAP), (277, CAP-h),
                        (222, CAP-h), (62+s, CAP-h, 62+s, 591), (62+s, 0)),
                  rect(0, X-h, 258, X)), 24, 21)
    add("t", join(shape((66, 685), (66+s, 685), (66+s, 154), (66+s, h, 222, h),
                        (268, h), (268, 0), (210, 0), (66, 0, 66, 145)),
                  rect(0, X-h, 265, X)), 24)
    add("r", join(rect(0, 0, s, X), shape((s-14, 411), (s, X+9, 246, X+9),
                                         (246, X-h-14), (s, X-h-14, s, 301), (s-14, 301))), 48, 21)
    n = join(rect(0, 0, s, X),
             shape((s-18, 409), (s, X+9, w-124, X+9), (w, X+9, w, 398), (w, 0),
                   (w-s, 0), (w-s, 392), (w-s, X+9-h, mid, X+9-h),
                   (s, X+9-h, s, 372), (s-18, 372)))
    add("n", n)
    add("h", join(n, rect(0, 0, s, CAP)))
    add("m", join(n, n.transform(translateX=w-s)))
    add("u", n.transform(-1, 0, 0, -1, w, X))
    add("yу", shape((0, X), (s, X), (mid+8, 148), (w-s, X), (w, X), (mid+31, -66),
                    (mid+2, -191, 78, -191), (22, -191), (22, h-191), (56, h-191),
                    (mid-38, h-191, mid-19, -20), (mid-15, 0)), 30)
    # File names, dates, prices and punctuation used by the Russian UI.
    d = s+6
    period = rect(0, 0, d, d)
    comma = shape((0, 0), (0, d), (d, d), (d, 6), (d/2, -106), (4, -106), (32, 0))
    add(".", period, 52)
    add(",", comma, 52)
    add("…", join(period, period.transform(translateX=192), period.transform(translateX=384)))
    add(":", join(period, period.transform(translateY=420)), 59)
    add(";", join(comma, period.transform(translateY=420)), 59)
    add("·", period.transform(translateY=290), 91)
    add("•", round_rect(0, 226, 218, 444, 109), 90)
    add("!", join(period, shape((0, CAP), (d, CAP), (d-9, 203), (9, 203))), 58)
    add("'", rect(0, 520, s-10, CAP))
    for c, y, reversed_quote in [('”', CAP, False), ('“', CAP, True), ('„', d, False),
                                  ('’', CAP, False), ('‘', CAP, True), ('"', CAP, False)]:
        q = glyphs["'"][0] if c == '"' else comma.transform(translateY=y-d)
        if reversed_quote:
            q = q.transform(-1, 0, 0, -1, d, CAP+CAP-d-106)
        add(c, q if c in "’‘" else join(q, q.transform(translateX=d+55)))
    for c, length in zip("-‐‑–—−", [258, 258, 258, 410, 642, 410]):
        add(c, rect(0, 296, length, 296+h-5), 54)
    add("_", rect(0, -126, 436, h-126), 9)
    add("+", join(rect(0, 335-h/2, 406, 335+h/2), rect(203-h/2, 132, 203+h/2, 538)))
    add("=", join(rect(0, 208, 406, 208+h), rect(0, 386, 406, 386+h)))
    slash = shape((0, -92), (225, CAP+38), (225+h, CAP+38), (h, -92))
    paren = shape((199, 804), (s+14, 635, s+14, 315), (s+14, -5, 199, -174),
                  (111, -174), (0, -10, 0, 315), (0, 640, 111, 804))
    bracket = shape((0, 793), (209, 793), (209, 793-h), (s, 793-h),
                    (s, h-151), (209, h-151), (209, -151), (0, -151))
    chevron = shape((0, 288), (117, 487), (s+117, 487), (s, 288), (s+117, 89), (117, 89))
    for left, right, path in [('/', '\\', slash), ('(', ')', paren), ('[', ']', bracket),
                              ('<', '>', chevron), ('«', '»', join(chevron, chevron.transform(translateX=176)))]:
        add(left, path)
        add(right, flip(path, path.bounds[2]))
    add("|", rect(0, -130, h, 789), 81)
    percent = cut(round_rect(0, 403, 225, 750, 112), round_rect(63, 463, 162, 690, 49))
    add("%", join(percent, percent.transform(translateX=326, translateY=-413),
                  shape((61, 0), (412, CAP), (490, CAP), (139, 0))))
    add("#", join(rect(0, 203, 483, 203+h), rect(0, 461, 483, 461+h),
                  rect(46, 0, 46+h, CAP).transform(skewX=.12),
                  rect(260, 0, 260+h, CAP).transform(skewX=.12)))
    add("№", join(glyphs["N"][0], bowl(278, 235, 646).transform(translateX=w+74),
                  rect(w+74, 106, w+352, 106+h)))
    # Ukrainian labels and links in the language and account pickers.
    for chars, ht in (("І", CAP), ("і", X)):
        add(chars, glyphs["I" if ht == CAP else "i"][0], 53)
        add("Ї" if ht == CAP else "ї", join(rect(-s/2, 0, s/2, ht),
            rect(-s-28, ht+68, -28, ht+68+s), rect(28, ht+68, s+28, ht+68+s)), 31)
    for c, reflected in (("Є", "Э"), ("є", "э")):
        add(c, flip(glyphs[reflected][0], w))
    for c, base, ht in (("Ґ", "Г", CAP), ("ґ", "г", X)):
        path = glyphs[base][0]
        r = path.bounds[2]
        add(c, join(path, rect(r-s, ht-8, r, ht+123)))
    add("→", join(rect(0, 330-h/2, 580, 330+h/2),
                  shape((292, 557), (396, 557), (623, 330), (396, 103),
                        (292, 103), (519, 330))))
    add("$", join(glyphs["S"][0], rect(209, -89, 273, 833)))
    add("@", join(
        cut(cut(round_rect(0, -66, 666, 750, 322), round_rect(72, 0, 594, 681, 249)),
            rect(421, -88, 691, 222)),
        cut(round_rect(155, 125, 486, 567, 164), round_rect(236, 196, 405, 496, 85)),
        shape((405, 557), (486, 557), (486, 260), (486, 195, 540, 195),
              (594, 195, 594, 260), (666, 260), (666, 126, 537, 126),
              (405, 126, 405, 260))))
    return glyphs


def build(name, weight):
    outlines = draw(weight == 600)
    glyphs, metrics, cmap = {}, {}, {}

    def record(key, path, side, advance):
        pen = TTGlyphPen(None)
        if path is not None:
            path = path.transform(translateX=side-path.bounds[0])
            path.simplify(clockwise=True)
            path.draw(pen)
        glyphs[key] = pen.glyph()
        metrics[key] = (advance, side)

    record(".notdef", cut(rect(0, 0, 360, CAP), rect(60, 60, 300, CAP-60)), 50, 460)
    for c, width in [(' ', 218), ('\u00a0', 218), ('\u202f', 145)]:
        key = f"uni{ord(c):04X}"
        record(key, None, 0, width)
        cmap[ord(c)] = key
    for c, (p, side, right) in sorted(outlines.items()):
        key = f"uni{ord(c):04X}"
        width = round(p.bounds[2]-p.bounds[0])
        if c in "0123456789":
            side = (490-width)//2
            right = 490-width-side
        record(key, p, side, side+width+right)
        cmap[ord(c)] = key

    fb = FontBuilder(1000, isTTF=True)
    fb.setupGlyphOrder(list(glyphs))
    fb.setupCharacterMap(cmap)
    fb.setupGlyf(glyphs)
    fb.setupHorizontalMetrics(metrics)
    fb.setupHorizontalHeader(ascent=950, descent=-230)
    family = "Bamboo Display"
    fb.setupNameTable(dict(familyName=family if weight == 400 else f"{family} {name}",
                           styleName="Regular", typographicFamily=family, typographicSubfamily=name,
                           fullName=f"{family} {name}", psName=f"BambooDisplay-{name}",
                           uniqueFontIdentifier=f"BambooDisplay-{name}-1.000", version="Version 1.000",
                           description="bambooedisk UI adaptation of Bambo0e Display, bambooe-sites.ru"))
    fb.setupOS2(version=4, usWeightClass=weight, usWidthClass=4, fsType=0,
                fsSelection=0x80 | (0x40 if weight == 400 else 0),
                sTypoAscender=950, sTypoDescender=-230, sTypoLineGap=0,
                usWinAscent=950, usWinDescent=230, sxHeight=X, sCapHeight=CAP)
    fb.setupPost(underlinePosition=-110, underlineThickness=55)
    fb.font["head"].created = fb.font["head"].modified = SOURCE["head"].created
    fb.font.recalcTimestamp = False
    fb.save(FONTS / f"bamboo_display_{name.lower()}.ttf")


if __name__ == "__main__":
    build("Regular", 400)
    build("SemiBold", 600)
