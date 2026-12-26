package app.lanpocket.remote;
import android.app.*;import android.os.*;import android.view.*;import android.webkit.*;import java.time.Duration;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;import org.robolectric.util.ReflectionHelpers;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,qualifiers="w390dp-h844dp-notnight-mdpi",application=Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V48NativeActivity{
 public static class Fake extends MainActivity{@Override void poll(){} @Override void fetchActions(){} @Override void fetchWorkbench(boolean b){}}
 ActivityController<Fake> c;Fake a;
 void start(){c=Robolectric.buildActivity(Fake.class);a=c.get();Pair.prefs(a).edit().clear().apply();SyncIntent.stop(a);a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").apply();c.create().start().resume().visible().windowFocusChanged(true);layout();}
 void layout(){Shadows.shadowOf(Looper.getMainLooper()).idle();View root=a.getWindow().getDecorView();root.measure(View.MeasureSpec.makeMeasureSpec(390,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(844,View.MeasureSpec.EXACTLY));root.layout(0,0,390,844);}
 long sent(LampViewer v){return ((Number)ReflectionHelpers.getField(v,"lastHostSent")).longValue();}
 void advance(long ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
 void touch(){long t=SystemClock.elapsedRealtime();MotionEvent e=MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,50,70,0),cancel=MotionEvent.obtain(t,t+1,MotionEvent.ACTION_CANCEL,50,70,0);a.dispatchTouchEvent(e);a.dispatchTouchEvent(cancel);e.recycle();cancel.recycle();}
 @After public void close(){if(c!=null)c.pause().stop().destroy();}
 @Test public void hostEventsAcrossPagesWithoutSyntheticReset(){start();LampViewer l=a.lamp;Assert.assertNotNull(l);ReflectionHelpers.setField(l,"ready",true);l.setPaused(false);Assert.assertEquals(-1,sent(l));a.refresh();advance(500);Assert.assertEquals(-1,sent(l));touch();long first=sent(l);Assert.assertTrue(first>=0);a.refresh();advance(500);Assert.assertEquals(first,sent(l));
 a.switchPage(2);layout();Assert.assertSame(l,a.parkedLamp);touch();long actual=a.lastGenuineLampInput;Assert.assertTrue(actual>first);Assert.assertEquals(first,sent(l));advance(2000);a.switchPage(0);layout();Assert.assertSame(l,a.lamp);Assert.assertEquals(actual,sent(l));WebView w=ReflectionHelpers.getField(l,"web");Assert.assertTrue(Shadows.shadowOf(w).getLastEvaluatedJavascript().contains("noteHostActivity(")||sent(l)==actual);
 advance(500);a.showAmbient();layout();Assert.assertSame(l,a.ambientViewer);Assert.assertEquals(actual,sent(l));touch();Assert.assertTrue(sent(l)>actual);long before=sent(l);advance(500);a.switchAmbient(0);layout();Assert.assertSame(l,a.ambientViewer);Assert.assertEquals(before,sent(l));a.refreshAmbient();Assert.assertEquals(before,sent(l));
 }
}
