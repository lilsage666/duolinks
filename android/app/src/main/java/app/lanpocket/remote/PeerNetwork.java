package app.lanpocket.remote;

import android.content.*;
import android.net.*;
import android.os.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

final class PeerNetwork {
 static final String QUERY="DUOLINKS_DISCOVER_91";
 static String label(Context c){String saved=c.getSharedPreferences("installation91",0).getString("name",null);if(saved!=null&&!saved.trim().isEmpty())return saved;
 String name=null;try{name=android.provider.Settings.Global.getString(c.getContentResolver(),"device_name");}catch(RuntimeException unavailable){}
 if(name==null||name.trim().isEmpty())name=android.os.Build.MODEL;if(name==null||name.trim().isEmpty())name="Android";
 name=name.replaceAll("[\\p{Cntrl}]","").trim();return name.substring(0,Math.min(48,name.length()));}
 static String id(Context c){synchronized(PeerNetwork.class){SharedPreferences p=c.getSharedPreferences("installation91",0);String s=p.getString("uuid","");if(s.isEmpty()){s=UUID.randomUUID().toString();if(!p.edit().putString("uuid",s).commit())throw new IllegalStateException("Device ID unavailable");}return s;}}
 static boolean candidate(NetworkCapabilities q){return q!=null&&(q.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)||q.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)||q.hasTransport(NetworkCapabilities.TRANSPORT_VPN));}
 static final StableNetworkPool<Network> NETWORKS=new StableNetworkPool<>();
 static String routeSignature(LinkProperties links){if(links==null)return "";ArrayList<String> items=new ArrayList<>();for(LinkAddress a:links.getLinkAddresses())items.add("a:"+a);for(RouteInfo r:links.getRoutes())items.add("r:"+r);Collections.sort(items);return links.getInterfaceName()+"|"+String.join("|",items);}
 static Network stable(Network selected,Network[] live,LinkProperties links){return NETWORKS.reuse(selected,Arrays.asList(live),routeSignature(links));}
 static void linkLost(Network network){NETWORKS.lost(network);DeviceCompatibility.event("NETWORK_LOST");}
 static void linkUpdated(Network network,LinkProperties links){if(NETWORKS.linkChanged(network,routeSignature(links)))DeviceCompatibility.event("NETWORK_CHANGED");}
 static Network route(Context c,String host)throws IOException{ConnectivityManager cm=c.getSystemService(ConnectivityManager.class);if(cm==null)throw new NoRouteToHostException();InetAddress a=InetAddress.getByName(host);Network best=null;LinkProperties bestLinks=null;int bestScore=-1;Network[] live=cm.getAllNetworks();Network active=cm.getActiveNetwork();for(Network n:live){NetworkCapabilities caps=cm.getNetworkCapabilities(n);if(!candidate(caps))continue;LinkProperties p=cm.getLinkProperties(n);if(p==null)continue;for(RouteInfo r:p.getRoutes())if(r.matches(a)){int score=2*r.getDestination().getPrefixLength()+(n.equals(active)?1:0);if(score>bestScore){bestScore=score;best=n;bestLinks=p;}}}Network chosen=stable(best,live,bestLinks);if(chosen==null)throw new NoRouteToHostException();return chosen;}
 static HttpsURLConnection open(Context ctx,LanApi.Config c,URL u)throws IOException{
  try{if(!u.getProtocol().equals("https")||!u.getHost().equals(c.host)||u.getPort()!=c.port)throw new IOException("Unexpected endpoint");
  HttpsURLConnection h=(HttpsURLConnection)route(ctx,c.host).openConnection(u,java.net.Proxy.NO_PROXY);PinnedPeer.configure(h,c.pin);return h;}catch(java.security.GeneralSecurityException e){throw new IOException("Invalid PC fingerprint",e);}
 }
 static LanApi.Config exchange(Context ctx,String text,String alias)throws Exception{return PeerInvite.exchange(text,id(ctx),alias,(hint,url)->open(ctx,hint,url));}
 static void saveAlias(Context ctx,String alias){ctx.getSharedPreferences("installation91",0).edit().putString("name",alias.trim()).apply();}
 
 static boolean current(Context ctx,LanApi.Config previous){try{return !Pair.authRequired(ctx)&&Pair.same(previous,Pair.read(ctx));}catch(Exception ignored){return false;}}
 static boolean verifyMove(Context ctx,LanApi.Config previous,String host,int port,java.util.function.BooleanSupplier lease)throws Exception{
    if(!lease.getAsBoolean()||!current(ctx,previous))return false;
    LanApi.Config c=new LanApi.Config(host,port,previous.token,previous.pin,previous.serverId,previous.deviceId);
    JSONObject status=new LanApi(c,url->open(ctx,c,url)).guarded(()->lease.getAsBoolean()&&current(ctx,previous)).status();
    JSONObject d=status.optJSONObject("deviceV91");if(d==null||!c.deviceId.equals(d.optString("id")))return false;
    synchronized(Pair.class){if(!lease.getAsBoolean()||Pair.authRequired(ctx)||!Pair.same(previous,Pair.read(ctx)))return false;
      LanApi.Config actual=Pair.read(ctx);
      // A current endpoint verification is health evidence, not a route change.
      if(!actual.host.equals(host)||actual.port!=port){Pair.save(ctx,c);DeviceCompatibility.event("ROUTE_CHANGED");}return true;}}
 static final java.util.concurrent.ExecutorService RECOVERY_WORKER=java.util.concurrent.Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"duolinks-route-recovery");t.setDaemon(true);return t;});
 static final ReconnectCoordinator<LanApi.Config> RECOVERY=new ReconnectCoordinator<>(RECOVERY_WORKER,SystemClock::elapsedRealtime,Pair::same);
 static void healthy(LanApi.Config cfg){if(cfg!=null&&cfg.secure())synchronized(Pair.class){RECOVERY.healthy(cfg);}}
 static void recover(Context ctx,LanApi.Config previous){
  if(ctx==null||previous==null||!previous.secure())return;
  RECOVERY.request(previous,()->current(ctx,previous)&&(AppVisibility.foreground()||LuxService.current!=null&&BackgroundSupport.desired(ctx)&&BackgroundSupport.notificationsAllowed(ctx)),lease->discover(ctx,previous,lease));
 }
 private static boolean discover(Context ctx,LanApi.Config previous,java.util.function.BooleanSupplier lease){
  if(!lease.getAsBoolean())return false;
  long budget=SystemClock.elapsedRealtime()+12000;int probes=0;
  // A healthy status or heartbeat cancels this job. Avoid another full timeout on the failed
  // address; a matching discovery response can re-verify the current endpoint immediately.
  if(!lease.getAsBoolean())return false;
  // Discover current link-local addresses before old route history. Only two authenticated
  // candidate probes per attempt; bound the UDP collection and never scan arbitrary hosts.
  try{ConnectivityManager cm=ctx.getSystemService(ConnectivityManager.class);int networks=0;
   for(Network network:cm.getAllNetworks()){
    if(!lease.getAsBoolean())return false;if(SystemClock.elapsedRealtime()>=budget||networks>=3||probes>=2)break;
    NetworkCapabilities cap=cm.getNetworkCapabilities(network);if(!candidate(cap)||cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN))continue;
    LinkProperties links=cm.getLinkProperties(network);if(links==null)continue;networks++;
    try(MulticastSocket socket=new MulticastSocket()){network.bindSocket(socket);socket.setTimeToLive(1);socket.setBroadcast(true);int count=0;byte[] q=QUERY.getBytes(StandardCharsets.US_ASCII);
      try{NetworkInterface nic=NetworkInterface.getByName(links.getInterfaceName());if(nic!=null){socket.setNetworkInterface(nic);socket.send(new DatagramPacket(q,q.length,InetAddress.getByName("239.255.91.65"),48765));count++;}}catch(Exception ignored){}
      for(LinkAddress a:links.getLinkAddresses()){byte[] b=a.getAddress().getAddress();int bits=a.getPrefixLength();if(b.length!=4||bits<8||bits>30||count++>3)continue;for(int i=bits;i<32;i++)b[i/8]|=(byte)(128>>(i%8));socket.send(new DatagramPacket(q,q.length,InetAddress.getByAddress(b),48765));}
      if(count==0)continue;long deadline=Math.min(budget,SystemClock.elapsedRealtime()+700);Set<String> seen=new HashSet<>();
      for(int i=0;i<8&&probes<2;i++){if(!lease.getAsBoolean())return false;long left=deadline-SystemClock.elapsedRealtime();if(left<1)break;socket.setSoTimeout((int)left);DatagramPacket msg=new DatagramPacket(new byte[512],512);socket.receive(msg);
       try{JSONObject j=new JSONObject(new String(msg.getData(),0,msg.getLength(),StandardCharsets.UTF_8));if(j.optInt("v")!=91||!previous.serverId.equals(j.optString("serverId")))continue;String h=msg.getAddress().getHostAddress();int port=j.getInt("port");if(!seen.add(h+":"+port))continue;probes++;if(verifyMove(ctx,previous,h,port,lease))return true;}catch(Exception rejected){}
      }
     }catch(Exception ignored){}
   }
  }catch(Exception ignored){}
  if(!lease.getAsBoolean()||SystemClock.elapsedRealtime()>=budget||probes>=2)return false;
  // Known authenticated route history remains a fallback, including routable VPN addresses.
  try{SharedPreferences prefs=Pair.prefs(ctx);if((previous.serverId+"|"+previous.pin).equals(prefs.getString("route_tag",""))){String[] routes=prefs.getString("route_list","").split(",");for(int i=0;i<Math.min(3,routes.length)&&probes<2;i++){if(!lease.getAsBoolean()||SystemClock.elapsedRealtime()>=budget)return false;String[] rp=routes[i].split(":");if(rp.length!=2)continue;
   try{int port=Integer.parseInt(rp[1]);LanApi.Config saved=Pair.read(ctx);if(saved.host.equals(rp[0])&&port==saved.port)continue;probes++;if(verifyMove(ctx,previous,rp[0],port,lease))return true;}catch(Exception ignored){}
  }}}catch(Exception ignored){}
  return false;
 }
 private PeerNetwork(){}
}
