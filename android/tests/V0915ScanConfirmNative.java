package app.lanpocket.remote;
import android.app.*;import android.content.*;import android.os.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;import java.nio.file.*;import org.json.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V0915ScanConfirmNative{
 public static class Fake extends MainActivity {@Override void poll(){} @Override void fetchWorkbench(boolean b){} @Override void fetchActions(){}}
 @Test public void decodedInvitationRequiresExplicitConfirmation()throws Exception{
  ActivityController<Fake> c=Robolectric.buildActivity(Fake.class);Fake a=c.get();a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).commit();Pair.prefs(a).edit().clear().commit();UiLanguage.set(a,"zh");c.create().start().resume().visible();a.scanInvite91();Intent launched=Shadows.shadowOf(a).getNextStartedActivity();Assert.assertNotNull(launched);Assert.assertEquals(PairScanActivity.class.getName(),launched.getComponent().getClassName());
  JSONObject fixture=new JSONObject(new String(Files.readAllBytes(Paths.get(System.getProperty("duo.fixture.dir"),"pair-v91.json")),java.nio.charset.StandardCharsets.UTF_8));a.handleScannedInvitation91(Activity.RESULT_OK,new Intent().putExtra(PairScanActivity.EXTRA_INVITE,fixture.getString("text")));
  AlertDialog d=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();Assert.assertNotNull(d);Assert.assertNotNull(d.getButton(AlertDialog.BUTTON_POSITIVE));Assert.assertFalse(a.pairBusy);Assert.assertFalse(Pair.prefs(a).contains("enc"));d.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();Assert.assertFalse(Pair.prefs(a).contains("enc"));
  c.pause().stop().destroy();
 }
}
