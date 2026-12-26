package app.lanpocket.remote;
import android.view.*;import android.widget.*;import android.graphics.*;import android.os.*;import java.io.*;import java.util.*;import java.time.Duration;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class V35p1NativeAod{
 public static class Fake extends MainActivity {int hits;@Override void activate(Workbench.Tile t){hits++;}}
 void layout(Fake a,int w,int h){View d=a.getWindow().getDecorView();d.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));d.layout(0,0,w,h);}
 void draw(Fake a,int w,int h,int phase)throws Exception{Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);a.getWindow().getDecorView().draw(new Canvas(b));try(FileOutputStream out=new FileOutputStream(new File(System.getProperty("duo.preview.dir"),"aod-"+w+"x"+h+"-phase"+phase+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}b.recycle();}
 float x(View v){return v.getLeft()+v.getTranslationX();}float y(View v){return v.getTop()+v.getTranslationY();}
 void tap(Fake a,View b){int[] p=new int[2];b.getLocationInWindow(p);float x=p[0]+b.getWidth()/2f,y=p[1]+b.getHeight()/2f;tapAt(a,x,y);}
 void tapAt(Fake a,float x,float y){long t=SystemClock.uptimeMillis();a.dispatchTouchEvent(MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,x,y,0));a.dispatchTouchEvent(MotionEvent.obtain(t,t+20,MotionEvent.ACTION_UP,x,y,0));Shadows.shadowOf(Looper.getMainLooper()).idle();}
 void validate(Fake a,int w,int h,int phase){
  float lx=x(a.ambientLamp),ly=y(a.ambientLamp),nx=x(a.ambientNav),ny=y(a.ambientNav),gx=x(a.ambientGroup),gy=y(a.ambientGroup);
  Assert.assertTrue(lx>=0&&ly>=0&&lx+a.ambientLamp.getWidth()<=w&&ly+a.ambientLamp.getHeight()<=gy);
  Assert.assertTrue(nx>=0&&ny>=0&&nx+a.ambientNav.getWidth()<=w&&ny+a.ambientNav.getHeight()<=h);
  Assert.assertTrue(gx>=0&&gx+a.ambientGroup.getWidth()<=w&&gy+a.ambientGroup.getHeight()<=ny);
  System.out.println("AOD "+w+"x"+h+" phase "+phase+" lamp="+lx+","+ly+" nav="+nx+","+ny+" group="+gx+","+gy);
 }
 void run(int w,int h)throws Exception{
  RuntimeEnvironment.setQualifiers("w"+w+"dp-h"+h+"dp-notnight-mdpi");ActivityController<Fake> c=Robolectric.buildActivity(Fake.class);Fake a=c.get();a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").apply();c.create().start().resume().visible().windowFocusChanged(true);
  try{
   a.tiles.set(0,a.tiles.get(0).withSpan(2,2));a.tiles.set(1,a.tiles.get(1).withSpan(1,2));a.tiles.set(3,a.tiles.get(3).withSpan(2,1));String before=Workbench.save(a.tiles);
   a.switchPage(2);a.online=a.remote=a.ready=true;a.showAmbient();Assert.assertTrue(a.idle);layout(a,w,h);
   Set<String> lamp=new HashSet<>(),nav=new HashSet<>();
   for(int phase:new int[]{0,4,8}){a.shiftStep=phase;a.positionAmbient(phase);layout(a,w,h);a.positionAmbient(phase);validate(a,w,h,phase);lamp.add(x(a.ambientLamp)+","+y(a.ambientLamp));nav.add(x(a.ambientNav)+","+y(a.ambientNav));draw(a,w,h,phase);}
   Assert.assertEquals(3,lamp.size());Assert.assertEquals(3,nav.size());Assert.assertEquals(a.tiles.size(),a.ambientTiles.size());Assert.assertEquals(before,Workbench.save(a.tiles));
   int timerStep=a.shiftStep;a.lastShift=SystemClock.elapsedRealtime();Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(40500));Assert.assertEquals((timerStep+1)%9,a.shiftStep);layout(a,w,h);a.positionAmbient(a.shiftStep);
   int old=a.shiftStep;a.aodTouching=true;a.shift();Assert.assertEquals(old,a.shiftStep);a.aodTouching=false;a.touchHeld=false;a.shift();Assert.assertNotEquals(old,a.shiftStep);layout(a,w,h);a.positionAmbient(a.shiftStep);
   // Tap actual moved nav hit-box, not performClick.
   tap(a,a.ambientNav.getChildAt(0));Assert.assertEquals(0,a.page);layout(a,w,h);a.positionAmbient(a.shiftStep);layout(a,w,h);validate(a,w,h,a.shiftStep);
   tap(a,a.ambientNav.getChildAt(1));Assert.assertEquals(2,a.page);layout(a,w,h);a.positionAmbient(a.shiftStep);layout(a,w,h);
   tap(a,a.ambientLamp);Assert.assertEquals(0,a.page);layout(a,w,h);a.positionAmbient(a.shiftStep);layout(a,w,h);
   // Same page lamp click is safe; bottom work tab remains clickable.
   tap(a,a.ambientNav.getChildAt(1));Assert.assertEquals(2,a.page);layout(a,w,h);a.positionAmbient(a.shiftStep);layout(a,w,h);
   a.online=a.remote=a.ready=true;a.refreshAmbient();Button key=null;for(Map.Entry<Button,Workbench.Tile> entry:a.ambientTiles.entrySet())if("key".equals(entry.getValue().type)&&"up".equals(entry.getValue().ids.get(0))){key=entry.getKey();break;}Assert.assertNotNull(key);Assert.assertTrue(key.isEnabled());tap(a,key);Assert.assertEquals(1,a.hits);Assert.assertTrue(a.idle);
   tapAt(a,2,2);Assert.assertTrue(a.idle);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(120));tapAt(a,2,2);Assert.assertFalse(a.idle);Assert.assertEquals(2,a.page);
   Assert.assertEquals(before,Workbench.save(a.tiles));
  }finally{c.pause().stop().destroy();}
 }
 @Test public void width390()throws Exception{run(390,844);}
 @Test public void width360()throws Exception{run(360,640);}
 @Test public void width320()throws Exception{run(320,480);}
 @Test public void foldingKeepsBlackModeAndRebuildsSafeAnchors()throws Exception{
  RuntimeEnvironment.setQualifiers("w390dp-h844dp-notnight-mdpi");ActivityController<Fake> c=Robolectric.buildActivity(Fake.class);Fake a=c.get();a.getPreferences(0).edit().putBoolean("launch_entrance",false).putString("sound_profile","off").apply();c.create().start().resume().visible().windowFocusChanged(true);
  try{a.switchPage(2);a.showAmbient();layout(a,390,844);a.positionAmbient(4);
   android.content.res.Configuration cfg=new android.content.res.Configuration(a.getResources().getConfiguration());cfg.screenWidthDp=320;cfg.screenHeightDp=480;cfg.smallestScreenWidthDp=320;c.configurationChange(cfg);layout(a,320,480);a.positionAmbient(4);layout(a,320,480);a.positionAmbient(4);Assert.assertTrue(a.idle);Assert.assertEquals(320,a.ambientConfigWidth);Assert.assertEquals(480,a.ambientConfigHeight);validate(a,320,480,4);
  }finally{c.pause().stop().destroy();}
 }
}
