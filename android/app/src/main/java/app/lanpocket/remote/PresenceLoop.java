package app.lanpocket.remote;
import android.os.*;
import android.app.KeyguardManager;
import java.util.concurrent.*;
/** Foreground service-owned, single serialized presence stream. No access to other apps. */
final class PresenceLoop {
 static volatile boolean appForeground=true,running=false;
 static volatile String note=UiLex.s("未启用");
 private final PresenceProtocol.Cadence cadence=new PresenceProtocol.Cadence();
 private final Runnable authFailure;private final LanApi api;private final PowerManager power;private final KeyguardManager guard;private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();
 private ScheduledFuture<?> timer;private volatile boolean enabled=true;private volatile long retryAt;private int failures;private String lastAttempt="";
 PresenceLoop(LanApi api,PowerManager p,KeyguardManager guard,Runnable onAuth){this.api=api;power=p;this.guard=guard;authFailure=onAuth;}
 void networkChanged(){retryAt=0;}
 void start(){running=true;note=UiLex.s("等待后台亮屏");timer=worker.scheduleWithFixedDelay(this::tick,0,250,TimeUnit.MILLISECONDS);}
 PresenceProtocol.State state(boolean active){boolean interactive=power!=null&&power.isInteractive();boolean locked=guard==null||guard.isKeyguardLocked()||guard.isDeviceLocked();return PresenceProtocol.State.background(active,AppVisibility.foreground(),interactive,locked);}
 private void tick(){tickAt(SystemClock.elapsedRealtime());}
 synchronized void tickAt(long now){if(!enabled)return;
  try{
   PresenceProtocol.State s=state(true);
   // Clearing a previously acknowledged candidate is never deferred by the normal retry backoff.
   boolean clear=!s.awayCandidate&&cadence.ack.endsWith(":true")&&!s.fingerprint().equals(lastAttempt);
   if(now<retryAt&&!clear||!cadence.send(s,now))return;
   lastAttempt=s.fingerprint();api.presence(s);if(!enabled)return;cadence.ack(s,now);failures=0;retryAt=0;
   note=s.awayCandidate?UiLex.s("后台亮屏 · 已同步至电脑"):!s.interactive?UiLex.s("手机熄屏或锁定"):s.appForeground?UiLex.s("应用在前台"):UiLex.s("已停止候选");
  }catch(Exception e){if(!enabled)return;failures=Math.min(3,failures+1);int code=e instanceof LanApi.Fault?((LanApi.Fault)e).code:0;retryAt=now+(code==404||code==400||code==401?10000:Math.min(5000,1000L<<failures));note=code==404||code==400?UiLex.s("请同步更新电脑端 duolinks 到 V39.0.1 或更新版"):code==401?UiLex.s("配对已失效"):Pair.hint(e)+UiLex.s(" · 失联恢复由电脑处理");if(code==401){authFailure.run();stop();}}
 }
 void stop(){if(!enabled)return;enabled=false;running=false;note=UiLex.s("已停止");if(timer!=null)timer.cancel(false);
  try{worker.execute(()->{try{api.presence(state(false));}catch(Exception ignored){/* PC expires the lease after 10s. */}});}catch(RejectedExecutionException ignored){}finally{worker.shutdown();}
 }
}
