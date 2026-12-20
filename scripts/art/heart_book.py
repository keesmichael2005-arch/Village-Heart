"""Draws the Heart book (#148) as pixel art: the open book (320 x 200) and its bookmark ribbons (30 x 16 each). Pure Python, no packages.
Run:  ~/.local/bin/debbie-run --quick python3 -I scripts/art/heart_book.py \
        src/main/resources/assets/villageheart/textures/gui/heart_book.png \
        src/main/resources/assets/villageheart/textures/gui/sprites/heart
The second argument is optional: the folder the ribbon sprites (ribbon_<bookmark>.png, ribbon_locked.png) are written to.
The page geometry here is HeartBook's (core/heart/HeartBook.java): paper x 8..158 and 162..311, y 9..190, spine at 159..161.
"""
import random, struct, sys, zlib

W, H = 320, 200


def hexc(h, a=255):
    h = h.lstrip('#'); return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


def new_image(w, h):
    return [[(0, 0, 0, 0) for _ in range(w)] for _ in range(h)]


def png_bytes(img):
    h, w = len(img), len(img[0])
    raw = b''.join(b'\x00' + b''.join(bytes(p) for p in row) for row in img)
    def chunk(t, d): return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)
    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0))
            + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))


# ---- the book ---------------------------------------------------------------------------------------------------------------

img = new_image(W, H)
rnd = random.Random(7)


def put(x, y, c):
    if 0 <= x < W and 0 <= y < H: img[y][x] = c


def get(x, y):
    return img[y][x] if 0 <= x < W and 0 <= y < H else None


def rect(x0, y0, x1, y1, c):
    for y in range(y0, y1):
        for x in range(x0, x1): put(x, y, c)


def rounded(x0, y0, x1, y1, r, c):
    for y in range(y0, y1):
        for x in range(x0, x1):
            dx = max(x0 + r - x, 0, x - (x1 - 1 - r)); dy = max(y0 + r - y, 0, y - (y1 - 1 - r))
            if dx * dx + dy * dy <= r * r + 1: put(x, y, c)


OUT = hexc('1e0d05'); COV = hexc('5a2812'); COV_HI = hexc('7a3a1a'); COV_LO = hexc('3f1b0a'); COV_SPECK = hexc('4c2210')
PAGE = hexc('f4ecd4'); PAGE2 = hexc('ece2c4'); EDGE = hexc('dccb9f'); EDGE2 = hexc('c9b385'); LINE = hexc('a88a5c')
STACK = hexc('e3d5ae'); STACK2 = hexc('b9a273')
SPINE = hexc('8c6a44'); SPINE_D = hexc('5e4329')
CX = W // 2  # the spine: x 159..161

# cover: dark rounded leather, outline, bevel, speckle
rounded(0, 0, W, H, 8, OUT)
rounded(1, 1, W - 1, H - 1, 7, COV)
for x in range(8, W - 8): put(x, 2, COV_HI); put(x, H - 3, COV_LO)
for y in range(8, H - 8): put(2, y, COV_HI); put(W - 3, y, COV_LO)
for _ in range(700):
    x, y = rnd.randrange(3, W - 3), rnd.randrange(3, H - 3)
    if img[y][x] == COV: put(x, y, COV_SPECK if rnd.random() < .65 else COV_HI)
# the spine down the cover's middle: a raised band, with a binding notch cut into the top and the bottom
for y in range(1, H - 1):
    for x in (CX - 3, CX + 2):
        if get(x, y) not in (None, (0, 0, 0, 0)): put(x, y, COV_LO)
    for x in (CX - 2, CX + 1):
        if get(x, y) not in (None, (0, 0, 0, 0)): put(x, y, COV_HI)
for (y0, d) in ((0, 1), (H - 1, -1)):
    for i in range(4):  # a V cut, 4 deep
        y = y0 + d * i
        for x in range(CX - 5 + i, CX + 5 - i): put(x, y, (0, 0, 0, 0))
        put(CX - 6 + i, y, OUT); put(CX + 5 - i, y, OUT)
    put(CX - 1, y0 + d * 4, OUT); put(CX, y0 + d * 4, OUT)
    # stitches either side of the notch
    for sx in (CX - 9, CX + 8):
        put(sx, y0 + d * 3, hexc('c9a46a')); put(sx, y0 + d * 4, hexc('8a6a3a'))

# the page stack under the pages: two paper edges peeking out at the outer sides and the bottom
PX0, PY0, PX1, PY1 = 8, 9, W - 8, H - 9   # paper x 8..311, y 9..190
for i, col in enumerate((STACK, STACK2)):
    d = i + 1
    rect(PX0 - d, PY0 + 2 + d, PX0 - d + 1, PY1 + d - 1, col)          # left outer edge
    rect(PX1 + d - 1, PY0 + 2 + d, PX1 + d, PY1 + d - 1, col)          # right outer edge
    rect(PX0 + 2, PY1 + d - 1, CX - 2, PY1 + d, col)                    # left bottom edge
    rect(CX + 2, PY1 + d - 1, PX1 - 2, PY1 + d, col)                    # right bottom edge
for x in range(PX0 + 4, CX - 3, 3): put(x, PY1 + 1, STACK)           # paper grain in the stack
for x in range(CX + 4, PX1 - 4, 3): put(x, PY1 + 1, STACK)


def page(x0, x1, left):
    rect(x0, PY0, x1, PY1, PAGE)
    for y in range(PY0, PY1):
        for x in range(x0, x1):
            outer = (x - x0) if left else (x1 - 1 - x)
            d = min(y - PY0, PY1 - 1 - y, outer)
            if d == 0: put(x, y, LINE if rnd.random() < .85 else EDGE2)
            elif d == 1: put(x, y, EDGE if rnd.random() < .8 else EDGE2)
            elif d == 2 and rnd.random() < 0.5: put(x, y, EDGE if rnd.random() < .7 else PAGE2)
            elif d <= 6 and rnd.random() < 0.07: put(x, y, PAGE2)
    # worn corners: a nibble out of each outer corner
    cx0 = x0 if left else x1 - 1
    step = 1 if left else -1
    for (cy, dy) in ((PY0, 1), (PY1 - 1, -1)):
        put(cx0, cy, EDGE2)
        put(cx0, cy + dy, LINE); put(cx0 + step, cy, LINE)
    # the gutter: shading toward the spine
    for i, col in enumerate([hexc('cdbb8e'), hexc('d9c9a0'), hexc('e2d4ae'), hexc('e9ddbc'), hexc('eee4c8')]):
        x = (x1 - 1 - i) if left else (x0 + i)
        for y in range(PY0 + 1, PY1 - 1): put(x, y, col)


page(PX0, CX - 1, True)
page(CX + 2, PX1, False)
for y in range(PY0 - 1, PY1 + 2):
    put(CX - 1, y, SPINE); put(CX, y, SPINE_D); put(CX + 1, y, SPINE)

# page curl, bottom right: the corner folds up along a diagonal and shows its pale back; under it, the next page
CURL = 10
for i in range(CURL):
    for j in range(CURL - i):
        put(PX1 - 1 - j, PY1 - 1 - i, STACK if i + j < CURL - 1 else LINE)   # the page beneath, then the fold line
for i in range(CURL - 1):
    for j in range(CURL - 1 - i):
        x, y = PX1 - 1 - (CURL - 1 - i), PY1 - 1 - (CURL - 1 - j)      # the corner mirrored over the fold
        put(x, y, EDGE2 if i == 0 or j == 0 else hexc('fbf6e6'))
for i in range(CURL): put(PX1 - 1 - i, PY1 - 1, STACK2); put(PX1 - 1, PY1 - 1 - i, STACK2)

with open(sys.argv[1], 'wb') as f: f.write(png_bytes(img))

# ---- the ribbons -------------------------------------------------------------------------------------------------------------
# Each bookmark its own colour; grey is only for a locked one (the Guide is rose, not grey: GeneratedAssetsTest.heartBookArt).

RIBBONS = [('village', 'b03a2e'), ('people', '3d6fb0'), ('buildings', '5f8f2f'), ('stores', 'b08a2e'), ('market', '2f8f86'),
           ('members', '7d4fa0'), ('guide', 'cf6a93'), ('locked', '6b6358')]
RW, RH = 30, 16


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c[:3]) + (c[3],)


def ribbon(colour):
    r = new_image(RW, RH)
    base = hexc(colour)
    hi, lo, dark = shade(base, 1.25), shade(base, 0.75), hexc('2a1207')
    for y in range(RH):
        for x in range(RW):
            # a swallowtail: a V cut 4 deep into the free (right) end
            cut = 4 - min(abs(y * 2 + 1 - RH), 8) // 2
            if x >= RW - cut: continue
            edge = y in (0, RH - 1) or x == RW - cut - 1
            if edge: r[y][x] = dark
            elif y == 1: r[y][x] = hi
            elif y == RH - 2: r[y][x] = lo
            elif (x + y) % 7 == 0: r[y][x] = shade(base, 0.92)  # the weave
            else: r[y][x] = base
    return r


if len(sys.argv) > 2:
    for name, colour in RIBBONS:
        with open(sys.argv[2].rstrip('/') + '/ribbon_' + name + '.png', 'wb') as f: f.write(png_bytes(ribbon(colour)))
