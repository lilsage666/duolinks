package app.lanpocket.remote;
import org.json.*;
public class V46WarmthAutoTest{
 static int n;static void check(boolean b){n++;if(!b)throw new AssertionError("case "+n);}
 public static void main(String[] args)throws Exception{
  Warmth.Profile p=new Warmth.Profile(true,"ambient",30,10,80,"06:30","18:30",30,true,-5,10,90);
  JSONObject body=p.json();check(body.getString("mode").equals("ambient"));check(body.getInt("ambientOffset")==-5);check(p.manual(44).json().getInt("ambientMax")==90);check(p.manual(44).mode.equals("manual"));check(p.enabled(false).ambientMin==10);check(p.mode("schedule",30).ambientOffset==-5);check(p.editSchedule(20,70,"07:00","19:00",10).mode.equals("ambient"));check(p.automatic(20,0,100).ambientOffset==20);
  for(int[] invalid:new int[][]{{21,0,100},{-21,0,100},{0,100,100},{0,5,4},{0,-1,100},{0,0,101}}){boolean refused=false;try{p.automatic(invalid[0],invalid[1],invalid[2]);}catch(Exception e){refused=true;}check(refused);}
  JSONObject s=new JSONObject().put("warmth",p.json().put("supported",true).put("remoteEnabled",true).put("effective",80).put("version",46).put("ambientFresh",true));Warmth w=new Warmth(s);check(w.ambientSupported&&w.ambientFresh&&w.effective==80);check(w.allowed(true,false,false));check(!w.allowed(false,false,false));check(!w.allowed(true,true,false));s.getJSONObject("warmth").put("ambientFresh",false).put("effective",JSONObject.NULL).put("reason","等待环境光");w=new Warmth(s);check(w.available&&!w.ambientFresh&&w.effective==null);check(w.reason.equals("等待环境光"));
  Warmth.Profile legacy=new Warmth.Profile(true,"schedule",20,10,80,"06:30","18:30",30);check(!legacy.json().has("ambientOffset"));JSONObject old=new JSONObject().put("warmth",legacy.json().put("supported",true).put("remoteEnabled",true).put("effective",30));check(new Warmth(old).available&&!new Warmth(old).ambientSupported);s.getJSONObject("warmth").put("ambientMin",90).put("ambientMax",30);check(!new Warmth(s).available);System.out.println("TOTAL "+n);
 }
}
