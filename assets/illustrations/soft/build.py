#!/usr/bin/env python3
# Hand-built "soft silhouette" (style A) empty-state illustrations, 100x100, single colour.
# status-asleep.svg is the Paper-generated original and is not rebuilt here.
# Copy the output into apps/ios/Sources/Resources/Assets.xcassets/status-soft-*.imageset.
import math, os
OUT = os.path.dirname(os.path.abspath(__file__))

def rr(x, y, w, h, r):
    r = min(r, w / 2, h / 2)
    return (f"M{x+r:.2f} {y:.2f}H{x+w-r:.2f}A{r:.2f} {r:.2f} 0 0 1 {x+w:.2f} {y+r:.2f}V{y+h-r:.2f}"
            f"A{r:.2f} {r:.2f} 0 0 1 {x+w-r:.2f} {y+h:.2f}H{x+r:.2f}A{r:.2f} {r:.2f} 0 0 1 {x:.2f} {y+h-r:.2f}"
            f"V{y+r:.2f}A{r:.2f} {r:.2f} 0 0 1 {x+r:.2f} {y:.2f}Z")

def circle(cx, cy, r):
    return f"M{cx-r:.2f} {cy:.2f}A{r:.2f} {r:.2f} 0 1 0 {cx+r:.2f} {cy:.2f}A{r:.2f} {r:.2f} 0 1 0 {cx-r:.2f} {cy:.2f}Z"

def star4(cx, cy, r):
    # soft four-point sparkle
    k = r * 0.28
    return (f"M{cx:.2f} {cy-r:.2f}Q{cx+k:.2f} {cy-k:.2f} {cx+r:.2f} {cy:.2f}Q{cx+k:.2f} {cy+k:.2f} {cx:.2f} {cy+r:.2f}"
            f"Q{cx-k:.2f} {cy+k:.2f} {cx-r:.2f} {cy:.2f}Q{cx-k:.2f} {cy-k:.2f} {cx:.2f} {cy-r:.2f}Z")

def rounded_star(cx, cy, size):
    r = size / 1.902
    c = (cx, cy + r * 0.0955)
    v = [(c[0] + (r if i % 2 == 0 else r * .5) * math.cos(i * math.pi / 5 - math.pi / 2),
          c[1] + (r if i % 2 == 0 else r * .5) * math.sin(i * math.pi / 5 - math.pi / 2)) for i in range(10)]
    def tw(a, b, d):
        l = math.hypot(b[0]-a[0], b[1]-a[1]); return (a[0]+(b[0]-a[0])*d/l, a[1]+(b[1]-a[1])*d/l)
    d = []
    for i, p in enumerate(v):
        cut = r * (0.28 if i % 2 == 0 else 0.07)
        en, ex = tw(p, v[(i+9) % 10], cut), tw(p, v[(i+1) % 10], cut)
        d.append(("M" if i == 0 else "L") + f"{en[0]:.2f} {en[1]:.2f}Q{p[0]:.2f} {p[1]:.2f} {ex[0]:.2f} {ex[1]:.2f}")
    return "".join(d) + "Z"

def bus(x, y, w=64, h=30):
    """Side-view bus body with wheel arches, windows cut out (evenodd), plus wheels."""
    r = h * 0.3; wr = h * 0.24; gap = wr + h * 0.07
    w1, w2 = x + w * 0.24, x + w * 0.76; by = y + h
    body = (f"M{x+r:.2f} {y:.2f}H{x+w-r*1.6:.2f}Q{x+w:.2f} {y:.2f} {x+w:.2f} {y+r*1.8:.2f}V{by-r*0.5:.2f}"
            f"Q{x+w:.2f} {by:.2f} {x+w-r*0.5:.2f} {by:.2f}H{w2+gap:.2f}A{gap:.2f} {gap:.2f} 0 0 0 {w2-gap:.2f} {by:.2f}"
            f"H{w1+gap:.2f}A{gap:.2f} {gap:.2f} 0 0 0 {w1-gap:.2f} {by:.2f}H{x+r*0.5:.2f}Q{x:.2f} {by:.2f} {x:.2f} {by-r*0.5:.2f}"
            f"V{y+r:.2f}Q{x:.2f} {y:.2f} {x+r:.2f} {y:.2f}Z")
    wy, wh = y + h * 0.2, h * 0.32
    ww = (w * 0.78 - 4 * 2.2) / 4
    windows = "".join(rr(x + w * 0.06 + i * (ww + 2.6), wy, ww, wh, 2.2) for i in range(4))
    windshield = rr(x + w * 0.88, wy, w * 0.07, h * 0.5, 2)
    wheels = circle(w1, by, wr) + circle(w1, by, wr * 0.38) + circle(w2, by, wr) + circle(w2, by, wr * 0.38)
    return f'<path fill-rule="evenodd" d="{body}{windows}{windshield}" fill="#000"/><path fill-rule="evenodd" d="{wheels}" fill="#000"/>'

def svg(name, body):
    open(os.path.join(OUT, f"status-{name}.svg"), "w").write(
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100" width="100" height="100">{body}</svg>\n')

# no buses coming: a bus-stop plate (little bus face cut out) on a pole + an empty bench, sparkles
plate = rr(15, 12, 30, 26, 7) + rr(20.5, 17, 19, 8, 3) + circle(24, 31.5, 2.6) + circle(36, 31.5, 2.6)
pole = rr(27.5, 36, 5, 47, 2.5) + rr(21, 81, 18, 5, 2.5)
bench = rr(46, 52, 40, 7, 3.5) + rr(46, 66, 40, 7, 3.5) + rr(50, 58, 4.5, 10, 2) + rr(77.5, 58, 4.5, 10, 2) \
    + rr(50, 71, 4.5, 15, 2.25) + rr(77.5, 71, 4.5, 15, 2.25)
svg("noArrivals", f'<path fill-rule="evenodd" d="{plate}" fill="#000"/><path d="{pole}{bench}" fill="#000"/>'
                  f'<path d="{star4(70, 26, 6)}{star4(82, 37, 3.5)}" fill="#000"/>')

# search, no match: lens ring with a tiny route (two stops) inside, chunky handle
lens = circle(42, 42, 27) + circle(42, 42, 19)
route = rr(31, 40, 22, 4, 2) + circle(31, 42, 4.5) + circle(53, 42, 4.5)
handle = "M61.5 57.5L84 80Q87.5 83.5 84 87Q80.5 90.5 77 87L54.5 64.5Z"
svg("noMatch", f'<path fill-rule="evenodd" d="{lens}" fill="#000"/><path d="{route}{handle}" fill="#000"/>')

# no favourites: the app's rounded star with two sparkles, like the night sky in A
svg("noFavorites", f'<path d="{rounded_star(46, 54, 58)}" fill="#000"/><path d="{star4(80, 22, 7)}{star4(88, 38, 4)}" fill="#000"/>')

# no timetable: a calendar page with binder rings and blank rows cut out
page = rr(16, 20, 68, 66, 12)
rows = "".join(rr(27, 42 + i * 11, w, 5, 2.5) for i, w in enumerate([46, 34, 40]))
rings = rr(31, 12, 7, 16, 3.5) + rr(62, 12, 7, 16, 3.5)
svg("noTimetable", f'<path fill-rule="evenodd" d="{page}{rows}" fill="#000"/><path d="{rings}" fill="#000"/>')

# offline: the side-view bus under a signal that's out (arcs + a small crossed badge)
arcs = "".join(f'<path d="M{40-r*0.87:.2f} {40-r*0.5:.2f}A{r:.2f} {r:.2f} 0 0 1 {40+r*0.87:.2f} {40-r*0.5:.2f}" fill="none" stroke="#000" stroke-width="5" stroke-linecap="round"/>' for r in (9, 18))
dot = circle(40, 39, 3.5)
badge = circle(66, 22, 10)
cross = "M61.8 16.2L60.2 17.8 64.4 22 60.2 26.2 61.8 27.8 66 23.6 70.2 27.8 71.8 26.2 67.6 22 71.8 17.8 70.2 16.2 66 20.4Z"
svg("offline", arcs + f'<path d="{dot}" fill="#000"/><path fill-rule="evenodd" d="{badge}{cross}" fill="#000"/>' + bus(18, 50))
print("ok")
