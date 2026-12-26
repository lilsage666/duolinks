package app.lanpocket.remote;
import java.net.*;import org.json.*;
public class LinkV11{
 public static void main(String[] args)throws Exception{
  LanApi a=new LanApi(new LanApi.Config("192.168.1.5",8765,"TESTONLY-DUOLINKS-V11-2026"),u->(HttpURLConnection)new URL("http","127.0.0.1",18765,u.getFile()).openConnection(Proxy.NO_PROXY));
  JSONObject status=a.status();if(!VoiceTarget.follow(status)||!VoiceTarget.app(status).equals("MockEditor"))throw new AssertionError(status);System.out.println("PASS actual PC V11 foreground app/status");
  byte[] wav=Wav.wrap(new byte[6400],6400);
  try{a.voice(wav);throw new AssertionError("missing ticket");}catch(LanApi.Fault e){if(e.code!=409)throw e;System.out.println("PASS follow voice without ticket rejected");}
  VoiceTarget old=a.voiceTarget();a.key("tab");Thread.sleep(170);JSONObject draft=a.voice(wav,old);if(draft.getBoolean("inserted")||draft.getString("text").isEmpty())throw new AssertionError(draft);System.out.println("PASS focus change after ticket only draft, no insertion");
  try{a.voice(wav,old);throw new AssertionError("ticket reused");}catch(LanApi.Fault e){if(e.code!=409)throw e;System.out.println("PASS consumed ticket rejected");}
  VoiceTarget current=a.voiceTarget();JSONObject done=a.voice(wav,current);if(!done.getBoolean("inserted"))throw new AssertionError(done);System.out.println("PASS unchanged foreground target permits one mock insertion");
 }
}
