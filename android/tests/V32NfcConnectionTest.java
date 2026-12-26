package app.lanpocket.remote;
import android.app.*;import android.content.*;import android.content.pm.PackageManager;import android.net.Uri;import android.nfc.*;import android.os.*;import android.view.*;import android.widget.*;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;import org.json.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V32NfcConnectionTest{
 @Test public void exactNdefNoPrivateDataAndNonemptyRefused()throws Exception{
   NdefMessage m=NfcLaunchTag.message();Assert.assertEquals(2,m.getRecords().length);Assert.assertEquals(NdefRecord.TNF_EXTERNAL_TYPE,m.getRecords()[0].getTnf());Assert.assertEquals(0,m.getRecords()[0].getPayload().length);
   Assert.assertEquals(NfcLaunchTag.PACKAGE,new String(m.getRecords()[1].getPayload(),java.nio.charset.StandardCharsets.UTF_8));Assert.assertTrue(NfcLaunchTag.ours(new NdefMessage(m.toByteArray())));
   NdefMessage foreign=new NdefMessage(NdefRecord.createUri("https://example.com"));Assert.assertTrue(NfcLaunchTag.refusal(foreign,true,1000).contains("未覆盖"));Assert.assertTrue(NfcLaunchTag.refusal(null,false,1000).contains("只读"));Assert.assertTrue(NfcLaunchTag.refusal(null,true,3).contains("容量不足"));Assert.assertEquals("",NfcLaunchTag.refusal(null,true,1000));Assert.assertTrue(NfcLaunchTag.refusal(m,true,1000).contains("已是"));
   Intent valid=new Intent(NfcAdapter.ACTION_NDEF_DISCOVERED,Uri.parse(NfcLaunchTag.URI)).putExtra(NfcAdapter.EXTRA_NDEF_MESSAGES,new Parcelable[]{m}).putExtra("key","enter").putExtra("token","malicious-test");
   Assert.assertTrue(NfcLaunchTag.validLaunch(valid));Assert.assertFalse(NfcLaunchTag.validLaunch(new Intent(valid).setData(Uri.parse("vnd.android.nfc://ext/other:launch"))));Assert.assertFalse(NfcLaunchTag.validLaunch(new Intent(valid).putExtra(NfcAdapter.EXTRA_NDEF_MESSAGES,new Parcelable[]{foreign})));
   ActivityController<NfcEntryActivity> c=Robolectric.buildActivity(NfcEntryActivity.class,valid);c.create();Intent next=Shadows.shadowOf(c.get()).getNextStartedActivity();Assert.assertNotNull(next);Assert.assertEquals(MainActivity.class.getName(),next.getComponent().getClassName());Assert.assertNull(next.getExtras());Assert.assertNull(next.getData());c.destroy();
 }
 @Test public void connectionOnlyOnceAfterSustainedLossAndDeviceChange(){
  ConnectionEdge x=new ConnectionEdge();Assert.assertTrue(x.authenticated(0,100));Assert.assertFalse(x.authenticated(0,300));x.failed(0,500);Assert.assertFalse(x.authenticated(0,1000));x.failed(0,2000);x.failed(0,2500);Assert.assertTrue(x.authenticated(0,6000));Assert.assertFalse(x.authenticated(0,7000));Assert.assertTrue(x.authenticated(1,7500));
 }
 public static class Fake extends MainActivity {int pings;@Override void connectionConnected(){pings++;}}
 View find(View v,String text){if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View t=find(g.getChildAt(i),text);if(t!=null)return t;}}return null;}
 @Test public void actualSettingsEntryNoHardwareAndConnectionToggle()throws Exception{
  ActivityController<Fake> c=Robolectric.buildActivity(Fake.class);Fake a=c.get();a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").apply();c.create().start().resume().visible();
  try{JSONObject status=new JSONObject();a.update(status);a.update(status);Assert.assertEquals(1,a.pings);a.openSettings(MainActivity.CONNECTION);View t=find(a.body,"连接成功提示");Assert.assertTrue(t instanceof Switch);t.performClick();Assert.assertFalse(a.connectionNotice);Assert.assertFalse(a.getPreferences(0).getBoolean("connection_notice",true));a.epoch++;a.update(status);Assert.assertEquals(1,a.pings);
   Shadows.shadowOf(a.getPackageManager()).setSystemFeature(PackageManager.FEATURE_NFC,false);View nfc=find(a.body,"NFC 碰一碰启动标签");Assert.assertNotNull(nfc);nfc.performClick();Assert.assertTrue(a.status.contains("没有 NFC"));Assert.assertNull(a.nfcWriter);
  }finally{c.pause().stop().destroy();}
 }
}
