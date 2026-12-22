"""Draw the animated award medals of the demo as .tgs files (gzipped Lottie).

    python3 Scripts/make_medals.py
"""
import gzip
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MOCK = ROOT / "app/src/mock/assets/mock/award_stickers"
FIXTURE = ROOT / "app/src/test/resources/award_sticker.tgs"
FRAMES = 180

# name: ribbon, rim, face, symbol, points of the star (0 is a circle)
MEDALS = {
    "wings": ("#1E88E5", "#F9A825", "#FFD54F", "#FFFFFF", 8),
    "champion": ("#7E57C2", "#F9A825", "#FFE082", "#7E57C2", 5),
    "bronze": ("#C62828", "#8D5524", "#C98B5B", "#FFE0C2", 5),
    "pioneer": ("#00897B", "#546E7A", "#CFD8DC", "#00897B", 4),
    "deal": ("#EF6C00", "#2E7D32", "#81C784", "#FFFFFF", 6),
    "sharp-eye": ("#3949AB", "#0277BD", "#81D4FA", "#01579B", 0),
}


def still(value):
    return {"a": 0, "k": value}


def moving(*keys):
    """keys: (frame, value) pairs; every segment eases in and out."""
    ease = {"i": {"x": [0.6], "y": [1]}, "o": {"x": [0.4], "y": [0]}}
    return {"a": 1, "k": [{"t": t, "s": v, **ease} for t, v in keys]}


def colour(text):
    return [round(int(text[i:i + 2], 16) / 255, 4) for i in (1, 3, 5)] + [1]


def group(shape, fill, rotation=0, position=(0, 0)):
    return {"ty": "gr", "it": [
        shape,
        {"ty": "fl", "c": still(colour(fill)), "o": still(100), "r": 1},
        {"ty": "tr", "p": still(list(position)), "a": still([0, 0]), "s": still([100, 100]),
         "r": still(rotation), "o": still(100)}]}


def circle(size):
    return {"ty": "el", "p": still([0, 0]), "s": still([size, size])}


def star(points, radius):
    return {"ty": "sr", "sy": 1, "d": 1, "pt": still(points), "p": still([0, 0]), "r": still(0),
            "ir": still(radius * 0.48), "is": still(0), "or": still(radius), "os": still(0)}


def ribbon():
    return {"ty": "rc", "d": 1, "p": still([0, 0]), "s": still([74, 210]), "r": still(10)}


def layer(index, name, shapes, position, scale=None, rotation=None):
    return {"ddd": 0, "ind": index, "ty": 4, "nm": name, "sr": 1, "ip": 0, "op": FRAMES, "st": 0, "bm": 0,
            "ks": {"o": still(100), "r": rotation or still(0), "p": still([*position, 0]),
                   "a": still([0, 0, 0]), "s": scale or still([100, 100, 100])},
            "shapes": shapes}


def medal(name, band, rim, face, symbol, points):
    middle = (256, 306)
    turn = moving((0, [-10]), (45, [10]), (90, [-10]), (135, [10]), (180, [-10]))
    beat = moving((0, [100, 100, 100]), (90, [112, 112, 100]), (180, [100, 100, 100]))
    mark = [group(star(points, 78), symbol)] if points else [group(circle(46), face), group(circle(112), symbol)]
    return {"tgs": 1, "v": "5.5.2", "fr": 60, "ip": 0, "op": FRAMES, "w": 512, "h": 512, "nm": name,
            "ddd": 0, "assets": [], "layers": [
                layer(1, "symbol", mark, middle, scale=beat, rotation=turn),
                layer(2, "disc", [group(circle(228), face), group(circle(276), rim)], middle),
                layer(3, "ribbon", [group(ribbon(), band, 24, (-52, 0)), group(ribbon(), band, -24, (52, 0))],
                      (256, 142))]}


MOCK.mkdir(parents=True, exist_ok=True)
for name, look in MEDALS.items():
    data = gzip.compress(json.dumps(medal(name, *look), separators=(",", ":")).encode(), mtime=0)
    (MOCK / f"medal-{name}.tgs").write_bytes(data)
    if name == "champion":
        FIXTURE.write_bytes(data)
