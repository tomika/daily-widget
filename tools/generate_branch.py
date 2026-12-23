"""Generates the drawables of the Blossom style (NatureStyle.kt) into app/src/main/res/drawable.

Run it from the root of the repository: python tools/generate_branch.py

For each season there is a picture (branch_x), its animation (branch_x_play) and the selector that plays the
animation when the picture is released (branch_x_touch). The launcher runs these on its own, without waking the app.
Every animation has to end in the state of the still picture, because its last frame stays on the screen.
"""
import math
import random

OUT = "app/src/main/res/drawable/"
SIZE = 120
ANDROID = 'xmlns:android="http://schemas.android.com/apk/res/android"'
BARK, BARK_LIGHT = "#6B4A2F", "#8A6442"


def n(value):
    text = f"{value:.2f}".rstrip("0").rstrip(".")
    return "0" if text == "-0" else text


def pt(x, y):
    return f"{n(x)},{n(y)}"


def bezier(p, t):
    u = 1 - t
    return tuple(u**3 * p[0][i] + 3 * u * u * t * p[1][i] + 3 * u * t * t * p[2][i] + t**3 * p[3][i] for i in (0, 1))


def tapered(p, start, end, lift=0.0, steps=14):
    """A filled curve that gets thinner; with a lift only its upper edge, for snow."""
    left, right = [], []
    for i in range(steps + 1):
        t = i / steps
        x, y = bezier(p, t)
        x2, y2 = bezier(p, min(1, t + .01))
        x1, y1 = bezier(p, max(0, t - .01))
        length = math.hypot(x2 - x1, y2 - y1)
        nx, ny = -(y2 - y1) / length, (x2 - x1) / length
        if ny > 0:
            nx, ny = -nx, -ny
        w = (start + (end - start) * t) / 2
        wave = .35 * math.sin(i * 2.1) * w / 3
        if lift:
            left.append((x + nx * (w + lift * math.sin(math.pi * t) + .2), y + ny * (w + lift * math.sin(math.pi * t) + .2)))
            right.append((x + nx * w * .3, y + ny * w * .3))
        else:
            left.append((x + nx * (w + wave), y + ny * (w + wave)))
            right.append((x - nx * w, y - ny * w))
    points = left + right[::-1]
    return "M" + "L".join(pt(*q) for q in points) + "Z"


def circle(x, y, r):
    return f"M{pt(x - r, y)}a{n(r)},{n(r)} 0,1 0,{n(2 * r)} 0a{n(r)},{n(r)} 0,1 0,{n(-2 * r)} 0Z"


def shape(x, y, angle, commands):
    """Places a path that is drawn around the origin."""
    c, s = math.cos(math.radians(angle)), math.sin(math.radians(angle))
    out = ""
    for letter, *points in commands:
        out += letter + " ".join(pt(x + a * c - b * s, y + a * s + b * c) for a, b in points)
    return out


def petal(x, y, r, angle):
    return shape(x, y, angle, [("M", (0, 0)), ("C", (-.62 * r, -.3 * r), (-.55 * r, -1.02 * r), (-.14 * r, -r)), ("L", (0, -.86 * r)),
                               ("L", (.14 * r, -r)), ("C", (.55 * r, -1.02 * r), (.62 * r, -.3 * r), (0, 0)), ("Z",)])


def leaf(x, y, r, angle):
    return shape(x, y, angle, [("M", (0, 0)), ("C", (-.55 * r, -.3 * r), (-.42 * r, -.85 * r), (0, -r)),
                               ("C", (.42 * r, -.85 * r), (.55 * r, -.3 * r), (0, 0)), ("Z",)])


def path(data, fill, name=None, alpha=None, indent=2):
    pad = "    " * indent
    extra = (f'\n{pad}    android:name="{name}"' if name else "") + (f'\n{pad}    android:fillAlpha="{alpha}"' if alpha is not None else "")
    return f'{pad}<path{extra}\n{pad}    android:fillColor="{fill}"\n{pad}    android:pathData="{data}" />\n'


def group(name, x, y, content, indent=2, extra=""):
    pad = "    " * indent
    return (f'{pad}<group\n{pad}    android:name="{name}"{extra}\n{pad}    android:pivotX="{n(x)}"\n{pad}    android:pivotY="{n(y)}">\n'
            f'{content}{pad}</group>\n')


def animate(prop, frames, easing="@android:interpolator/fast_out_slow_in"):
    """frames: (time in ms, value), the first one at the start of the movement."""
    out = ""
    for (t0, v0), (t1, v1) in zip(frames, frames[1:]):
        delay = f'\n                    android:startOffset="{t0}"' if out == "" and t0 else ""
        out += (f'                <objectAnimator{delay}\n                    android:duration="{t1 - t0}"\n'
                f'                    android:interpolator="{easing}"\n                    android:propertyName="{prop}"\n'
                f'                    android:valueFrom="{n(v0)}"\n                    android:valueTo="{n(v1)}"\n'
                f'                    android:valueType="floatType" />\n')
    return f'            <set android:ordering="sequentially">\n{out}            </set>\n'


def target(name, *animations):
    return (f'    <target android:name="{name}">\n        <aapt:attr name="android:animation">\n        <set>\n'
            + "".join(animations) + "        </set>\n        </aapt:attr>\n    </target>\n")


MAIN = ((126, 5), (92, 20), (62, 4), (14, 30))
TWIGS = [((84, 12.5), (72, 24), (66, 30), (58, 44)), ((54, 14.6), (44, 8), (38, 6), (30, 5)), ((104, 12), (100, 26), (96, 34), (94, 46)),
         ((36, 21), (30, 30), (26, 36), (25, 44))]
# Position and size along the branch.
SPOTS = [(14, 30, 8), (30, 6, 7), (58, 45, 8.5), (94, 47, 7.5), (44, 17, 7), (70, 12, 9), (72, 27, 6.5), (25, 45, 6.5), (100, 29, 6.5), (106, 8, 8)]


def branch(rnd):
    out = "".join(path(tapered(t, 2.6, 1), BARK, indent=3) for t in TWIGS)
    out += path(tapered(MAIN, 7.5, 1.8), BARK, indent=3)
    lighter = tuple((x, y - .9) for x, y in MAIN)
    return out + path(tapered(lighter, 2, .4), BARK_LIGHT, indent=3)


def blossom(index, x, y, r, colors, heart, stamen):
    out = "".join(path(petal(x, y, r, k * 72 + index * 23), colors[index % len(colors)], indent=4) for k in range(5))
    out += path(circle(x, y, r * .26), heart, indent=4)
    out += path("".join(circle(x + math.cos(k * 1.2566 + index) * r * .4, y + math.sin(k * 1.2566 + index) * r * .4, r * .07) for k in range(5)), stamen, indent=4)
    return group(f"spot{index}", x, y, out, 3)


def cluster(index, x, y, r, colors, rnd):
    out = ""
    for k in range(5):
        angle = 180 + (k - 2) * 52 + rnd.uniform(-14, 14)
        out += path(leaf(x, y, r * rnd.uniform(1.15, 1.6), angle), rnd.choice(colors), indent=4)
    return group(f"spot{index}", x, y, out, 3)


def falling(rnd, count, draw, colors, starts=None):
    """Pieces that are invisible until the animation; returns their picture and their movement."""
    picture, moves = "", ""
    for i in range(count):
        x, y = starts[i % len(starts)][:2] if starts else (rnd.uniform(6, 114), rnd.uniform(-2, 14))
        x, y = x + rnd.uniform(-5, 5), y + rnd.uniform(0, 5)
        picture += group(f"fall{i}", x, y, path(draw(x, y, rnd), colors[i % len(colors)], f"piece{i}", 0, 3), 2)
        start, length = rnd.randint(80, 900), rnd.randint(1500, 2300)
        drop, sway = SIZE + 4 - y, rnd.uniform(5, 13) * rnd.choice((-1, 1))
        third = length // 3
        moves += target(f"fall{i}",
                        animate("translateY", [(start, 0), (start + length, drop), (start + length + 10, 0)], "@android:anim/linear_interpolator"),
                        animate("translateX", [(start, 0), (start + third, sway), (start + 2 * third, -sway * .6), (start + length, sway * .7),
                                               (start + length + 10, 0)], "@android:anim/accelerate_decelerate_interpolator"),
                        animate("rotation", [(start, 0), (start + length, rnd.choice((-1, 1)) * rnd.uniform(160, 420)), (start + length + 10, 0)],
                                "@android:anim/linear_interpolator"))
        moves += target(f"piece{i}", animate("fillAlpha", [(start, 0), (start + 150, 1), (start + length - 350, 1), (start + length, 0)],
                                             "@android:anim/linear_interpolator"))
    return picture, moves


def butterfly(x, y):
    wing = lambda side: (path(petal(x, y, 8, side * 48), "#F2A33A", indent=4) + path(petal(x, y, 5.6, side * 118), "#E8842B", indent=4)
                         + path(circle(x + side * 4.2, y - 3.9, 1.1), "#FFF3DC", indent=4))
    body = path(shape(x, y, 0, [("M", (-.7, -3.4)), ("L", (.7, -3.4)), ("L", (.45, 4.2)), ("L", (-.45, 4.2)), ("Z",)]), "#4A3323", indent=3)
    picture = group("fly", x, y, group("wingLeft", x, y, wing(-1), 3) + group("wingRight", x, y, wing(1), 3) + body)
    beats = [(i * 130, 1 if i % 2 == 0 else .25) for i in range(21)]
    route = [(0, 0, 0), (500, -22, 22), (1050, 14, 44), (1600, 36, 20), (2100, 16, -6), (2600, 0, 0)]
    moves = target("wingLeft", animate("scaleX", beats)) + target("wingRight", animate("scaleX", beats))
    ease = "@android:anim/accelerate_decelerate_interpolator"
    moves += target("fly", animate("translateX", [(t, a) for t, a, _ in route], ease), animate("translateY", [(t, b) for t, _, b in route], ease),
                    animate("rotation", [(0, 0), (500, -24), (1050, 18), (1600, 26), (2100, -14), (2600, 0)], ease))
    return picture, moves


def season(name):
    rnd = random.Random(name)
    inside, outside, moves = branch(rnd), "", ""
    if name == "spring":
        pinks = ["#F6B3C8", "#FBD0DC", "#F39DB8"]
        inside += "".join(path(leaf(x, y, 7, a), g, indent=3) for x, y, a, g in
                          [(38, 9, 20, "#9CBF6B"), (62, 38, 200, "#86AF58"), (84, 14, 160, "#9CBF6B"), (20, 26, -60, "#86AF58"), (97, 38, 120, "#9CBF6B")])
        inside += "".join(path(circle(x, y, 1.9), "#E77E9F", indent=3) for x, y in [(50, 9), (64, 34), (33, 27), (88, 20), (96, 22), (22, 39)])
        inside += "".join(blossom(i, x, y, r, pinks, "#D65A80", "#F2C14E") for i, (x, y, r) in enumerate(SPOTS))
        # A fifth of a turn brings the five petals back to where they were.
        for i in range(len(SPOTS)):
            t = 60 * i
            moves += target(f"spot{i}", *(animate(p, [(t, 1), (t + 220, .55), (t + 620, 1.22), (t + 900, 1)]) for p in ("scaleX", "scaleY")),
                            animate("rotation", [(t, 0), (t + 900, 72)]))
        outside, fall = falling(rnd, 14, lambda x, y, r: petal(x, y, 5.5, r.uniform(0, 360)), pinks, SPOTS)
        moves += fall
    elif name == "summer":
        inside += "".join(cluster(i, x, y, r, ["#6FA045", "#85B455", "#588A38"], rnd) for i, (x, y, r) in enumerate(SPOTS))
        inside += "".join(blossom(20 + i, x, y, 6, ["#FFFDF6"], "#F0B93A", "#E39A2B") for i, (x, y) in enumerate([(66, 17), (28, 12), (98, 38), (60, 50)]))
        outside, moves = butterfly(48, 27)
    elif name == "autumn":
        reds = ["#D9622B", "#E89A35", "#B8432A", "#EFBE4E"]
        inside += "".join(cluster(i, x, y, r, reds, rnd) for i, (x, y, r) in enumerate(SPOTS))
        outside, moves = falling(rnd, 12, lambda x, y, r: leaf(x, y, 9.5, r.uniform(0, 360)), reds, SPOTS)
    else:
        inside += "".join(path(tapered(t, 2.6, 1, 1.1), "#D3E3F0", indent=3) for t in TWIGS) + path(tapered(MAIN, 7.5, 1.8, 2.2), "#D3E3F0", indent=3)
        for i, (x, y, r) in enumerate(SPOTS):
            berries = "".join(path(circle(x + a, y + b, 2.7), c, indent=4) for a, b, c in [(-2.6, 1, "#B3262B"), (2.4, .4, "#C9353A"), (0, 4, "#D8474B")])
            inside += group(f"spot{i}", x, y - 3, berries + path(circle(x - 1.2, y + 3.2, .7), "#F3B5B5", indent=4), 3)
        outside, moves = falling(rnd, 22, lambda x, y, r: circle(x, y, r.uniform(1.1, 2.3)), ["#B9D2E6", "#CFE0EE"])
    if name != "spring":
        for i in range(len(SPOTS)):
            t = 30 * i
            moves += target(f"spot{i}", animate("rotation", [(t, 0), (t + 160, 13), (t + 400, -11), (t + 640, 7), (t + 880, 0)],
                                                "@android:anim/accelerate_decelerate_interpolator"))
    moves = target("branch", animate("rotation", [(0, 0), (260, -3.2), (720, 2.2), (1200, -1.1), (1700, 0)],
                                     "@android:anim/accelerate_decelerate_interpolator")) + moves
    note = "<!-- Generated by tools/generate_branch.py -->\n"
    head = '<?xml version="1.0" encoding="utf-8"?>\n' + note
    save(f"branch_{name}", head + f'<vector {ANDROID}\n    android:width="{SIZE}dp"\n    android:height="{SIZE}dp"\n    android:viewportWidth="{SIZE}"\n'
         f'    android:viewportHeight="{SIZE}">\n' + group("branch", 122, 6, inside, 1) + outside + "</vector>\n")
    save(f"branch_{name}_play", head + f'<animated-vector {ANDROID}\n    xmlns:aapt="http://schemas.android.com/aapt"\n'
         f'    android:drawable="@drawable/branch_{name}">\n{moves}</animated-vector>\n')
    save(f"branch_{name}_touch", head + f'''<animated-selector {ANDROID}>
    <item
        android:id="@+id/touch_down"
        android:drawable="@drawable/branch_{name}"
        android:state_pressed="true" />
    <item
        android:id="@+id/touch_up"
        android:drawable="@drawable/branch_{name}" />
    <transition
        android:drawable="@drawable/branch_{name}_play"
        android:fromId="@id/touch_down"
        android:toId="@id/touch_up" />
</animated-selector>
''')


def wood_slice():
    rnd = random.Random("wood")
    waves = [(k, rnd.uniform(.004, .016) , rnd.uniform(0, 6.28)) for k in range(2, 9)]

    def ring(radius, cx=50, cy=50, rough=1.0):
        points = []
        for i in range(48):
            a = i / 48 * 2 * math.pi
            r = radius * (1 + rough * sum(w * math.sin(k * a + p) for k, w, p in waves))
            points.append((cx + r * math.cos(a), cy + r * math.sin(a)))
        return "M" + "L".join(pt(*q) for q in points) + "Z"

    out = path(ring(48, rough=1.5), "#4F3320", indent=1) + path(ring(45.6, rough=1.3), "#7B5534", indent=1) + path(ring(43, rough=1.1), "#EBCFA0", indent=1)
    for radius, color, width in [(39.5, "#D9B47C", 1.1), (35, "#DDBB86", .8), (31.5, "#D3AB70", 1.2), (26.5, "#DDBB86", .8), (22.5, "#D6B078", 1),
                                 (17.5, "#DDBB86", .8), (13, "#D3AB70", 1), (8, "#D6B078", .9), (3.5, "#C99C5E", 1)]:
        shift = (43 - radius) / 43
        out += (f'    <path\n        android:pathData="{ring(radius, 50 + 2.2 * shift, 50 - 1.6 * shift)}"\n        android:strokeColor="{color}"\n'
                f'        android:strokeWidth="{width}" />\n')
    for a, r0, r1 in [(.5, 30, 42), (2.3, 34, 42.5), (4.3, 25, 42)]:
        out += path(f"M{pt(50 + r0 * math.cos(a), 50 + r0 * math.sin(a))}L{pt(50 + r1 * math.cos(a - .025), 50 + r1 * math.sin(a - .025))}"
                    f"L{pt(50 + r1 * math.cos(a + .025), 50 + r1 * math.sin(a + .025))}Z", "#A87B47", indent=1)
    save("wood_slice", '<?xml version="1.0" encoding="utf-8"?>\n<!-- Generated by tools/generate_branch.py -->\n'
         f'<vector {ANDROID}\n    android:width="100dp"\n    android:height="100dp"\n    android:viewportWidth="100"\n    android:viewportHeight="100">\n{out}</vector>\n')


def save(name, content):
    with open(f"{OUT}{name}.xml", "w", encoding="utf-8", newline="\n") as file:
        file.write(content)


for each in ("spring", "summer", "autumn", "winter"):
    season(each)
wood_slice()
