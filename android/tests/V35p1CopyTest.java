package app.lanpocket.remote;
import android.app.*;import android.os.*;import android.view.*;import android.widget.*;import java.util.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.*;import org.robolectric.shadows.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,qualifiers="w320dp-h480dp-notnight-mdpi",application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V35p1CopyTest{
 View find(View v,String text){if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View x=find(g.getChildAt(i),text);if(x!=null)return x;}}return null;}
 List<Spinner> spinners(View root){List<Spinner> out=new ArrayList<>();if(root instanceof Spinner)out.add((Spinner)root);if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int i=0;i<g.getChildCount();i++)out.addAll(spinners(g.getChildAt(i)));}return out;}
 void labels(Spinner sp,String... expected){Assert.assertEquals(expected.length,sp.getAdapter().getCount());for(int i=0;i<expected.length;i++)Assert.assertEquals(expected[i],sp.getAdapter().getItem(i).toString());}
 @Test public void professionalVisibleChoicesAtCompactWidth()throws Exception{
  ActivityController<V35NativeHoldTest.Fake> c=Robolectric.buildActivity(V35NativeHoldTest.Fake.class);V35NativeHoldTest.Fake a=c.get();a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").apply();c.create().start().resume().visible().windowFocusChanged(true);try{
   a.update(a.state());a.refresh();a.holdButton.performClick();AlertDialog lock=(AlertDialog)ShadowDialog.getLatestDialog();List<Spinner> s=spinners(lock.getWindow().getDecorView());labels(s.get(0),"测光锁定","当前亮度锁定");labels(s.get(1),"定时锁定","锁定至日出","锁定至日落","持续锁定");lock.dismiss();
   a.openSettings(MainActivity.CONNECTION);Assert.assertNotNull(find(a.body,"设备配对"));Assert.assertNotNull(find(a.body,"NFC 启动标签"));Assert.assertNotNull(find(a.body,"连接状态提示"));
   a.openSettings(MainActivity.DISPLAY);Assert.assertNotNull(find(a.body,"背景 · 动态丝绸"));Assert.assertNotNull(find(a.body,"减少动态效果时仍播放丝绸"));a.chooseBackground();AlertDialog bg=(AlertDialog)ShadowDialog.getLatestDialog();Assert.assertEquals("动态丝绸",bg.getListView().getAdapter().getItem(0).toString());Assert.assertEquals("静态丝绸",bg.getListView().getAdapter().getItem(1).toString());Assert.assertEquals("本机壁纸",bg.getListView().getAdapter().getItem(2).toString());bg.dismiss();
   for(String label:SoundProfile.LABELS)Assert.assertFalse(label.contains("·"));
  }finally{c.pause().stop().destroy();}
 }
}
