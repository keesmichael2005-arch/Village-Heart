"""Draws the Heart book (#148, ornate art #155) as pixel art. Pure Python, no packages.

Run:  ~/.local/bin/debbie-run --quick python3 -I scripts/art/heart_book.py src/main/resources/assets/villageheart/textures/gui

It writes, under that folder:
  heart_book.png                  the open book, 320 x 200: leather cover with gold corner pieces and clasps, layered torn page edges,
                                  a dark spine with crossed thread stitches
  heart_seal.png                  the red wax seal with a heart, on the book's bottom-right corner
  heart_map_scrap.png             the village map scrap sticking out of the book's left side, an X for the Heart
  sprites/heart/ribbon_<id>.png   the bookmark ribbons, 30 x 16 (cloth, stitched edges, a fold, a shaded swallowtail)
  sprites/heart/sketch_<id>.png   the ink sketch at the end of each title row, 32 x 18; sketch_<id>_big.png for an empty right page
  sprites/heart/initial_frame.png the gold frame of the illuminated letter, 18 x 18: 2 px of gold, open inside (the screen fills
                                  it with the bookmark's colour and writes the letter twice its size, 14 px high, over it)
  sprites/heart/divider.png       the drawn rule under each title, 136 x 3

The geometry is HeartBook's (core/heart/HeartBook.java): paper x 8..158 and 162..311, y 9..190; writing x 16..151 and 168..303,
y 14..175. Shapes that need care (corner pieces, clasps, the seal's heart, the map, the sketches) are palette grids, every pixel chosen;
metal is shaded from its outline with the light from the top left.
"""
import os, struct, sys, zlib

W, H = 320, 200
CLEAR = (0, 0, 0, 0)


def hexc(h, a=255):
    h = h.lstrip('#')
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


def shade(c, f):
    return tuple(max(0, min(255, int(round(v * f)))) for v in c[:3]) + (c[3],)


def mix(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3)) + (255,)


class Img:
    def __init__(self, w, h):
        self.w, self.h = w, h
        self.px = [[CLEAR] * w for _ in range(h)]

    def put(self, x, y, c):
        if 0 <= x < self.w and 0 <= y < self.h and c is not None:
            self.px[y][x] = c

    def get(self, x, y):
        return self.px[y][x] if 0 <= x < self.w and 0 <= y < self.h else None

    def rect(self, x0, y0, x1, y1, c):
        for y in range(y0, y1):
            for x in range(x0, x1):
                self.put(x, y, c)

    def grid(self, ox, oy, rows, pal, flipx=False):
        w = len(rows[0])
        for r in rows:
            assert len(r) == w, (len(r), w, r)
        for y, row in enumerate(rows):
            for x, ch in enumerate(row):
                if ch in '. ':
                    continue
                self.put(ox + (w - 1 - x if flipx else x), oy + y, pal[ch])

    def blit(self, other, ox, oy):
        for y in range(other.h):
            for x in range(other.w):
                c = other.px[y][x]
                if c[3]:
                    self.put(ox + x, oy + y, c)

    def png(self):
        raw = b''.join(b'\x00' + b''.join(bytes(p) for p in row) for row in self.px)

        def chunk(t, d):
            return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)

        return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', self.w, self.h, 8, 6, 0, 0, 0))
                + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))


def hash2(x, y, seed=0):
    """A fixed pseudo-random value in 0..1 for a pixel (the same on every run)."""
    n = (x * 374761393 + y * 668265263 + seed * 2147483647) & 0xffffffff
    n = ((n ^ (n >> 13)) * 1274126177) & 0xffffffff
    return ((n ^ (n >> 16)) & 0xffff) / 65535.0


# ---- palettes ----------------------------------------------------------------------------------------------------------------

OUT = hexc('1a0b04')                                                     # the darkest outline
LEATHER = [hexc('2e1207'), hexc('3f190a'), hexc('552511'), hexc('6a3117'), hexc('82401f'), hexc('9c4a2a')]  # deep shadow .. rim light
GOLD = [hexc('3d2507'), hexc('7c5214'), hexc('b5852a'), hexc('dcb04a'), hexc('f8e08a')]                   # outline, dark, mid, light, shine
PAPER = [hexc('f4ecd4'), hexc('efe5c8'), hexc('e6d8b4'), hexc('d9c69b'), hexc('c2a877'), hexc('a08455'), hexc('6e5434')]
THREAD = [hexc('f1e2b8'), hexc('c9ad74'), hexc('8a6a40')]
INK = hexc('3b2a1a')        # dark ink: outlines
INK_MID = hexc('7a5a36')    # mid ink: shading lines
INK_LIGHT = hexc('d8c398')  # a light ink wash on the page
PAPER_HI = hexc('fbf5e2')   # the paper's highlight


# ---- metal: a gold shape from a mask, shaded from its own outline, light from the top left -------------------------------------

def metal(img, ox, oy, rows, flipx=False, flipy=False, pal=GOLD):
    """Gold from a mask: '#' metal, 'r' a rivet (a 2 x 2 domed stud from there), '+' a pierced hole. Outlined, then bevelled from
    the outline inward after flipping, so the light always comes from the top left."""
    h, w = len(rows), len(rows[0])
    cell = {}
    for y, row in enumerate(rows):
        assert len(row) == w, row
        for x, ch in enumerate(row):
            if ch == '.':
                continue
            cell[(w - 1 - x if flipx else x, h - 1 - y if flipy else y)] = ch

    def m(x, y):
        return cell.get((x, y), '.') not in ('.', '+')

    # the outline goes round the metal, outside it; a pierced hole is dark
    for (x, y), ch in cell.items():
        if ch == '+':
            img.put(ox + x, oy + y, pal[0])
            continue
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1), (1, 1)):
            if not m(x + dx, y + dy) and cell.get((x + dx, y + dy)) != '+':
                img.put(ox + x + dx, oy + y + dy, pal[0])
    for (x, y), ch in cell.items():
        if ch == '+':
            continue
        tl = not m(x - 1, y) or not m(x, y - 1)
        br = not m(x + 1, y) or not m(x, y + 1)
        if tl and br:
            c = pal[3]
        elif tl:
            c = pal[4] if not m(x - 1, y - 1) else pal[3]
        elif br:
            c = pal[1]
        elif not m(x - 2, y) or not m(x, y - 2):
            c = pal[3]
        elif not m(x + 2, y) or not m(x, y + 2):
            c = pal[2]
        else:
            c = pal[2] if (x * 3 + y) % 7 else pal[3]
        img.put(ox + x, oy + y, c)
    for (x, y), ch in cell.items():
        if ch == 'r':  # a domed rivet: shine at its top left, dark at its bottom right
            for (dx, dy, k) in ((0, 0, 4), (1, 0, 2), (0, 1, 2), (1, 1, 0)):
                img.put(ox + x + dx, oy + y + dy, pal[k])


# the corner piece for the top-left corner; the others are this one flipped. It covers the cover's corner and the page's.
CORNER = [
    "####################..",
    "#####################.",
    "##r#####r#######r###..",
    "###################...",
    "#####..........####...",
    "####.##.........##....",
    "####.###..............",
    "####..###.............",
    "##r#...##.............",
    "####....#.............",
    "####..................",
    "####..................",
    "####..................",
    "####..................",
    "##r#..................",
    "####..................",
    "###...................",
    "##....................",
    "#.....................",
    "......................",
    "......................",
    "......................",
]

# a clasp on the cover's edge: a gold plate, two rivets either end, an engraved ring in the middle
CLASP = [
    ".######.",
    "########",
    "#r###r##",
    "########",
    "########",
    "##+++###",
    "#+###+##",
    "#+###+##",
    "##+++###",
    "########",
    "########",
    "#r###r##",
    "########",
    ".######.",
]


# ---- the book ----------------------------------------------------------------------------------------------------------------

PX0, PY0, PX1, PY1 = 8, 9, W - 8, H - 9   # the paper: x 8..311, y 9..190
CX = W // 2                              # the spine's middle


def tear(n, seed, amp=2):
    """A torn edge: n offsets in 0..amp that wander a pixel at a time (a run of each), never noise."""
    out, v = [], 0
    for i in range(n):
        r = hash2(i // 3, seed, 17)
        if r < 0.28 and v > 0:
            v -= 1
        elif r > 0.72 and v < amp:
            v += 1
        out.append(v)
    return out


def book():
    img = Img(W, H)

    # cover: a rounded leather slab; top-left rim lit, bottom-right in shadow; pebbled grain in 2 x 2 blocks
    R = 7
    for y in range(H):
        for x in range(W):
            dx = max(R - x, 0, x - (W - 1 - R))
            dy = max(R - y, 0, y - (H - 1 - R))
            d2 = dx * dx + dy * dy
            if d2 > R * R + 2:
                continue
            if d2 > (R - 1) * (R - 1) + 1 and (dx or dy) or x in (0, W - 1) or y in (0, H - 1):
                img.put(x, y, OUT)
                continue
            g = hash2(x // 2, y // 2, 3)
            c = LEATHER[2]
            if g > 0.86:
                c = LEATHER[3]
            elif g < 0.10:
                c = LEATHER[1]
            img.put(x, y, c)
    for x in range(R, W - R):
        img.put(x, 1, LEATHER[4]); img.put(x, 2, LEATHER[3])
        img.put(x, H - 2, LEATHER[0]); img.put(x, H - 3, LEATHER[1])
    for y in range(R, H - R):
        img.put(1, y, LEATHER[4]); img.put(2, y, LEATHER[3])
        img.put(W - 2, y, LEATHER[0]); img.put(W - 3, y, LEATHER[1])
    # a tooled line around the cover, 4 in from its edge: a groove (dark) with a lit lip under it
    for x in range(10, W - 10):
        img.put(x, 4, LEATHER[0]); img.put(x, 5, LEATHER[4])
        img.put(x, H - 5, LEATHER[0]); img.put(x, H - 4, LEATHER[3])
    for y in range(10, H - 10):
        img.put(4, y, LEATHER[0]); img.put(5, y, LEATHER[4])
        img.put(W - 5, y, LEATHER[0]); img.put(W - 4, y, LEATHER[3])

    # the page stack: two older leaves under each page, torn, each a little further out; a shadow on the leather under them
    for side in (0, 1):
        x0, x1 = (PX0, CX - 1) if side == 0 else (CX + 2, PX1)
        layers = [(3, PAPER[4], PAPER[5], 31), (2, PAPER[3], PAPER[4], 29), (1, PAPER[2], PAPER[3], 23)]
        for out, fill, edge, seed in layers:
            top = tear(x1 - x0, seed + side * 7)
            bot = tear(x1 - x0, seed + 3 + side * 7)
            outer = tear(PY1 - PY0, seed + 5 + side * 7)
            for x in range(x0, x1):
                i = x - x0
                ya = PY0 - out + top[i] + (1 if out == 3 else 0)
                yb = PY1 + out - bot[i] - (1 if out == 3 else 0)
                for y in range(ya, yb):
                    j = min(max(y - PY0, 0), PY1 - PY0 - 1)
                    xo = (x0 - out + outer[j]) if side == 0 else (x1 - 1 + out - outer[j])
                    if (side == 0 and x < xo) or (side == 1 and x > xo):
                        continue
                    on_edge = y in (ya, yb - 1) or x == xo
                    img.put(x, y, edge if on_edge else fill)
        # the shadow the stack throws on the cover: below it (light from the top left)
        for x in range(x0 - 2, x1 + 2):
            for y in range(PY1 + 3, PY1 + 5):
                c = img.get(x, y)
                if c in LEATHER[1:5]:
                    img.put(x, y, LEATHER[0] if y == PY1 + 3 else LEATHER[1])

    # the pages: parchment, a torn outer edge, aged toward it, a few fibres; shaded toward the spine
    for side in (0, 1):
        x0, x1 = (PX0, CX - 1) if side == 0 else (CX + 2, PX1)
        top = tear(x1 - x0, 41 + side)
        bot = tear(x1 - x0, 43 + side)
        outer = tear(PY1 - PY0, 47 + side)
        for x in range(x0, x1):
            i = x - x0
            for y in range(PY0 + top[i], PY1 - bot[i]):
                j = y - PY0
                xo = (x0 + outer[j]) if side == 0 else (x1 - 1 - outer[j])
                if (side == 0 and x < xo) or (side == 1 and x > xo):
                    continue
                d = min(y - (PY0 + top[i]), (PY1 - bot[i] - 1) - y, (x - xo) if side == 0 else (xo - x))
                if d == 0:
                    c = PAPER[5] if hash2(x, y, 5) < 0.8 else PAPER[4]
                elif d == 1:
                    c = PAPER[3] if hash2(x, y, 6) < 0.7 else PAPER[2]
                elif d == 2:
                    c = PAPER[2] if hash2(x, y, 7) < 0.6 else PAPER[1]
                elif d <= 4 and hash2(x, y, 8) < 0.25:
                    c = PAPER[1]
                else:
                    c = PAPER[0]
                    # fibres: a short pale streak now and then
                    if hash2(x // 4, y, 9) > 0.985:
                        c = PAPER[1]
                img.put(x, y, c)
        # the gutter: the page curves down into the spine
        ramp = [PAPER[4], PAPER[3], PAPER[2], PAPER[2], PAPER[1], PAPER[1]]
        for k, c in enumerate(ramp):
            x = (x1 - 1 - k) if side == 0 else (x0 + k)
            for y in range(PY0 + 3, PY1 - 3):
                if img.get(x, y) in PAPER[:3]:
                    img.put(x, y, c)
    # foxing: a few pale brown spots in the margins (never where the screen writes)
    for (fx, fy) in ((11, 30), (12, 31), (10, 150), (150, 186), (306, 40), (307, 41), (300, 186), (170, 186), (60, 186)):
        img.put(fx, fy, PAPER[2])

    # the spine: a dark leather strip between the pages, crossed thread stitches over it
    for y in range(PY0 - 2, PY1 + 2):
        for x, c in ((CX - 3, OUT), (CX - 2, LEATHER[2]), (CX - 1, LEATHER[4]), (CX, LEATHER[3]), (CX + 1, LEATHER[2]), (CX + 2, LEATHER[1]),
                     (CX + 3, OUT)):
            img.put(x, y, c)
    for y0 in range(PY0 + 4, PY1 - 10, 15):
        stitch(img, CX - 5, y0)

    # gold corner pieces and clasps
    n = len(CORNER)
    metal(img, 0, 0, CORNER)
    metal(img, W - n, 0, CORNER, flipx=True)
    metal(img, 0, H - n, CORNER, flipy=True)
    metal(img, W - n, H - n, CORNER, flipx=True, flipy=True)
    clasp(img, 0, 40)
    clasp(img, W - 9, 160)
    return img


def stitch(img, x0, y0):
    """One crossed stitch over the spine, 11 x 9: two strands from holes punched in the pages' edges; the first strand lies on top."""
    holes = ((x0, y0), (x0 + 10, y0), (x0, y0 + 8), (x0 + 10, y0 + 8))
    for (hx, hy) in holes:
        img.put(hx, hy, PAPER[6])
    for k in range(1, 8):
        # the strand under: top right to bottom left, its shadow to the right (light from the top left)
        x, y = x0 + 10 - k - (1 if k > 4 else 0), y0 + k
        if k != 4:
            img.put(x, y, THREAD[1]); img.put(x + 1, y, THREAD[2])
    for k in range(1, 8):
        x, y = x0 + k + (1 if k > 4 else 0), y0 + k
        img.put(x, y, THREAD[0]); img.put(x + 1, y, THREAD[1])
    img.put(x0 + 5, y0 + 5, THREAD[2])


def clasp(img, x, y):
    """A gold clasp on the cover's edge, with its shadow on the leather under and right of it."""
    for (dx, dy) in ((1, len(CLASP)), (2, len(CLASP)), (3, len(CLASP))):
        img.put(x + dx + 2, y + dy, LEATHER[0])
    metal(img, x, y, CLASP)


# ---- the seal ----------------------------------------------------------------------------------------------------------------

WAX = [hexc('4a0b0b'), hexc('6e1414'), hexc('92201c'), hexc('b0302a'), hexc('d24c40'), hexc('f08070')]
SEAL_W, SEAL_H = 24, 25

# the heart pressed into the wax, 9 x 8: 'o' its outline in the groove, '#' raised wax
HEART = [
    ".oo...oo.",
    "o##o.o##o",
    "o#######o",
    "o#######o",
    ".o#####o.",
    "..o###o..",
    "...o#o...",
    "....o....",
]
# the two ribbon ends that hang out from under the seal, 13 x 9
SEAL_RIBBON = [
    ".rRRk...kRRr.",
    ".rRRk...kRRr.",
    "rRRk.....kRRr",
    "rRRk.....kRRr",
    "rRk.......kRr",
    "rRk.......kRr",
    "rk.........kr",
    "k...........k",
]


def seal():
    img = Img(SEAL_W, SEAL_H)
    pal = {'r': hexc('c23a30'), 'R': hexc('9a2420'), 'k': hexc('5a1010')}
    img.grid(5, 16, SEAL_RIBBON, pal)
    cx, cy, r = 11.5, 10.0, 9.8
    # the blob: a disc with a few bumps where the wax ran
    bumps = {(3, 17): 1.5, (20, 17): 1.2, (21, 5): 0.8, (1, 8): 0.9, (8, 20): 1.3}
    for y in range(SEAL_H):
        for x in range(SEAL_W):
            dx, dy = x - cx, y - cy
            d = (dx * dx + dy * dy) ** 0.5
            inside = d <= r
            for (bx, by), br in bumps.items():
                if (x - bx) ** 2 + (y - by) ** 2 <= br * br:
                    inside = True
            if not inside:
                continue
            # light from the top left on a dome: brighter where the surface faces it
            light = -(dx + dy) / (r * 1.414)
            if d > r - 1.2:
                c = WAX[0] if light < 0.2 else WAX[1]
            elif light > 0.55:
                c = WAX[4]
            elif light > 0.2:
                c = WAX[3]
            elif light > -0.45:
                c = WAX[2]
            else:
                c = WAX[1]
            # the pressed ring: a groove, dark on its lit side, light on its far side
            if 6.4 <= d <= 7.4:
                c = WAX[1] if light > 0 else WAX[3]
            img.put(x, y, c)
    # the heart in the middle, raised: lit at its top left
    hx, hy = 7, 6
    for y, row in enumerate(HEART):
        for x, ch in enumerate(row):
            if ch == '.':
                continue
            if ch == 'o':
                c = WAX[0]
            else:
                up = HEART[y - 1][x] if y > 0 else '.'
                left = row[x - 1] if x > 0 else '.'
                down = HEART[y + 1][x] if y + 1 < len(HEART) else '.'
                rt = row[x + 1] if x + 1 < len(row) else '.'
                c = WAX[5] if (up != '#' or left != '#') and not (down != '#' or rt != '#') else WAX[4] if up != '#' or left != '#' else \
                    WAX[2] if down != '#' or rt != '#' else WAX[3]
            img.put(hx + x, hy + y, c)
    # a shine on the wax's top left
    for (x, y) in ((5, 4), (6, 3), (7, 3), (4, 5)):
        img.put(x, y, WAX[5])
    return img


# ---- the map scrap -----------------------------------------------------------------------------------------------------------

SCRAP_W, SCRAP_H = 36, 56
# The map's things, stamped on the paper: '.' leaves the paper, 'o' dark ink, 'm' mid ink, 'l' a light wash, 'w' the paper's
# highlight, 'x' the red X (the map's one colour), 'X' its dark edge.
COTTAGE = [
    "..o..",
    ".omo.",
    "ommmo",
    ".owo.",
    ".ooo.",
]
BELL = [
    "..o..",
    ".olo.",
    ".olo.",
    "ollmo",
    "ooooo",
    "..o..",
]
TREE = [
    ".oo.",
    "olmo",
    "ommo",
    ".oo.",
    "..m.",
]
FIELD = [
    "mmmmmmm",
    ".......",
    "mmmmmmm",
    ".......",
    "mmmmmmm",
]
THE_X = [
    "xX...xX",
    ".xX.xX.",
    "..xxX..",
    ".xX.xX.",
    "xX...xX",
]
COMPASS = [
    "..m..",
    "..o..",
    "mooom",
    "..o..",
    "..m..",
]


def scrap():
    img = Img(SCRAP_W, SCRAP_H)
    paper, old, edge, shadow = hexc('efe2bf'), hexc('e2d0a2'), hexc('9c7e50'), hexc('2a1207')
    # the outline of the torn sheet: its left edge leans a little; every edge wanders a pixel at a time
    left, right = tear(SCRAP_H, 61, 2), tear(SCRAP_H, 63, 2)
    top, bottom = tear(SCRAP_W, 65, 2), tear(SCRAP_W, 67, 2)
    inside = set()
    for y in range(2, SCRAP_H - 3):
        xl = 1 + left[y] + (SCRAP_H - y) // 28
        xr = SCRAP_W - 3 - right[y]
        for x in range(xl, xr + 1):
            if y < 2 + top[x] or y > SCRAP_H - 4 - bottom[x]:
                continue
            inside.add((x, y))
    # the dog-eared top-right corner: folded down, its back showing
    fold = {(x, y) for (x, y) in inside if (SCRAP_W - 3 - x) + (y - 2) < 6}
    inside -= fold
    for (x, y) in inside:
        edge_px = any((x + dx, y + dy) not in inside for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
        near = any((x + dx, y + dy) not in inside for dx, dy in ((2, 0), (-2, 0), (0, 2), (0, -2), (1, 1), (-1, -1)))
        img.put(x, y, edge if edge_px else old if near and hash2(x, y, 21) < 0.7 else paper)
    # the shadow it throws on the book, below and right (light from the top left)
    for (x, y) in list(inside):
        for (dx, dy) in ((1, 1), (0, 1), (1, 0)):
            if (x + dx, y + dy) not in inside and img.get(x + dx, y + dy) == CLEAR:
                img.put(x + dx, y + dy, (shadow[0], shadow[1], shadow[2], 150))
    # the folded corner: the back of the sheet, a crease along the fold
    fx0, fy0 = SCRAP_W - 9, 2
    for k in range(6):
        for j in range(6 - k):
            img.put(fx0 + 1 + j, fy0 + k, old if j < 5 - k else edge)
    for k in range(7):
        img.put(fx0 + k, fy0 + k, edge)
    # fold creases: the sheet was folded in four
    for y in range(4, SCRAP_H - 6):
        if (17, y) in inside:
            img.put(17, y, hexc('e6d6ac')); img.put(18, y, hexc('f8eed4'))
    for x in range(2, SCRAP_W - 3):
        if (x, 28) in inside:
            img.put(x, 28, hexc('e6d6ac')); img.put(x, 29, hexc('f8eed4'))
    pal = {'o': INK, 'm': INK_MID, 'l': INK_LIGHT, 'w': PAPER_HI, 'x': hexc('c0281c'), 'X': hexc('6e1410')}
    # a river down the left, two banks and a wash between them
    river = [5, 5, 6, 6, 7, 7, 7, 6, 6, 5, 5, 5, 6, 7, 8, 8, 9, 9, 9, 8, 8, 7, 7, 6, 6, 6, 7, 8, 9, 10, 10, 10, 9, 9, 8, 8, 8, 9, 10, 11,
             11, 11, 10, 10, 9, 9, 9]
    for i, rx in enumerate(river):
        y = 5 + i
        img.put(rx, y, INK_MID); img.put(rx + 1, y, INK_LIGHT); img.put(rx + 2, y, INK_LIGHT); img.put(rx + 3, y, INK_MID)
    # the road: dashes from the bottom up to the village, a bridge where it crosses the river
    road = [(14, 50), (14, 48), (15, 46), (15, 44), (16, 42), (17, 40), (18, 38), (19, 36), (20, 34)]
    for (x, y) in road:
        img.put(x, y, INK); img.put(x, y + 1, INK_MID)
    for y in (21, 23):
        for x in range(4, 13):
            img.put(x, y, INK)
    for x in range(13, 22, 2):
        img.put(x, 22, INK_MID)
    # the village: cottages round the bell, the Heart's X beside it
    for (x, y) in ((22, 9), (28, 13), (20, 16)):
        img.grid(x, y, COTTAGE, pal)
    img.grid(25, 20, BELL, pal)
    img.grid(19, 25, THE_X, pal)
    for (x, y) in ((13, 6), (29, 31), (25, 41), (6, 46), (30, 45)):
        img.grid(x, y, TREE, pal)
    img.grid(21, 44, FIELD, pal)
    img.grid(3, 33, COMPASS, pal)
    return img


# ---- the ribbons -------------------------------------------------------------------------------------------------------------
# Each bookmark its own colour (HeartBook.Bookmark.colour); grey is only for a locked one.

RIBBONS = [('village', 'b03a2e'), ('people', '3d6fb0'), ('buildings', '5f8f2f'), ('stores', 'b08a2e'), ('market', '2f8f86'),
           ('members', '7d4fa0'), ('guide', 'cf6a93'), ('charts', '343c86'), ('locked', '6b6358')]
RW, RH = 30, 16


def ribbon(colour):
    r = Img(RW, RH)
    base = hexc(colour)
    hi, lo, weave, dark = shade(base, 1.22), shade(base, 0.72), shade(base, 0.9), hexc('2a1207')
    thread = mix(base, hexc('fff3d6'), 0.55)
    tail0 = 22  # the tail darkens from here to the fork
    for y in range(RH):
        cut = 4 - min(abs(y * 2 + 1 - RH), 8) // 2   # a swallowtail: a V cut 4 deep into the free (right) end
        for x in range(RW - cut):
            edge = y in (0, RH - 1) or x == RW - cut - 1
            if edge:
                c = dark
            elif y == 1:
                c = hi
            elif y == RH - 2:
                c = lo
            elif (x + 2 * y) % 5 == 0:
                c = weave                                  # the twill of the cloth
            else:
                c = base
            if not edge and x >= tail0:
                c = shade(c, 1.0 - 0.05 * (x - tail0))      # the tail turns away from the light
            r.put(x, y, c)
        # stitches along both edges
    for x in range(2, RW - 5, 3):
        r.put(x, 2, thread); r.put(x + 1, 2, thread)
        r.put(x, RH - 3, thread); r.put(x + 1, RH - 3, thread)
    # the fold where the ribbon comes out over the page: a crease, lit on its left
    for y in range(1, RH - 1):
        r.put(14, y, shade(base, 0.62)); r.put(13, y, shade(base, 1.18))
    return r


# ---- sketches: brown ink drawings ----------------------------------------------------------------------------------------------
# '.' clear, 'o' dark ink, 'm' mid ink, 'l' a light wash, 'w' the paper's highlight, 'x' the accent (the bookmark's colour), 'X' darker

SKETCHES = {
    'village': [
        "....o...........................",
        "...oxo.................o........",
        "..oxxXo...............oxo.......",
        ".oooooooo............oxxXo......",
        ".om....mo...........oxxxXXo.....",
        ".om.oo.mo..........oxxxxXXXo....",
        ".om.lmo.mo........oooooooooo....",
        ".om.lmo.mo.........olllllmo.....",
        ".omollmomo....o....olwolllmo....",
        ".om.ooo.mo...oxo...olooollomo...",
        ".om..o..mo..oxxXo..ollllloomo...",
        ".om.....mo.oooooo..ollllloomo...",
        ".om.....mo..olmo...ollllloomo...",
        ".om.....mo..owmo...ooooooooooo..",
        ".om.....mo..oomo..m.......mm....",
        ".om.....mo..oomo.m.m.m.m.m......",
        "ommm...mmmo.oooo.m....m....m.m..",
        "m.m.m.m.m.m.m.m.m.m.m.m.m.m.m.m.",
    ],
    'people': [
        "................................",
        ".......ooo..........ooo.........",
        "......olllo........olllo........",
        "......olwlo..ooo...olwlo........",
        "......ollmo.olllo..ollmo........",
        ".......ooo..olwlo...ooo.........",
        "......oxxxo.ollmo..omllmo.......",
        ".....oxxxxXo.ooo..omlllmmo......",
        ".....oxxxxXo.oxxxooomlllmmo.....",
        "....oxoxxXoXoxxxXoomlllllmmo....",
        "....oo.xxX.ooxxxXo.omlllmmo.....",
        ".......xxX..oxxxxXoomlllmmo.....",
        ".......xxXX.oxxxxXo.omllmmo.....",
        "......oxxXXooxxxxXo.omllmmo.....",
        "......oxxXXo.oxxXo..omllmmo.....",
        "......oo.oo..oo.oo...oo.oo......",
        "....mmmmmmmmmmmmmmmmmmmmmmmmm...",
        "................................",
    ],
    'buildings': [
        "...............o................",
        "..............ooo...............",
        ".............om.mo..............",
        "............om.m.mo.............",
        "...........om.m.m.mo............",
        "..........om.m.m.m.mo...........",
        ".........om.m.m.m.m.mo..........",
        "........oooooooooooooooo........",
        ".........om.m.o.m.o.m.mo........",
        ".........o.m.mo.m.om.m.o........",
        ".........om.m.o.m.o.m.mo..oxx...",
        ".........ooooooooooooooo..oxX...",
        ".........om.m.o.m.o.m.mo..m.....",
        ".........o.m.mo.m.om.m.o..m.....",
        ".........om.m.o.m.o.m.mo.mmm....",
        ".........ooooooooooooooo........",
        "......mmmmmmmmmmmmmmmmmmmmmm....",
        "................................",
    ],
    'stores': [
        "................................",
        "................................",
        "...........ooooooooo............",
        "..........oxxxxxxxxXo...........",
        "..........oXXXXXXXXXo...........",
        "..........ooooooooooo..ooooo....",
        "..........olllllllllo.olllmmo...",
        "..........olllolllllo.ommmmmo...",
        "..oooo....olllwolllmo.olllmmo...",
        ".olllmo...olllolllllo.ommmmmo...",
        ".ommmmo...olllllllllo.olllmmo...",
        ".olllmo...olllllllllo.olllmmo...",
        ".ommmmo...olllllllllo.ommmmmo...",
        ".olllmo...ommmmmmmmmo.olllmmo...",
        ".olllmo...ooooooooooo.ommmmmo...",
        "..oooo................ooooooo...",
        ".mmmmmmmmmmmmmmmmmmmmmmmmmmmmmm.",
        "................................",
    ],
    'market': [
        "................................",
        ".........oooooooooooooo.........",
        "........oxwxwxwxwxwxwxwo........",
        ".......oxxXxxXxxXxxXxxXxo.......",
        ".......ooooooooooooooooooo......",
        "........om............mo........",
        "........om..oo..ooo...mo........",
        "........om.olmo.olmo..mo........",
        "........ooooooooooooooooo.......",
        "........olllllllllllllllo.......",
        "........ommmmmmmmmmmmmmmoooooo..",
        "........ooooooooooooooooo.......",
        "..........ooo........ooo........",
        ".........om.mo......om.mo.......",
        ".........o.o.o......o.o.o.......",
        ".........om.mo......om.mo.......",
        "....mmmmmmooommmmmmmmooommmmm...",
        "................................",
    ],
    'members': [
        "....o...........................",
        "....oxxxxxxo....................",
        "....oxxxxxxXo...................",
        "....oxxwxxxXo...................",
        "....oxxxxxxXo...................",
        "....oxxxxxXXo.......ooo.........",
        "....oxxxoxxXo......olllo........",
        "....oxxo.oxXo.....olo.olo.......",
        "....oxo...oXo.....olo.olo.......",
        "....oo.....oo......olllo........",
        "....o...............oooo........",
        "....o...............olo.........",
        "....o...............olooo.......",
        "....o...............olo.........",
        "....o...............olooo.......",
        "....o...............ooo.........",
        "..mmmmm.........................",
        "................................",
    ],
    'guide': [
        "..............................o",
        ".............................oxo",
        "............................oxXo",
        "...........................oxXo",
        "..........................oxXo",
        ".........................oxXo",
        "........................oxXo",
        ".oo...............oo...oxXo",
        "olmooooooooooooooolmo.oxo",
        "olmwllllllllllllllmlmooo......",
        "olmlmmmmmmmmmlllllmlmo.o..oooo",
        "olmllllllllllllllllmlmo.o.olllo",
        "olmlmmmmmmmmmmmlllmlmo..oommmmo",
        "olmllllllllllllllllmlmo..olllllo",
        "olmlmmmmmmlllllllllmlmo..ommmmmo",
        "olmoooooooooooooooolmo...olllllo",
        ".oo...............oo.....ooooooo",
        "mmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmm",
    ],
    'charts': [
        "..........................xXX...",
        "..o......................x.XX...",
        ".ooo..................xxx.......",
        "..o..................XX..oooo...",
        "..o.................xXX..olmo...",
        "..o........XX.....xx.....olmo...",
        ".mo......xxXXxx..x..oooo.olmo...",
        "..o....xx......xXX..olmo.olmo...",
        "..o...XX..oooo..XX..olmo.olmo...",
        "..o...XX..olmo......olmo.olmo...",
        ".mo.......olmo.oooo.olmo.olmo...",
        "..o..oooo.olmo.olmo.olmo.olmo...",
        "..o..olmo.olmo.olmo.olmo.olmo...",
        "..o..olmo.olmo.olmo.olmo.olmo...",
        "..o..olmo.olmo.olmo.olmo.olmoo..",
        "..ooooooooooooooooooooooooooooo.",
        ".............................o..",
        ".mm.mmmmmm.mmmmmm.mmmmmm.mmmmmm.",
    ],
}

BIG_SKETCHES = {
    'people': [
        "........................................................",
        "...................ooo..................................",
        "..................olllo.......................ooo.......",
        ".................ollwlo......................olllo......",
        ".................olllmo.....ooo.............olwllo......",
        "..................olmo.....olllo............ollllo......",
        "...................oo.....ollwlo.............olmo.......",
        "................ooxxxoo...olllmo..............oo........",
        "...............oxxxxxxXo...olmo.............oommoo......",
        "..............oxxxxxxxXXo...oo.............omlllmmo.....",
        ".............oxoxxxxxxXoXo.oxxxoo.........omllllmmmo....",
        ".............oxooxxxxXXooXoxxxxxXo.......omolllllmmom...",
        ".............ooooxxxxXXoo.oxxxxxxXo.....omoollllmmmoom..",
        ".................xxxxXX..oxoxxxxXoXo...omo.olllllmmo.om.",
        ".................xxxxXX..oxoxxxxXoXo...oo..olllllmmo..o.",
        ".................xxxxXXX.oo.xxxxX.oo.......olllllmmo....",
        ".................xxxxxXX....xxxxX..........olllllmmo....",
        "................oxxxxxXXo...xxxxXX........ollllllmmo....",
        "................oxxxxxXXo..oxxxxXXo.......olllllllmmo...",
        "................oxxxxxXXo..oxxxxXXo.......olllllllmmo...",
        "................oxxxxxXXo..oxxxxXXo......ollllllllmmo...",
        "................ooxxxxXoo..oxxxxXXo......ollllllllmmmo..",
        ".................oxxooXo....oxxoXo.......oooooooooooo...",
        ".................oxo.oXo....oxo.oo........oo.....oo.....",
        ".................oo..oo.....oo..oo........oo.....oo.....",
        "..............mmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmm...",
        "...........m..m..m..m..m..m..m..m..m..m..m..m..m..m.....",
        "........................................................",
        "........................................................",
        "........................................................",
        "........................................................",
        "........................................................",
        "........................................................",
        "........................................................",
        "........................................................",
        "........................................................",
    ],
    'buildings': [
        "........................................................",
        "..........................o.............................",
        ".........................omo............................",
        "........................om.mo...........................",
        ".......................om...mo..........................",
        "......................om.....mo.........................",
        ".....................om.......mo........................",
        "....................om.........mo.......o...............",
        "...................om.....o.....mo.....oxo..............",
        "..................om.....o.o.....mo...oxxXo.............",
        ".................om.....o...o.....mo...omo..............",
        "................om.....o.....o.....mo...m...............",
        "...............ooooooooooooooooooooooo..m...............",
        "................om.......om.......mo....m...............",
        "................o.m.....o.m......m.o....m...............",
        "................o..m...o..m.....m..o....m.....ooo.......",
        "................o...m.o...m....m...o....m....olllo......",
        "................o....o....m...m....o....m...ollllmo.....",
        "................o...o.m...m..m.....o....m...ommmmmo.....",
        "................o..o...m..m.m......o....m...olllllo.....",
        "................o.o.....m.mm.......o....m...ommmmmo.....",
        "................ooooooooooooooooooooo...m...olllllo.....",
        "................om......mo......mo..o..mmm...ooooooo....",
        "................o.m....m.o.....m.o..o...................",
        "................o..m..m..o....m..o..o...................",
        "................o...mm...o...m...o..o.......ooooooooo...",
        "................o...mm...o..m....o..o......ollllllllmo..",
        "................o..m..m..o.m.....o..o.....ooooooooooooo.",
        "................o.m....m.om......o..o...................",
        "................oooooooooooooooooooo....................",
        "...........mmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmm...",
        "........m...m...m...m...m...m...m...m...m...m...m.......",
        "........................................................",
        "........................................................",
        "........................................................",
        "........................................................",
    ],
    'members': [
        "........................................................",
        "...........o............................................",
        "...........oxxxxxxxxxxxo................................",
        "...........oxxxxxxxxxxxXo...............................",
        "...........oxxxxwwxxxxxXo...............................",
        "...........oxxxwxxwxxxxXo...............................",
        "...........oxxxwxxwxxxXXo...............................",
        "...........oxxxxwwxxxxXXo...............................",
        "...........oxxxxxxxxxxXXo..................ooooo........",
        "...........oxxxxxxxxxXXXo.................olllllo.......",
        "...........oxxxxxoxxxxXXo................olloooolo......",
        "...........oxxxxo.oxxxXXo...............olo.....olo.....",
        "...........oxxxo...oxxXXo...............olo.....olo.....",
        "...........oxxo.....oxXXo...............olo.....olo.....",
        "...........oxo.......oXXo................olloooolo......",
        "...........oo.........oXo.................ollllmo.......",
        "...........o...........oo..................ooloo........",
        "...........o.................................lo.........",
        "...........o.................................lo.........",
        "...........o.................................loooo......",
        "...........o.................................lommo......",
        "...........o.................................lo.........",
        "...........o.................................looo.......",
        "...........o.................................lomo.......",
        "...........o.................................lo.........",
        "...........o.................................loooo......",
        "...........o.................................lommo......",
        "...........o.................................ooo........",
        "...........o............................................",
        ".........mmmmm..........................................",
        "........mmmmmmm.........................................",
        "........................................................",
        "........................................................",
        "........................................................",
        "........................................................",
        "........................................................",
    ],
}


def sketch(rows, accent, w):
    assert all(len(r) <= w for r in rows), [r for r in rows if len(r) > w]
    rows = [r.ljust(w, '.') for r in rows]
    h = len(rows)
    img = Img(w, h)
    a = hexc(accent)
    pal = {'o': INK, 'm': INK_MID, 'l': INK_LIGHT, 'w': PAPER_HI, 'x': a, 'X': shade(a, 0.7)}
    img.grid(0, 0, rows, pal)
    return img


# ---- the illuminated letter's frame and the divider ---------------------------------------------------------------------------

INITIAL = 18
FRAME = [
    "r###############r#",
    "##################",
    "##..............##",
    "##..............##",
    "##..............##",
    "##..............##",
    "##..............##",
    "##..............##",
    "##..............##",
    "##..............##",
    "##..............##",
    "##..............##",
    "##..............##",
    "##..............##",
    "##..............##",
    "##..............##",
    "r###############r#",
    "##################",
]


def initial_frame():
    img = Img(INITIAL, INITIAL)
    metal(img, 0, 0, FRAME)
    return img


def divider():
    w, h = 136, 3
    img = Img(w, h)
    c = w // 2
    for x in range(3, w - 3):
        d = abs(x - c)
        if d <= 5:
            continue
        # the line: dark ink near the middle, fading to a wash at its ends
        col = INK if d < 30 else INK_MID if d < 58 else INK_LIGHT
        img.put(x, 1, col)
    # the middle: a small diamond with a dot either side; dots at the ends
    img.grid(c - 5, 0, ["....o.o....",
                        ".o.o.m.o.o.",
                        "....o.o...."], {'o': INK, 'm': INK_MID})
    img.put(1, 1, INK_MID); img.put(w - 2, 1, INK_MID)
    return img


# ---- writing it all ----------------------------------------------------------------------------------------------------------

COLOURS = dict(RIBBONS)


def images():
    """Every file, by its path under textures/gui."""
    out = {'heart_book.png': book(), 'heart_seal.png': seal(), 'heart_map_scrap.png': scrap()}
    for name, colour in RIBBONS:
        out['sprites/heart/ribbon_' + name + '.png'] = ribbon(colour)
    for name, rows in SKETCHES.items():
        out['sprites/heart/sketch_' + name + '.png'] = sketch(rows, COLOURS[name], 32)
    for name, rows in BIG_SKETCHES.items():
        out['sprites/heart/sketch_' + name + '_big.png'] = sketch(rows, COLOURS[name], 56)
    out['sprites/heart/initial_frame.png'] = initial_frame()
    out['sprites/heart/divider.png'] = divider()
    return out


def main(argv):
    root = argv[1].rstrip('/')
    for rel, img in images().items():
        path = root + '/' + rel
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, 'wb') as f:
            f.write(img.png())


if __name__ == '__main__':
    main(sys.argv)
