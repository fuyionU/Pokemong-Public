# 星涧驿四人联机

[联机与乘车操作](../../../godot/README.md#从星涧驿去星弧竞技场) · [TCP 服务器](../../../launch/macos/局域网服务器.command) · [四端联测脚本](../../../tools/starbrook/check_station.py)

## 同一趟列车

地图右上角的「联机大厅」可用 O 打开。四位训练家各用自己的客户端，输入同一个服务器地址与房号。每班最多 4 人。在站台、台阶或下方桥面中央按 E 准备，按 Esc 取消。首位准备者是本班房主，可以等到驿站内全员准备，也可以按 Enter 或点击「直接出发」。已准备的玩家自动走向车门，离门最近的人先走。

![服务器与房号输入](connect.png)

![房主等候时查看准备人数](boarding.png)

[四人依次进门、右转和发车的实机演示](../express/queue.mp4)使用固定站位在游戏里录制，时长约 10 秒，无声。挡住通道的玩家会侧移，等前一名乘客转进车厢后，下一人才过门。

![依次进门](../express/doorway.png)

![四位乘客在各自的车窗旁](../express/passengers.png)

![错过列车后隐藏交互，显示下一班时间](missed.png)

## 接待与开战

列车到站后在竞技场内自由行走。画面中间的小菊儿来自项目的非玩家角色表。接近她按 E 或点交谈，选择「准备」可调整赛制、精灵、招式及训练。首位确认登车的玩家可以设定本场赛制。联机时同车乘客都选「开始！」才开战。

![四位训练家抵达场中央](four.png)

![开始与准备](reception.png)

![单打准备菜单](prepare.png)

三人加一名电脑或四人参赛时，「准备」菜单多出「分队」。任何玩家都可选「自由分队」指定自己的搭档，另外两位自动组队。选「随机分队」会重新抽签，可能抽到原搭档。两队名单同步显示，绿色标记代表自己所在的队伍。有人选「开始！」后，需要所有已确认的玩家取消开始才能再调整。

![分队方式和双方名单](pairing.png)

![自由选择搭档](choose-partner.png)

![四个客户端使用闪电双打规则，完成报名和选出后的首回合](doubles.png)

## 复核方法

在开发根目录构建 JAR 后运行下列命令。测试使用回环地址、临时端口与独立存档，路径由脚本打印。设置 GODOT 环境变量可指定 Godot 4.8 可执行文件。

```sh
sh build.sh test
python3 tools/starbrook/check_station.py
CAPTURE_SEAT=3 python3 tools/starbrook/check_station.py --late
python3 tools/starbrook/check_station.py --app dist/Pokémong.app
```
