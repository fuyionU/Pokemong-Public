"""Render the supplied Platinum sequences offline for the local game. Read the package as-is, including its nonstandard signed bends."""
import os, wave, struct, csv, functools, math, json, re, collections
from pathlib import Path
import numpy as np
S=Path(os.environ['SOUND'])
O=Path(__file__).resolve().parents[1]

G=Path(os.environ['GAME'])
R=G/'src/main/resources'
def rows(n):
    return list(csv.DictReader((S/n).open(encoding='utf-8-sig')))
info=rows('05_元数据/sequence_info.csv')
seq={r['名称']:r for r in info}
aliases=collections.defaultdict(list)
for r in info:
    aliases[Path(r['文件']).stem].append(r['名称'])
def key(s):
    if s in seq:return s
    if s.startswith(('DP_','PL_')) and 'SEQ_SE_'+s in seq: return 'SEQ_SE_'+s
    if s=='SE_CONFIRM':return 'SEQ_SE_DP_SELECT'
    if s in aliases:return aliases[s][0]
    raise ValueError(s)
def fromcmd(s):
    name,idx=re.fullmatch(r'(.+)_sseq(?:_(\d+))?',s).groups()
    return aliases[name][int(idx or '0')]
def file(k):
    return Path(seq[k]['文件']).stem
def short(k):
    return file(k).removeprefix('SEQ_SE_')
banks={k['name']:k['waves'] for k in json.load((S/'05_元数据/pl_sound_data.json').open())['bankInfo'] if k.get('waves')}
bfiles={p.stem:p for p in S.glob('*/banks/*.txt')}
samples={p.name:p for p in S.glob('*/samples_pcm/*') if p.is_dir()}
HZ=22050
def read(f):
    with wave.open(str(f),'rb') as w:
        assert w.getsampwidth()==2
        return np.frombuffer(w.readframes(w.getnframes()),'<i2').astype(float).reshape(-1,w.getnchannels()).mean(axis=1)/32768,w.getframerate()
def write(f,y,rate=HZ):
    f.parent.mkdir(exist_ok=True,parents=True)
    with wave.open(str(f),'wb') as w:
        w.setparams((1 if y.ndim==1 else y.shape[1],2,rate,0,'NONE','NONE'))
        w.writeframes((y.clip(-.995,.995)*32767).astype('<i2').tobytes())
@functools.cache
def sample(arc,idx):
    p=samples[arc]/f'{idx:03d}.wav'
    a,h=read(p)
    ad=(p.parents[2]/'samples_adpcm_original'/arc/p.name).read_bytes()
    sm=ad.rfind(b'smpl')
    loop=None
    if sm>0 and len(ad)>=sm+68:
        start,end=struct.unpack_from('<II',ad,sm+52)
        if start<end and start<len(a):loop=start,min(end+1,len(a))
    return a,h,loop
@functools.cache
def instruments(bank):
    m={}
    for line in bfiles[bank].read_text().splitlines():
        if not line.strip():continue
        a=[x.strip() for x in line.split(',')]
        if line[0].isspace():
            cap=next(caps)
            rec=list(map(int,a))
            for k in range(bottom,cap+1):m[prg,k]=rec
            bottom=cap+1
        else:
            prg,typ=int(a[0]),a[1]
            if typ=='NULL':continue
            if typ=='Drums':
                bottom=int(a[2]);caps=iter(range(bottom,int(a[3])+1))
            elif typ=='Keysplit':
                bottom=0;caps=iter(map(int,a[2:]))
            else:
                rec=[{'Single':1,'PSG1':2,'PSG2':3}[typ]]+list(map(int,a[2:]))
                for k in range(128):m[prg,k]=rec
    return m
def midi(data,repeat=False,marks=None):
    ppq=int.from_bytes(data[12:14],'big')
    i=14;tracks=[];labels={}
    def var():
        nonlocal i
        value=0
        while True:
            b=data[i];i+=1
            value=(value<<7)|(b&127)
            if b<128:return value
    while i<len(data):
        assert data[i:i+4]==b'MTrk'
        end=i+8+int.from_bytes(data[i+4:i+8],'big');i+=8
        tr=[];tracks.append(tr)
        while i<end:
            delta=var();b=data[i];i+=1
            if b==255:
                tag=data[i];i+=1
                n=var();v=data[i:i+n];i+=n
                if tag==1 and v.startswith(b'LABEL'):labels[v[-2:]]=tr,len(tr)+1
                tr.append((delta,255,tag,v))
            else:
                assert b>=128
                cmd=b>>4
                x=data[i];i+=1;y=0
                if cmd not in (12,13):y=data[i];i+=1
                tr.append((delta,cmd,x,y))
    events=[]
    for channel,tr in enumerate(tracks):
        t=0;j=0;stack=[];loops=[];passes=0
        for it in range(100000):
            if j>=len(tr):break
            dt,c,x,y=tr[j];t+=dt;j+=1
            if t>ppq*3000:break
            if c==255:
                if x==1 and y.startswith(b'LABEL'):events.append((t,channel,-1,y[-2:],0))
                if x==1 and y.startswith(b'JUMP'):events.append((t,channel,-2,y[-2:],0))
                if x==47:
                    events.append((t,channel,0,0,0))
                    break
                if x==81:events.append((t,channel,c,x,int.from_bytes(y,'big')))
                elif x==1 and y.startswith((b'CALL',b'JUMP')):
                    if y.startswith(b'JUMP'):
                        if not repeat or passes>=2:
                            events.append((t,channel,0,0,0))
                            break
                        passes+=1
                    else:stack.append((tr,j))
                    tr,j=labels[y[-2:]]
                elif x==6 and y==b'\xfd':
                    if not stack:break
                    tr,j=stack.pop()
            elif c==11 and x==89:loops.append([j,y if y>0 else 1])
            elif c==11 and x==90 and loops:
                loops[-1][1]-=1
                if loops[-1][1]>0:j=loops[-1][0]
                else:loops.pop()
            else:events.append((t,channel,c,x,y))
    sec=tick=0;tempo=500000
    for t,k,c,x,y in sorted(events,key=lambda e:e[0]):
        sec+=(t-tick)*tempo/1e6/ppq;tick=t
        if c<0:
            if marks is not None:marks.append((k,c,x,sec))
        elif c==255:tempo=y
        else:yield sec,k,c,x,y
def signed(v):return v if v<128 else v-256
def notes(data,bgm,limit):
    pending=collections.defaultdict(collections.deque)
    programs=[0]*16;ctrl=[{7:127,10:64,11:127,12:127,13:0,20:2,128:0} for _ in programs]
    mixed=[];lanes=[[] for _ in programs]
    for sec,k,c,x,y in midi(data,False):
        if sec>limit:break
        cfg=ctrl[k]
        if c==0:
            for (chan,pitch),queue in pending.items():
                if k==chan:
                    while queue:mixed.append((*queue.popleft(),sec))
        if c==12:programs[k]=x
        if c in (11,14):
            if c==14:cfg[128]=signed(y)
            else:cfg[x]=y
            bend=cfg[128]*cfg[20]/128+signed(cfg[13])
            gain=(cfg[7]*cfg[11]*cfg[12]/(127**3))**1.75
            lanes[k].append((sec,bend,gain,cfg[10]))
        if c==9 and y:
            pending[k,x].append((sec,k,programs[k],x,y,cfg.copy()))
        if (c==8 or (c==9 and not y)) and pending[k,x]:
            mixed.append((*pending[k,x].popleft(),sec))
    for q in pending.values():
        for n in q:mixed.append((*n,limit))
    return sorted(mixed,key=lambda n:n[0]),[np.array([(0.,0.,1.,64.),*v]).T for v in lanes]
def fall(v):
    if v==127:return 65535
    if v==126:return 15360
    return v*2+1 if v<50 else 7680/(126-v)
def attack(a):
    if a==127:return .00085
    coef=([0,1,5,14,26,38,51,63,73,84,92,100,109,116,123,127,132,137,143][127-a] if a>=109 else 255-a)
    return min(1.2,max(.001,.0052*math.log(.08)/math.log(coef/256.)))
def render(k,limit=None):
    meta=seq[k];bgm=meta['类别']=='BGM'
    if not limit:limit=19 if bgm else 6.0
    bank=meta['银行'];instr=instruments(bank)
    mixed,lanes=notes((S/meta['文件']).read_bytes(),bgm,limit)
    z=np.zeros((round(HZ*limit),2) if bgm else (round(HZ*limit),))
    end=0
    for start,ch,pc,n,vel,cfg,stop in mixed:
        desc=instr.get((pc,n))
        if not desc or not desc[0]:continue
        typ,idx,arc,root,a,d,s,r,pan=desc
        a,d,s,r=[min(127,cfg.get(85+i,v)) for i,v in enumerate((a,d,s,r))]
        gate=max(.005,stop-start)
        rel=np.clip(346/fall(r),.005,.52 if not bgm else .95)
        begin=round(start*HZ);last=min(len(z),begin+round((gate+rel)*HZ))
        if last<=begin:continue
        time=np.arange(last-begin)/HZ
        ts,bs,vs,ps=lanes[ch]
        ids=np.searchsorted(ts,np.minimum(start+time,stop-1e-7),side='right')-1
        bend=bs[ids];volume=vs[ids]
        if cfg.get(1) and not cfg.get(22):
            bend+=np.sin(time*math.tau*cfg.get(21,16)*.36)*cfg[1]*cfg.get(23,1)/130
        phase=np.cumsum(2**((n-root+bend)/12))/HZ
        if typ==1:
            w,hz,loop=sample(banks[bank][arc],idx)
            pos=phase*hz
            if loop:
                x,y=loop;sel=pos>=y
                pos[sel]=x+(pos[sel]-x)%(y-x)
            snd=np.interp(pos,np.arange(len(w)),w,right=0.)
        elif typ==2:
            f=phase*261.6256
            duty=min(.875,(idx+1)/8)
            snd=(((f%1)<duty)*1.-duty)*.58
        else:
            snd=np.random.default_rng(797).uniform(-.3,.3,32768)[(phase*32768).astype(int)%32768]
        att=attack(a)
        sustain=(s/127.)**2
        env=np.minimum(1,(time+.00001)/att)**1.6*np.maximum(sustain,np.exp(-np.maximum(0,time-att)*fall(d)/55.0))
        env*=np.exp(-np.maximum(0,time-gate)*6.5/rel)
        sig=snd*env*volume*(vel/127)**1.85
        if bgm:
            side=(ps[ids]+pan-64).clip(0,127)/127
            z[begin:last,0]+=sig*np.sqrt(1-side)
            z[begin:last,1]+=sig*np.sqrt(side)
        else:z[begin:last]+=sig
        end=max(last,end)
    z=z[:end]
    if end<1 or np.max(abs(z))<1e-8:raise ValueError('silent '+k)
    if bgm:
        for delay,mix in ((.076,.09),(.141,.06),(.217,.04)):
            offset=int(delay*HZ)
            z[offset:]+=mix*z[:-offset,::-1]
    else:
        nz=np.nonzero(abs(z)>np.max(abs(z))*.003)[0]
        z=z[:nz[-1]+500]
    pk=np.max(abs(z));rms=np.mean(z**2)**.5
    z*=min(.87/pk,(.105 if bgm else .135)/rms)
    fade=min(len(z)//3,int((1.1 if bgm else .026)*HZ))
    if fade and not bgm:z[-fade:]*=np.linspace(1,0,fade).reshape([-1]+[1]*(z.ndim-1))
    return z
