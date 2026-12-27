package app.lanpocket.remote;
import android.app.*;import android.content.*;import android.graphics.*;import android.os.*;import android.view.*;import android.widget.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;import java.io.*;import java.time.Duration;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=Application.class) @LooperMode(LooperMode.Mode.PAUSED) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class V0917PolishNative {
 public static class Fake extends MainActivity{@Override void poll(){}@Override void fetchActions(){}@Override void fetchWorkbench(boolean b){}@Override void fetchStats(boolean b){}}
 void shot(Activity a,String n,int w,int h)throws Exception{if(a instanceof MainActivity)((MainActivity)a).cancelVisualMotion();Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(250));View root=a.getWindow().getDecorView();root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);root.draw(new Canvas(b));try(FileOutputStream f=new FileOutputStream(new File(System.getProperty("duo.preview.dir"),n+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,f);}b.recycle();}
 void run(int w,int h,boolean en,boolean dark,float scale)throws Exception{
 RuntimeEnvironment.setQualifiers((en?"en-rUS-":"zh-rCN-")+"w"+w+"dp-h"+h+"dp-"+(dark?"night":"notnight")+"-mdpi");
 ActivityController<Fake> c=Robolectric.buildActivity(Fake.class);Fake a=c.get();android.content.res.Configuration config=new android.content.res.Configuration(a.getResources().getConfiguration());config.fontScale=scale;a.getResources().updateConfiguration(config,a.getResources().getDisplayMetrics());a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putBoolean("always_on",true).putString("sound_profile","off").putString("theme_mode",dark?"dark":"light").commit();UiLanguage.set(a,en?"en":"zh");
 c.create().start().resume().visible().windowFocusChanged(true);a.setBackgroundChoice("static",null);String prefix=w+"-"+(en?"en":"zh")+"-"+scale+"-";
 try{shot(a,prefix+"light",w,h);Assert.assertTrue(a.luxButton.getHeight()>=48);Assert.assertTrue(a.manualSlider.getHeight()>=48);Assert.assertTrue(a.warmSlider.getHeight()>=48);Assert.assertTrue(a.holdButton.getHeight()>=48);
 a.switchPage(2);shot(a,prefix+"workbench",w,h);Assert.assertEquals(3,a.whiteCols);Assert.assertEquals(a.tiles.size(),a.tileViews.size());Assert.assertTrue(a.whiteGrid.getWidth()<=w);for(Button b:a.tileViews.keySet()){Assert.assertTrue(b.getWidth()>=48);Assert.assertTrue(b.getHeight()>=48);}
 a.switchPage(3);shot(a,prefix+"stats",w,h);a.openSettings("");shot(a,prefix+"settings",w,h);a.openSettings(MainActivity.BACKGROUND);shot(a,prefix+"background",w,h);
 a.openSettings(MainActivity.CONNECTION);shot(a,prefix+"connection",w,h);a.switchPage(0);a.showAmbient();shot(a,prefix+"aod-workbench",w,h);Assert.assertEquals(a.tiles.size(),a.ambientTiles.size());a.switchAmbient(0);shot(a,prefix+"aod-light",w,h);
 }finally{c.pause().stop().destroy();}
 }
 @Test public void chinese320()throws Exception{run(320,640,false,false,1);}
 @Test public void english360Large()throws Exception{run(360,720,true,true,1.4f);}
 @Test public void chinese390()throws Exception{run(390,844,false,false,1);}
}
