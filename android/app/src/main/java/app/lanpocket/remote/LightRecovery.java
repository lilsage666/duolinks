package app.lanpocket.remote;
import java.util.*;
/** On-change samples stay valid until explicit re-registration or stop.
 * Recovery reacts to lifecycle or missing first event, never silence alone. */
final class LightRecovery{
 static final long FIRST_WAIT=6500,REARM_COOLDOWN=20000,RESUME_AGE=8000,MANUAL_COOLDOWN=2500;
 private long registeredAt,lastEvent=-1,lastRearm=-1;
 private int missingAttempts,version;
 synchronized int register(long now,boolean newSession){registeredAt=now;lastEvent=-1;lastRearm=now;if(newSession)missingAttempts=0;return ++version;}
 synchronized void invalidate(){version++;lastEvent=-1;missingAttempts=0;}
 synchronized int version(){return version;}
 synchronized boolean accepts(int gen){return gen==version;}
 synchronized void primary(Long at,long now){if(at==null){if(lastEvent>=0){lastEvent=-1;registeredAt=now;missingAttempts=0;}return;}if(lastEvent!=at){lastEvent=at;missingAttempts=0;}}
 synchronized boolean sample(int gen,long now){if(gen!=version)return false;lastEvent=now;missingAttempts=0;return true;}
 synchronized boolean noFirst(long now){return lastEvent<0&&now-registeredAt>=FIRST_WAIT&&missingAttempts<2&&(lastRearm<0||now-lastRearm>=FIRST_WAIT);}
 synchronized boolean resume(long now){return now-lastRearm>=REARM_COOLDOWN&&(lastEvent<0||now-lastEvent>=RESUME_AGE);}
 synchronized boolean manually(long now){return lastRearm<0||now-lastRearm>=MANUAL_COOLDOWN;}
 synchronized void missingRetry(){missingAttempts++;}
 synchronized long lastEvent(){return lastEvent;}
 synchronized long registeredAt(){return registeredAt;}
 synchronized boolean waiting(){return lastEvent<0;}
 static boolean valid(float value){return Float.isFinite(value)&&value>=0&&value<=1000000;}
 static boolean ackFresh(long ack,long now){return ack>0&&now>=ack&&now-ack<=8000;}
 static int retryDelay(int failures){return Math.min(30,1<<Math.min(5,Math.max(0,failures)));}
}
