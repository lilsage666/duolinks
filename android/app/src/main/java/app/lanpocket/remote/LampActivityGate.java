package app.lanpocket.remote;
/** Only actual user input enters this gate, never a PC status poll. */
final class LampActivityGate{
 private long last=Long.MIN_VALUE;
 boolean event(boolean foreground,boolean light,boolean aod,boolean visibleLamp,long now,boolean direct){
  if(!foreground||!light||aod||!visibleLamp||!direct||now<0)return false;
  if(last!=Long.MIN_VALUE&&now>=last&&now-last<250)return false;
  last=now;return true;
 }
 boolean foregroundEvent(boolean foreground,long now,boolean direct){if(!foreground||!direct||now<0)return false;if(last!=Long.MIN_VALUE&&now>=last&&now-last<250)return false;last=now;return true;}
 void reset(){last=Long.MIN_VALUE;}
}
