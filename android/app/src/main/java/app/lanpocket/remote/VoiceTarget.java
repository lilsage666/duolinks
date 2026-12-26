package app.lanpocket.remote;
import org.json.JSONObject;

/** One recording's in-memory foreground ticket. Never persisted or logged. */
final class VoiceTarget {
 final String ticket,app;
 VoiceTarget(JSONObject j){Object t=j.opt("ticket"),a=j.opt("target");
  if(!(t instanceof String)||!validTicket((String)t)||!(a instanceof String)||safeApp((String)a).isEmpty())throw new IllegalArgumentException(UiLex.s("电脑未返回有效语音目标"));
  ticket=(String)t;app=safeApp((String)a);
 }
 static boolean validTicket(String ticket){return ticket!=null&&ticket.matches("[A-Za-z2-7]{24}");}
 static boolean follow(JSONObject j){Object x=j.opt("followForeground");if(x==null||x==JSONObject.NULL)return false;if(!(x instanceof Boolean))throw new IllegalArgumentException(UiLex.s("电脑目标模式不明确"));return (Boolean)x;}
 static String app(JSONObject j){Object x=j.opt("foregroundApp");return x instanceof String?safeApp((String)x):"";}
 static String safeApp(String s){if(s==null)return "";String x=s.replaceAll("[\\p{Cntrl}]"," ").trim();return x.length()>96?x.substring(0,96):x;}
}
