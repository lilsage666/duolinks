package app.lanpocket.remote;
import java.net.*;import org.json.*;
class LinkV2 {
 public static void main(String[] q)throws Exception{
  LanApi a=new LanApi(new LanApi.Config("192.168.1.5",8765,"TESTONLY-DESKLINK-PAIR-2026"),u->(HttpURLConnection)new URL("http","127.0.0.1",18765,u.getFile()).openConnection(Proxy.NO_PROXY));
  String mode=q[0]; byte[] wav=Wav.wrap(new byte[3200],3200);
  switch(mode){
   case "normal":
    JSONObject stat=a.status();if(!stat.getBoolean("voiceReady")||!stat.getString("version").equals("2.0.0"))throw new AssertionError(stat);System.out.println("PASS status V2");
    a.lux(234.5f);System.out.println("PASS lux");
    for(String key:new String[]{"enter","up","down","tab","escape","ctrl_c"}){a.key(key);Thread.sleep(300);}System.out.println("PASS 6 keys");
    JSONObject j=a.voice(wav);if(!j.getBoolean("inserted")||!j.getString("text").equals("测试草稿"))throw new AssertionError(j);System.out.println("PASS WAV real Go handler and mock insertion "+j);
    if(!a.actions().getBoolean("enabled"))throw new AssertionError();a.action("test-action");System.out.println("PASS configured action");
    try{a.action("unknown");throw new AssertionError();}catch(LanApi.Fault e){if(e.code!=404)throw e;System.out.println("PASS unknown action rejected");}
    break;
   case "reconnect":a.status();System.out.println("PASS old credential after fresh fixture process (simulated same persisted token)");break;
   case "focus_change":JSONObject j2=a.voice(wav);if(j2.getBoolean("inserted")||!j2.getString("text").equals("测试草稿"))throw new AssertionError(j2);System.out.println("PASS focus changed during ASR: text returned without injection");break;
   case "revoked":try{a.status();throw new AssertionError();}catch(LanApi.Fault e){if(e.code!=401)throw e;System.out.println("PASS revoked token rejected");}break;
   default:int rc=Integer.parseInt(mode);try{a.voice(wav);throw new AssertionError();}catch(LanApi.Fault e){if(e.code!=rc)throw e;System.out.println("PASS voice rejected "+rc);}
    if(rc!=503){try{a.action("test-action");throw new AssertionError();}catch(LanApi.Fault e){if(e.code!=rc)throw e;System.out.println("PASS configured action rejected "+rc);}}
  }
 }
}
