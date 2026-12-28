package app.lanpocket.remote;
import android.os.*;
import android.app.KeyguardManager;
import java.util.concurrent.*;
/** Sends only consented two booleans; never reads any other app or identifier. */
final class UsageStatsLoop {
 static volatile boolean running=false;static volatile String note=UiLex.s("未启用");
 private final PresenceClassifier classifier=new PresenceClassifier();
 private final LanApi api;private final PowerManager power;private final KeyguardManager guard;private final Runnable authFailure;
 private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();private volatile boolean active=true;private ScheduledFuture<?> timer;private boolean last=false,lastInteractive=false;private volatile long next=0;private int fails=0;
 UsageStatsLoop(LanApi api,PowerManager power,KeyguardManager guard,Runnable authFailure){this.api=api;this.power=power;this.guard=guard;this.authFailure=authFailure;}
 void start(){running=true;note=UiLex.s("等待活动证据");timer=worker.scheduleWithFixedDelay(this::tick,0,250,TimeUnit.MILLISECONDS);}
 void sample(float x,float y,float z,long now){if(active)classifier.sample(x,y,z,now);}
 boolean interactive(){try{return active&&power!=null&&guard!=null&&power.isInteractive()&&!guard.isKeyguardLocked()&&!guard.isDeviceLocked()&&!power.isPowerSaveMode();}catch(RuntimeException unavailable){return false;}}
 boolean candidate(){return candidate(interactive());}private boolean candidate(boolean interactive){return interactive&&DailyStats.candidate(active,AppVisibility.foreground(),true,false,false,classifier.state(SystemClock.elapsedRealtime()));}
 void networkChanged(){next=0;}
 private void tick(){if(!active)return;long now=SystemClock.elapsedRealtime();boolean interaction=interactive(),value=candidate(interaction);
  // A newly negative state immediately revokes the prior estimated activity; otherwise 5-second heartbeat.
  if(now<next&&!(last&&!value)&&!(lastInteractive&&!interaction))return;
  try{api.statsPresence(interaction,value);if(!active)return;last=value;lastInteractive=interaction;fails=0;next=SystemClock.elapsedRealtime()+5000;note=value?UiLex.s("正在同步估算活动"):UiLex.s("活动同步待机");}
  catch(Exception e){if(!active)return;last=false;lastInteractive=false;fails=Math.min(5,fails+1);next=SystemClock.elapsedRealtime()+Math.min(10000,1000L<<fails);if(e instanceof LanApi.Fault&&((LanApi.Fault)e).code==401){note=UiLex.s("配对已失效");authFailure.run();stop();}else note=Pair.hint(e);}
 }
 void stop(){if(!active)return;active=false;running=false;note=UiLex.s("已停止");if(timer!=null)timer.cancel(false);try{worker.execute(()->{try{api.statsPresence(false,false);}catch(Exception ignored){}});}catch(RejectedExecutionException ignored){}finally{worker.shutdown();}}
}
