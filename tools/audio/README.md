# 地图与对战音频

运行游戏只用随包资源。星涧驿白天播放用户提供的景山将太《ミシロタウン》，夜晚播放所提供白金包中的水脉市夜版。无联网依赖。音源供本地项目内部使用，原有音乐、声音和采样的权利归原权利人。导入清单及上游说明在开发目录 assets/audio。表中 town 对应 godot/audio，battle 对应 src/main/resources/audio。音乐短名与首次循环采样点见两侧的 loops.gd 和 music.tsv。

## 重建音频

重建需要 Python 3.13、NumPy、原音效包及 Pokamo 工作区的白金声音方案。日曲原件为用户提供的 MP3，SHA-256 为 b991b1f30ac9e35bd99be3805ce8695199ab34d059007e8deb79c3942451e397。导入器按本机 afconvert 的解码样本校验第二遍对应乐句。更换录音时需重新测量。原始 MP3 不会写入 JAR。

在开发根目录运行以下命令，先准备 SOUND、REVIEW 与 DAY 三个环境变量，分别指向音效包目录、声音方案目录及原始 MP3。

```sh
export GAME="$PWD"
export STAGE="$(mktemp -d "$PWD/build/audio.XXXXXXXX")"
export DAY_PCM="$STAGE/untrimmed.wav"
afconvert -f WAVE -d LEI16 "$DAY" "$DAY_PCM"
python3 tools/audio/import_audio.py
```

检查临时目录 sources.csv 中的 SHA-256、原始路径及音色库。复核后分别更新两侧运行目录，保留 Godot 导入配置、来源表和原有图鉴键。四首地图曲采用未压缩 WAV 导入。白金音乐依据原序列调度子程序，取跳转点作为循环边界。音色包络、调制和音量仍是近似值。音效用先前试听工程渲染的 WAV，形态叫声按图鉴键映射，统一转换成 22.05 kHz PCM。所有 467 招按动画内的首次数序选用素材，神速、十万伏特等另定时间，不逐帧执行原作脚本。石板脚步、水流、微风和火盆底声由生成器合成。

## 回归

运行 sh build.sh test 检查 Java。随后用 Godot 4.8 运行下列命令。第二条录制的是游戏总线，检查不需要麦克风。

```sh
"$GODOT" --headless --path godot --import
"$GODOT" --headless --path godot --max-fps 60 --script res://tests/verify_audio.gd -- verify-audio "$PWD/build/sound-test.wav"
```

独立 Java 版使用 Java Sound，F8 静音，启动参数 -Dstarisles.silent=true 可停用播放器。多窗口联调只让焦点窗口出声。星涧驿版于画面之前传一段长度加 ASCII 的本机提示，由 Godot 从同一 JAR 读取音频。联机只传公开结算事件，音频文件不会发给其他玩家。
