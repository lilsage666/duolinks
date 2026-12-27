package app.lanpocket.remote;
import android.os.*;import android.view.*;import android.widget.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V0910ModeNative {
 @Test @Config(qualifiers="w320dp-h600dp-notnight-mdpi") public void nativePopupOpenDoesNotSendAndRevokedCannotAct()throws Exception{
  ActivityController<V46NativeWarmth.Fake> c=Robolectric.buildActivity(V46NativeWarmth.Fake.class);V46NativeWarmth.Fake a=c.get();
  try{Pair.prefs(a).edit().clear().apply();SyncIntent.stop(a);a.getPreferences(0).edit().putBoolean("launch_entrance",false).putString("sound_profile","off").apply();c.create().start().resume().visible().windowFocusChanged(true);
   a.update(a.status());a.refresh();
   View v=a.getWindow().getDecorView();v.measure(View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(600,View.MeasureSpec.EXACTLY));v.layout(0,0,320,600);
   Assert.assertNotNull(a.homeWarmSelector);Assert.assertTrue(a.homeWarmSelector.isEnabled());Assert.assertTrue(a.homeWarmSelector.getMinHeight()>=a.dp(48));
   a.homeWarmSelector.performClick();Assert.assertNotNull(a.modePopup);Assert.assertTrue(a.homeWarmModes[0].isSelected());Assert.assertTrue(a.writes.isEmpty());
   a.authorized=false;a.update(a.status());a.refresh();a.homeWarmModes[1].performClick();Assert.assertTrue(a.writes.isEmpty());
   a.authorized=true;a.old=true;a.update(a.status());a.refresh();a.homeWarmSelector.performClick();Assert.assertEquals(View.GONE,a.homeWarmModes[2].getVisibility());a.dismissModeMenu();
  }finally{c.pause().stop().destroy();}
 }
}
