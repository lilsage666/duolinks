package app.lanpocket.remote;
import android.content.Context;
import android.media.*;

/** Original local mechanical/UI samples; never alters Android volume or ringer state. */
final class UiEffects {
 private SoundPool pool;private int stream=0,pendingType=-1,pendingLevel=0;private long pendingAt;private final int[] ids=new int[5];private final java.util.Set<Integer> loaded=java.util.Collections.synchronizedSet(new java.util.HashSet<>());
 private final AudioManager audio;private final android.app.NotificationManager notifications;
 UiEffects(Context c){audio=(AudioManager)c.getSystemService(Context.AUDIO_SERVICE);notifications=c.getSystemService(android.app.NotificationManager.class);try{AudioAttributes attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();pool=new SoundPool.Builder().setMaxStreams(1).setAudioAttributes(attrs).build();pool.setOnLoadCompleteListener((p,id,status)->{if(status==0){loaded.add(id);if(pendingType>=0&&ids[pendingType]==id){int type=pendingType,level=pendingLevel;long age=android.os.SystemClock.elapsedRealtime()-pendingAt;pendingType=-1;if(age>=0&&age<=250)play(type,level);}}});String[] names={"key_thock","key_clack","key_tactile","key_clicky","dial_detent"};for(int i=0;i<names.length;i++){int res=c.getResources().getIdentifier(names[i],"raw",c.getPackageName());if(res!=0)ids[i]=pool.load(c,res,1);}}catch(RuntimeException ignored){close();}}
 boolean audible(){try{return audio!=null&&audio.getRingerMode()==AudioManager.RINGER_MODE_NORMAL&&audio.getStreamVolume(AudioManager.STREAM_MUSIC)>0&&interruptionAllowed();}catch(RuntimeException e){return false;}}
 boolean interruptionAllowed(){if(notifications==null)return true;int mode=notifications.getCurrentInterruptionFilter();return mode!=android.app.NotificationManager.INTERRUPTION_FILTER_NONE&&mode!=android.app.NotificationManager.INTERRUPTION_FILTER_ALARMS;}
 void key(String profile,int level){int i=SoundProfile.index(profile);if(i<4)play(i,level);}
 void dial(int level){play(4,level);}
 private void play(int type,int level){float gain=FeedbackLevel.sound(level);if(gain<=0||pool==null||type<0||type>=ids.length||ids[type]==0||!audible())return;if(!loaded.contains(ids[type])){pendingType=type;pendingLevel=level;pendingAt=android.os.SystemClock.elapsedRealtime();return;}pendingType=-1;try{if(stream!=0)pool.stop(stream);stream=pool.play(ids[type],gain,gain,1,0,1f);}catch(RuntimeException ignored){}}
 void silence(){pendingType=-1;if(pool!=null&&stream!=0){try{pool.stop(stream);}catch(RuntimeException ignored){}stream=0;}}
 void close(){silence();if(pool!=null){pool.release();pool=null;}loaded.clear();}
}
