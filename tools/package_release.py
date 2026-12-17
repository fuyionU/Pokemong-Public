"""打包同一版本的 Godot 工程、Java 源码与 JAR、启动器、工具和文档。"""
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED, ZIP_STORED
import hashlib
import sys
import plistlib
import re
from starbrook.package_project import private_file, project_files

root = Path(__file__).resolve().parents[1]
def check_sound(game):
    names=game.namelist()
    assert len(game.read('audio/moves.tsv').splitlines())==467
    assert sum(n.startswith('audio/cry/') and n.endswith('.wav') for n in names)==494
    assert sum(n.startswith('audio/music/') and n.endswith('.wav') for n in names)==11
    for row in game.read('audio/moves.tsv').decode().splitlines():
        for k in row.split('\t')[2].split(','):
            if k not in ('cry','follow'):assert game.getinfo('audio/fx/'+k+'.wav').file_size>44

def battle_release():
    """只分发 Java 对战程序、启动脚本和赛制手册。"""
    package = root / 'dist/StarIsles-v2.3-Battle.zip'
    package.parent.mkdir(parents=True, exist_ok=True)
    jar = root / 'build/StarIsles.jar'
    prefix = 'StarIsles/'
    with ZipFile(jar) as game:
        assert b'Implementation-Version: 2.3' in game.read('META-INF/MANIFEST.MF')
        check_sound(game)
        for cls in ('client/FormatView','model/Format','server/Series','server/Room'):
            assert game.getinfo(f'arena/{cls}.class').file_size > 0
        assert not game.testzip()
    paths = [jar, root / 'tools/audio/README.md']
    for folder in ('launch/macos','launch/windows','docs/battle/formats'):
        paths.extend(p for p in sorted((root / folder).iterdir()) if p.is_file() and not p.name.startswith('.') and not private_file(p))
    with ZipFile(package,'w',compression=ZIP_DEFLATED) as out:
        for p in paths:
            out.write(p,prefix+p.relative_to(root).as_posix(),compress_type=ZIP_STORED if p==jar else ZIP_DEFLATED)
        out.writestr(prefix+'开始游戏.txt','完整解压后进入 launch/macos 或 launch/windows，打开「赛制对战」。需要 Java 17 或更高版本。\n'
                    '对战设置版使用 STATE20，请同步更新服务器与客户端。F8 切换静音。直接单人试打请选择「示例练习」。本机两人双打请打开「本机64双打」。\n'
                    '操作和规则见 docs/battle/formats/启动指南.md 与 index.html。\n')
    with ZipFile(package) as z:
        assert not z.testzip()
        assert z.read(prefix+'build/StarIsles.jar') == jar.read_bytes()
        for name in ('赛制对战','64双打练习','本机64双打','打开游戏','局域网服务器','本机双人','本机四人','单打练习','双打练习'):
            assert z.getinfo(prefix+'launch/macos/'+name+'.command').external_attr >> 16 & 0o111
            assert z.getinfo(prefix+'launch/windows/'+name+'.bat').file_size
        print(package,package.stat().st_size,'bytes',len(z.namelist()),'files')


if sys.argv[1:] == ['--battle-only']:
    battle_release()
    sys.exit(0)

project = project_files(root / 'godot')
app = plistlib.loads((root / 'tools/starbrook/Info.plist').read_bytes())
version = app['CFBundleShortVersionString']
if not re.fullmatch(r'\d+\.\d+\.\d+', version) or app['CFBundleVersion'] != version:
    raise ValueError('星涧驿应用版本号不一致')
for file, field, expected in [('project.godot', 'config/version', version),
                              ('export_presets.cfg', 'application/version', version),
                              ('export_presets.cfg', 'application/short_version', version),
                              ('export_presets.cfg', 'application/file_version', version + '.0'),
                              ('export_presets.cfg', 'application/product_version', version + '.0')]:
    if f'{field}="{expected}"' not in project[file].read_text(encoding='utf-8').splitlines():
        raise ValueError(f'{file} 的 {field} 应为 {expected}')
release = root / f'dist/pokepang-{version}.zip'
release.parent.mkdir(exist_ok=True)
prefix = 'Poképong/'
resources = root / 'src/main/resources'
jar = root / 'build/StarIsles.jar'
# 只收录开发、启动和文档需要的文件。历史发布包和素材库独立保管。
paths = [jar, *project.values()] + [root / name for name in (
    'build.sh', 'StarIsles.iml', '.gitignore', 'README.md',
    '.idea/.gitignore', '.idea/encodings.xml',
    '.idea/misc.xml', '.idea/modules.xml',
)]
for folder in ('.run', 'src', 'launch', 'tools', 'docs'):
    for p in (root / folder).rglob('*'):
        if p.is_file() and not private_file(p) and not set(p.parts).intersection({'.DS_Store', '__pycache__'}):
            paths.append(p)
with ZipFile(jar) as game:
    check_sound(game)
    manifest = game.read('META-INF/MANIFEST.MF')
    assert b'Implementation-Version: 2.3' in manifest and b'Main-Class: arena.client.ClientMain' in manifest
    assert b'Implementation-Build: 732' in manifest
    assert len(game.read('roster.tsv').decode().splitlines()) == 733
    model = game.read('arena-intent.bin')
    assert model[:8] == b'ARINT001' and len(model) == 8 + (5_000_000 + 507) * 4
    for component in ('IntentNetwork', 'Search', 'Scout', 'TeamBuilder', 'SetPlanner'):
        assert game.getinfo('arena/server/' + component + '.class').file_size > 0
    for table in ('arena-builder.txt', 'arena-value.txt', 'arena-human.txt', 'arena-teams.txt', 'arena-sets.txt', 'arena-usage.tsv'):
        assert game.getinfo(table).file_size > 0
    for row in (root/'tools/data/unova/item-icons.tsv').read_text(encoding='utf8').splitlines():
        if row.startswith('#'):continue
        index,_,expected,_=row.split('\t')
        assert hashlib.sha256(game.read(f'art/held/{index}.png')).hexdigest()==expected,index
    assert sum(n.startswith('art/party/forms/') and n.endswith('.png') for n in game.namelist()) == 83
    assert {name for name in game.namelist() if name.startswith('art/weather/') and name.endswith('.png')} == {
        f'art/weather/{w}.png' for w in ('sunny','rain','sandstorm','hail','fog')}
    assert all(f'art/landscapes/{n:02}.png' in game.namelist() for n in range(1,21))
    assert len(game.read('second-abilities.tsv').decode().splitlines()) == 261
    assert not game.testzip()
    fx = [line.split('\t') for line in game.read('fx/catalog.tsv').decode().splitlines() if not line.startswith('#')]
    assert len(fx) == 387 and sum(int(row[4]) for row in fx) == 26199
    pages = {f'fx/{row[0]}-{page}.png' for row in fx for page in range(int(row[3]))}
    assert len(pages) == 389 and pages == {n for n in game.namelist() if n.startswith('fx/') and n.endswith('.png')}
    assert all(f'fx/{row[0]}.tsv' in game.namelist() for row in fx)
    for p in paths:
        if p.is_relative_to(resources):
            name = p.relative_to(resources).as_posix()
            assert game.read(name) == p.read_bytes(), f'请重新构建 JAR，资源不一致 {name}'
included = set(paths)
for doc in ('README.md',
            'godot/README.md', 'launch/README.md', 'tools/starbrook/README.md', 'docs/starbrook/README.md'):
    page = root / doc
    for link in re.findall(r'\]\(([^)]*)\)', page.read_text(encoding='utf-8')):
        path = link.split('#', 1)[0]
        if not path or '://' in path:
            continue
        target = (page.parent / path).resolve()
        if target not in included and not any(target in p.parents for p in included):
            raise ValueError(f'{doc} 的链接未打包 {link}')
with ZipFile(release,'w',compression=ZIP_DEFLATED,compresslevel=6) as out:
    for p in sorted(paths):
        name = prefix + p.relative_to(root).as_posix()
        out.write(p, name, compress_type=ZIP_STORED if p==jar else ZIP_DEFLATED)
with ZipFile(release) as out:
    assert len(out.namelist()) == len(set(out.namelist()))
    assert not out.testzip()
    assert out.getinfo(prefix+'godot/launch/macos/星涧驿.command').external_attr >> 16 & 0o111
    for name in ['赛制对战', '64双打练习', '本机64双打', '打开游戏', '单打练习', '双打练习', '本机双人', '本机四人', '局域网服务器']:
        assert out.getinfo(prefix+'launch/macos/'+name+'.command').external_attr >> 16 & 0o111
        assert out.getinfo(prefix+'launch/windows/'+name+'.bat').file_size
print(release,release.stat().st_size,'bytes',len(paths),'files')
with release.open('rb') as f:
    print('sha256',hashlib.file_digest(f,'sha256').hexdigest())

