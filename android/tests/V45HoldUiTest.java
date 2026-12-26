package app.lanpocket.remote;
import org.json.*;import java.time.*;
public class V45HoldUiTest {
 static int n;static void check(boolean b){n++;if(!b)throw new AssertionError("case "+n);}
 static JSONObject hold()throws Exception{return new JSONObject().put("active",false).put("canMeasure",true).put("version",45).put("revision",1234567890123L).put("nightly",new JSONObject().put("enabled",false).put("mode","solar").put("start","18:00").put("end","06:00").put("target",JSONObject.NULL));}
 public static void main(String[] args)throws Exception{HoldV45 h=new HoldV45(hold());check(h.supported&&!h.enabled&&h.target==null);check(h.revision==1234567890123L);JSONObject start=h.withRevision(BrightnessHold.request("start","current","forever",0,true));check(start.getString("source").equals("current")&&start.getString("until").equals("forever")&&start.getLong("revision")==h.revision);JSONObject end=h.update("duration",30);check(end.getInt("minutes")==30&&!end.has("source")&&!end.has("target"));check(h.update("sunrise",0).getString("until").equals("sunrise"));check(h.update("forever",0).getString("until").equals("forever"));
 check(HoldV45.customMinutes(23,0,LocalDateTime.of(2026,12,25,22,30))==30);check(HoldV45.customMinutes(6,0,LocalDateTime.of(2026,12,25,23,0))==420);check(HoldV45.customMinutes(22,30,LocalDateTime.of(2026,12,25,22,30))==1440);
 check(HoldV45.fixedValid("22:00","06:00"));check(!HoldV45.fixedValid("06:00","22:00"));check(!HoldV45.validTime("24:00"));
 JSONObject nightly=h.nightly("nightlyEnable","solar","18:00","06:00");check(nightly.getString("action").equals("nightlyEnable")&&!nightly.has("target"));check(h.nightly("nightlyUpdate","fixed","22:00","06:30").getString("start").equals("22:00"));check(!h.nightly("nightlyCapture","","","").has("mode"));check(!h.nightly("nightlyDisable","","","").has("start"));check(!new HoldV45(new JSONObject().put("active",false)).supported);
 JSONObject old=new JSONObject().put("active",false).put("canMeasure",true);check(new BrightnessHold(old).supported&&!new BrightnessHold(old).modern.supported);JSONObject malformed=hold().put("revision","123");check(!new HoldV45(malformed).supported);
 System.out.println("TOTAL "+n);
 }
}
