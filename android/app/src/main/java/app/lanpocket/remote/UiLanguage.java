package app.lanpocket.remote;
import android.content.Context;
import android.content.res.Configuration;
import android.app.Application;
import java.util.Locale;
/** UI only. This preference never affects speech-recognition or wire language. */
public final class UiLanguage extends Application {
 static String choice(Context c){return c.getSharedPreferences("interface",0).getString("language","system");}
 static boolean sync(Context c){return sync(c,c.getResources().getConfiguration());}
 static boolean sync(Context c,Configuration cfg){Locale l=cfg.getLocales().isEmpty()?Locale.getDefault():cfg.getLocales().get(0);boolean before=UiLex.english;UiLex.english=UiLex.resolve(choice(c),l);return before!=UiLex.english;}
 static void set(Context c,String v){if(!v.equals("en")&&!v.equals("zh")&&!v.equals("system"))throw new IllegalArgumentException();c.getSharedPreferences("interface",0).edit().putString("language",v).apply();sync(c);}
 @Override public void onCreate(){super.onCreate();sync(this);}
 @Override public void onConfigurationChanged(Configuration cfg){super.onConfigurationChanged(cfg);sync(this,cfg);}
}
