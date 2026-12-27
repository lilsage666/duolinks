package app.lanpocket.remote;
import android.app.*;import android.view.*;import android.widget.*;import android.os.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;import java.util.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V0915AodLargeNative {
 public static class Fake extends MainActivity{int clicks=0;@Override void activate(Workbench.Tile t){clicks++;}@Override void poll(){}@Override void fetchActions(){}@Override void fetchWorkbench(boolean a){}}
 void layout(Fake a,int w,int h){View root=a.getWindow().getDecorView();root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);}
 void run(int width,int height,boolean custom)throws Exception{
  RuntimeEnvironment.setQualifiers("w"+width+"dp-h"+height+"dp-notnight-mdpi");ActivityController<Fake> c=Robolectric.buildActivity(Fake.class);Fake a=c.get();a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putBoolean("always_on",true).putString("sound_profile","off").commit();UiLanguage.set(a,"zh");c.create().start().resume().visible().windowFocusChanged(true);
  if(custom)a.tiles.set(0,a.tiles.get(0).withSpan(2,2));String initial=Workbench.save(a.tiles);a.online=a.remote=a.ready=true;a.showAmbient();Assert.assertTrue(a.idle);
  layout(a,width,height);Set<Float> positions=new HashSet<>();
  for(int step=0;step<9;step++){a.shiftStep=step;a.positionAmbient(step);layout(a,width,height);a.positionAmbient(step);float x=a.ambientGroup.getTranslationX();positions.add(x);Assert.assertTrue(x>=0&&x+a.ambientGroup.getWidth()<=width);Assert.assertTrue(a.ambientGroup.getTranslationY()+a.ambientGroup.getHeight()<=a.ambientNav.getTranslationY());}
  Assert.assertTrue(positions.size()>=3);Assert.assertEquals(a.tiles.size(),a.ambientTiles.size());Assert.assertEquals(initial,Workbench.save(a.tiles));
  View grid=a.ambientBoard.getChildAt(0);Assert.assertTrue(grid.getWidth()<=a.ambientBoard.getWidth());int oldUnit=Math.min(90,(Math.min(360,width-64)-24)/3);
  Button key=null;for(Map.Entry<Button,Workbench.Tile> e:a.ambientTiles.entrySet())if(e.getValue().identity().equals("key:up"))key=e.getKey();Assert.assertNotNull(key);Assert.assertTrue(key.getWidth()>=oldUnit*1.07f);Assert.assertTrue(key.getHeight()>=82);Assert.assertTrue(key.isEnabled());int[] xy=new int[2];key.getLocationInWindow(xy);float tx=xy[0]+key.getWidth()/2f,ty=xy[1]+key.getHeight()/2f;long now=SystemClock.uptimeMillis();key.dispatchTouchEvent(MotionEvent.obtain(now,now,MotionEvent.ACTION_DOWN,key.getWidth()/2f,key.getHeight()/2f,0));key.dispatchTouchEvent(MotionEvent.obtain(now,now+20,MotionEvent.ACTION_UP,key.getWidth()/2f,key.getHeight()/2f,0));org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idle();Assert.assertEquals(1,a.clicks);
  if(height<=640)Assert.assertTrue(grid.getHeight()>a.ambientBoard.getHeight());Assert.assertEquals(initial,Workbench.save(a.tiles));c.pause().stop().destroy();
 }
 @Test public void width320()throws Exception{run(320,480,false);}
 @Test public void width360()throws Exception{run(360,640,true);}
 @Test public void width390()throws Exception{run(390,844,false);}
}
