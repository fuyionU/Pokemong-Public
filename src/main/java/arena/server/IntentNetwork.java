package arena.server;

import java.io.*;
import java.nio.*;
import java.util.*;

/** 训练端见 tools/train_intent.py。只对公开帧推理，参数只读，临时数组属于单次调用。 */
final class IntentNetwork {
    static final int PARAMETERS=5_000_000;
    private static final int D=IntentFrame.NUMERIC, IN=461, H=512, MID=1440;
    private final float[] w=new float[1+2*D+PARAMETERS];
    private static final class Lazy {static final IntentNetwork NET=new IntentNetwork();}
    record Prediction(double[] intent,double[] moves){}
    private IntentNetwork(){
        try(var stream=new DataInputStream(Objects.requireNonNull(
                getClass().getResourceAsStream("/arena-intent.bin"),"缺少对战模型"))){
            if(stream.readLong()!=0x4152494e54303031L)throw new IOException("对战模型版本错误");
            byte[] data=new byte[4*w.length];
            stream.readFully(data);
            if(stream.read()!=-1)throw new IOException("对战模型长度错误");
            ByteBuffer.wrap(data).asFloatBuffer().get(w);
            for(float value:w)if(!Float.isFinite(value))throw new IOException("对战模型数值错误");
            if(w[0]<=0)throw new IOException("概率校准参数错误");
            for(int j=0;j<D;j++)if(w[1+D+j]<=0)throw new IOException("特征尺度错误");
        }catch(IOException e){throw new UncheckedIOException(e);}
    }
    static Prediction predict(IntentFrame frame){return Lazy.NET.forward(frame);}
    private int linear(int offset,float[] input,float[] output,boolean relu){
        int bias=offset+input.length*output.length;
        for(int i=0;i<output.length;i++){
            float a=0,b=0,c=0,d=0;
            int j=0;
            for(;j+3<input.length;j+=4){
                a+=w[offset++]*input[j];b+=w[offset++]*input[j+1];
                c+=w[offset++]*input[j+2];d+=w[offset++]*input[j+3];
            }
            for(;j<input.length;j++)a+=w[offset++]*input[j];
            float value=(a+b)+(c+d)+w[bias+i];
            output[i]=relu?Math.max(0,value):value;
        }
        return bias+output.length;
    }
    private static double[] softmax(float[] z,int from,int size,double temperature){
        double[] p=new double[size];
        double peak=z[from],sum=0;
        for(int i=1;i<size;i++)peak=Math.max(peak,z[from+i]);
        for(int i=0;i<size;i++)sum+=p[i]=Math.exp((z[from+i]-peak)/temperature);
        for(int i=0;i<size;i++)p[i]/=sum;
        return p;
    }
    private Prediction forward(IntentFrame frame){
        float[] x=new float[IN];
        for(int i=0;i<D;i++)x[i]=Math.max(-5,Math.min(5,(frame.numeric()[i]-w[i+1])/w[1+D+i]));
        int offset=1+2*D;
        for(int i=0;i<4;i++)System.arraycopy(w,offset+38*frame.keys()[i],x,D+38*i,38);
        offset+=733*38;
        for(int i=0;i<2;i++)System.arraycopy(w,offset+28*frame.keys()[4+i],x,D+152+28*i,28);
        offset+=561*28;
        float[] h=new float[H],wide=new float[MID],step=new float[H],output=new float[566];
        offset=linear(offset,x,h,true);
        for(int i=0;i<3;i++){
            offset=linear(offset,h,wide,true);
            offset=linear(offset,wide,step,false);
            for(int j=0;j<H;j++)h[j]+=.5f*step[j];
        }
        if(linear(offset,h,output,false)!=w.length)throw new IllegalStateException("对战模型层数错误");
        return new Prediction(softmax(output,0,6,w[0]),softmax(output,6,560,1));
    }
}
