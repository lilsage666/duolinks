package app.lanpocket.remote;
import android.app.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V091Native {
 public static class Fake extends MainActivity {@Override void poll(){} @Override void fetchWorkbench(boolean b){} @Override void fetchStats(boolean b){} @Override void fetchActions(){}}
 @Test public void serviceNotifications()throws Exception{LuxService s=Robolectric.buildService(LuxService.class).get();java.lang.reflect.Method m=LuxService.class.getDeclaredMethod("notification");m.setAccessible(true);for(boolean en:new boolean[]{false,true}){UiLanguage.set(s,en?"en":"zh");Notification n=(Notification)m.invoke(s);Assert.assertEquals(en?"Ambient light sensing":"环境光检测",n.extras.getCharSequence(Notification.EXTRA_TITLE));Assert.assertNull(n.extras.getCharSequence(Notification.EXTRA_TEXT));Assert.assertNotNull(n.contentIntent);Assert.assertEquals(1,n.actions.length);}}
 Button button(View v,String name){if(v instanceof Button&&name.contentEquals(((Button)v).getText()))return (Button)v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){Button b=button(g.getChildAt(i),name);if(b!=null)return b;}}return null;}
 @Test public void settingsPairingDialogAndRoles()throws Exception{ActivityController<Fake> ctrl=Robolectric.buildActivity(Fake.class);Fake a=ctrl.get();UiLanguage.set(a,"zh");ctrl.create().start().resume().visible();String id=PeerNetwork.id(a);Assert.assertEquals(id,PeerNetwork.id(a));UUIDcheck(id);a.openSettings(MainActivity.CONNECTION);a.page=1;a.showPanel();Button b=button(a.getWindow().getDecorView(),"粘贴电脑配对信息");Assert.assertNotNull(b);b.performClick();AlertDialog dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();Assert.assertNotNull(dialog);Assert.assertNotNull(dialog.getButton(AlertDialog.BUTTON_POSITIVE));dialog.dismiss();a.page=0;a.showPanel();a.update(new JSONObject().put("deviceV91",new JSONObject().put("primary",false)));a.refresh();Assert.assertTrue(a.secondary91);Assert.assertEquals("环境光 · 副手机",a.lightSourceView.getText());Assert.assertEquals("电脑使用主手机照度",a.luxState.getText());a.update(new JSONObject().put("deviceV91",new JSONObject().put("primary",true)));Assert.assertFalse(a.secondary91);a.update(new JSONObject());Assert.assertFalse(a.secondary91);ctrl.pause().stop().destroy();}
 @Test public void shapeAndFoleyResources(){android.content.Context context=RuntimeEnvironment.getApplication();java.util.Set<String> shapes=new java.util.HashSet<>();for(int x=1;x<=2;x++)for(int y=1;y<=2;y++)shapes.add(MainActivity.shapeCue(new Workbench.Tile("voice","x",java.util.Collections.emptyList(),x,y)));Assert.assertEquals(4,shapes.size());for(String id:UiEffects.FOLEY){Assert.assertTrue(UiEffects.known(id));Assert.assertNotNull(UiEffects.pattern(id));Assert.assertNotEquals(0,context.getResources().getIdentifier(id,"raw",context.getPackageName()));}Assert.assertFalse(UiEffects.known("remote_operation"));} 
 static void UUIDcheck(String s){Assert.assertEquals(4,java.util.UUID.fromString(s).version());}
}
