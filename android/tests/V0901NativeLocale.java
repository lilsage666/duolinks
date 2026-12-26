package app.lanpocket.remote;
import android.app.*;import android.os.*;import android.view.*;import android.widget.*;import android.content.res.Configuration;import java.util.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,qualifiers="en-rUS-w360dp-h780dp-mdpi",application=Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V0901NativeLocale {
 public static class Fake extends MainActivity { @Override void poll(){} @Override void fetchActions(){} @Override void fetchWorkbench(boolean b){} }
 ActivityController<Fake> c; Fake a;
 void start(){c=Robolectric.buildActivity(Fake.class);a=c.get();c.create().start().resume().visible();layout(360);}
 void layout(int w){Shadows.shadowOf(Looper.getMainLooper()).idle();View v=a.getWindow().getDecorView();v.measure(View.MeasureSpec.makeMeasureSpec(w,1073741824),View.MeasureSpec.makeMeasureSpec(780,1073741824));v.layout(0,0,w,780);}
 String visible(View v){StringBuilder b=new StringBuilder();if(v.getVisibility()!=View.VISIBLE)return "";if(v instanceof TextView)b.append(((TextView)v).getText()).append(";");if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)b.append(visible(g.getChildAt(i)));}return b.toString();}
 void has(String s){String t=visible(a.getWindow().getDecorView());Assert.assertTrue(s+" missing: "+t,t.contains(s));}
 void noHan(){String t=visible(a.getWindow().getDecorView());Assert.assertFalse(t,t.matches("(?s).*[\\u3400-\\u9fff].*"));}
 void settings(){a.openSettings("");layout(360);}
 void pick(int i){a.chooseLanguage();AlertDialog d=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();ListView v=d.getListView();v.performItemClick(v.getChildAt(i),i,i);layout(360);}
 @After public void end(){if(c!=null)c.pause().stop().destroy();}
 @Test public void systemEnglishAndManualPersistence(){start();Assert.assertEquals("system",UiLanguage.choice(a));has("Lighting");noHan();settings();has("Language · System default");noHan();pick(1);has("语言 · 简体中文");Assert.assertEquals("zh",UiLanguage.choice(a));c.pause().stop().destroy();start();settings();has("语言 · 简体中文");pick(2);has("Language · English");pick(0);has("Language · System default");}
 @Test public void localeChangeAndCustomLabels(){start();settings();Configuration z=new Configuration(a.getResources().getConfiguration());z.setLocales(new LocaleList(Locale.TAIWAN));a.onConfigurationChanged(z);has("语言 · 跟随系统");Configuration fr=new Configuration(z);fr.setLocales(new LocaleList(Locale.FRENCH));a.onConfigurationChanged(fr);has("Language · System default");pick(2);a.onConfigurationChanged(z);has("Language · English");Workbench.Tile t=new Workbench.Tile("action","我的音乐",Collections.singletonList("app.custom"));Assert.assertEquals("我的音乐",Workbench.tileName(t,null));}
 @Test public void englishPagesNarrowAndStats(){start();a.switchPage(2);layout(320);has("Workbench");noHan();a.switchPage(3);layout(390);has("Statistics");noHan();settings();a.openSettings(MainActivity.CALIBRATION);layout(360);noHan();}
}
