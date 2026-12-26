package app.lanpocket.remote;
import java.util.*;import org.json.*;
public class V35p1FusionTest{
 static int count;static void ok(boolean b,String s){if(!b)throw new AssertionError(s);System.out.println("PASS "+s);count++;}
 static LightProtocol.Status status(double value,String mode,String id,boolean estimated,boolean cal)throws Exception{return new LightProtocol.Status(new JSONObject().put("light",new JSONObject().put("lux",value).put("recommended",54).put("fusionMode",mode).put("fusionSource",id).put("fusionEstimated",estimated).put("calibrating",cal)));}
 public static void main(String[]args)throws Exception{
  LightProtocol.Reading f=new LightProtocol.Reading("front","Front",226.6f,"front"),r=new LightProtocol.Reading("rear","Rear estimate",0,"rear",true);List<LightProtocol.Reading> readings=Arrays.asList(f,r);
  JSONObject m=LightProtocol.body(readings,"rear","max");ok(m.getString("fusionMode").equals("max")&&m.getString("roomId").equals("rear"),"max retains calibration room metadata");
  ok(m.getJSONArray("readings").getJSONObject(1).getBoolean("estimated")&&m.getJSONArray("readings").getJSONObject(1).getDouble("lux")==0,"valid zero estimate sent verbatim");
  ok(!LightProtocol.body(readings,"rear").has("fusionMode")&&!LightProtocol.body(readings,"rear").getJSONArray("readings").getJSONObject(1).has("estimated"),"old PC exact original schema");
  boolean bad=false;try{LightProtocol.body(readings,"","primary");}catch(IllegalArgumentException e){bad=true;}ok(bad,"primary requires valid room");
  ReferenceLight local=ReferenceLight.choose(true,status(0,"","",false,false),226.6,false,"max","front");ok(local.local&&local.legacyMismatch&&local.lux==226.6&&!local.lowLight(),"old PC zero mismatch local correct, no low-light hint");
  ReferenceLight pc=ReferenceLight.choose(true,status(226.6,"max","front",false,false),226.6,false,"max","front");ok(!pc.local&&pc.lux==226.6&&pc.comfort.known()&&!pc.lowLight(),"confirmed PC source reference matches gauge");
  ReferenceLight pending=ReferenceLight.choose(true,status(0,"max","rear",true,false),226.6,false,"max","front");ok(pending.local&&pending.pending&&!pending.lowLight(),"new PC stale zero status does not override current max");
  ReferenceLight zero=ReferenceLight.choose(true,status(0,"max","rear",true,false),0d,true,"max","rear");ok(!zero.local&&zero.lux==0&&zero.lowLight()&&zero.estimated,"zero/zero valid, estimate marked");
  ReferenceLight offline=ReferenceLight.choose(false,status(0,"max","rear",true,false),226.6,true,"max","rear");ok(offline.local&&offline.estimated&&offline.title().contains("本地")&&!offline.lowLight(),"offline local source and estimate");
  ReferenceLight unknown=ReferenceLight.choose(false,status(0,"max","rear",true,false),null,false,"max","");ok(unknown.lux==null&&!unknown.lowLight(),"offline no sample not converted to zero");
  ReferenceLight cal=ReferenceLight.choose(true,status(0,"primary","rear",true,true),4d,true,"primary","rear");ok(cal.lux==4&&!cal.comfort.known()&&!cal.lowLight(),"calibration raw value without grade or advice");
  System.out.println("TOTAL "+count+" PASS");
 }
}
