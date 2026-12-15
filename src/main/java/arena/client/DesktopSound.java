package arena.client;

import javax.sound.sampled.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import static arena.client.BattleAudio.Sound;

/** The standalone client has one output line. All disk access and mixing stay off Swing's EDT. */
final class DesktopSound implements AutoCloseable {
    private static final AudioFormat FORMAT=new AudioFormat(22050,16,2,true,false);
    private static final int FRAMES=256;
    private final BlockingQueue<Sound> requests=new ArrayBlockingQueue<>(80);
    private final Map<String,byte[]> samples=new HashMap<>();
    private final List<Voice> voices=new ArrayList<>();
    private final ExecutorService loader=Executors.newSingleThreadExecutor(r->{
        var t=new Thread(r,"music-loader");t.setDaemon(true);return t;
    });
    private final java.util.concurrent.atomic.AtomicReference<Voice> pending=new java.util.concurrent.atomic.AtomicReference<>();
    private volatile String wanted="";
    private volatile boolean muted,closed;
    private Thread thread;
    void mute(boolean value){muted=value;}
    void accept(Sound sound){
        if(closed)return;
        if(sound.name().equals("clear"))requests.clear();
        if(sound.name().startsWith("music/")||sound.name().equals("clear")||sound.name().equals("stop")){
            wanted=sound.name();pending.set(null);
        }
        requests.offer(sound);
        if(thread==null){
            thread=new Thread(this::run,"battle-mixer");
            thread.setDaemon(true);thread.start();
        }
    }
    private static byte[] pcm(String name)throws IOException,UnsupportedAudioFileException{
        try(var raw=DesktopSound.class.getResourceAsStream("/audio/"+name+".wav")){
            if(raw==null)throw new FileNotFoundException(name);
            try(var data=AudioSystem.getAudioInputStream(new BufferedInputStream(raw))){
                var f=data.getFormat();
                if(f.getSampleRate()!=22050||f.isBigEndian()||f.getSampleSizeInBits()!=16||
                        f.getChannels()!=(name.startsWith("music/")?2:1))throw new IOException("Unexpected PCM: "+name);
                return data.readAllBytes();
            }
        }
    }
    private void process(Sound s){
        String key=s.name();
        if(key.equals("clear")||key.equals("stop")||s.loop()>=0){
            for(var v:voices)if(key.equals("clear")||v.music)v.release();
            if(s.loop()>=0)loader.execute(()->{
                if(!wanted.equals(key)||closed)return;
                try{
                    Voice track=new Voice(s,pcm(key));
                    if(wanted.equals(key)&&!closed)pending.set(track);
                }catch(Exception ex){System.err.println("音乐缺失 "+key);}
            });
            return;
        }
        if(muted)return;
        try{
            byte[] data=samples.get(key);
            if(data==null){data=pcm(key);samples.put(key,data);}
            if(voices.size()>=22)voices.stream().filter(v->!v.music).findFirst().ifPresent(voices::remove);
            voices.add(new Voice(s,data));
        }catch(Exception ex){System.err.println("音效缺失 "+key);}
    }
    private static final class Voice {
        final Sound sound;final byte[] pcm;final boolean music;
        final float left,right;
        int at,end,remaining=Integer.MAX_VALUE;
        Voice(Sound sound,byte[] pcm){
            this.sound=sound;this.pcm=pcm;music=sound.loop()>=0;
            end=pcm.length/(music?4:2);
            if(sound.limit()>0)end=Math.min(end,sound.limit()*22050/1000);
            left=(float)(sound.gain()*Math.sqrt(1-sound.pan()));
            right=(float)(sound.gain()*Math.sqrt(1+sound.pan()));
        }
        void release(){remaining=Math.min(remaining,music?6600:550);}
        int sample(int offset){return (pcm[offset]&255)|(pcm[offset+1]<<8);}
        boolean mix(float[] mix,float duck){
            for(int i=0;i<mix.length;i+=2){
                if(at>=end){
                    if(!music||sound.loop()>=end)return true;
                    at=sound.loop();
                }
                if(remaining<=0)return true;
                int p=at*(music?4:2);
                float env=music?duck*Math.min(1,at/3600f):Math.min(1,(end-at)/550f);
                env*=Math.min(1f,remaining--/(music?6600f:550f));
                mix[i]+=sample(p)*left*env;
                mix[i+1]+=sample(music?p+2:p)*right*env;
                at++;
            }
            return false;
        }
    }
    private void run(){
        try(var line=AudioSystem.getSourceDataLine(FORMAT)){
            line.open(FORMAT,FRAMES*4*6);line.start();
            float[] mix=new float[FRAMES*2];byte[] buffer=new byte[FRAMES*4];
            float duck=1;
            while(!closed){
                for(Sound s;(s=requests.poll())!=null;)process(s);
                Voice incoming=pending.getAndSet(null);
                if(incoming!=null){
                    if(incoming.sound.name().equals(wanted))voices.add(incoming);
                }
                Arrays.fill(mix,0);
                boolean cry=voices.stream().anyMatch(v->v.sound.name().startsWith("cry/"));
                duck+=( (cry?.60f:1f)-duck )*(cry?.35f:.06f);
                float gain=duck;
                voices.removeIf(v->v.mix(mix,gain));
                for(int i=0;i<mix.length;i++){
                    int n=muted?0:(int)Math.max(-32767,Math.min(32767,mix[i]));
                    buffer[i*2]=(byte)n;buffer[i*2+1]=(byte)(n>>8);
                }
                line.write(buffer,0,buffer.length);
            }
        }catch(Exception ex){System.err.println("音频设备不可用，继续静音运行。");}
        finally{close();}
    }
    public void close(){closed=true;loader.shutdownNow();}
}
