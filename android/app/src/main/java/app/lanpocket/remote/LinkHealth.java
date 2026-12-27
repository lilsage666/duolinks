package app.lanpocket.remote;
import java.io.*;import java.net.*;import javax.net.ssl.*;
/** Distinguish endpoint access from read-only status authority, never enable an action based on a heartbeat. */
final class LinkHealth {
 enum Code{TIMEOUT,NO_ROUTE,REFUSED,TLS,AUTH,DENIED,BUSY,HTTP,IO,CANCELLED,OTHER}
 static Code classify(Throwable e){
  if(e instanceof LanApi.Cancelled)return Code.CANCELLED;
  if(e instanceof LanApi.Fault){int c=((LanApi.Fault)e).code;return c==401?Code.AUTH:c==403?Code.DENIED:c==429||c==502||c==503||c==504?Code.BUSY:Code.HTTP;}
  if(e instanceof SSLException)return Code.TLS;if(e instanceof SocketTimeoutException)return Code.TIMEOUT;
  if(e instanceof NoRouteToHostException||e instanceof UnknownHostException)return Code.NO_ROUTE;
  if(e instanceof ConnectException)return Code.REFUSED;if(e instanceof IOException)return Code.IO;return Code.OTHER;
 }
 static boolean fresh(long ack,long now){return ack>0&&now>=ack&&now-ack<=8000;}
 static String age(long timestamp,long now){if(timestamp<=0||now<timestamp)return "none";long seconds=(now-timestamp)/1000;return seconds<5?"0-4s":seconds<10?"5-9s":seconds<30?"10-29s":seconds<60?"30-59s":seconds<300?"1-4min":"5min+";}
 private int fails;private Code last;
 synchronized boolean failed(Code c){if(c==Code.CANCELLED)return false;fails=Math.min(999,fails+1);last=c;return true;}
 synchronized boolean recovered(){boolean had=fails>0;fails=0;last=null;return had;}
 synchronized int failures(){return fails;}
 synchronized String reason(){return last==null?"none":last.name();}
 synchronized boolean confirming(long now,long statusAck,long samePeerLightAck){
  if(fails==0||last==null||last==Code.AUTH||last==Code.DENIED||last==Code.NO_ROUTE||last==Code.REFUSED||last==Code.TLS)return false;
  if(last==Code.BUSY)return true;
  return fresh(samePeerLightAck,now)||(fails==1&&fresh(statusAck,now));
 }
}
