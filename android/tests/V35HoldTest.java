package app.lanpocket.remote;
import org.json.*;
public class V35HoldTest{
 static int count;
 static void check(boolean v,String label){if(!v)throw new AssertionError(label);System.out.println("PASS "+label);count++;}
 public static void main(String[] args)throws Exception{
  JSONObject a=BrightnessHold.request("preview","measure","duration",60,true);check(a.getInt("minutes")==60&&a.getBoolean("returnAuto"),"1h measurement preview");
  check(!BrightnessHold.request("start","current","sunrise",0,true).has("minutes"),"sunrise no relative duration");
  check(!BrightnessHold.request("start","current","sunset",0,false).getBoolean("returnAuto"),"sunset manual return");
  check(BrightnessHold.request("start","current","forever",0,false).getString("until").equals("forever"),"indefinite hold");
  check(BrightnessHold.request("cancel","","",0,true).length()==2,"cancel explicit automatic");
  for(int n:new int[]{0,1441,-1}){boolean bad=false;try{BrightnessHold.request("start","current","duration",n,true);}catch(IllegalArgumentException e){bad=true;}check(bad,"reject duration "+n);}
  JSONObject state=new JSONObject().put("active",true).put("canMeasure",true).put("target",70).put("source","measure").put("until","sunrise").put("returnAuto",true).put("remainingSeconds",7200).put("deadline","2026-12-26T00:00:00Z").put("deadlineSource","online");
  BrightnessHold h=new BrightnessHold(state);check(h.active&&h.previewValid()&&h.target==70&&h.deadlineText().contains("联网")&&h.summary().contains("70%"),"authoritative status/deadline");
  check(!new BrightnessHold(null).supported,"old PC unavailable");
  check(!new BrightnessHold(new JSONObject(state.toString()).put("target",101)).previewValid(),"bad target not accepted");
  check(!new BrightnessHold(new JSONObject(state.toString()).put("deadline","invalid")).previewValid(),"bad deadline not accepted");
  LightProtocol.Status status=new LightProtocol.Status(new JSONObject().put("light",new JSONObject().put("hold",state).put("autoEnabled",true).put("manualOverride",false)));
  check(!status.isAuto()&&status.canEnableAuto()&&status.mode().equals("锁定"),"active hold overrides ordinary mode");
  LightProtocol.Status after=status.acknowledge(new JSONObject().put("manualOverride",true).put("actual",61));
  check(after.hold.supported&&!after.hold.active&&after.mode().equals("手动"),"successful manual slide clears hold");
  check(new BrightnessHold(new JSONObject(state.toString()).put("until","forever").put("deadline",JSONObject.NULL)).previewValid(),"forever no deadline");
  check(new BrightnessHold(new JSONObject(state.toString()).put("source","current").put("target",10)).previewValid(),"actual current below20 allowed, manual range unchanged");
  check(!new BrightnessHold(new JSONObject(state.toString()).put("target",10)).previewValid(),"measured target below auto range rejected");
  check(new BrightnessHold(new JSONObject(state.toString()).put("awaitingAuto",true)).summary().contains("等待恢复自动"),"expired pending auto not pretend resumed");
  System.out.println("TOTAL "+count+" PASS");
 }
}
