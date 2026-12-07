#!/usr/bin/env python3
"""Draws the four Adinkra marks used on otumfour.com as plain SVG paths.
Each mark lives in a 120x120 box and is a single-colour stroke (currentColor).
Usage: python3 tools/site/adinkra.py  -> writes docs/assets/svg/<mark>.svg and docs/assets/svg/sprite.svg
"""
import math, pathlib

def f(x): return f"{x:.1f}".rstrip('0').rstrip('.')

def spiral(cx, cy, r0, r1, a0, turns, cw=True, step=4):
    """Points of an Archimedean spiral from radius r0 to r1, starting at angle a0 (degrees, screen coords)."""
    n = max(2, int(abs(turns) * 360 / step))
    pts = []
    for i in range(n + 1):
        t = i / n
        a = math.radians(a0 + (1 if cw else -1) * turns * 360 * t)
        r = r0 + (r1 - r0) * t
        pts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    return pts

def arc(cx, cy, r, a0, a1, step=4):
    n = max(2, int(abs(a1 - a0) / step))
    return [(cx + r * math.cos(math.radians(a0 + (a1 - a0) * i / n)),
             cy + r * math.sin(math.radians(a0 + (a1 - a0) * i / n))) for i in range(n + 1)]

def poly(pts): return "L".join(f"{f(x)},{f(y)}" for x, y in pts)
def mirror_x(pts): return [(120 - x, y) for x, y in pts]
def mirror_y(pts): return [(x, 120 - y) for x, y in pts]

# Sankofa: heart whose lobes curl inward into two spirals ("go back and fetch it")
def sankofa():
    c = (36, 44)
    sp = spiral(c[0], c[1], 24, 6, 180, 1.8, True)      # starts at the lobe's left edge, turns over the top and inward
    left = "M60,110 C42,96 12,70 12,44 L" + poly(sp[1:])
    right = "M60,110 C78,96 108,70 108,44 L" + poly(mirror_x(sp[1:]))
    return [left, right]

# Akoma: the heart ("patience and tolerance")
def akoma():
    return ["M60,106 C34,86 12,68 12,42 C12,24 26,12 40,12 C51,12 58,18 60,27 C62,18 69,12 80,12 C94,12 108,24 108,42 C108,68 86,86 60,106 Z"]

# Dwennimmen: ram's horns, two pairs meeting at the centre ("strength with humility")
def dwennimmen():
    c = (30, 34); r = 22
    sp = spiral(c[0], c[1], r, 6, -90, 1.5, cw=False)
    p0, p1, p2, p3 = (60, 60), (60, 36), (48, c[1] - r), (c[0], c[1] - r)
    bez = []
    for i in range(21):
        t = i / 20
        bez.append(tuple((1-t)**3*p0[k] + 3*(1-t)**2*t*p1[k] + 3*(1-t)*t**2*p2[k] + t**3*p3[k] for k in (0, 1)))
    full = bez + sp[1:]
    return ["M" + poly(p) for p in (full, mirror_x(full), mirror_y(full), mirror_x(mirror_y(full)))]

# Nyansapo: the wisdom knot, one continuous band that crosses itself four times
def nyansapo():
    r = 15; a, b = 45, 75; L, R, T, B = 30, 90, 30, 90
    d = f"M{a},{B}L{a},{T}L" + poly(arc(L, T, r, 0, -270))       # up, round the top-left loop, ends at (30,45)
    d += f"L{R},{a}" + "L" + poly(arc(R, T, r, 90, -180))         # along to the top-right loop, ends at (75,30)
    d += f"L{b},{B}" + "L" + poly(arc(R, B, r, 180, -90))         # down to the bottom-right loop, ends at (90,75)
    d += f"L{L},{b}" + "L" + poly(arc(L, B, r, -90, -360)) + "Z"  # back along to the bottom-left loop, closes at (45,90)
    cross = [(a, a, 'h'), (b, a, 'v'), (b, b, 'h'), (a, b, 'v')]  # which strand passes over at each crossing
    g = 6.2; gaps = []
    for x, y, over in cross:
        h = f"M{x-g},{y}L{x+g},{y}"; v = f"M{x},{y-g}L{x},{y+g}"
        gaps.append((v, h.replace(f"{x-g}", f"{x-g-3}").replace(f"{x+g}", f"{x+g+3}")) if over == 'h' else (h, v.replace(f"{y-g}", f"{y-g-3}").replace(f"{y+g}", f"{y+g+3}")))
    return d, gaps

SW = 5.5
def svg(body, extra=""):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 120 120" fill="none" stroke="currentColor" '
            f'stroke-width="{SW}" stroke-linecap="round" stroke-linejoin="round"{extra}>{body}</svg>')

def paths(ds): return "".join(f'<path d="{d}"/>' for d in ds)

def nyansapo_body():
    d, gaps = nyansapo()
    body = f'<path d="{d}"/>'
    for cut, over in gaps:
        body += f'<path d="{cut}" stroke="var(--gap,#fff)" stroke-width="{SW+2}" stroke-linecap="butt"/>'
        body += f'<path d="{over}" stroke-linecap="butt"/>'
    return body

marks = {
    "sankofa": paths(sankofa()),
    "akoma": paths(akoma()),
    "dwennimmen": paths(dwennimmen()),
    "nyansapo": nyansapo_body(),
}

if __name__ == "__main__":
    root = pathlib.Path(__file__).resolve().parents[2] / "docs" / "assets"
    (root / "svg").mkdir(parents=True, exist_ok=True)
    sprite = '<svg xmlns="http://www.w3.org/2000/svg">'
    for k, v in marks.items():
        (root / "svg" / f"{k}.svg").write_text(svg(v, ' style="color:#111;--gap:#fff"'))
        sprite += f'<symbol id="{k}" viewBox="0 0 120 120">{v}</symbol>'
    sprite += "</svg>"
    (root / "svg" / "sprite.svg").write_text(sprite)
    print("ok", {k: len(v) for k, v in marks.items()})
