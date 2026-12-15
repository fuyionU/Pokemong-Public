<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="color-scheme" content="dark">
<title>星涧驿的一天 · poképang</title>
<style>
:root{
 --bg:#09101a;--paper:#f5eedc;--gold:#ebc47d;--faint:#99a7bb;--line:#344050;--quiet:#738397;
 --sidebar:clamp(242px,20vw,310px);--gap:clamp(22px,2.4vw,40px);--serif:"Songti SC",STSong,"Noto Serif CJK SC",serif
}
*{box-sizing:border-box}
body{margin:0;background:radial-gradient(ellipse at 20% -55%,#233245,transparent 66%),var(--bg);color:var(--paper);font:15px/1.6 "PingFang SC","Microsoft YaHei",sans-serif;min-height:100svh}
button,a,input{font:inherit;color:inherit}
button,a{background:none;border:0;border-radius:0;text-decoration:none;padding:0;cursor:pointer;touch-action:manipulation}
button:focus-visible,a:focus-visible,input:focus-visible{outline:2px solid var(--gold);outline-offset:3px}
button:hover,a:hover{color:var(--gold)}
h1,h2,p,figure,ul{margin:0}
[hidden]{display:none!important}
svg{display:block;flex-shrink:0}
.shell{width:min(95%,1680px,max(1060px,calc((100svh - 268px) * 1.7778 + var(--sidebar) + var(--gap))));margin:auto;padding:0 0 22px}
header,.brand,nav,.inline,.bar,.modes,.track,.line,.hero-tools,footer,.spot,.stamp,.when,.watch,.transport{display:flex;align-items:center}
header,footer,.bar,.line,.when{justify-content:space-between}
header{min-height:86px;gap:20px;border-bottom:1px solid var(--line);margin-bottom:25px}
.brand{gap:14px}
h1{font:600 33px/1.2 var(--serif);letter-spacing:.15em;white-space:nowrap}
.brand .sigil{color:var(--gold);height:46px;width:46px}
.stamp{flex-direction:column;align-items:flex-start;border-left:1px solid var(--line);padding-left:17px}
small,.tiny,.index,time,.stamp,.ticks,.meta{font-family:"Avenir Next","Helvetica Neue",Arial,"PingFang SC",sans-serif;font-variant-numeric:tabular-nums}
.stamp span:first-child{font:600 15px/1.4 "Avenir Next",sans-serif;letter-spacing:.07em;color:var(--gold)}
.stamp span:last-child,.tiny{font-size:10px;font-weight:500;color:var(--faint);letter-spacing:.19em}
nav{gap:clamp(19px,3.2vw,50px);height:85px}
nav button{position:relative;align-self:stretch;color:#bbcad7;display:flex;align-items:center;gap:9px;font-weight:500;font-size:16px;letter-spacing:.05em}
nav button[aria-pressed=true]{color:var(--gold)}
nav button[aria-pressed=true]:after{content:'';position:absolute;bottom:-1px;width:100%;height:2px;background:currentColor}
nav button[aria-pressed=true]:before{content:'';position:absolute;bottom:-4px;left:calc(50% - 4px);width:8px;height:8px;transform:rotate(45deg);background:currentColor}
main{display:grid;grid-template-columns:minmax(0,1fr) var(--sidebar);gap:var(--gap);align-items:start}
.stage{position:relative;background:#050910;aspect-ratio:16/9;isolation:isolate;box-shadow:0 8px 35px #0004}
.stage:after{content:"";border:1px solid #f6dca531;position:absolute;inset:0;pointer-events:none;z-index:4}
.image,.image img,video,.compare,.compare img,.filmfail{position:absolute;top:0;left:0;width:100%;height:100%;object-fit:cover;display:block}
.image{cursor:zoom-in}
.image img{user-select:none;-webkit-user-drag:none}
.compare,video{z-index:2}
video{background:#000;object-fit:contain}
.filmfail{z-index:5;display:grid;align-items:center;justify-items:center;background:#0c1420ef;padding:35px;text-align:center}
.compare{--split:45%;touch-action:none;cursor:ew-resize}
.compare img{clip-path:inset(0 calc(100% - var(--split)) 0 0);pointer-events:none}
.divider{position:absolute;left:var(--split);top:0;bottom:0;width:2px;background:#fff2cf;box-shadow:0 1px 7px #0008;pointer-events:none}
.handle{display:grid;place-items:center;position:absolute;left:50%;top:50%;width:40px;aspect-ratio:1;border-radius:50%;transform:translate(-50%,-50%);background:#111a29ec;border:1px solid #eed6ab;box-shadow:0 2px 12px #0006}
.compare input{appearance:none;-webkit-appearance:none;position:absolute;inset:0;width:100%;height:100%;margin:0;background:transparent;cursor:ew-resize;color:transparent;touch-action:none}
.compare input::-webkit-slider-thumb{appearance:none;width:1px;height:100%;background:transparent}
.compare input::-moz-range-thumb{background:transparent;border:0;width:1px;height:100%}
.compare:focus-within{outline:2px solid var(--gold);outline-offset:3px}
.compare input:focus{outline:0}
.tag{position:absolute;top:14px;background:#080f1de0;padding:5px 12px;font-size:13px;color:#fff8e5;border:1px solid #e1c59352;pointer-events:none}
.tag.before{left:14px}.tag.after{right:14px}
.hero-tools{gap:17px}
.hero-tools button,.hero-tools a,.transport button,.watch,.line a{display:inline-flex;align-items:center;justify-content:center;gap:7px}
.bar{min-height:42px;color:var(--faint);font-size:13px;gap:8px}
.bar .info{white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
aside{display:flex;flex-direction:column;gap:clamp(10px,1vw,18px);min-width:0}
.meta{display:flex;align-items:center;gap:11px;letter-spacing:.12em;color:var(--gold);font-size:12px;white-space:nowrap}
.meta:after{content:"";height:1px;flex-grow:1;background:#9b87644a}
h2{font:600 clamp(26px,2.3vw,38px)/1.3 var(--serif);letter-spacing:.08em;margin-top:7px}
.transport{gap:9px;flex-shrink:0}
.transport button{width:29px;height:32px;border:1px solid var(--line);background:#141e2d;color:#ecdcbb}
.transport button:hover{border-color:var(--gold);background:#253044}
.explain{text-wrap:pretty;color:#bac4d0;line-height:1.77;min-height:3.54em;font-size:clamp(13px,1.06vw,16px)}
.list{border-top:1px solid var(--line)}
.when,.cue{position:relative;width:100%;min-height:clamp(40px,5.85svh,62px);padding:7px 13px;font-size:15px;color:#c9d3df;border-bottom:1px solid var(--line);text-align:left}
.when .inline{gap:12px}
.when time{color:#94a7c0;font-size:14px;letter-spacing:.055em}
.when[aria-pressed=true],.cue[aria-pressed=true]{color:#ffdc9b;background:linear-gradient(to right,#d8a96127,#d8a96108);box-shadow:inset 2px 0 var(--gold)}
.when[aria-pressed=true] time,.cue time{color:var(--gold)}
.when:hover,.cue:hover{background-color:#ffffff09;color:var(--gold)}
.icon{width:22px;height:22px;color:inherit}
.watch{width:100%;padding:11px 5px;background:#e8c58b;color:#1b1c23;font-weight:600;line-height:1.3;gap:10px;letter-spacing:.06em}
.watch:hover{background:#ffdaa1;color:#191b25}
.sub{display:flex;gap:10px;align-items:center;color:#96a7b9;font-size:13px}
.modes{gap:20px}
.modes button{color:var(--faint);font-size:14px;padding:0 0 5px}
.modes button[aria-pressed=true]{border-bottom:1px solid var(--gold);color:var(--gold)}
.cue{min-height:clamp(32px,4.4svh,50px);display:flex;align-items:center;gap:16px;font-size:14px}
.cue time{font-weight:500;letter-spacing:.06em;font-size:13px}
#strip{margin-top:15px;border-top:1px solid var(--line);padding-top:18px}
#rail{display:grid;grid-template-columns:repeat(10,1fr);gap:clamp(7px,.94vw,15px)}
.spot{align-items:stretch;min-width:0;flex-direction:column;text-align:left;gap:6px;color:#a6b4c8;font-size:clamp(12px,1.03vw,15px)}
.spot img{display:block;width:100%;aspect-ratio:1.782;object-fit:cover;opacity:.71;transition:opacity .13s ease}
.spot[aria-pressed=true] img,.spot:hover img{opacity:1}
.spot[aria-pressed=true] img{outline:2px solid var(--gold);outline-offset:1px}
.spot span{display:flex;align-items:baseline;gap:7px;white-space:nowrap}
.index{font-size:11px;color:var(--quiet);font-style:normal}
.spot[aria-pressed=true],.spot[aria-pressed=true] .index{color:var(--gold)}
footer{border-top:1px solid var(--line);margin-top:16px;padding:11px 0;color:#8fa0b6;font-size:12px;gap:14px}
.close{display:none}
body.wide{overflow:hidden}
.wide .stage{position:fixed;inset:0;margin:auto;width:min(100vw,177.77778svh);height:min(100svh,56.25vw);z-index:20;box-shadow:0 0 0 120vmax #04060c}
.wide .image{cursor:zoom-out}
.wide .close{display:grid;position:fixed;z-index:30;right:15px;top:14px;width:41px;height:41px;place-items:center;color:var(--paper);border:1px solid #fff4;background:#09101ad9;border-radius:50%}
.wide .tag.after{right:70px}
@media(max-height:810px) and (min-width:900px){
 header{min-height:64px;margin-bottom:15px}nav{height:63px}.shell{width:min(95%,max(1010px,calc((100svh - 217px) * 1.7778 + var(--sidebar) + var(--gap))))}
 h1{font-size:29px}.brand .sigil{height:39px;width:39px}aside{gap:9px}.bar{min-height:35px}#strip{margin-top:6px;padding-top:12px}
 .when{min-height:40px;padding:6px 10px}.explain{font-size:14px;line-height:1.65}.watch{padding:10px 0}footer{margin-top:11px}
}
@media(max-width:1040px){
 .index{display:none}.shell{width:94%}aside{gap:9px}.explain{font-size:14px}.when{min-height:39px}
 nav{gap:22px}nav button{font-size:15px}.brand .stamp{display:none}#rail{gap:9px}
}
@media(max-width:895px){
 .shell{width:min(94%,780px)}
 main{display:flex;flex-direction:column;gap:11px}figure,aside{width:100%}
 header{min-height:64px;margin-bottom:16px}nav{height:63px}
 aside .line{margin-top:-2px}.explain{min-height:0}.meta{font-size:11px}h1{font-size:28px}
 .list{display:grid;grid-template-columns:repeat(5,1fr);gap:0}.when{justify-content:center;flex-direction:column;gap:2px;padding:8px 4px;font-size:14px}
 .when .inline{gap:6px}.when time{font-size:12px}.when[aria-pressed=true],.cue[aria-pressed=true]{box-shadow:inset 0 -2px var(--gold)}
 .when .icon{width:18px;height:18px}
 .cue{flex-direction:column;align-items:center;text-align:center;gap:3px;padding:9px 3px;font-size:12px}
 .modes{margin:7px 0}#rail{grid-template-columns:repeat(5,1fr);gap:15px 10px}
 .spot{font-size:13px}.brand .sigil{height:36px;width:36px}.brand{gap:8px}
 footer{flex-direction:column;align-items:flex-start;gap:4px}.sub{font-size:12px}
}
@media(max-width:595px){
 .shell{width:93%}nav{gap:14px}nav button{font-size:14px;gap:0;letter-spacing:0}
 nav svg{display:none}h1{font-size:22px;letter-spacing:.09em}
 .brand .sigil{width:29px;height:29px}.brand{gap:5px}
 header{gap:8px;min-height:57px;margin-bottom:12px}nav{height:56px}
 .stage{margin-inline:-3.77%;width:107.54%}
 .bar{font-size:12px;min-height:39px}.hero-tools{gap:10px}.hero-tools span{display:none}
 .hero-tools button,.hero-tools a{width:28px;height:30px}
 h2{font-size:26px}.explain{font-size:14px}
 .when .inline{flex-direction:column;gap:3px}.when{font-size:13px}
 .cue time,.when time{font-size:11px}#rail{gap:12px 7px}.spot{font-size:11px;gap:4px}
 .tag{font-size:11px;padding:3px 7px;top:7px}.tag.before{left:7px}.tag.after{right:7px}.handle{width:32px}
 #keys{display:none}.sub{display:none}
}
@media(max-width:390px){
 .brand .sigil{display:none}h1{font-size:20px}nav button{font-size:13px}nav{gap:12px}
 .spot{font-size:10px}.cue{font-size:11px}
}
@media(prefers-reduced-motion:reduce){*{transition:none!important}}
</style>
</head>
<body>
<svg width="0" height="0" style="position:absolute;pointer-events:none" aria-hidden="true"><defs>
<symbol id="art" viewBox="0 0 24 24"><path d="M2 4h20v16H2zM2 17l6-7 5 5 3-3 6 6"/><circle cx="16.5" cy="8" r="1.6"/></symbol>
<symbol id="split" viewBox="0 0 24 24"><path d="M9 4H3v16h6M15 4h6v16h-6M12 1v22"/></symbol>
<symbol id="video" viewBox="0 0 24 24"><rect x="2.5" y="4" width="19" height="16" rx="2"/><path d="M10 8.5v7l5-3.5z"/></symbol>
<symbol id="play" viewBox="0 0 24 24"><path fill="currentColor" stroke="none" d="M6 3.8v16.4L20 12Z"/></symbol>
<symbol id="expand" viewBox="0 0 24 24"><path d="M3 9V3h6M15 3h6v6M3 15v6h6M15 21h6v-6"/></symbol>
<symbol id="save" viewBox="0 0 24 24"><path d="M12 2v13m-5-5 5 5 5-5M3 15v5h18v-5"/></symbol>
<symbol id="left" viewBox="0 0 24 24"><path d="m15 5-7 7 7 7"/></symbol>
<symbol id="right" viewBox="0 0 24 24"><path d="m9 5 7 7-7 7"/></symbol>
<symbol id="dawn" viewBox="0 0 24 24"><path d="M2 17h20M5 20h14M7 17a5 5 0 1 1 10 0M12 9V2m-3 3 3-3 3 3M3 8l2.6 2.5M21 8l-2.5 2.5"/></symbol>
<symbol id="noon" viewBox="0 0 24 24"><circle cx="12" cy="12" r="5"/><path d="M12 1v3m0 16v3M1 12h3m16 0h3M4 4l2.3 2.3m11.4 11.4L20 20M4 20l2.3-2.3M17.7 6.3 20 4"/></symbol>
<symbol id="dusk" viewBox="0 0 24 24"><path d="M2 16h20M4 19h16M8 22h8M5 16a7 7 0 1 1 14 0M12 2v3M2.8 6l2.4 2.5M21.2 6l-2.4 2.5"/></symbol>
<symbol id="evening" viewBox="0 0 24 24"><path d="M12 2a8 8 0 0 0 9 12A9 9 0 1 1 12 2ZM17 4v5M14.5 6.5h5M3 21h18"/></symbol>
<symbol id="night" viewBox="0 0 24 24"><path d="M12 2a8.5 8.5 0 0 0 9.5 12.4A9.5 9.5 0 1 1 12 2Z"/><path d="m17.5 2 .8 3.7 3.7.8-3.7.8-.8 3.7-.8-3.7-3.7-.8 3.7-.8Z" fill="currentColor" stroke-width=".6"/></symbol>
<symbol id="mist" viewBox="0 0 24 24"><path d="M2 6h11m3 0h6M6 10h14M2 14h8m3 0h9M5 18h12"/></symbol>
<symbol id="lamp" viewBox="0 0 24 24"><path d="m3 7 9-5 9 5ZM6 7l1 12h10l1-12M8 22h8M12 10v6"/></symbol>
<symbol id="focus" viewBox="0 0 24 24"><circle cx="12" cy="12" r="9.5"/><path d="M5.5 5.5 18 9m-4.5-6.2L17 15m4-6-8 9m5.5.5L6 15m4.5 6.2L7 9M3 15l8-9"/></symbol>
<symbol id="close" viewBox="0 0 24 24"><path d="M4 4l16 16M20 4 4 20"/></symbol>
</defs></svg>
<div class="shell">
<header>
 <div class="brand">
  <svg class="sigil" aria-hidden="true" viewBox="0 0 50 50" fill="none" stroke="currentColor"><circle cx="25" cy="25" r="20"/><circle cx="25" cy="25" r="17.6" stroke-dasharray="1.4 3.2"/><path d="M25 0 28 21 50 25 28 28 25 50 21.5 28 0 25 21.5 21Z" stroke="none" fill="currentColor"/><path d="m12 12 13 9 13-9-9 13 9 13-13-9-13 9 9-13Z" fill="currentColor" stroke="none"/><circle cx="25" cy="25" r="2.3" fill="#111927"/></svg>
  <h1>星涧驿</h1><div class="stamp"><span>poképang</span><span>STARBROOK &nbsp; / &nbsp; 03</span></div>
 </div>
 <nav aria-label="审阅内容">
  <button data-view="times" data-icon="art">五个时段</button>
  <button data-view="compare" data-icon="split">画面对照</button>
  <button data-view="film" data-icon="video">实机录像</button>
 </nav>
</header>
<main>
 <figure>
  <div class="stage" id="stage">
   <button class="image" id="image" aria-label="放大当前画面"><img id="still" alt="" draggable="false"></button>
   <div class="compare" id="compare" hidden>
    <img id="base" alt="" draggable="false">
    <span class="tag before" id="labelA"></span><span class="tag after" id="labelB"></span>
    <div class="divider"><div class="handle"><svg width="24" height="20" viewBox="0 0 24 20" fill="none" stroke="#ffe4ab" stroke-width="1.8"><path d="m9 4-6 6 6 6m6-12 6 6-6 6"/></svg></div></div>
    <input type="range" min="0" max="100" value="45" id="slider" aria-label="拖动分隔线调整左右画面占比">
   </div>
   <video id="movie" hidden controls preload="metadata" playsinline aria-label="Godot 连续实机录像"></video>
   <div class="filmfail" id="filmfail" hidden><div>当前浏览器未能播放这段视频。<br>可用下方的「保存录像」在本机播放器中查看。</div></div>
  </div>
  <figcaption class="bar">
   <span class="info" id="info"></span>
   <div class="hero-tools">
    <a id="download" title="保存" download><span>保存画面</span></a>
    <button id="zoom" data-icon="expand" aria-label="大图查看" title="大图查看 (F)"><span>大图</span></button>
   </div>
  </figcaption>
 </figure>
 <aside>
  <div>
   <div id="meta" class="meta"></div>
   <div class="line">
    <h2 id="title" aria-live="polite"></h2>
    <div class="transport"><button id="prev" data-icon="left" aria-label="上一处"></button><button id="next" data-icon="right" aria-label="下一处"></button></div>
   </div>
  </div>
  <p id="desc" class="explain"></p>
  <div class="modes" id="films" hidden>
   <button data-film="walk">沿路步行</button><button data-film="cycle">昼夜循环</button>
  </div>
  <div class="list" id="options"></div>
  <button class="watch" id="watch" data-icon="play"><span>看一整天</span></button>
  <div id="note" class="sub"></div>
 </aside>
</main>
<section id="strip" aria-label="沿途取景"><div id="rail"></div></section>
<footer><span>poképang　·　星涧驿 03　 /　Godot 4.8　·　独立场景样板</span><span id="keys">← → 换地点　　1 – 5 换时段　　F 大图　　Esc 返回</span></footer>
</div>
<button class="close" id="dismiss" data-icon="close" aria-label="收起大图"></button>
<script id="images" type="application/json">__VISUALS__</script>
<script>
"use strict"
const assets=JSON.parse(document.querySelector('#images').textContent)
const places=[
 ['gate','西桥门','+4.8 m','穿过琴手门前的彩旗，提灯先照到石座。看桥门檐下的铜饰和拱券投下的影子。'],
 ['bridge','灯石桥','+4.8 m','十六米长的石桥横跨两岸。脚下的星纹清晰，远处的车窗化成光斑。'],
 ['jetty','水岸灯台','±0.0 m','从货桥中段望向上游。两盏火盆照着木板，远处的桥拱落在水车和树梢之间。'],
 ['market','星纹夜市','±0.0 m','从红顶屋前出发。顺着果摊旁的灯往右走，第一段石阶就在树下。'],
 ['steps','双段石阶','+1.2 m','登上十二级石阶，向右横穿平台，再走十二级。镜头抬高时，桥门从墙后露出来。'],
 ['crest','琴手街','+4.8 m','右转穿过桥门就能到车站。沿着琴声向左走，还有一条上北岸步道的路。'],
 ['station','站钟前庭','+4.8 m','站钟指针跟着游戏时间走。接待员在门廊的短阶前，走近她就能交谈。'],
 ['sky','听车步道','+8.0 m','步道比灯石桥高出三米多。抬头能看见列车经过，脚下是通往西岸的石拱。'],
 ['mill','水车磨坊','±0.0 m','货桥接着磨坊和卸货台。水轮边有一条向北的上坡路，沿东岸两段石阶可以回到车站。'],
 ['town','两岸全景','0 — 8.0 m','从左下的夜市出发，过中间的灯石桥去右岸。北侧听车，南侧看水，两条支路都能绕回来。']
]
const times=[['清晨','06:15','dawn'],['正午','12:00','noon'],['黄昏','17:45','dusk'],['入夜','19:30','evening'],['深夜','23:30','night']]
const effects=[
 ['景深','focus','clear','关闭景深','开启景深','沿着地面看向远处。开启景深时，清晰的部分跟着人物所在的空间层变化。'],
 ['灯火','lamp','moon','仅环境光','开启灯火','保留相同的月光和镜头，切换火盆、窗灯和提灯。留意路边和墙脚的明暗。'],
 ['雾气','mist','dry','关闭雾气','开启雾气','对照河谷与建筑之间的层次。远处对比度降低，脚下道路依然清晰。'],
 ['昼夜','night',1,'正午 12:00','深夜 23:30','在同一个位置比较日照和月光，观察屋檐、人物投影和路面的颜色。'],
 ['上版','split','old','第二版 · Blender','第三版 · Godot','左侧是第二版 Blender 设计稿，右侧是本次 Godot 实机。两版的机位和灯具位置略有差异。']
]
const movies={
 walk:{title:'夜市到站钟',file:'walk.mp4',poster:'bridge',copy:'一镜走完约 62 米主路。经过两段石阶和两座桥门，最后在站钟旁与接待员交谈。',rate:'正常时钟',cues:[[0,'夜市集合'],[5.5,'西岸石阶'],[11.2,'西桥门'],[14.2,'提灯过桥'],[20.5,'站前交谈']]},
 cycle:{title:'西桥门的一天',file:'cycle.mp4',poster:'gate',copy:'镜头保持不动，时钟加速 30 倍。看晨光穿过拱门，路灯熄灭，又在黄昏亮起。',rate:'时钟 ×30',cues:[[1.5,'清晨'],[7.25,'正午'],[13,'黄昏'],[14.75,'入夜'],[18.75,'深夜']]}
}
const $=s=>document.querySelector(s), all=s=>Array.from(document.querySelectorAll(s))
const icon=(name,w=19)=>'<svg aria-hidden="true" width="'+w+'" height="'+w+'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-linejoin="round" stroke-linecap="round" stroke-width="1.55"><use href="#'+name+'"/></svg>'
all('[data-icon]').forEach(e=>e.insertAdjacentHTML('afterbegin',icon(e.dataset.icon)))
const pressed=(e,v)=>e.setAttribute('aria-pressed',String(v))
const txt=(s,val)=>$(s).textContent=val
const num=n=>String(n).padStart(2,'0')
const stamp=t=>(t<10?'0':'')+String(t)
const visible=(s,v)=>$(s).hidden=!v
const frame=$('#still'),video=$('#movie'), opts=$('#options'),slider=$('#slider'),rail=$('#rail')
let which=1,time=4,mode='times',effect=0,film='walk',lastMode='',lastFilm='',focusBack
const filmUrl=k=>movies[k].file
function wide(on){
 if(on){focusBack=document.activeElement;document.body.classList.add('wide');$('#dismiss').focus({preventScroll:true})}
 else{document.body.classList.remove('wide');if(focusBack?.isConnected)focusBack.focus({preventScroll:true})}
}
function save(url,filename,action='保存画面'){
 const a=$('#download');a.href=url;a.download=filename;a.title=action;a.setAttribute('aria-label',action)
 a.innerHTML=icon('save',16)+'<span>'+action+'</span>'
}
function splitView(){
 const n=+slider.value
 $('#compare').style.setProperty('--split',n+'%')
 slider.setAttribute('aria-valuetext','左图 '+n+'%，右图 '+(100-n)+'%')
 $('#labelA').style.visibility=n<23?'hidden':'visible'
 $('#labelB').style.visibility=n>77?'hidden':'visible'
}
function selectSpot(n){
 which=(n+places.length)%places.length
 if(mode==='film')mode='times'
 if(effect===4&&!assets[places[which][0]].old)effect=0
 draw()
}
function keyButton(parent,cl,html,index,fn){
 let b=document.createElement('button')
 b.type='button';b.className=cl;b.innerHTML=html;b.dataset.n=index;b.onclick=()=>fn(index)
 parent.appendChild(b)
 return b
}
function chooseView(v){
 mode=v
 if(v==='compare'&&effect===4&&!assets[places[which][0]].old)effect=0
 draw()
}
function showMovie(id,play=false){
 film=id
 chooseView('film')
 if(play)video.play().catch(()=>{})
}
function seek(t){
 if(video.readyState>=1)video.currentTime=t
 else video.addEventListener('loadedmetadata',()=>video.currentTime=t,{once:true})
 video.play().catch(()=>{})
}
function jump(d){
 if(mode==='film')showMovie(film==='walk'?'cycle':'walk')
 else selectSpot(which+d)
}
function updateCues(){
 if(mode!=='film')return
 const cues=movies[film].cues
 all('.cue').forEach((b,i)=>pressed(b,video.currentTime>=cues[i][0]&&(i===cues.length-1||video.currentTime<cues[i+1][0])))
}
function choice(i){
 if(mode==='times')time=i
 if(mode==='compare'){
  effect=i
  if(effect===4&&!assets[places[which][0]].old)which=1
 }
 draw()
}
function draw(){
 const [id,name,level,copy]=places[which],map=assets[id]
 const viewing=mode==='times',cmp=mode==='compare',playing=mode==='film'
 const movie=movies[film],previousFocus=opts.contains(document.activeElement)?document.activeElement.dataset.n:null
 all('[data-view]').forEach(b=>pressed(b,b.dataset.view===mode))
 all('[data-film]').forEach(b=>pressed(b,b.dataset.film===film))
 all('.spot').forEach((b,i)=>{
   pressed(b,which===i&&!playing)
   const key=places[i][0]
   const img=b.querySelector('img'),phase=viewing?time:4
   if(img.dataset.phase!==String(phase)){
    img.src=assets[key].thumbs[phase]
    img.dataset.phase=String(phase)
   }
 })
 if(!playing)video.pause()
 visible('#image',!playing);$('#image').disabled=cmp
 visible('#compare',cmp);visible('#movie',playing);visible('#films',playing)
 visible('#filmfail',false)
 $('#prev').setAttribute('aria-label',playing?'上一段录像':'上一处')
 $('#next').setAttribute('aria-label',playing?'下一段录像':'下一处')
 opts.replaceChildren()
 txt('#title',playing?movie.title:name)
 txt('#meta',playing?'实机录像　/　00:24':'机位 '+num(which+1)+'　/　'+level)
 txt('#watch span',playing?(video.paused||lastFilm!==film?'播放录像':'暂停录像'):(viewing?'观看昼夜循环':'观看连续行走'))
 if(playing){
   const url=filmUrl(film)
   if(lastFilm!==film||!video.src){
      video.pause()
      video.poster=assets[movie.poster][4]
      video.src=url;lastFilm=film
   }else visible('#filmfail',!!video.error)
   txt('#desc',movie.copy)
   txt('#info','1280 × 720　·　30 fps　·　'+movie.rate)
   txt('#note','点击时间跳转。两段录像均为无声画面。')
   movie.cues.forEach(([t,word],i)=>keyButton(opts,'cue','<time>00:'+stamp(t)+'</time><span>'+word+'</span>',i,()=>seek(t)))
   save(url,movie.file,'保存录像')
   updateCues()
 }else{
   const on=cmp?4:time
   frame.src=map[on]
   frame.alt=name+' · '+times[on][0]+' · Godot 实机画面'
   save(map[on],'星涧驿-'+name+'-'+times[on][0]+'.webp')
   const choices=viewing?times:effects
   choices.forEach((v,i)=>{
      let old=cmp&&i===4
      let label=old&&!map.old?'上版 · 灯石桥':v[0]
      let when=viewing?v[1]:(old?'02 / 03':(i===3?'12 ↔ 23':'23:30'))
      let b=keyButton(opts,'when','<span class="inline">'+icon(v[viewing?2:1],21)+'<span>'+label+'</span></span><time>'+when+'</time>',i,choice)
      pressed(b,i===(viewing?time:effect))
   })
   if(cmp){
      const ef=effects[effect]
      $('#base').src=map[ef[2]];$('#base').alt=name+' · '+ef[3]
      txt('#labelA',ef[3]);txt('#labelB',ef[4]);txt('#desc',ef[5])
      txt('#info','拖动竖线比较左右画面')
      txt('#note',effect===4?'本项采用两版设计各自的取景。':'除对照项外，镜头与人物位置保持一致。')
      save(map[4],'星涧驿-'+name+'-深夜.webp','保存右图')
      splitView()
   }else{
      txt('#desc',copy);txt('#note','默认时钟每 12 分钟走完一天。')
      txt('#info','Godot 实机　·　1280 × 720　·　'+times[time][0]+' '+times[time][1])
   }
 }
 if(previousFocus!=null&&mode===lastMode)opts.children[+previousFocus]?.focus({preventScroll:true})
 lastMode=mode
}
places.forEach(([id,name],i)=>{
 let button=keyButton(rail,'spot','<img alt="" draggable="false"><span><i class="index">'+num(i+1)+'</i>'+name+'</span>',i,selectSpot)
 button.setAttribute('aria-label','查看'+name)
})
all('[data-view]').forEach(b=>b.onclick=()=>chooseView(b.dataset.view))
all('[data-film]').forEach(b=>b.onclick=()=>showMovie(b.dataset.film))
$('#prev').onclick=()=>jump(-1);$('#next').onclick=()=>jump(1)
$('#watch').onclick=()=>{
 if(mode!=='film')return showMovie(mode==='times'?'cycle':'walk',true)
 if(video.paused)video.play().catch(()=>{})
 else video.pause()
}
slider.oninput=splitView
$('#zoom').onclick=()=>wide(true);$('#dismiss').onclick=()=>wide(false)
$('#image').onclick=()=>wide(!document.body.classList.contains('wide'))
video.addEventListener('timeupdate',updateCues)
video.addEventListener('error',()=>{if(mode==='film')visible('#filmfail',true)})
video.addEventListener('play',()=>{if(mode==='film')txt('#watch span','暂停录像')})
video.addEventListener('pause',()=>{if(mode==='film')txt('#watch span',video.ended?'重新播放':'播放录像')})
document.addEventListener('keydown',e=>{
 if(e.altKey||e.metaKey||e.ctrlKey)return
 const k=e.key.toLowerCase()
 if(k==='escape'){wide(false);return}
 if(k==='f'){wide(!document.body.classList.contains('wide'));return}
 if((k==='arrowleft'||k==='arrowright')&&e.target!==slider&&e.target!==video){e.preventDefault();jump(k==='arrowleft'?-1:1)}
 if(/^[1-5]$/.test(k)){e.preventDefault();time=Number(k)-1;chooseView('times')}
})
draw()
</script>
</body></html>
