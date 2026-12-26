package app.lanpocket.remote;
import android.app.*;import android.content.*;import android.os.*;import android.graphics.*;import android.view.*;import android.widget.*;import java.io.*;import java.util.*;import java.time.Duration;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class V36NativeSpacing{
 ActivityController<MainActivity> c; MainActivity a;
 void begin(){c=Robolectric.buildActivity(MainActivity.class);a=c.get();a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").apply();c.create().start().resume().visible().windowFocusChanged(true);a.setBackgroundChoice("static",null);}
 @After public void finish(){if(c!=null)c.pause().stop().destroy();}
 void settle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(260));}
 View find(View v,String text){if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View x=find(g.getChildAt(i),text);if(x!=null)return x;}}return null;}
 void layout(int w,int h){View root=a.getWindow().getDecorView();root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);}
 void shot(String name,int w,int h)throws Exception{layout(w,h);Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);a.getWindow().getDecorView().draw(new Canvas(b));try(FileOutputStream o=new FileOutputStream(new File(System.getProperty("duo.preview.dir"),name))){b.compress(Bitmap.CompressFormat.PNG,100,o);}b.recycle();}
 void pages(int w,int h,boolean mixed)throws Exception{
  begin();settle();layout(w,h);settle();layout(w,h);Assert.assertNotNull(find(a.root,"光照"));Assert.assertNotNull(a.holdButton);Assert.assertTrue(a.lampSlot.getLayoutParams().height>=92);shot("light-"+w+"x"+h+".png",w,h);
  a.switchPage(2);settle();layout(w,h);Assert.assertNotNull(find(a.root,"工作台"));Assert.assertEquals(a.tiles.size(),a.tileViews.size());Assert.assertTrue("grid clipped: "+a.whiteGrid.getWidth()+" vs "+a.body.getWidth(),a.whiteGrid.getWidth()<=a.body.getWidth());shot("desk-"+w+"x"+h+".png",w,h);
  if(mixed){a.tiles.set(0,a.tiles.get(0).withSpan(2,1));a.tiles.set(1,a.tiles.get(1).withSpan(1,2));a.tiles.set(2,a.tiles.get(2).withSpan(2,2));a.showPanel();settle();layout(w,h);Assert.assertEquals(a.tiles.size(),a.tileViews.size());for(Button b:a.tileViews.keySet()){Assert.assertTrue(b.getWidth()>=48);Assert.assertTrue(b.getHeight()>=48);}shot("mixed-"+w+"x"+h+".png",w,h);}
  a.openSettings(MainActivity.GESTURES);settle();layout(w,h);Assert.assertNotNull(find(a.body,"动作手势"));Assert.assertNotNull(find(a.root,"设置"));a.settingsScroll.scrollTo(0,10000);layout(w,h);Assert.assertNotNull(find(a.root,"设置"));a.settingsBack();settle();layout(w,h);shot("settings-"+w+"x"+h+".png",w,h);
  System.out.println("SIZE "+w+"x"+h+" outer="+a.body.getPaddingLeft()+" tileGap="+a.whiteGap+" cols="+a.whiteCols+" unit="+a.whiteUnit);
 }
 @Test @Config(qualifiers="w360dp-h640dp-night-mdpi") public void accessibilityFont()throws Exception{
  begin();android.content.res.Configuration config=new android.content.res.Configuration(a.getResources().getConfiguration());config.fontScale=1.5f;a.getResources().updateConfiguration(config,a.getResources().getDisplayMetrics());a.switchPage(2);settle();layout(360,640);Assert.assertEquals(2,a.whiteCols);for(Button b:a.tileViews.keySet()){Assert.assertTrue(b.getHeight()>=48);Assert.assertTrue(b.getWidth()>=48);}shot("workbench-largefont-night.png",360,640);a.openSettings(MainActivity.GESTURES);settle();layout(360,640);Assert.assertNotNull(find(a.body,"动作手势"));shot("settings-largefont-night.png",360,640);
 }
 @Test @Config(qualifiers="w390dp-h844dp-notnight-mdpi") public void wide()throws Exception{pages(390,844,true);}
 @Test @Config(qualifiers="w360dp-h640dp-notnight-mdpi") public void regular()throws Exception{pages(360,640,true);}
 @Test @Config(qualifiers="w320dp-h480dp-notnight-mdpi") public void fold()throws Exception{pages(320,480,true);}
 @Test @Config(qualifiers="w640dp-h360dp-land-notnight-mdpi") public void landscape()throws Exception{pages(640,360,true);}
}
