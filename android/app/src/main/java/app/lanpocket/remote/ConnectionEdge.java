package app.lanpocket.remote;
/** Foreground notification gate for authenticated successful connection edges. */
final class ConnectionEdge{
 private int generation=Integer.MIN_VALUE;private boolean ever,online;private long downAt=-1;
 static final long RECONNECT_MIN_MS=3500;
 boolean authenticated(int g,long now){
  if(g!=generation){generation=g;ever=false;online=false;downAt=-1;}
  if(online)return false;
  boolean notify=!ever||downAt>=0&&now-downAt>=RECONNECT_MIN_MS;
  online=true;ever=true;downAt=-1;return notify;
 }
 void failed(int g,long now){if(g!=generation){generation=g;ever=false;online=false;downAt=-1;return;}if(online){online=false;downAt=now;}}
}
