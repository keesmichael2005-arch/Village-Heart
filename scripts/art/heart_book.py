"""Draws the Heart book spread (320 x 200) as pixel art. Pure Python, no packages.
Run: ~/.local/bin/debbie-run --quick python3 -I scripts/art/heart_book.py src/main/resources/assets/villageheart/textures/gui/heart_book.png
"""
import random, struct, sys, zlib

W, H = 320, 200
img = [[(0, 0, 0, 0) for _ in range(W)] for _ in range(H)]
rnd = random.Random(7)

def hexc(h, a=255):
    h = h.lstrip('#'); return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)

def put(x, y, c):
    if 0 <= x < W and 0 <= y < H: img[y][x] = c

def rect(x0, y0, x1, y1, c):
    for y in range(y0, y1):
        for x in range(x0, x1): put(x, y, c)

OUT = hexc('2a1207'); COV = hexc('6b2f14'); COV_HI = hexc('86401d'); COV_LO = hexc('4d210c')
PAGE = hexc('f4ecd4'); PAGE2 = hexc('ebe0c0'); EDGE = hexc('dccb9f'); EDGE2 = hexc('c9b385'); LINE = hexc('a88a5c')
SPINE = hexc('8c6a44'); SPINE_D = hexc('5e4329')

def rounded(x0, y0, x1, y1, r, c):
    for y in range(y0, y1):
        for x in range(x0, x1):
            dx = max(x0 + r - x, 0, x - (x1 - 1 - r)); dy = max(y0 + r - y, 0, y - (y1 - 1 - r))
            if dx * dx + dy * dy <= r * r + 1: put(x, y, c)

# cover: outline, fill, bevel
rounded(0, 2, W, H - 2, 7, OUT)
rounded(1, 3, W - 1, H - 3, 6, COV)
for x in range(6, W - 6): put(x, 4, COV_HI); put(x, H - 5, COV_LO)
for y in range(8, H - 8): put(2, y, COV_HI); put(W - 3, y, COV_LO)
# leather speckle
for _ in range(500):
    x, y = rnd.randrange(3, W - 3), rnd.randrange(5, H - 5)
    if img[y][x] == COV: put(x, y, COV_LO if rnd.random() < .6 else COV_HI)
# spine notches top and bottom
cx = W // 2
for (yy, d) in ((0, 1), (H - 1, -1)):
    for i in range(4):
        rect(cx - 6 + i, yy + d * i if d > 0 else yy - i, cx + 6 - i, (yy + d * i if d > 0 else yy - i) + 1, OUT if i == 0 else COV)

# pages
PX0, PY0, PX1, PY1 = 8, 9, W - 8, H - 9
def page(x0, x1, left):
    rect(x0, PY0, x1, PY1, PAGE)
    # worn edge band: 3px, ragged
    for y in range(PY0, PY1):
        for x in range(x0, x1):
            outer = (x - x0) if left else (x1 - 1 - x)
            d = min(y - PY0, PY1 - 1 - y, outer)
            if d == 0: put(x, y, LINE)
            elif d <= 2 and rnd.random() < (0.9 if d == 1 else 0.45): put(x, y, EDGE if rnd.random() < .7 else EDGE2)
            elif d <= 5 and rnd.random() < 0.08: put(x, y, PAGE2)
    # page stack lines on the outer edge
    sx = x0 - 1 if left else x1
    for y in range(PY0 + 2, PY1 - 2):
        put(sx, y, EDGE2); put(sx - 1 if left else sx + 1, y, LINE if y % 2 else EDGE2)
    # spine shading toward the middle
    for i, col in enumerate([hexc('d8c79b'), hexc('e2d3ab'), hexc('e9dcb8'), hexc('eee3c6')]):
        x = (x1 - 1 - i) if left else (x0 + i)
        for y in range(PY0 + 1, PY1 - 1): put(x, y, col)
page(PX0, cx - 1, True)
page(cx + 1, PX1, False)
for y in range(PY0 - 1, PY1 + 1): put(cx - 1, y, SPINE); put(cx, y, SPINE_D); put(cx + 1, y, SPINE)
# page curl, bottom-right
for i in range(9):
    for j in range(9 - i):
        x, y = PX1 - 2 - j, PY1 - 2 - i
        put(x, y, hexc('fbf6e6') if j + i < 7 else LINE)
for i in range(9): put(PX1 - 2 - (8 - i), PY1 - 2 - i, LINE)

raw = b''.join(b'\x00' + b''.join(bytes(p) for p in row) for row in img)
def chunk(t, d): return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)
png = b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', W, H, 8, 6, 0, 0, 0)) + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b'')
open(sys.argv[1], 'wb').write(png)
