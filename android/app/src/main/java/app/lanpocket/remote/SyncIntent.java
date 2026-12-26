package app.lanpocket.remote;
import android.content.*;
/** Restore explicit intent only; never persist or replay an operation or unconfirmed PC adjustment. */
final class SyncIntent {
 static boolean lux(Context c){return c.getSharedPreferences("sync_intent_v38",Context.MODE_PRIVATE).getBoolean("lux",false);}
 static boolean hasLux(Context c){return c.getSharedPreferences("sync_intent_v38",Context.MODE_PRIVATE).contains("lux");}
 static void lux(Context c,boolean enabled){c.getSharedPreferences("sync_intent_v38",Context.MODE_PRIVATE).edit().putBoolean("lux",enabled).apply();}
 static boolean presence(Context c){return c.getSharedPreferences("presence_v12",Context.MODE_PRIVATE).getBoolean("requested",false);}
 static void presence(Context c,boolean enabled){c.getSharedPreferences("presence_v12",Context.MODE_PRIVATE).edit().putBoolean("requested",enabled).apply();}
 static boolean stats(Context c){return c.getSharedPreferences("sync_intent_v38",Context.MODE_PRIVATE).getBoolean("stats",false);}
 static void stats(Context c,boolean enabled){c.getSharedPreferences("sync_intent_v38",Context.MODE_PRIVATE).edit().putBoolean("stats",enabled).apply();}
 static void stop(Context c){lux(c,false);presence(c,false);stats(c,false);}
 static boolean restore(boolean paired,boolean authenticated,boolean foreground,boolean allowed,boolean desired,boolean running,boolean attempted){return paired&&authenticated&&foreground&&allowed&&desired&&!running&&!attempted;}
 static int page(int value){return value==1||value==2||value==3?value:0;}
}
