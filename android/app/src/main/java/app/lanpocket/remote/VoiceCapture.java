package app.lanpocket.remote;
import android.media.*;
import java.io.*;
import java.util.Arrays;

/** User-initiated transient PCM memory only. No recording file. */
final class VoiceCapture {
  private final AudioRecord rec;
  private final byte[] pcm; // fixed transient buffer; foreground lease reserves upload time
  private Thread reader;private volatile boolean active;private volatile String error;private volatile int pos=0;
  VoiceCapture(){this(120);}
  VoiceCapture(int maxSeconds){
    pcm=new byte[16000*2*Math.max(1,Math.min(120,maxSeconds))];
    int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
    if(min<=0)throw new IllegalStateException(UiLex.s("手机不支持 16kHz PCM"));
    rec=new AudioRecord(MediaRecorder.AudioSource.MIC,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min,4096)*2);
    if(rec.getState()!=AudioRecord.STATE_INITIALIZED){rec.release();throw new IllegalStateException(UiLex.s("麦克风初始化失败"));}
  }
  void start(){
    try{rec.startRecording();if(rec.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException(UiLex.s("麦克风启动失败"));}
    catch(RuntimeException e){rec.release();throw e;}
    active=true;
    reader=new Thread(()->{
      short[] buf=new short[2048];
      while(active&&pos+2<=pcm.length){
        int n=rec.read(buf,0,Math.min(buf.length,(pcm.length-pos)/2));if(n<0){if(active)error=UiLex.s("麦克风读取失败");break;}
        for(int i=0;i<n;i++){short v=buf[i];pcm[pos++]=(byte)v;pcm[pos++]=(byte)(v>>8);}
      }
      Arrays.fill(buf,(short)0);
    },"desklink-voice-capture");reader.start();
  }
  boolean complete(){return pos>=pcm.length||error!=null;}
  byte[] stop(boolean keep)throws IOException{
    active=false;try{rec.stop();}catch(RuntimeException ignored){}
    boolean done=true;try{reader.join(1000);done=!reader.isAlive();}catch(InterruptedException e){done=false;Thread.currentThread().interrupt();}
    rec.release();try{
      if(!keep)return null;
      if(!done||error!=null||pos<3200)throw new IOException(error==null?UiLex.s("录音太短或停止失败"):error);
      return Wav.wrap(pcm,pos);
    }finally{Arrays.fill(pcm,(byte)0);}
  }
}
