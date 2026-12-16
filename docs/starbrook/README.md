# 星涧驿 · 联机大厅设计提案 01

> **星涧驿 v3.5**　[乘车与分队](../../godot/README.md#从星涧驿去星弧竞技场) · [存档备份与换机](../../README.md#存档备份与换机)
>
> **历史版本 · 3.4.0**　[水车支架与整圈录像](lobby/mill-frame/index.html) · [乘车去竞技场](express/ride.mp4)
>
> **历史版本 IIId · 3.3.2**　[水车磨坊](lobby/mill.png) · [入夜](lobby/dusk.png) · [火炬柔影](lobby/torch.png) · [水车与火炬实机复核](lobby/optics-3.3.2/index.html) · [四人选角](lobby/selection.png) · [白露与小菊儿](lobby/elesa.png) · [交谈与操作](../../godot/README.md#选择训练家与交谈)
>
> **光照与场景 · 3.2.0**　[阴影对照](blender/shadows.mp4) · [火焰与列车](blender/details.mp4) · [Blender 与 Godot 同机位对照](blender/review.html) · [运行与验证](blender/README.md) · [过桥](blender/walk.mp4) · [昼夜](blender/cycle.mp4)
>
> **历史版本 · 初代经典光照**　[星涧驿 03 · Godot 实机审阅](v3/review.html) · [游戏与验证说明](v3/README.md) · [连续行走](v3/walk.mp4) · [昼夜循环](v3/cycle.mp4)
>
> [第二版地图](v2/review.html) · [路线、灯光和动画说明](v2/README.md)　下文保留第一版制作时的记录。

2026-12-15　**初版记录。** 这是一组 Blender 静态机位。地名、布局、尺度和建筑均为提案。尚未制作 Godot 工程、碰撞、行走动画、NPC 交互或联机逻辑。既有 Java 工程未变。

[离线审阅页](review.html)　·　[总体动线和剖面](01-plan.png)　·　[四个沿途视角](02-views.png)　·　[原始美术方向与录像帧例](../../Architecture.md)

打开审阅页，按 M 隐藏路线，先看能否依靠石阶、桥头灯和站钟找到前庭。再切换至俯视图，看两岸的停留空间。点击 01 至 04 的标签或按左右方向键查看各机位。

## 设计意图

把进入对战前的短路程分成两次发现。出生点看得到坡口与桥拱，登上石阶才看到完整的桥面和车站。朝站钟走，接待员就在门外。玩家在前庭交谈后进入现有编队系统，其他人可在木台或花台停留。后方铁路只提供距离感。主路上的转向、遮挡和冷暖过渡是这版的主要审阅点。

## 空间草案

单位按米估算。下表为 Blender 世界坐标，X 朝东，Y 朝北，Z 为高度。若需要换成 Godot 的 Y 轴朝上坐标，可按 (X, Z, −Y) 对照。数字用于还原布局，后续需实测步幅、镜头、护栏和碰撞。

| 图上位置 | X | Y | Z | 说明 |
| --- | ---: | ---: | ---: | --- |
| 01 街角集合 | −13.6 | −6.3 | 0.0 | 星纹中心，预留 2–4 人出生空间 |
| 02 西阶下口 | −8.8 | −4.8 | 0.0 | 宽约 3.5，北行 16 级 |
| 西阶上口 | −8.8 | 0.1 | 3.2 | 到 Y 约 2.0 处右转 |
| 03 灯石桥 | 0.0 | 2.0 | 3.2 | 桥面东西长约 11，栏墙间净宽约 3.4 |
| 04 接待员 | 13.4 | 1.3 | 3.2 | 站门外，身前与两侧留交谈空间 |
| A 溪边木台 | −3.7 | −7.7 | 0.0 | 从西阶前直行至水边，原路返回 |
| B 观景花台 | 13.6 | −6.7 | 1.8 | 从前庭向南下七级，原路返回 |

## 工程与选材

Blender 5.3.1 总览源文件在本地项目的 `assets/planning/starbrook/Starbrook.blend`，贴图已内嵌。场景几何按用途分组合并，用于推敲空间和视角。四张近景采用各自独立的构图与角色姿态。交互页内嵌六张静帧，无需联网。若进入实现阶段，建议从原始模型重新导入，单独拆分遮挡体、灯具和可走面。

- 建筑来自项目方提供的 `assets/environments/Black:White_标志性建筑素材/01_黑白1_建筑模型/`，分别为 `295496_红豆杉博士研究所/model.glb`、`294805_唐草镇建筑/model.glb`、`295517_齿轮站/model.glb`。索引与出处保存在包根的 `manifest.csv` 和每组的 `source.txt`，上传者为 Cheesy Mac n Cheese，来源为 The Models Resource。
- 人物来自 `assets/characters/pokemon-bw-character-assets/overworld/human/`。采用 `hilbert` 的 00、01、03、10 帧，`hilda` 和 `clerk_f` 的 03 帧。保留原始包的 `manifest.csv`、`README.md` 和署名。
- 按两套素材包的来源说明，原游戏素材权利归 Nintendo、Creatures、GAME FREAK 及 The Pokémon Company 等原权利方。此稿用于项目内部的非商业设计审阅。桥梁、地形、道路、配景与灯光在 Blender 中为本提案单独搭建。
