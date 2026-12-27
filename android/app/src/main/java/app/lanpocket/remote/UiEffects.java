package app.lanpocket.remote;
import android.content.Context;
import android.media.*;

/** Original local mechanical/UI samples; never alters Android volume or ringer state. */
final class UiEffects {
 static final String[] FOLEY={"key_round","key_square","key_tall","key_wide","key_large","switch_on","switch_off","rotary_tick","lamp_nod","lamp_spring","lamp_land","lamp_shy","lamp_release","lamp_curious"};
 static final int[][] PATTERNS={{10},{16},{9,-13,14},{21},{28,-12,12},{8,-16,16},{18,-12,7},{8},{9,-21,8},{10,-14,20},{27},{7,-27,7},{9,-14,12},{9,-28,12}};
 static boolean known(String id){return java.util.Arrays.asList(FOLEY).contains(id);}
 static int[] pattern(String s){int i=java.util.Arrays.asList(FOLEY).indexOf(s);return i<0?null:PATTERNS[i];}
 private static final int B_OFFSET=5+FOLEY.length;
 static int sampleIndex(String id,String profile){int i=java.util.Arrays.asList(FOLEY).indexOf(id),ix=SoundProfile.index(profile);if(i<0||ix<0||ix>=4)return -1;return i<5?(ix==0?5+i:ix==1?B_OFFSET+i:ix):5+i;}
 void foley(String id,String profile,int level){int sample=sampleIndex(id,profile);if(sample>=0)play(sample,level);}
 private SoundPool pool;private int stream=0,pendingType=-1,pendingLevel=0;private long pendingAt;private final int[] ids=new int[B_OFFSET+5];private final java.util.Set<Integer> loaded=java.util.Collections.synchronizedSet(new java.util.HashSet<>());
 private final AudioManager audio;private final android.app.NotificationManager notifications;
 UiEffects(Context c){audio=(AudioManager)c.getSystemService(Context.AUDIO_SERVICE);notifications=c.getSystemService(android.app.NotificationManager.class);try{AudioAttributes attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();pool=new SoundPool.Builder().setMaxStreams(1).setAudioAttributes(attrs).build();pool.setOnLoadCompleteListener((p,id,status)->{if(status==0){loaded.add(id);if(pendingType>=0&&ids[pendingType]==id){int type=pendingType,level=pendingLevel;long age=android.os.SystemClock.elapsedRealtime()-pendingAt;pendingType=-1;if(age>=0&&age<=250)play(type,level);}}});String[] names={"key_thock","key_clack","key_tactile","key_clicky","dial_detent"};for(int i=0;i<names.length;i++){int res=c.getResources().getIdentifier(names[i],"raw",c.getPackageName());if(res!=0)ids[i]=pool.load(c,res,1);}for(int i=0;i<FOLEY.length;i++){int res=c.getResources().getIdentifier(FOLEY[i],"raw",c.getPackageName());if(res!=0)ids[5+i]=pool.load(c,res,1);}for(int i=0;i<5;i++){int res=c.getResources().getIdentifier("b_"+FOLEY[i],"raw",c.getPackageName());if(res!=0)ids[B_OFFSET+i]=pool.load(c,res,1);}}catch(RuntimeException ignored){close();}}
 boolean audible(){try{return audio!=null&&audio.getRingerMode()==AudioManager.RINGER_MODE_NORMAL&&audio.getStreamVolume(AudioManager.STREAM_MUSIC)>0&&interruptionAllowed();}catch(RuntimeException e){return false;}}
 boolean interruptionAllowed(){if(notifications==null)return true;int mode=notifications.getCurrentInterruptionFilter();return mode!=android.app.NotificationManager.INTERRUPTION_FILTER_NONE&&mode!=android.app.NotificationManager.INTERRUPTION_FILTER_ALARMS;}
 void key(String profile,int level){int i=SoundProfile.index(profile);if(i<4)play(i,level);}
 void dial(int level){play(4,level);}
 private void play(int type,int level){float gain=FeedbackLevel.sound(level);if(gain<=0||pool==null||type<0||type>=ids.length||ids[type]==0||!audible())return;if(!loaded.contains(ids[type])){pendingType=type;pendingLevel=level;pendingAt=android.os.SystemClock.elapsedRealtime();return;}pendingType=-1;try{if(stream!=0)pool.stop(stream);stream=pool.play(ids[type],gain,gain,1,0,1f);}catch(RuntimeException ignored){}}
 void silence(){pendingType=-1;if(pool!=null&&stream!=0){try{pool.stop(stream);}catch(RuntimeException ignored){}stream=0;}}
 void close(){silence();if(pool!=null){pool.release();pool=null;}loaded.clear();}
}
