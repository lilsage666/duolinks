package app.lanpocket.remote;
import android.app.*;import android.content.*;import android.os.*;import android.graphics.*;import android.view.*;import android.widget.*;import java.io.*;import java.util.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V41NativeAodHeader{
 ActivityController<MainActivity> c;MainActivity a;
 void setup(){c=Robolectric.buildActivity(MainActivity.class);a=c.get();a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").putBoolean("always_on",true).apply();Pair.prefs(a).edit().clear().apply();SyncIntent.stop(a);c.create().start().resume().visible().windowFocusChanged(true);a.tiles.set(0,a.tiles.get(0).withSpan(2,2));a.tiles.set(1,a.tiles.get(1).withSpan(1,2));a.tiles.set(2,a.tiles.get(2).withSpan(2,1));a.showAmbient();idle();}
 @After public void finish(){if(c!=null)c.pause().stop().destroy();}
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
 void layout(int w,int h){View decor=a.getWindow().getDecorView();decor.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));decor.layout(0,0,w,h);}
 void checkSize(int w,int h)throws Exception{setup();layout(w,h);Assert.assertTrue(a.idle);Assert.assertEquals(2,a.page);Assert.assertEquals(a.tiles.size(),a.ambientTiles.size());Assert.assertSame(a.ambientMetrics,a.ambientClock.getParent());Assert.assertNotSame(a.ambientGroup,a.ambientMetrics.getParent());Assert.assertEquals("×",a.ambientConnection.getText().toString());a.online=true;a.refreshAmbient();Assert.assertEquals("✓",a.ambientConnection.getText().toString());
  for(int phase=0;phase<9;phase++){a.positionAmbient(phase);layout(w,h);a.positionAmbient(phase);layout(w,h);View icon=a.ambientConnection,metrics=a.ambientMetrics,lamp=a.ambientLampHost,group=a.ambientGroup,nav=a.ambientNav;
   Assert.assertTrue("icon inside screen",icon.getX()>=0);Assert.assertTrue("icon/metrics separated "+icon.getX()+","+metrics.getX(),icon.getX()+icon.getWidth()<=metrics.getX()+1);Assert.assertTrue("metrics/lamp separated",metrics.getX()+metrics.getWidth()<=lamp.getX()+1);Assert.assertTrue("lamp inside screen",lamp.getX()+lamp.getWidth()<=w+1);
   float topBottom=Math.max(icon.getY()+icon.getHeight(),Math.max(metrics.getY()+metrics.getHeight(),lamp.getY()+lamp.getHeight()));Assert.assertTrue("header avoids grid",topBottom<=group.getY()+1);Assert.assertTrue("grid avoids nav",group.getY()+group.getHeight()<=nav.getY()+1);
   Assert.assertTrue("expanded center controls",a.ambientBoard.getHeight()>=group.getHeight()-12);System.out.println("AOD HEAD "+w+"x"+h+" phase "+phase+" iconX="+icon.getX()+" metricsX="+metrics.getX()+" lampX="+lamp.getX()+" gridH="+a.ambientBoard.getHeight());
  }
  LampViewer original=a.ambientViewer;a.switchAmbient(0);idle();layout(w,h);Assert.assertSame(original,a.ambientViewer);Assert.assertSame(a.ambientMetrics,a.ambientLux.getParent());a.switchAmbient(2);idle();layout(w,h);Assert.assertSame(original,a.ambientViewer);Assert.assertEquals(a.tiles.size(),a.ambientTiles.size());
 }
 @Test @Config(qualifiers="w390dp-h844dp-notnight-mdpi") public void wide()throws Exception{checkSize(390,844);}
 @Test @Config(qualifiers="w360dp-h640dp-notnight-mdpi") public void medium()throws Exception{checkSize(360,640);}
 @Test @Config(qualifiers="w320dp-h480dp-notnight-mdpi") public void shortScreen()throws Exception{checkSize(320,480);}
}
