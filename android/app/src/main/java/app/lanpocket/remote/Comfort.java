package app.lanpocket.remote;
import org.json.JSONObject;
/** Contextual computer/desk illumination reference. Not a medical or regulatory limit. */
final class Comfort {
 static final String[] IDS={"very_dark","dim","comfortable","bright","very_bright"};
 static final String[] LABELS={"过暗","偏暗","舒适","偏亮","过亮"};
 static final String[] ADVICE={"可适度补光","适当增加环境照明","日常桌面光照参考","注意屏幕反光","注意眩光"};
 static final double[] BREAKS={0,75,200,500,1000,2000};
 static final int[] COLORS={0xffd15a56,0xffd9a05e,0xff6eaa7e,0xffd9a05e,0xffd15a56};
 static final int[] TEXT_COLORS={0xff9b3d39,0xff885921,0xff36774a,0xff885921,0xff9b3d39};
 final int level;final Double position,lux;final boolean fallback;
 Comfort(int lvl,Double pos,Double lx,boolean fallback){level=lvl;position=pos;lux=lx;this.fallback=fallback;}
 static Comfort unknown(){return new Comfort(-1,null,null,false);}
 static boolean valid(Double lux){return lux!=null&&Double.isFinite(lux)&&lux>=0&&lux<=1000000;}
 static int classify(double x){if(!Double.isFinite(x)||x<0)return -1;if(x<75)return 0;if(x<200)return 1;if(x<=500)return 2;if(x<=1000)return 3;return 4;}
 static double map(double x){if(!Double.isFinite(x)||x<0)return 0;if(x>=BREAKS[5])return 1;for(int i=0;i<5;i++)if(x<=BREAKS[i+1])return (i+(x-BREAKS[i])/(BREAKS[i+1]-BREAKS[i]))/5.0;return 1;}
 static Comfort from(JSONObject light,Double lux,boolean calibrating){
  if(calibrating||!valid(lux)||light==null)return unknown();
  int localLevel=classify(lux);
  if(!light.has("comfort"))return new Comfort(localLevel,map(lux),lux,true);
  JSONObject wire=light.optJSONObject("comfort");if(wire==null)return unknown();
  Object level=wire.opt("level"),position=wire.opt("position");int i=java.util.Arrays.asList(IDS).indexOf(level);
  if(i<0||i!=localLevel||!(position instanceof Number))return unknown();
  double pos=((Number)position).doubleValue();if(!Double.isFinite(pos)||pos<0||pos>1)return unknown();
  // Server is the source of the unified pointer; detect contradictory malformed payloads.
  if(Math.abs(pos-map(lux))>.025)return unknown();
  return new Comfort(i,pos,lux,false);
 }
 boolean known(){return level>=0&&position!=null&&lux!=null;}
 String label(){return known()?UiLex.s(LABELS[level]):UiLex.s("暂无数据");}
 String advice(){return known()?UiLex.s(ADVICE[level]):UiLex.s("等待有效照度");}
 int textColor(){return known()?TEXT_COLORS[level]:0xff606065;}
}
