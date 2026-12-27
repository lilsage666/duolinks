package app.lanpocket.remote;
import android.app.*;import android.view.*;import android.widget.*;import android.webkit.*;import android.os.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.util.ReflectionHelpers;import org.robolectric.android.controller.ActivityController;import java.time.Duration;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=Application.class,qualifiers="w210dp-h145dp-mdpi") @LooperMode(LooperMode.Mode.PAUSED)
public class V0924LampSmallNative{
 void layout(Activity a,int w,int h){View root=a.getWindow().getDecorView();root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);}
 boolean flag(LampViewer l,String k){return ReflectionHelpers.getField(l,k);}
 @Test public void zeroToVisibleViewportResizesAndDisposesObserver(){
 ActivityController<Activity> c=Robolectric.buildActivity(Activity.class);Activity a=c.get();c.create().start().resume().visible();LampViewer lamp=new LampViewer(a);FrameLayout frame=new FrameLayout(a);frame.addView(lamp,new FrameLayout.LayoutParams(-1,-1));a.setContentView(frame);
 try{WebView web=ReflectionHelpers.getField(lamp,"web");Assert.assertNotNull(web);ReflectionHelpers.setField(lamp,"ready",true);
 lamp.setVisibility(View.INVISIBLE);layout(a,0,0);lamp.viewport(true);Assert.assertTrue("not visible remains paused",flag(lamp,"paused"));
 lamp.setVisibility(View.VISIBLE);layout(a,210,145);lamp.measure(View.MeasureSpec.makeMeasureSpec(210,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(145,View.MeasureSpec.EXACTLY));lamp.layout(0,0,210,145);lamp.viewport(true);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));Assert.assertTrue("visible wrapper recognized",flag(lamp,"lastViewportSeen"));Assert.assertFalse("visible wrapper unpaused",flag(lamp,"paused"));Assert.assertTrue("scheduled actual resize bridge",Shadows.shadowOf(web).getLastEvaluatedJavascript().contains("resize()"));
 layout(a,180,110);lamp.measure(View.MeasureSpec.makeMeasureSpec(180,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(110,View.MeasureSpec.EXACTLY));lamp.layout(0,0,180,110);lamp.viewport(true);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));Assert.assertEquals(180,(int)ReflectionHelpers.getField(lamp,"lastViewportW"));
 lamp.viewport(false);Assert.assertTrue(flag(lamp,"paused"));lamp.dispose();Assert.assertNull(ReflectionHelpers.getField(lamp,"viewportObserver"));Assert.assertFalse(flag(lamp,"viewportQueued"));
 }finally{lamp.dispose();c.pause().stop().destroy();}
 }
}
