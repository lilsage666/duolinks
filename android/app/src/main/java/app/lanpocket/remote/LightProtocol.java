package app.lanpocket.remote;
import java.util.*;
import org.json.*;

/** Platform-independent V3 schema/legacy fallback; used by production and test harness. */
final class LightProtocol {
 static final class Reading {
  final String id,name,role;final float lux;final boolean estimated;
  Reading(String i,String n,float l,String r){this(i,n,l,r,false);}
  Reading(String i,String n,float l,String r,boolean e){
   if(i==null||!i.matches("[A-Za-z0-9_.-]{1,64}")||n==null||n.isEmpty()||n.length()>80||!Float.isFinite(l)||l<0||l>1000000||r==null||!r.matches("front|rear|unknown"))throw new IllegalArgumentException(UiLex.s("无效光照读数"));
   id=i;name=n;lux=l;role=r;estimated=e;
  }
  JSONObject json()throws JSONException{return json(false);}
  JSONObject json(boolean modern)throws JSONException{JSONObject j=new JSONObject().put("id",id).put("name",name).put("lux",lux).put("role",role);if(modern&&estimated)j.put("estimated",true);return j;}
 }
 static JSONObject body(List<Reading> r,String roomId)throws JSONException {return body(r,roomId,null);}
 static JSONObject body(List<Reading> r,String roomId,String fusionMode)throws JSONException {
  if(r==null||r.isEmpty()||r.size()>4||roomId==null||roomId.length()>64)throw new IllegalArgumentException(UiLex.s("无效传感器组"));
  JSONArray a=new JSONArray();Set<String> ids=new HashSet<>();for(Reading x:r){if(!ids.add(x.id))throw new IllegalArgumentException(UiLex.s("重复传感器"));a.put(x.json(fusionMode!=null));}
  if(!roomId.isEmpty()&&!ids.contains(roomId))throw new IllegalArgumentException(UiLex.s("主传感器不在当前组"));JSONObject j=new JSONObject().put("readings",a).put("roomId",roomId);if(fusionMode!=null){if(!fusionMode.equals("max")&&!fusionMode.equals("primary")||fusionMode.equals("primary")&&roomId.isEmpty())throw new IllegalArgumentException(UiLex.s("无效照度参考模式"));j.put("fusionMode",fusionMode);}return j;
 }
 static final class Sender {
  private final LanApi api;private boolean legacy=false;
  Sender(LanApi api){this.api=api;}
  void send(List<Reading> r,String roomId)throws Exception{
   send(r,roomId,null);}
  void send(List<Reading> r,String roomId,String mode)throws Exception{JSONObject data=body(r,roomId,mode);
   if(!legacy){try{api.light(data);return;}catch(LanApi.Fault e){if(e.code!=404)throw e;legacy=true;}}
   api.lux(r.get(0).lux);
  }
  boolean isLegacy(){return legacy;}
 }
 static final class Profile {
  final int trim,minOffset,maxOffset,baseMin,baseMax;
  Profile(int t,int low,int high,int bmin,int bmax){if(!valid(t,low,high,bmin,bmax))throw new IllegalArgumentException(UiLex.s("最低亮度必须低于最高亮度"));trim=t;minOffset=low;maxOffset=high;baseMin=bmin;baseMax=bmax;}
  static int clamp(int v){return Math.max(20,Math.min(100,v));}
  static boolean valid(int t,int lo,int hi,int bmin,int bmax){return t>=-30&&t<=30&&lo>=-30&&lo<=30&&hi>=-30&&hi<=30&&bmin>=0&&bmax<=100&&bmin<=bmax&&clamp(bmin+lo+t)<clamp(bmax+hi+t);}
  static Profile parse(JSONObject p){if(p==null)return null;Integer t=integer(p,"trim",-30,30),lo=integer(p,"minOffset",-30,30),hi=integer(p,"maxOffset",-30,30),min=integer(p,"baseMin",0,100),max=integer(p,"baseMax",0,100);if(t==null||lo==null||hi==null||min==null||max==null||!valid(t,lo,hi,min,max))return null;return new Profile(t,lo,hi,min,max);}
  static Integer integer(JSONObject x,String k,int lo,int hi){Object o=x.opt(k);if(!(o instanceof Number))return null;double n=((Number)o).doubleValue();if(!Double.isFinite(n)||n!=Math.rint(n)||n<lo||n>hi)return null;return (int)n;}
  JSONObject edits()throws JSONException{return new JSONObject().put("trim",trim).put("minOffset",minOffset).put("maxOffset",maxOffset);}
 }
 static final class Status {
  final Double lux,recommended,actual;final String fusionMode,fusionSource;final boolean fusionEstimated,fusionLimited;final String fusionReason;final Integer sensorCount;final boolean calibrating,recovering;final Comfort comfort;
  final Boolean manualEnabled,manualSupported,manualOverride,autoEnabled,lowLight;final Profile profile;final int rangeMin,rangeMax;final BrightnessHold hold;
  Status(JSONObject root){JSONObject x=root.optJSONObject("light");
   fusionMode=mode(x);fusionSource=x==null?"":x.optString("fusionSource","");fusionEstimated=x!=null&&x.optBoolean("fusionEstimated");fusionLimited=x!=null&&x.optBoolean("fusionLimited");fusionReason=x==null?"":x.optString("fusionReason","");hold=new BrightnessHold(x==null?null:x.optJSONObject("hold"));lux=number(x,"lux",0,1000000);recommended=number(x,"recommended",0,100);actual=number(x,"actual",0,100);
   Double count=number(x,"sensorCount",0,4);sensorCount=count==null?null:count.intValue();calibrating=x!=null&&x.optBoolean("calibrating",false);recovering=x!=null&&x.optBoolean("recovering",false);comfort=Comfort.from(x,lux,calibrating);manualEnabled=bool(x,"manualEnabled");manualSupported=bool(x,"manualSupported");manualOverride=bool(x,"manualOverride");autoEnabled=bool(x,"autoEnabled");lowLight=bool(x,"lowLight");profile=Profile.parse(x==null?null:x.optJSONObject("profile"));Integer min=x==null?null:Profile.integer(x,"rangeMin",20,100),max=x==null?null:Profile.integer(x,"rangeMax",20,100);rangeMin=min!=null&&max!=null&&min<max?min:20;rangeMax=min!=null&&max!=null&&min<max?max:100;
  }
  private Status(Status old,JSONObject ack){fusionMode=old.fusionMode;fusionSource=old.fusionSource;fusionEstimated=old.fusionEstimated;fusionLimited=old.fusionLimited;fusionReason=old.fusionReason;hold=ack.has("hold")?new BrightnessHold(ack.optJSONObject("hold")):old.hold.supported?new BrightnessHold(inactiveHold(old.hold)):old.hold;lux=old.lux;recommended=old.recommended;actual=ack.has("actual")?number(ack,"actual",0,100):old.actual;sensorCount=old.sensorCount;calibrating=old.calibrating;recovering=old.recovering;comfort=old.comfort;manualEnabled=old.manualEnabled;manualSupported=old.manualSupported;Boolean m=bool(ack,"manualOverride");manualOverride=m==null?old.manualOverride:m;autoEnabled=Boolean.TRUE.equals(m)?Boolean.FALSE:old.autoEnabled;lowLight=old.lowLight;profile=old.profile;rangeMin=old.rangeMin;rangeMax=old.rangeMax;}
  static String mode(JSONObject x){String s=x==null?"":x.optString("fusionMode","");return "max".equals(s)||"primary".equals(s)?s:"";}
  boolean supportsFusion(){return !fusionMode.isEmpty();}
  private static JSONObject inactiveHold(BrightnessHold old){try{return new JSONObject().put("active",false).put("canMeasure",old.canMeasure);}catch(Exception e){return new JSONObject();}}
  Status acknowledge(JSONObject ack){return new Status(this,ack);}
  boolean suggestLamp(boolean online){return online&&!calibrating&&Boolean.TRUE.equals(lowLight);}
  boolean isAuto(){return !hold.active&&Boolean.TRUE.equals(autoEnabled)&&Boolean.FALSE.equals(manualOverride);}
  String mode(){return hold.active?UiLex.s("锁定"):Boolean.TRUE.equals(manualOverride)?UiLex.s("手动"):isAuto()?UiLex.s("自动"):Boolean.FALSE.equals(autoEnabled)?UiLex.s("自动已关闭"):UiLex.s("未同步");}
  boolean canEnableAuto(){return hold.active||Boolean.TRUE.equals(manualOverride)||Boolean.FALSE.equals(autoEnabled);}
  private static Boolean bool(JSONObject x,String key){Object v=x==null?null:x.opt(key);return v instanceof Boolean?(Boolean)v:null;}
  private static Double number(JSONObject x,String k,double min,double max){if(x==null||!x.has(k)||x.isNull(k))return null;Object v=x.opt(k);if(!(v instanceof Number))return null;double n=((Number)v).doubleValue();return Double.isFinite(n)&&n>=min&&n<=max?n:null;}
 }
}
