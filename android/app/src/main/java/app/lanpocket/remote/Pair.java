package app.lanpocket.remote;

import android.content.*;
import android.net.*;
import android.security.keystore.*;
import android.util.Base64;
import java.io.*;
import java.net.*;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

final class Pair {
  private static final String ALIAS="lanpocket_pair_v1";
  static SharedPreferences prefs(Context c){return c.getSharedPreferences("pair",Context.MODE_PRIVATE);}
  private static SecretKey key(boolean create)throws Exception{
    KeyStore s=KeyStore.getInstance("AndroidKeyStore");s.load(null);
    if(!s.containsAlias(ALIAS)){
      if(!create)throw new IOException(UiLex.s("请先在配对页保存电脑信息"));
      KeyGenerator g=KeyGenerator.getInstance("AES","AndroidKeyStore");
      g.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());g.generateKey();
    }
    return (SecretKey)s.getKey(ALIAS,null);
  }
  static synchronized void save(Context ctx,LanApi.Config c)throws Exception{
    Cipher x=Cipher.getInstance("AES/GCM/NoPadding");x.init(Cipher.ENCRYPT_MODE,key(true));
    String payload=c.secure()?"~91\n"+new org.json.JSONArray().put(c.token).put(c.pin).put(c.serverId).put(c.deviceId).toString():c.token;
    String enc=Base64.encodeToString(x.doFinal(payload.getBytes("UTF-8")),Base64.NO_WRAP);
    SharedPreferences prefs=prefs(ctx);String routeTag=c.serverId+"|"+c.pin;java.util.LinkedHashSet<String> endpoints=new java.util.LinkedHashSet<>();if(c.secure()){endpoints.add(c.host+":"+c.port);if(routeTag.equals(prefs.getString("route_tag","")))for(String end:prefs.getString("route_list","").split(","))if(end.matches("[0-9.]{7,15}:[0-9]{1,5}")&&endpoints.size()<3)endpoints.add(end);}
    if(!prefs.edit().putString("route_tag",c.secure()?routeTag:"").putString("route_list",String.join(",",endpoints)).putString("host",c.host).putInt("port",c.port).putString("iv",Base64.encodeToString(x.getIV(),Base64.NO_WRAP)).putString("enc",enc).putBoolean("auth_invalid",false).commit())throw new IOException(UiLex.s("无法保存配对"));
  }
  static synchronized LanApi.Config read(Context ctx)throws Exception{
    SharedPreferences p=prefs(ctx);String iv=p.getString("iv",null);if(iv==null) throw new IOException(UiLex.s("请先保存并测试配对"));
    Cipher x=Cipher.getInstance("AES/GCM/NoPadding");x.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,Base64.decode(iv,0)));
    String value=new String(x.doFinal(Base64.decode(p.getString("enc",""),0)),"UTF-8");String host=p.getString("host","");int port=p.getInt("port",8765);
    if(value.startsWith("~91\n")){org.json.JSONArray v=new org.json.JSONArray(value.substring(4));if(v.length()!=4)throw new IOException("Invalid pairing");String pin=v.getString(1);PinnedPeer.decodePin(pin);return new LanApi.Config(host,port,v.getString(0),pin,v.getString(2),v.getString(3));}
    return new LanApi.Config(host,port,value);
  }
  static synchronized void clear(Context ctx)throws Exception{
    prefs(ctx).edit().clear().commit();KeyStore s=KeyStore.getInstance("AndroidKeyStore");s.load(null);if(s.containsAlias(ALIAS))s.deleteEntry(ALIAS);
  }
  static boolean same(LanApi.Config a,LanApi.Config b){return a!=null&&b!=null&&a.token.equals(b.token)&&(a.secure()&&b.secure()?a.pin.equals(b.pin)&&a.serverId.equals(b.serverId)&&a.deviceId.equals(b.deviceId):!a.secure()&&!b.secure()&&a.host.equals(b.host)&&a.port==b.port);}
  static boolean samePeer(LanApi.Config a,LanApi.Config b){return a!=null&&b!=null&&(a.secure()&&b.secure()?a.pin.equals(b.pin)&&a.serverId.equals(b.serverId)&&a.deviceId.equals(b.deviceId):same(a,b));}
  static boolean current(Context ctx,LanApi.Config c){try{return !authRequired(ctx)&&same(c,read(ctx));}catch(Exception e){return false;}}
  static boolean authRequired(Context c){return prefs(c).getBoolean("auth_invalid",false);}
  static synchronized void markInvalid(Context c,LanApi.Config failed){try{if(same(read(c),failed)){prefs(c).edit().putBoolean("auth_invalid",true).commit();SyncIntent.stop(c);}}catch(Exception ignored){}}
  static LanApi api(Context ctx,LanApi.Config c){
    if(c.secure())return new LanApi(c,url->{try{LanApi.Config current=read(ctx);if(!same(c,current)||authRequired(ctx))throw new IOException("Pairing changed");return PeerNetwork.open(ctx,current,new URL("https",current.host,current.port,url.getFile()));}catch(GeneralSecurityException e){throw new IOException("Pairing unavailable",e);}catch(IOException e){throw e;}catch(Exception e){throw new IOException("Pairing unavailable",e);}}).guarded(()->current(ctx,c)).onUnauthorized(()->markInvalid(ctx,c)).recoverWith(()->PeerNetwork.recover(ctx.getApplicationContext(),c)).onTransportSuccess(()->PeerNetwork.healthy(c));
    return legacyProbe(ctx,c).guarded(()->current(ctx,c)).onUnauthorized(()->markInvalid(ctx,c));
  }
  // Only explicit user-confirmed first pairing may contact an unbound legacy endpoint.
  static LanApi legacyProbe(Context ctx,LanApi.Config c){if(c.secure())throw new IllegalArgumentException("Expected legacy endpoint");return new LanApi(c,url->{
      ConnectivityManager cm=(ConnectivityManager)ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
      if(cm==null)throw new NoRouteToHostException();Network best=null;LinkProperties bestLinks=null;int longest=-1;boolean ambiguous=false;Network active=cm.getActiveNetwork();InetAddress target=InetAddress.getByName(c.host);Network[] live=cm.getAllNetworks();
      for(Network n:live){
        NetworkCapabilities cap=cm.getNetworkCapabilities(n);if(cap==null||!cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)||cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN))continue;
        LinkProperties links=cm.getLinkProperties(n);int prefix=-1;if(links!=null)for(RouteInfo route:links.getRoutes())if(route.matches(target))prefix=Math.max(prefix,route.getDestination().getPrefixLength());
        if(prefix<0)continue;if(prefix>longest||prefix==longest&&n.equals(active)){best=n;bestLinks=links;longest=prefix;ambiguous=false;}else if(prefix==longest&&best!=null&&!best.equals(active))ambiguous=true;
      }
      if(best==null||ambiguous)throw new IOException(UiLex.s("未找到唯一可到达电脑的 Wi-Fi 局域网，请检查连接"));
      return (HttpURLConnection)PeerNetwork.stable(best,live,bestLinks).openConnection(url,java.net.Proxy.NO_PROXY);
    });
  }
  static String hint(Throwable e){if(e instanceof LanApi.Fault || e instanceof IllegalArgumentException)return e.getMessage()==null?UiLex.s("操作失败，请检查连接"):e.getMessage();if(e instanceof java.net.SocketTimeoutException)return UiLex.s("连接超时，请检查地址和电脑防火墙");if(e instanceof java.net.ConnectException||e instanceof java.net.NoRouteToHostException)return UiLex.s("无法连接电脑，请检查同一 Wi-Fi、服务和端口");String s=e.getMessage();return s==null?UiLex.s("操作失败，请检查连接"):s;}
  private Pair(){}
}
