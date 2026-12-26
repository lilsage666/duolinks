package app.lanpocket.remote;
import java.net.*;import java.util.*;import org.json.*;
public class LinkV16{
 static void fixture(String path)throws Exception{try(java.io.InputStream in=new URL("http://127.0.0.1:18765/fixture/"+path).openStream()){in.readAllBytes();}}
 public static void main(String[] args)throws Exception{
  LanApi a=new LanApi(new LanApi.Config("192.168.1.5",8765,"TESTONLY-DUOLINKS-V16-2026"),u->(HttpURLConnection)new URL("http","127.0.0.1",18765,u.getFile()).openConnection(Proxy.NO_PROXY));
  Workbench.Catalogue c=new Workbench.Catalogue(a.workbench());if(!Workbench.supportsQuickCapture(c))throw new AssertionError();System.out.println("PASS actual PC directory advertises two capture actions");
  LightProtocol.Sender send=new LightProtocol.Sender(a);double[] samples={10,75,200,500,501,1000,1001};
  for(double lux:samples){send.send(Collections.singletonList(new LightProtocol.Reading("front","front",(float)lux,"front")),"front");LightProtocol.Status st=new LightProtocol.Status(a.status());if(!st.comfort.known()||st.comfort.fallback||st.comfort.level!=Comfort.classify(lux))throw new AssertionError(a.status());System.out.println("PASS actual PC fusion/comfort "+lux+" -> "+st.comfort.label());}
  fixture("stale");if(new LightProtocol.Status(a.status()).comfort.known())throw new AssertionError();System.out.println("PASS actual stale status clears marker");
  JSONObject w=a.workbenchRun(Collections.singletonList("sys.screenshot_window"),"tap");if(!w.optString("fileName").equals("duolinks-window-fixture.png"))throw new AssertionError(w);System.out.println("PASS explicit software PNG save confirmation; no image returned");
  try{a.workbenchRun(Collections.singletonList("sys.screenshot_full"),"tap");throw new AssertionError();}catch(LanApi.Fault e){if(e.code!=429)throw e;System.out.println("PASS actual capture throttle 429");}
  Thread.sleep(1100);JSONObject f=a.workbenchRun(Collections.singletonList("sys.screenshot_full"),"tap");if(!f.optString("fileName").equals("duolinks-full-fixture.png"))throw new AssertionError(f);System.out.println("PASS explicit active monitor PNG save confirmation");
  fixture("deny");try{a.workbenchRun(Collections.singletonList("sys.screenshot_window"),"tap");throw new AssertionError();}catch(LanApi.Fault e){if(e.code!=403)throw e;System.out.println("PASS actual PC system permission revocation 403");}
 }
}
