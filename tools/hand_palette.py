"""손 팔레트 그림을 Paint 리소스팩에 넣는다: python hand_palette.py <들어온 팩.zip> <나갈 팩.zip>
판은 128x72픽셀이고 한 블록이 64픽셀이다 (HandPaletteBoard.java의 자리와 같다)."""
import colorsys, io, json, os, sys, zipfile
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
dump = lambda v: json.dumps(v, separators=(",", ":")).encode()
png = lambda i: (lambda b: (i.save(b, "PNG"), b.getvalue())[1])(io.BytesIO())


def files():
    out = {}
    im = Image.new("RGBA", (256, 256), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
    at = lambda x0, y0, x1, y1: (round(x0 * 2), round(y0 * 2), round(x1 * 2) - 1, round(y1 * 2) - 1)
    d.rounded_rectangle(at(0, 0, 128, 72), 6, fill=(35, 37, 43, 255), outline=(92, 97, 110, 255), width=2)
    for a in ((3, 3, 85, 53), (87, 3, 97, 53), (99, 3, 125, 21)): d.rectangle(at(*a), fill=(14, 15, 18, 255))
    for y in range(96):
        for x in range(160): im.putpixel((8 + x, 8 + y), tuple(round(v * 255) for v in colorsys.hsv_to_rgb((x + .5) / 160, 1 - y / 95, 1)) + (255,))
        d.line((0, 150 + y, 15, 150 + y), fill=(round(255 * (1 - y / 95)),) * 3 + (255,))
    d.rectangle((32, 150, 63, 181), fill=(255,) * 4)
    ring = Image.new("RGBA", (32, 32), (0, 0, 0, 0)); q = ImageDraw.Draw(ring)
    q.rectangle((0, 0, 31, 31), outline=(16, 16, 18, 255), width=6); q.rectangle((2, 2, 29, 29), outline=(255,) * 4, width=3)
    panels, sizes = (Image.open(os.path.join(HERE, "hand_palette", f"palette_{n}.png")).convert("RGBA") for n in ("panels", "sizes"))
    strip = Image.new("RGBA", (512, 256), (0, 0, 0, 0)); strip.paste(panels.crop((5, 3, 281, 33)), (0, 0)); strip.paste(sizes, (0, 64))
    for n, i in (("hand_palette", im), ("hand_palette_mark", ring), ("hand_palette_strip", strip)): out[f"assets/paint/textures/item/{n}.png"] = png(i)
    # (반 바퀴 돌아서 보이므로 앞면이 모델의 북쪽이고 왼쪽이 모델의 동쪽이다.)
    def quad(x0, y0, x1, y1, z, uv, tint=None, texture="#t"):
        face = {"uv": uv, "texture": texture}
        if tint is not None: face["tintindex"] = tint
        return {"from": [24 - x1 / 4, 17 - y1 / 4, z], "to": [24 - x0 / 4, 17 - y0 / 4, z], "faces": {"north": face}}
    white = [2.1, 9.5, 3.9, 11.2]
    parts = [quad(0, 0, 128, 72, 8, [0, 0, 16, 9]), quad(88, 4, 96, 52, 7.95, [0, 9.375, 1, 15.375], 0), quad(100, 4, 124, 20, 7.95, white, 1)]
    parts += [quad(100 + 8.5 * (n % 3), 24 + 10 * (n // 3), 107 + 8.5 * (n % 3), 32 + 10 * (n // 3), 7.95, white, 2 + n) for n in range(9)]
    parts.append(quad(4.2, 56, 4.2 + 276 * 13 / 30, 69, 7.95, [0, 0, 276 / 32, 30 / 16], None, "#s"))
    # 아이템은 면이 향한 쪽으로 그늘이 진다. 50도 눕혀 두면 위를 향한 면으로 치고, 세우는 것은 HandPaletteBoard.lit()이 한다.
    # 그때 겹친 칸이 밀리지 않게 칸 사이도 좁힌다.
    def lean(e): return {**e, **{k: e[k][:2] + [round(8 - (8 - e[k][2]) * .4, 3)] for k in ("from", "to")}, "rotation": {"origin": [8, 8, 8], "axis": "x", "angle": 50}}
    model = lambda t, e: dump({"textures": {"t": f"paint:item/{t}", "s": "paint:item/hand_palette_strip", "particle": f"paint:item/{t}"}, "elements": [lean(q) for q in e]})
    whole = lambda uv: [{"from": [0, 0, 8], "to": [16, 16, 8], "faces": {"north": {"uv": uv, "texture": "#t"}}}]
    item = lambda n, **k: dump({"model": {"type": "minecraft:model", "model": f"paint:item/{n}", **k}})
    out["assets/paint/models/item/hand_palette.json"] = model("hand_palette", parts)
    out["assets/paint/items/hand_palette.json"] = item("hand_palette", tints=[{"type": "minecraft:custom_model_data", "index": n, "default": 0xFFFFFF} for n in range(11)])
    out["assets/paint/models/item/hand_palette_mark.json"] = model("hand_palette_mark", whole([0, 0, 16, 16]))
    out["assets/paint/items/hand_palette_mark.json"] = item("hand_palette_mark")
    for n in range(24):
        x, y = n % 4 * 110, 64 + n // 4 * 22
        out[f"assets/paint/models/item/hand_palette_size_{n + 1}.json"] = model("hand_palette_strip", whole([x / 32, y / 16, (x + 110) / 32, (y + 22) / 16]))
        out[f"assets/paint/items/hand_palette_size_{n + 1}.json"] = item(f"hand_palette_size_{n + 1}")
    # 핫바에서는 그대로 보이고, 손에 들면 판을 가리므로 안 보인다.
    out["assets/paint/items/palette_held.json"] = dump({"model": {"type": "minecraft:select", "property": "minecraft:display_context", "cases": [{"when": ["gui", "ground", "fixed", "thirdperson_righthand", "thirdperson_lefthand"], "model": {"type": "minecraft:model", "model": "paint:item/palette"}}], "fallback": {"type": "minecraft:empty"}}})
    return out


if __name__ == "__main__":
    new = files()
    with zipfile.ZipFile(sys.argv[1]) as a, zipfile.ZipFile(sys.argv[2], "w", zipfile.ZIP_DEFLATED) as b:
        for n in a.namelist():
            if n not in new and not n.endswith("/"): b.writestr(a.getinfo(n), a.read(n))
        for n, v in sorted(new.items()): b.writestr(n, v)
    print(len(new), "files put into", sys.argv[2])
