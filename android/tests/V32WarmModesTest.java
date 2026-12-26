package app.lanpocket.remote;
import android.app.*;import android.view.*;import android.widget.*;import android.os.*;import android.graphics.*;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;import org.robolectric.shadows.ShadowAlertDialog;
import java.util.*;import org.json.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,qualifiers="w390dp-h844dp-mdpi",application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V32WarmModesTest{
 public static class Fake extends MainActivity{
  Warmth.Profile sent; @Override void requestWarmth(Warmth.Profile p){sent=p;}
 }
 ActivityController<Fake> c;Fake a;
 @Before public void start()throws Exception{c=Robolectric.buildActivity(Fake.class);a=c.get();a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").apply();c.create().start().resume().visible();mock(true);}
 void mock(boolean allowed)throws Exception{Warmth.Profile p=new Warmth.Profile(true,"schedule",30,10,75,"06:30","18:30",40);JSONObject w=p.json().put("supported",true).put("remoteEnabled",allowed).put("effective",44);JSONObject l=new JSONObject().put("lux",326).put("recommended",58).put("actual",64).put("sensorCount",1).put("manualEnabled",true).put("manualSupported",true).put("manualOverride",false).put("autoEnabled",true);
 a.update(new JSONObject().put("warmth",w).put("light",l));a.refresh();}
 @After public void stop(){if(c!=null)c.pause().stop().destroy();}
 void gather(View v,List<EditText> e){if(v instanceof EditText)e.add((EditText)v);if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)gather(g.getChildAt(i),e);}}
 @Test public void scheduleEntryShowsSettingsAndSubmitsExistingProtocol()throws Exception{
  Assert.assertTrue(a.warmSettings.isSelected());Assert.assertFalse(a.warmManualMode.isSelected());Assert.assertEquals("白天 10% · 夜晚 75% · 40 分钟渐变",a.warmSummary.getText().toString());Assert.assertTrue(a.warmSummary.getContentDescription().toString().contains("06:30"));
  Assert.assertTrue(a.warmSettings.performClick());Shadows.shadowOf(Looper.getMainLooper()).idle();AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();Assert.assertNotNull(dialog);List<EditText> e=new ArrayList<>();gather(dialog.getWindow().getDecorView(),e);Assert.assertEquals(6,e.size());
  e.get(1).setText("24");e.get(2).setText("82");e.get(3).setText("07:15");e.get(4).setText("19:45");e.get(5).setText("55");dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();Shadows.shadowOf(Looper.getMainLooper()).idle();
  Assert.assertNotNull(a.sent);Assert.assertEquals("schedule",a.sent.mode);Assert.assertEquals(24,a.sent.day);Assert.assertEquals(82,a.sent.night);Assert.assertEquals("07:15",a.sent.sunrise);Assert.assertEquals("19:45",a.sent.sunset);Assert.assertEquals(55,a.sent.transition);Assert.assertEquals(82,a.sent.json().getInt("nightStrength"));
 }
 @Test public void manualPreservesScheduleAndAuthorization()throws Exception{
  a.warmManualMode.performClick();Assert.assertNotNull(a.sent);Assert.assertEquals("manual",a.sent.mode);Assert.assertEquals(44,a.sent.strength);Assert.assertEquals(10,a.sent.day);Assert.assertEquals(75,a.sent.night);Assert.assertEquals(40,a.sent.transition);
  Assert.assertTrue(a.warmSettings.isSelected()); // no optimistic mode change without authoritative status.
  a.sent=null;mock(false);Assert.assertFalse(a.warmSettings.isEnabled());Assert.assertFalse(a.warmManualMode.isEnabled());a.warmManualMode.performClick();Assert.assertNull(a.sent);
 }
 @Test public void closedMoonVectorIsDrawable(){int resource=a.getResources().getIdentifier("duo_moon","drawable",a.getPackageName());Assert.assertTrue(resource!=0);Assert.assertNotNull(a.getDrawable(resource));}
}
