package app.lanpocket.remote;
import org.json.JSONObject;
/** One displayed source for value, comfort band, low-light advice and model. */
final class ReferenceLight {
 final Double lux;final boolean local,estimated,pending,legacyMismatch;final Comfort comfort;
 private ReferenceLight(Double value,boolean local,boolean estimated,boolean pending,boolean legacyMismatch,Comfort comfort){lux=value;this.local=local;this.estimated=estimated;this.pending=pending;this.legacyMismatch=legacyMismatch;this.comfort=comfort;}
 static ReferenceLight choose(boolean online,LightProtocol.Status pc,Double phone,boolean phoneEstimated,String phoneMode,String phoneSource){
  boolean valid=Comfort.valid(phone),fused=online&&pc.comfort.known()&&Comfort.valid(pc.lux);
  // PC publishes raw reference and its recommendation together. Use local only until matching new status.
  boolean matches=fused&&(!valid||Math.abs(pc.lux-phone)<=Math.max(.2,phone*.002));
  boolean modern=pc.supportsFusion();
  if(modern&&valid&&fused)matches=matches&&phoneMode.equals(pc.fusionMode)&&(pc.fusionSource.isEmpty()||pc.fusionSource.equals(phoneSource));
  boolean legacyMismatch=online&&valid&&!modern&&"max".equals(phoneMode)&&fused&&!matches;
  boolean useLocal=valid&&(!online||!fused||!matches);
  if(pc.calibrating)return new ReferenceLight(valid?phone:null,valid,valid&&phoneEstimated,false,false,Comfort.unknown());
  if(useLocal)return new ReferenceLight(phone,true,phoneEstimated,online,legacyMismatch,Comfort.from(new JSONObject(),phone,false));
  if(fused)return new ReferenceLight(pc.lux,false,modern&&pc.fusionEstimated,false,false,pc.comfort);
  return new ReferenceLight(null,false,false,false,false,Comfort.unknown());
 }
 boolean lowLight(){return comfort.known()&&lux<75;}
 String title(){return UiLex.s("环境光")+(local?UiLex.s(" · 本地"):"")+(estimated?UiLex.s(" · 估算"):"");}
}
