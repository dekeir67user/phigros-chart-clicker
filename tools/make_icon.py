import math
import os
import struct
import zlib

S = 3
W = 192
N = W * S
BG = (11, 18, 32)
BLUE = (45, 127, 249)
WHITE = (255, 255, 255)


def seg_dist(px, py, x1, y1, x2, y2):
    dx = x2 - x1
    dy = y2 - y1
    length = dx * dx + dy * dy
    t = 0.0 if length == 0 else max(0.0, min(1.0, ((px - x1) * dx + (py - y1) * dy) / length))
    return math.hypot(px - (x1 + t * dx), py - (y1 + t * dy))


def in_poly(x, y, poly):
    inside = False
    j = len(poly) - 1
    for i in range(len(poly)):
        xi, yi = poly[i]
        xj, yj = poly[j]
        if ((yi > y) != (yj > y)) and (x < (xj - xi) * (y - yi) / (yj - yi) + xi):
            inside = not inside
        j = i
    return inside


FLAG = [(112, 44), (141, 57), (149, 80), (143, 103), (135, 87), (123, 77), (112, 72)]

pixels = []
for yy in range(N):
    row = []
    for xx in range(N):
        x = (xx + 0.5) / S
        y = (yy + 0.5) / S
        c = BG
        d = math.hypot(x - 78, y - 128)
        if 40 <= d <= 46 or 53 <= d <= 57:
            c = BLUE
        if ((x - 78) / 31.0) ** 2 + ((y - 128) / 22.0) ** 2 <= 1.0:
            c = WHITE
        if seg_dist(x, y, 106, 124, 112, 44) <= 4.2:
            c = WHITE
        if in_poly(x, y, FLAG):
            c = WHITE
        row.append(c)
    pixels.append(row)

out = bytearray()
for y in range(N):
    out.append(0)
    for x in range(N):
        out.extend(pixels[y][x])

down = bytearray()
for y in range(W):
    for x in range(W):
        r = g = b = 0
        for dy in range(S):
            for dx in range(S):
                c = pixels[y * S + dy][x * S + dx]
                r += c[0]
                g += c[1]
                b += c[2]
        n = S * S
        down.extend((r // n, g // n, b // n))

by = bytearray()
for y in range(W):
    by.append(0)
    by.extend(down[y * W * 3:(y + 1) * W * 3])


def chunk(kind, data):
    return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xffffffff)


png = b"\x89PNG\r\n\x1a\n"
png += chunk(b"IHDR", struct.pack(">IIBBBBB", W, W, 8, 2, 0, 0, 0))
png += chunk(b"IDAT", zlib.compress(bytes(by), 9))
png += chunk(b"IEND", b"")

target = os.path.join(os.path.dirname(__file__), "..", "res", "drawable", "ic_launcher.png")
os.makedirs(os.path.dirname(target), exist_ok=True)
with open(target, "wb") as f:
    f.write(png)
print(target)
