package app.lanpocket.remote;

import android.Manifest;
import android.app.Activity;
import android.app.Application;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import org.robolectric.android.controller.ActivityController;
import static org.robolectric.Shadows.shadowOf;

@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk=35,application=Application.class)
@LooperMode(LooperMode.Mode.PAUSED)
public class V0915ScanNative {
 Object get(Object a,String n)throws Exception{
  java.lang.reflect.Field f=PairScanActivity.class.getDeclaredField(n);f.setAccessible(true);return f.get(a);
 }
 Button button(View v,String text){if(v instanceof Button&&text.contentEquals(((Button)v).getText()))return (Button)v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){Button b=button(g.getChildAt(i),text);if(b!=null)return b;}}return null;}
 @Test public void deniedPermissionRotationPasteAndStop()throws Exception{
  Application app=RuntimeEnvironment.getApplication();shadowOf(app).denyPermissions(Manifest.permission.CAMERA);
  shadowOf(app.getPackageManager()).setSystemFeature(PackageManager.FEATURE_CAMERA_ANY,true);
  UiLex.english=true;
  ActivityController<PairScanActivity> ctrl=Robolectric.buildActivity(PairScanActivity.class).create().start().resume().visible();
  PairScanActivity a=ctrl.get();
  a.onRequestPermissionsResult(195,new String[]{Manifest.permission.CAMERA},new int[]{PackageManager.PERMISSION_DENIED});
  Assert.assertNull(get(a,"camera"));
  Configuration cfg=new Configuration(a.getResources().getConfiguration());cfg.orientation=Configuration.ORIENTATION_LANDSCAPE;a.onConfigurationChanged(cfg);
  Assert.assertNull(get(a,"camera"));
  Button paste=button(a.getWindow().getDecorView(),"Paste invitation");Assert.assertNotNull(paste);paste.performClick();
  Assert.assertTrue(a.isFinishing());
  Assert.assertEquals(Activity.RESULT_CANCELED,shadowOf(a).getResultCode());
  Assert.assertTrue(shadowOf(a).getResultIntent().getBooleanExtra(PairScanActivity.EXTRA_PASTE,false));
  ctrl.pause().stop().destroy();Assert.assertEquals(false,get(a,"resumed"));Assert.assertNull(get(a,"camera"));Assert.assertNull(get(a,"workerThread"));
 }
 @Test public void missingHardwareCancelNoCamera()throws Exception{
  Application app=RuntimeEnvironment.getApplication();shadowOf(app.getPackageManager()).setSystemFeature(PackageManager.FEATURE_CAMERA_ANY,false);
  UiLex.english=true;
  ActivityController<PairScanActivity> ctrl=Robolectric.buildActivity(PairScanActivity.class).create().start().resume().visible();
  PairScanActivity a=ctrl.get();
  Assert.assertNull(get(a,"camera"));
  Button cancel=button(a.getWindow().getDecorView(),"Cancel");Assert.assertNotNull(cancel);cancel.performClick();
  Assert.assertEquals(Activity.RESULT_CANCELED,shadowOf(a).getResultCode());Assert.assertTrue(a.isFinishing());
  ctrl.pause().stop().destroy();Assert.assertNull(get(a,"workerThread"));
 }
}
