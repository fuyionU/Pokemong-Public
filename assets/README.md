# 本地素材库

在浏览器打开 [离线目录](index.html)，按类别和关键词检索 28 组常用素材。每个卡片可打开预览或所在文件夹。[来源清单](catalog.csv) 可按原始路径、当前路径、来源与大小筛选，路径相对于项目根目录。原包中的说明、署名与索引随文件保留。

## 查找素材

| 目录 | 常用入口 | 用途 |
| --- | --- | --- |
| `pokemon/unova/` | [全国图鉴](pokemon/unova/dex/README.md) · [合众技能](pokemon/unova/learn/可习得技能说明.md) · [战斗像素](pokemon/unova/forms/战斗像素资源说明.md) | 战斗使用的第 5 世代数据导出、来源清单和 1,400 份像素素材 |
| `pokemon/` | [557 条图鉴](pokemon/宝可梦白金_全557只_美术与能力值/index.html) · [493 张立绘](pokemon/宝可梦_官方立绘_493/index.html) · [小头像](pokemon/宝可梦白金_493只精灵小头像/) · [初始 20 只](pokemon/白金精灵图鉴/index.html) | 基础与扩展形态、头像、原图、能力值与触发条件 |
| `characters/` | [黑白人物](characters/pokemon-bw-character-assets/index.html) · [源资料](characters/source/) | 训练师、地图人物、特写、预览与调色板 |
| `environments/` | [高清](environments/高清背景待审核/背景审核.html) · [复古](environments/复古版待审核/复古版审核.html) · [建筑与城市](environments/Black:White_标志性建筑素材/index.html) | 两套 20 张背景、提示词与建筑模型 |
| `ui/` | [白金图标](ui/宝可梦白金_图标包/index.html) · [剑盾图标](ui/宝可梦剑盾_图标包/index.html) · [审阅稿](ui/reviews/) | 属性、状态、分类、菜单与网络图标 |
| `weather/` | [天气机制](weather/宝可梦白金_天气系统.md) · [天气美术](weather/宝可梦白金_天气美术资源/README.md) | 截图、天气道具、形态和粒子 |
| `effects/` | [387 招导入源](effects/招式特效补全_387/index.html) · [对照](effects/招式特效_387_全量复核版/对照/) · [第四世代 GIF](effects/宝可梦第四世代_全招式动画GIF/) | 图集、时间轴、原片、技能分图与粒子定义 |
| `moves/` | [白金图鉴与招式](moves/platinum-json/platinum-dex.html) | 习得表、中文说明与旧版预设来源 |
| `items/` | [道具图鉴](items/宝可梦白金_道具图鉴/index.html) · [携带道具](items/宝可梦白金_携带道具/index.html) · [合众图标](items/unova/README.md) | 白金数据及合众 31 枚背包图标 |
| `abilities/`、`training/` | [特性图鉴](abilities/宝可梦白金_特性图鉴/index.html) · [性格倍率](training/宝可梦_全性格与属性倍率.csv) | 特性与精灵映射、性格修正 |
| `reference/`、`planning/` | [提取参考](reference/) · [收集清单](planning/收集清单.png) | 外部工作区的源表、图集、切片、预览与项目早期美术清单 |

## 取用与核对

- 运行时使用 [src/main/resources](../src/main/resources/)，发布包只带运行所需资源与开发文件。素材库中的人物、建筑、候选稿等不会自动替换当前画面。
- `Pokamo` 指迁移前的工程目录，`default-workspace` 指 `~/Documents/deepseek-harness/default-workspace`。后者按包复制，外部原件保留。黑白人物的 `source/` 只收录预览、数据与原始资源。工具链、嵌套仓库、请求头、网页缓存和无关文档留在来源目录。
- 清单按素材包或独立文件计 144 项，包括 13 个分类的 20,348 个素材文件和 11 个原始素材压缩包。已移除的 23 个历史工程包不再列入清单。
- 在项目根目录运行 `shasum -a 256 --quiet -c assets/SHA256SUMS`，可复核整理时的 18,938 个文件。校验表未包含后续追加的 7 个音频相关文件和 1 张界面图片。
- 历史工具和中间稿在 `archive/legacy/work/`。其中 `bg20`、`retro20` 是场景制作过程，`type-pixel-v1`、`category-pixel-v1`、`status-pixel-v1` 是徽章制作过程，`fx387` 是特效处理与复核过程。旧脚本可能依赖原机器路径。
- 保留原素材包的说明与署名。使用范围以各包所附条款为准。
