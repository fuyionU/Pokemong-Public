# 星涧驿三维场景与审阅资料重建

已有本地 Godot 工程可以直接运行。[操作与回归](../../godot/README.md) 中的命令无需 Blender。下述步骤用于修改三维源稿与重新采集画面。

## 竞技场专列

列车双门、站台和石阶由 [make_town.py](make_town.py) 生成。重建时用 `sh tools/starbrook/build.sh --from-models`。打包应用前先运行 `sh build.sh test build/screenshots`。预览脚本把 JAR 放入应用的 `Contents/Resources`，并对打包结果执行乘车测试。

场馆来自同一工作区的「星弧竞技场-II/漫游」。在副本中运行 `godot --headless --path godot --script "$PWD/tools/starbrook/import_court.gd" -- "/路径/星弧竞技场-II/漫游"`，用 [导入器](import_court.gd) 把 court.json、court.bin 与贴图合入 `godot/arena/court.scn`。读取旧版模型时，导入器跳过中场红白图案和两侧站位圈，保留完整的地面、边线和计时屏。同步复查场馆的 `制作/sources.json`。运行时无需访问原目录。星涧驿预留了训练家背影的四张横条，更新角色时同步检查 `src/main/resources/art/starbrook/` 与 `godot/art/cast/` 的同名文件。

场馆共 154 个网格。八面场边锦旗分两批导出，旗杆仍归入黄铜批次。改动「星弧竞技场-II/制作/borders.py」时，同时核对漫游目录与 [Godot 旗面材质](../../godot/arena/pennant.gdshader) 的波形、周期和 UV 约定，确保导入后的旗顶 V 为 0，旗尾 V 为 1。两处着色器内容应一致。检查[场边视角](../../docs/starbrook/express/pennants.png)与[动画](../../docs/starbrook/express/pennants.mp4)。

## 人物导入与对话

从开发根目录运行 `python3 tools/starbrook/import_cast.py`，再用 Godot 4.8 执行 `--headless --path godot --import`。脚本比对[档案表](../data/宝可梦黑白_147人物档案.csv)的 147 个素材 ID 与地图清单，选取具名独立人物，生成 [cast.gd](../../godot/actors/cast.gd)，复制 10 张横条和 4 张特写并更新[来源](../../godot/art/sources.json)。先在副本复查差异，保留来源库。项目的地图索引将天桐与寇恩对调，天桐使用与绿色头发特写相符的 `cress_sheet.png`（原始索引 `leader1c`，正面第 2 帧，从 0 计）。保留逻辑 ID `cilan`。黑连、白露的纵向迈步帧以第 31 行为鞋底，其余玩家帧为第 30 行。

[台词](../../godot/actors/stories.gd)按《黑／白》的经历单独编写，原始档案不进入游戏包。修改时核对角色在此时认识谁、经历过什么，不预设玩家的初始伙伴或版本。运行 [verify_lobby.gd](../../godot/tests/verify_lobby.gd) 检查 24 组角色的开场、96 条分支和 96 条重访接话、换人记忆与像素字宽，再按[操作与回归](../../godot/README.md)检查实机。走路与提灯检查覆盖四位玩家。

## 从布景生成 Godot 场景

在开发根目录执行。macOS 上使用 Blender 5.3.1 自带的 Python 和 NumPy、Godot 4.8、rsync。可用环境变量 GODOT、BLENDER 指定可执行文件。所有生成物写入新建的 build/starbrook.* 目录。

    sh tools/starbrook/build.sh

默认读取本地 `assets/planning/starbrook/Starbrook-Rail.blend`。原始 III、IIIb 和 IIIc 均保留。也可以把修改过的 .blend 绝对路径作为第一个参数。原稿内嵌 20 张建筑纹理。静态布景含 3 个地标建筑、街区网格、13 组火焰及独立提灯、水车和列车。演员、河面、时钟指针、后期、取景与交互在 Godot 中创建。源稿的活动相机、太阳、世界背景、点光和发光强度会随布景导出。Godot 运行时无需 Blender。

1. [export_set.py](export_set.py) 读取标记过的布景，按分区和用途打包顶点、法线、原 UV、各面尺寸与材质编号。CUSTOM0 用两个半精度通道保存发光强度和粗糙度，保留最高 27 的原始发光值。坐标从东、北、上转为 Godot 的 X、Y、Z = 东、上、南，并翻转三角形绕序。中间流 set.bin 与 set.json 以及贴图副本仅用于本次转换。
2. [pack_set.gd](pack_set.gd) 将数据写为 map/starbrook.scn，保留 ShaderMaterial、活动物件和灯位。暂存工程会先导入贴图，再运行转换。打包时核对 Blender 五处地标的投影。[场景检查](../../godot/tests/verify_set.gd) 核对模型、纹理、光源、材质通道和源文件 SHA-256，随后检查时间与通行。用 F5 检查遮挡和光影，再同步经过核对的场景、贴图和碰撞参数。
3. 对现有网格改形时，保留物件名、材质上的 paint 和 family 属性，以及场景中的 starbrook_lights 与 starbrook_fires 数据。火盆位置和灯位需同步。工具读取当前帧求值后的网格，应用世界变换和法线逆转置。保留原稿的透视相机、无偏移的 16∶9 画幅、Sun 和 Background 节点。灯光从实际点光物件导入，starbrook_lights 保留为历史数据。经典和 Blender 光照都从实际点光构建，V 键只切换光色、亮度、材质和后期。调整台面或障碍物后，记得改 [walkways.gd](../../godot/map/walkways.gd)。

IIId 的轨后树用和站前相同的 `oak()` 生成，每棵独立分组。修改轨旁布景后，导出器按列车沿 X 轴完整移动的截面检查静态物件，逐面筛查，不依赖发车时的一帧。树叶南北方向的 9 毫米摆幅计入余量。火盆根节点保留 `brazier_scale` 尺寸。Blender 中的火焰只用于静态预览。Godot 以火盆位置为原点，在固定空间中采样向上运动的三维噪声。火星和灯光共用场景时间。

## 磨坊与火盆

磨坊的水车、前后轴座、桥侧木架和靠岸石墩均由 [make_town.py](make_town.py) 放置。轴心以 Blender 的 `wx, wy, wz` 为准。固定支架单独导出为 `MillFrame`，与旋转的 `Wheel` 同级。轴穿过两个中空轴套，不能将支架并入旋转网格。更改后用 [verify_set.gd](../../godot/tests/verify_set.gd) 检查轴套内径、转轴外径、承重桩、叶片入水深度和轮缘净距，再以第 9 机位检查桥灯是否遮挡轮心。火盆的发光半径按火盆尺寸缩放，检查时在西阶和东阶切换两种光照。参考[白天](../../docs/starbrook/lobby/mill-frame/day.png)和[深夜](../../docs/starbrook/lobby/torch.png)实机图。

## 阴影检查

街道和站前广场按 6 米分块，保留所有三角形。Godot 里的不透明物体把同一个 Mesh 交给只画深度的子节点。这个节点随父物件移动，共用树叶位移函数。带镂空贴图的建筑和人物仍按纹理轮廓投影。仅玩家镜头对挡住角色的屋顶做局部淡化。

[相机](../../godot/system/camera_rig.gd) 从实际行走位移推算前方 0.48 秒的机位。[灯光](../../godot/system/lighting.gd) 用当前和预测机位的视锥面检查整盏灯的影响球体，进入和退出分别留 0.6 与 1.8 米余量，避免在边缘来回切换。光源不按角色距离排名。8192 像素阴影图集分成 256 个等大的 512 像素区域。太阳与月亮使用 4096 像素的四级联阴影，步行与全景的范围分别为 136 米与 185 米。

更改镜头、路线或地图边界后运行 [verify_shadows.gd](../../godot/tests/verify_shadows.gd)。该检查覆盖两套光照、11 处取景、3 条行走路线、冲刺折返与停止。检查所有与画面相交的光照范围都有投影，并记录进入画面首帧才打开的次数。最后用实际图形设备运行两套 `smoke` 检查，确认阴影图集、光照模式切换和渲染正常。

## 复查日影与踏步

[日影采样](probe_sun.gd) 以 3.1.2 的跟随机位观察灯石桥，起始游戏时间 12:33。每套光照先录 20 帧固定对照，再以 1/60 秒步进录 120 帧，只转动主光。画面按 1280 × 720 渲染，输出区域从 (245, 255) 起，宽 782、高 259 像素。下方命令在根目录执行，需图形环境、Python 3 和 NumPy。对照旧版时用已导入的旧工程替换 `--path` 和输出目录，再把两份目录传给统计脚本。

    mkdir -p build
    CAP=$(mktemp -d "$PWD/build/sun.XXXXXXXX")
    GODOT="${GODOT:-$HOME/Downloads/Godot.app/Contents/MacOS/Godot}"
    "$GODOT" --path godot --disable-render-loop --disable-vsync --resolution 320x180 --script "$PWD/tools/starbrook/probe_sun.gd" -- "$CAP"
    python3 tools/starbrook/measure_sun.py "$CAP"

[统计脚本](measure_sun.py) 取未编码的绿色通道，计算相邻帧差值的均方根、每帧变化至少 12 级的像素数，以及连续两次变化方向相反且幅度均至少 6 级的像素数。控制组用于确认静态噪声。重建和打包脚本同时运行 [楼梯扩展检查](../../godot/tests/verify_stairs.gd)，用人物脚底像素向真实三角面投射线，覆盖走跑、上下、三条横向位置和五档帧率。落脚支撑阈值为 0.101 米。模型变动后应从同一份源稿同时更新楼梯碰撞和实机图。

## 从原模型重建

若需从最早的 GLB 和程序几何重新搭建，可运行以下命令。它要求开发根目录有项目方完整的 assets/environments/Black:White_标志性建筑素材 库。随附的布景稿走上一条命令即可。

    sh tools/starbrook/build.sh --from-models

[make_town.py](make_town.py) 继承第二版的道路坐标，增加砌石、窗框、手工瓦排、拱券、车厢、灯台和植物。原 GLB 在 [索引](../../godot/art/sources.json) 中。角色横条保留原始文件，无需重建。

## macOS 本机预览

[白底双龙图标](../../godot/art/starbrook.svg)取自项目选定的 16 × 16 点阵。预览脚本使用 [app_assets.gd](app_assets.gd) 直接写入十个尺寸的 ICNS。16 和 32 像素使用逐通道 ARGB，保留末尾白色像素。128 像素及以上每边留出宽度的 1/16。生成的应用名为 `Pokémong.app`，联机启动器从该应用读取同目录中的对战资源。

在开发根目录运行 `sh tools/starbrook/preview_macos.sh`。脚本在临时构建目录导入并检查工程，使用 [导出预设](../../godot/export_presets.cfg) 生成 PCK，将已安装的 Godot 可执行文件复制到新应用，同时写入图标和许可说明。随后只给新副本做本地签名并校验主场景加载。安装的 Godot 不会被修改。应用的架构取决于本机引擎，仅供本地内部预览，未公证。当前开发机使用 Apple 芯片。

从根目录运行 `python3 tools/starbrook/package_project.py build/Starbrook-Godot.zip` 创建新的可编辑工程包，需 Python 3.11+，目标文件须不存在。脚本按字节复查归档并校验 macOS 启动器权限。用 `ditto -x -k` 解压到空目录，首次导入、双模式检查和应用内置 PCK 验证通过后，再将新包及应用移到 dist。启动时传入 `-- smoke` 或 `-- smoke blender` 分别检查经典和原稿光照。

拷贝可编辑工程时只需保留 `godot/`，排除 `.godot/` 和 `.DS_Store`，保留所有 `.uid` 和 `.import` 文件。首次打开时选择根目录的 `project.godot`。

## 录制与审阅页

以下命令从开发根目录执行。先完成 Godot 首次导入。新建空目录可以避免旧帧混入。录制使用实际游戏的摄像机、行走逻辑和时钟，使用固定的 1/30 秒步进。图形采集需要桌面图形会话，编码使用 macOS 的 Swift 和 AVFoundation。

    mkdir -p build
    CAP=$(mktemp -d "$PWD/build/record.XXXXXXXX")
    mkdir -p "$CAP/walk" "$CAP/cycle" "$CAP/stills" "$CAP/old"
    GODOT="${GODOT:-$HOME/Downloads/Godot.app/Contents/MacOS/Godot}"
    "$GODOT" --path godot -- record "$CAP/walk" walk 30 1
    "$GODOT" --path godot -- record "$CAP/cycle" cycle 30 1
    swiftc -O tools/starbrook/encode.swift -o "$CAP/encode"
    "$CAP/encode" "$CAP/walk" "$CAP/walk.mp4" 30 10900000
    "$CAP/encode" "$CAP/cycle" "$CAP/cycle.mp4" 30 6400000

录制参数依次为目标目录、内容、每秒帧数、每几帧取一次。最后一项填 1 才能得到完整序列。每段附有时间、脚底坐标和对话状态的 timeline.csv。录像采集独立于机器实时帧率。

新版[同机位对照](../../docs/starbrook/blender/review.html) 使用同级 stills 下的实机 PNG 和 EEVEE 参考图。主相机名为 blender。其他五个机位为 gate、bridge、market、station 和 sky，坐标见 [camera_rig.gd](../../godot/system/camera_rig.gd)。举例从游戏采集一组对照。

    "$GODOT" --path godot -- stills "$CAP/stills" "blender-19.5-source,bridge-19.5-source,bridge-19.5-classic-clear-dry,bridge-19.5-classic"

依次表示原稿机位、灯石桥实机、桥上关闭景深与雾、桥上经典光照。实机导出后按页面后缀整理。无后缀存 Blender 光照，-classic 存默认经典光照，-clear 存经典光照关闭景深与雾的画面。Blender 参考图以 -ref.png 结尾。实机不会加载这些图片。

### 经典光照的历史审阅页

历史网页生成需要 Node.js 24 与 sharp 0.35。下面采集 10 机位各 8 张图。可将第二版的原始图片放在 old 下，生成上版对照。开发根目录里保留第二版的压缩包和总览图。分离的网页与两段录像需在同一目录，给最后一条命令追加 portable 即可内嵌录像。

    LIST=$(node -e 'console.log("gate bridge jetty market steps crest station sky mill town".split(" ").flatMap(k=>"6.25 12 17.75 19.5 23.5 23.5-clear 23.5-moon 23.5-dry".split(" ").map(t=>k+"-"+t)).join(","))')
    "$GODOT" --path godot -- stills "$CAP/stills" "$LIST"
    unzip -jo assets/planning/starbrook/Starbrook-II-source.zip "out/*.png" -d "$CAP/old"
    cp docs/starbrook/v2/00-town.png "$CAP/old/town.png"
    node tools/starbrook/review.cjs "$CAP/stills" "$CAP/old" "$CAP/review.html"

第二版的 8 张可比画面由 [review.cjs](review.cjs) 按机位读取。上版缺失的两个取景点会引导到灯石桥。保留原有 v1 和 v2 资源，在单独的 v3 目录核对新审阅页。Java 运行和对战逻辑无需上述工具。
