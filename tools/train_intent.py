"""Train the 5M opponent model on Apple Silicon. Input is produced by arena.server.IntentData."""
import argparse
import json
import math
import time
from pathlib import Path
import numpy as np
import mlx.core as mx
import mlx.nn as nn
import mlx.optimizers as optim
from mlx.utils import tree_flatten

SEED=145031
BATCH=512

class Block(nn.Module):
    def __init__(self):
        super().__init__()
        self.up=nn.Linear(512,1440)
        self.down=nn.Linear(1440,512)
        self.noise=nn.Dropout(.32)

    def __call__(self,x):
        return x+.5*self.down(self.noise(nn.relu(self.up(x))))

class Intent(nn.Module):
    def __init__(self):
        super().__init__()
        self.species=nn.Embedding(733,38)
        self.last=nn.Embedding(561,28)
        self.input=nn.Linear(461,512)
        self.blocks=[Block() for _ in range(3)]
        self.noise=nn.Dropout(.24)
        self.output=nn.Linear(512,566)

    def __call__(self,x,keys):
        species=self.species(keys[:,:4]).reshape(-1,152)
        actions=self.last(keys[:,4:]).reshape(-1,56)
        h=nn.relu(self.input(mx.concatenate([x,species,actions],axis=1)))
        for block in self.blocks:
            h=block(h)
        return self.output(self.noise(h))

    def ordered(self):
        yield self.species.weight
        yield self.last.weight
        yield self.input.weight
        yield self.input.bias
        for b in self.blocks:
            yield b.up.weight
            yield b.up.bias
            yield b.down.weight
            yield b.down.bias
        yield self.output.weight
        yield self.output.bias

def loss_fn(model,features,keys,labels):
    logits=model(features,keys)
    intent=nn.losses.cross_entropy(logits[:,:6],labels[:,0],label_smoothing=.02)
    move=nn.losses.cross_entropy(logits[:,6:],labels[:,1],label_smoothing=.015)
    return mx.mean(intent+.32*move)

def probability(logits,temp=1.):
    z=logits/temp
    e=np.exp(z-z.max(1,keepdims=True))
    return e/e.sum(1,keepdims=True)

def metrics(logits,y,temp=1.):
    p=probability(logits[:,:6],temp)
    return dict(n=len(y),accuracy=float(np.mean(p.argmax(1)==y[:,0])),
                switch_brier=float(np.mean((p[:,0]-(y[:,0]==0))**2)),
                nll=float(-np.log(p[np.arange(len(y)),y[:,0]].clip(1e-12)).mean()),
                move_top1=float(np.mean(logits[:,6:].argmax(1)==y[:,1])))

def main(args):
    mx.set_default_device(mx.gpu)
    mx.random.seed(SEED)
    rng=np.random.default_rng(SEED)
    model=Intent()
    count=sum(v.size for _,v in tree_flatten(model.trainable_parameters()))
    assert count==5_000_000 and sum(v.size for v in model.ordered())==count
    device=mx.device_info()["device_name"]
    data=np.memmap(args.frames,dtype=">i4",mode="r").reshape(-1,264)
    fold,gen,game=data[:,:3].T.astype(np.int32)
    keys=data[:,5:11].astype(np.int32)
    labels=data[:,3:5].astype(np.int32)
    x=data[:,11:].view(">f4").astype(np.float32)
    assert set(fold)=={0,1,2,3,4} and np.isfinite(x).all()
    assert keys[:,:4].min()>=0 and keys[:,:4].max()<733 and keys[:,4:].min()>=0 and keys[:,4:].max()<561
    for a,b in ((0,4),(1,2),(1,3),(2,3)):
        assert not set(game[fold==a]).intersection(game[fold==b])
    fit,hum,dev,test,simtest=(np.flatnonzero(fold==i) for i in range(5))
    stats=dict(device=device,seed=SEED,parameters=count,folds=[
        dict(rows=len(z),games=len(np.unique(game[z]))) for z in (fit,hum,dev,test,simtest)])
    print(json.dumps(stats),flush=True)
    train=np.concatenate((fit,hum))
    mean=x[train].mean(axis=0)
    scale=np.maximum(x[train].std(axis=0),.24)
    normalized=np.clip((x-mean)/scale,-5.,5.)
    X,K,Y=map(mx.array,(normalized,keys,labels))
    mx.eval(X,K,Y,model.parameters())
    def infer(indices):
        model.eval()
        out=[]
        for start in range(0,len(indices),1024):
            j=mx.array(indices[start:start+1024].astype(np.int32))
            out.append(np.array(model(X[j],K[j])))
        return np.concatenate(out)
    args.dir.mkdir(exist_ok=True,parents=True)
    best=float('inf')
    best_file=args.dir/"best.safetensors"
    epochs=[]
    t=time.monotonic()
    loss_grad=nn.value_and_grad(model,loss_fn)
    for phase,num,lr in (("sim",args.pretrain,.00065),("human",args.epochs,.00024)):
        adam=optim.AdamW(learning_rate=lr,weight_decay=.035,bias_correction=True)
        stale=0
        for epoch in range(num):
            model.train()
            ids=np.concatenate((fit,hum)) if phase=="sim" else np.concatenate((hum,rng.choice(fit,len(hum)//2,replace=False)))
            ids=rng.permutation(ids).astype(np.int32)
            adam.learning_rate=lr*(.2+.8*math.cos(math.pi*epoch/(2*num))**2)
            loss_total=0.
            for start in range(0,len(ids),BATCH):
                j=mx.array(ids[start:start+BATCH])
                loss,grads=loss_grad(model,X[j],K[j],Y[j])
                adam.update(model,grads)
                mx.eval(loss,model.parameters(),adam.state)
                loss_total+=float(loss.item())*len(j)
            v=metrics(infer(dev),labels[dev])
            row=dict(phase=phase,epoch=epoch+1,loss=round(loss_total/len(ids),5),dev=v,
                     seconds=round(time.monotonic()-t,2))
            print(json.dumps(row),flush=True)
            epochs.append(row)
            if not np.isfinite(v["nll"]):
                raise RuntimeError("Non-finite validation loss")
            if v["nll"]<best:
                best=v["nll"]
                stats["selected"]=[phase,epoch+1]
                model.save_weights(str(best_file))
                stale=0
            else:
                stale+=1
            if phase=="human" and stale>=5:
                break
    model.load_weights(str(best_file))
    val=infer(dev)
    temp=min(np.arange(.75,1.551,.025),key=lambda u: metrics(val,labels[dev],u)["nll"])
    stats["temperature"]=round(float(temp),4)
    stats["dev"]=metrics(val,labels[dev],temp)
    # Freeze before any SPL XVII evaluation. Big-endian float32, no runtime Python dependency.
    with (args.dir/"arena-intent.bin").open("wb") as file:
        file.write(b"ARINT001")
        for arr in [np.array([temp]),mean,scale,*model.ordered()]:
            np.asarray(arr,dtype=">f4").tofile(file)
    # MLX on the M5 uses different matrix kernels on GPU and CPU. Evaluate the
    # exported model in CPU float32 as well, for the deployment parity check.
    ids=dev[:12]
    gpu_logits=infer(ids)
    mx.set_default_device(mx.cpu)
    cpu=Intent()
    cpu.load_weights(str(best_file))
    cpu.eval()
    reference=np.array(cpu(mx.array(normalized[ids]),mx.array(keys[ids])))
    mx.set_default_device(mx.gpu)
    stats["gpu_cpu_max"]=float(np.max(np.abs(probability(gpu_logits[:,:6],temp)-probability(reference[:,:6],temp))))
    with (args.dir/"vectors.bin").open("wb") as file:
        for i,logits in zip(ids,reference):
            data[i,5:].tofile(file)
            np.array(probability(logits[None,:6],temp),dtype=">f4").tofile(file)
            np.array(probability(logits[None,6:]),dtype=">f4").tofile(file)
    for name,idx in (("gen4",test[gen[test]==4]),("gen5",test[gen[test]==5]),("simtest",simtest)):
        stats[name]=metrics(infer(idx),labels[idx],temp)
    stats["elapsed"]=round(time.monotonic()-t,1)
    stats["peak_mb"]=round(mx.get_peak_memory()/1e6,1)
    print(json.dumps(stats),flush=True)
    stats["epochs"]=epochs
    (args.dir/"metrics.json").write_text(json.dumps(stats,indent=2)+"\n")

if __name__=="__main__":
    parser=argparse.ArgumentParser()
    parser.add_argument("frames",type=Path)
    parser.add_argument("dir",type=Path)
    parser.add_argument("--pretrain",type=int,default=4)
    parser.add_argument("--epochs",type=int,default=18)
    main(parser.parse_args())
