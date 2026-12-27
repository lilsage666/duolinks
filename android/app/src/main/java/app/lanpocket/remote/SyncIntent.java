package app.lanpocket.remote;
import android.content.*;
/** Restore explicit intent only; never persist or replay an operation or unconfirmed PC adjustment. */
final class SyncIntent {
 private static volatile boolean writeBlocked=false;
 static void persist(SharedPreferences.Editor e,boolean explicitlyEnabled){boolean ok=e.commit();if(!ok)writeBlocked=true;else if(explicitlyEnabled)writeBlocked=false;}
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("sync_intent_v38",Context.MODE_PRIVATE);}
 static boolean lux(Context c){return !writeBlocked&&prefs(c).getBoolean("lux",false);}
 static boolean hasLux(Context c){return prefs(c).contains("lux");}
 static void lux(Context c,boolean enabled){persist(prefs(c).edit().putBoolean("lux",enabled),enabled);}
 // The v12 setting remains a read-only migration fallback until the first user change.
 static boolean presence(Context c){if(writeBlocked)return false;SharedPreferences p=prefs(c);return p.contains("presence")?p.getBoolean("presence",false):c.getSharedPreferences("presence_v12",Context.MODE_PRIVATE).getBoolean("requested",false);}
 static void presence(Context c,boolean enabled){persist(prefs(c).edit().putBoolean("presence",enabled),enabled);}
 static boolean stats(Context c){return !writeBlocked&&prefs(c).getBoolean("stats",false);}
 static void stats(Context c,boolean enabled){persist(prefs(c).edit().putBoolean("stats",enabled),enabled);}
 static void stop(Context c){persist(prefs(c).edit().putBoolean("lux",false).putBoolean("presence",false).putBoolean("stats",false),false);}
 static boolean restore(boolean paired,boolean authenticated,boolean foreground,boolean allowed,boolean desired,boolean running,boolean attempted){return paired&&authenticated&&foreground&&allowed&&desired&&!running&&!attempted;}
 static int page(int value){return value==1||value==2||value==3?value:0;}
}
