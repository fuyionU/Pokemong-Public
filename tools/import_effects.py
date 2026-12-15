"""校验并导入审阅过的 387 招。只复制透明 PNG，源帧号用于合并动作轨道。"""
from pathlib import Path
import json
import shutil
import struct
import sys

ROOT = Path(__file__).resolve().parents[1]
SOURCE = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / 'assets/effects/招式特效_387_精修'
OUT = ROOT / 'src/main/resources' / 'fx'


def actor(state):
    echo = state.get("echoX") or [0, 0]
    return (state.get("dx", 0), state.get("dy", 0), state.get("width", 1), state.get("height", 1),
            state.get("light", 1), *echo, state.get("echoAlpha", .35), int(state.get("appearance") == "target"))


def motion(frame):
    copy = frame.get("duplicate", {})
    return (frame.get("dim", 0), frame.get("cameraY", 0), *actor(frame.get("caster", {})),
            *actor(frame.get("target", {})), copy.get("x", 0), copy.get("y", 0), copy.get("alpha", 0))


def sprite(move, frame, dimensions):
    # 能力提示已画入成片。只标注跟随哪一席，不可再用角色轮廓裁一遍。
    anchor = 'AUTO'
    for overlay in move["maskAlternatives"]:
        if overlay["start"] <= frame["i"] <= overlay["end"]:
            anchor = {'caster': 'CASTER', 'target': 'TARGET'}[overlay["mask"]]
    if "sprite" not in frame:
        return (-1, 0, 0, 0, 0, 0, 0, anchor)
    page, x, y, w, h = move["sprites"][frame["sprite"]]
    dx, dy = frame["offset"]
    width, height = dimensions[page]
    assert 0 <= x < x + w <= width and 0 <= y < y + h <= height
    assert 0 <= dx < dx + w <= 256 and 0 <= dy < dy + h <= 144
    return page, x, y, w, h, dx, dy, anchor


def main():
    names = {int(f[0]): f[1] for line in (ROOT / 'src/main/resources/moves.tsv').read_text(encoding='utf-8').splitlines()
             if not line.startswith('#') and (f := line.split('\t'))}
    catalog = ['# 编号 名称 类型 图集数 帧数 时长(ms) 复核']
    pages, timelines = {}, {}
    tracks = 0
    for path in sorted((SOURCE / 'JSON').glob('*.json')):
        move = json.loads(path.read_text(encoding="utf-8"))
        key = move["id"]
        assert key not in timelines and names[key] == move['name'] and move['stage'] == [256, 144]
        assert move.get("pages") and not move["overlays"], f"#{key} 需要带独立透明成片的精修包"
        dimensions = []
        for i, file in enumerate(move["pages"]):
            src = SOURCE / file
            with src.open("rb") as image:
                assert image.read(8) == b'\x89PNG\r\n\x1a\n'
                image.seek(16)
                dimensions.append(struct.unpack(">II", image.read(8)))
            pages[f'{key}-{i}.png'] = src
        frames = move["frames"]
        assert frames and sum(f["ms"] for f in frames) == move["duration"]
        assert [f["i"] for f in frames] == sorted({f["i"] for f in frames})
        poses = None
        if move["kind"] == "动作补效":
            track = json.loads((SOURCE / move["originalTrack"]).read_text(encoding="utf-8"))
            assert track["id"] == key and track["source"] == move["source"]
            poses = {pose["i"]: pose for pose in track["frames"]}
            tracks += 1
        catalog.append('\t'.join(map(str, (key, move["name"], move["kind"], len(dimensions),
                                          len(frames), move["duration"], move["review"]))))
        rows = [f'{len(dimensions)} {len(frames)}']
        for f in frames:
            assert f["ms"] > 0
            fields = sprite(move, f, dimensions)
            if poses is not None:
                fields += motion(poses[f["i"]])
            rows.append('\t'.join(map(str, (f["ms"], *fields))))
        timelines[key] = '\n'.join(rows) + '\n'

    # 不让缺件的增量包覆盖在用资源。
    if len(timelines) != 387 or tracks != 10:
        raise ValueError(f'期望 387 招和 10 条动作轨道，实际 {len(timelines)} 招和 {tracks} 条轨道')
    OUT.mkdir(exist_ok=True)
    for name, src in pages.items():
        shutil.copyfile(src, OUT / name)
    for key, timeline in timelines.items():
        (OUT / f'{key}.tsv').write_text(timeline, encoding='ascii')
    (OUT / 'catalog.tsv').write_text('\n'.join(catalog) + '\n', encoding='utf-8')
    print(f'已导入 {len(timelines)} 招、{len(pages)} 页图集，合并 {tracks} 条动作轨道。')


if __name__ == '__main__':
    main()
