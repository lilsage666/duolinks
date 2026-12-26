package app.lanpocket.remote;
import java.util.*;
/** Only intentional shake is a supported action gesture. No orientation actions. */
final class GestureEngine {
 static final String SHAKE="shake";
 static final String[] IDS={SHAKE};
 static final String[] LABELS={"摇一摇"};
 static final long COOLDOWN=3000;
 private long lastFire=-100000,firstPeak=-100000,lastSample=-1;private boolean peak=false;
 void reset(){firstPeak=-100000;peak=false;lastSample=-1;}
 String acceleration(double x,double y,double z,long now,Set<String> enabled,boolean allowed){
  if(!allowed||enabled==null||!enabled.contains(SHAKE)){reset();return null;}
  double magnitude=Math.sqrt(x*x+y*y+z*z)/9.80665;if(!Double.isFinite(magnitude)){reset();return null;}
  if(lastSample>=0&&(now<lastSample||now-lastSample>900))reset();lastSample=now;
  boolean high=magnitude>=2.7;String result=null;
  if(high&&!peak){long dt=now-firstPeak;if(dt>=90&&dt<=600){firstPeak=-100000;if(now-lastFire>=COOLDOWN){lastFire=now;result=SHAKE;}}else firstPeak=now;}
  peak=high;return result;
 }
}
