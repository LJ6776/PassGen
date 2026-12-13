import zlib, struct, math

S = 4  # supersample
N = 432
W = N * S

def lerp(a, b, t): return tuple(int(a[i] + (b[i]-a[i])*t) for i in range(len(a)))
def over(dst, src, a):
    return tuple(int(src[i]*a + dst[i]*(1-a)) for i in range(4))

# 背景渐变
top = (18, 38, 32, 255)
bot = (7, 14, 12, 255)
px = [[(0,0,0,255)]*W for _ in range(W)]
for y in range(W):
    t = y / (W-1)
    c = lerp(top, bot, t)
    row = px[y]
    for x in range(W):
        row[x] = c

def blend(x, y, color, a):
    if 0 <= x < W and 0 <= y < W:
        px[y][x] = over(px[y][x], color, a)

def circle(cx, cy, r, color, ring=None):
    for y in range(int(cy-r-S), int(cy+r+S)+1):
        for x in range(int(cx-r-S), int(cx+r+S)+1):
            d = math.hypot(x-cx, y-cy)
            if ring:
                inner, outer = ring
                if inner <= d <= outer:
                    a = min(1.0, max(0.0, d-inner+0.5)) * min(1.0, max(0.0, outer-d+0.5))
                    blend(x, y, color, a)
            else:
                a = min(1.0, max(0.0, r-d+0.5))
                blend(x, y, color, a)

def rrect(x0, y0, x1, y1, rad, color, glow=False):
    for y in range(int(y0-S), int(y1+S)+1):
        for x in range(int(x0-S), int(x1+S)+1):
            dx = max(x0+rad-x, 0.0, x-(x1-rad))
            dy = max(y0+rad-y, 0.0, y-(y1-rad))
            d = math.hypot(dx, dy)
            a = min(1.0, max(0.0, rad-d+0.5))
            if glow:
                a *= 0.9
            blend(x, y, color, a)

# 顶部柔光
for y in range(W):
    for x in range(W):
        d = math.hypot(x-W*0.32, y-W*0.18)
        if d < W*0.62:
            a = max(0.0, 1-d/(W*0.62))**2 * 0.30
            px[y][x] = over(px[y][x], (52, 211, 153, 255), a)

# 锁钩（环）
circle(W*0.5, W*0.40, W*0.155, (167, 243, 208, 255), ring=(W*0.115, W*0.155))
# 锁体
rrect(W*0.30, W*0.44, W*0.70, W*0.74, W*0.075, (52, 211, 153, 255))
# 锁体高光
rrect(W*0.30, W*0.44, W*0.70, W*0.60, W*0.075, (134, 239, 172, 255), glow=True)
# 锁孔
circle(W*0.5, W*0.575, W*0.037, (6, 20, 15, 255))
rrect(W*0.5-W*0.016, W*0.575, W*0.5+W*0.016, W*0.655, W*0.014, (6, 20, 15, 255))

# 下采样 4x4
out = bytearray()
for y in range(N):
    out.append(0)
    for x in range(N):
        acc = [0,0,0,0]
        for dy in range(S):
            for dx in range(S):
                p = px[y*S+dy][x*S+dx]
                for i in range(4): acc[i] += p[i]
        out += bytes(min(255, acc[i]//(S*S)) for i in range(4))

def chunk(t, data):
    c = struct.pack('>I', len(data)) + t + data
    return c + struct.pack('>I', zlib.crc32(t + data) & 0xffffffff)

png = b'\x89PNG\r\n\x1a\n'
png += chunk(b'IHDR', struct.pack('>IIBBBBB', N, N, 8, 6, 0, 0, 0))
png += chunk(b'IDAT', zlib.compress(bytes(out), 9))
png += chunk(b'IEND', b'')
open('app/src/main/res/mipmap-xxxhdpi/ic_launcher.png','wb').write(png)
print('icon bytes', len(png))
