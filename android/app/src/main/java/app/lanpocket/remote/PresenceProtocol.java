package app.lanpocket.remote;
import org.json.*;
final class PresenceProtocol {
 static final class State {
  final boolean enabled,appForeground,interactive,awayCandidate;final String motion;
  State(boolean enabled,boolean foreground,boolean interactive,String motion){this(enabled,foreground,interactive,motion,PresenceClassifier.candidate(enabled,foreground,interactive,motion));}
  private State(boolean enabled,boolean foreground,boolean interactive,String motion,boolean candidate){if(motion==null||!motion.matches("held|placed|unknown"))throw new IllegalArgumentException(UiLex.s("无效状态"));this.enabled=enabled;appForeground=foreground;this.interactive=interactive;this.motion=motion;awayCandidate=candidate;}
  static State background(boolean enabled,boolean foreground,boolean interactive,boolean locked){boolean awake=interactive&&!locked;return new State(enabled,foreground,awake,"unknown",enabled&&!foreground&&awake);}
  JSONObject json()throws JSONException{return new JSONObject().put("enabled",enabled).put("appForeground",appForeground).put("interactive",interactive).put("motion",motion).put("awayCandidate",awayCandidate);}
  String fingerprint(){return enabled+":"+appForeground+":"+interactive+":"+motion+":"+awayCandidate;}
 }
 static final class Cadence{
  String ack="";long at=0;
  boolean send(State s,long now){return !s.fingerprint().equals(ack)||now-at>=3000;}
  void ack(State s,long now){ack=s.fingerprint();at=now;}
 }
 static final class Status{
  final Boolean enabled,overlayActive;final boolean backgroundOnly;final Integer dimPercent,pcIdleSeconds;
  Status(JSONObject j){backgroundOnly=Boolean.TRUE.equals(j.opt("presenceBackgroundOnly"));JSONObject p=j.optJSONObject("presence");enabled=bool(p,"enabled");overlayActive=bool(p,"overlayActive");dimPercent=integer(p,"dimPercent",0,100);pcIdleSeconds=integer(p,"pcIdleSeconds",0,1000000);}
  Boolean bool(JSONObject p,String k){Object v=p==null?null:p.opt(k);return v instanceof Boolean?(Boolean)v:null;}
  Integer integer(JSONObject p,String k,int min,int max){return p==null?null:LightProtocol.Profile.integer(p,k,min,max);}
 }
}
