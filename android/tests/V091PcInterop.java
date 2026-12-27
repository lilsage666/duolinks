package app.lanpocket.remote;
import java.nio.file.*;import java.net.*;import javax.net.ssl.*;import org.json.*;
public class V091PcInterop {
 public static void main(String[] args)throws Exception {
 String id=java.util.UUID.randomUUID().toString();String invitation=new String(Files.readAllBytes(Paths.get(args[0])),java.nio.charset.StandardCharsets.UTF_8);
 final boolean loop=args.length>2&&"--fixture-loopback".equals(args[2]);if(loop){JSONObject j=new JSONObject(invitation);j.put("host","192.168.123.123");invitation=j.toString();}
 LanApi.Config c=PeerInvite.exchange(invitation,id,args.length>1?args[1]:"Android QA", (cfg,u)->{HttpsURLConnection h=(HttpsURLConnection)(loop?new URL("https","127.0.0.1",u.getPort(),u.getFile()):u).openConnection(Proxy.NO_PROXY);PinnedPeer.configure(h,cfg.pin);return h;});
 LanApi api=new LanApi(c,u->{HttpsURLConnection h=(HttpsURLConnection)(loop?new URL("https","127.0.0.1",u.getPort(),u.getFile()):u).openConnection(Proxy.NO_PROXY);try{PinnedPeer.configure(h,c.pin);}catch(Exception e){throw new java.io.IOException("Invalid PC fingerprint",e);}return h;});
 JSONObject status=api.status().getJSONObject("deviceV91");if(!id.equals(status.getString("id")))throw new AssertionError("Unexpected device on PC");System.out.println("PASS: production Android pair exchange and status with production Go TLS server; primary="+status.getBoolean("primary"));
 }
}
