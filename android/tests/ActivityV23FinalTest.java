package app.lanpocket.remote;
import android.view.*;import android.widget.*;import android.content.*;import android.graphics.*;import android.os.*;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class ActivityV23FinalTest {
 MainActivity a; ActivityController<MainActivity> c;
 @Before public void start(){c=Robolectric.buildActivity(MainActivity.class);a=c.get();a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").apply();c.create().start().resume().visible();}
 @After public void stop(){if(c!=null)c.pause().stop().destroy();}
 View find(View v,String description){if(description.equals(v.getContentDescription()))return v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View f=find(g.getChildAt(i),description);if(f!=null)return f;}}return null;}
 View byText(View v,String text){if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View f=byText(g.getChildAt(i),text);if(f!=null)return f;}}return null;}
 void tab(String label){View t=find(a.getWindow().getDecorView(),label);assertNotNull("tab "+label,t);assertTrue(t.performClick());}
 void layout(){View v=a.getWindow().getDecorView();v.measure(View.MeasureSpec.makeMeasureSpec(390,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(844,View.MeasureSpec.EXACTLY));v.layout(0,0,390,844);}
 @Test public void vectorResources(){int res=a.getResources().getIdentifier("duo_mic","drawable",a.getPackageName());assertTrue("mic compiled resource",res!=0);assertNotNull(a.getDrawable(res));android.graphics.Path p=android.util.PathParser.createPathFromPathData("M5.5 10.5v2a6.5 6.5 0 0 0 13 0v-2M12 19v3");assertNotNull(p);}
 @Test public void openAndReturn(){assertEquals(0,a.page);layout();tab("工作台");assertEquals(2,a.page);assertEquals(a.tiles.size(),a.tileViews.size());layout();tab("光照");assertEquals(0,a.page);tab("工作台");assertEquals(2,a.page);layout();}
 @Test public void emptyAndLargeAndEdit(){a.tiles.clear();tab("工作台");assertEquals(2,a.page);assertEquals(0,a.tileViews.size());assertNotNull(byText(a.body,"添加工作台组件"));tab("光照");for(int i=0;i<60;i++)a.tiles.add(new Workbench.Tile("action","软件"+i,java.util.Collections.singletonList("launch_"+i)));tab("工作台");assertEquals(60,a.tileViews.size());layout();View edit=byText(a.body,"编辑");assertNotNull(edit);edit.performClick();assertTrue(a.editing);assertEquals(60,a.tileViews.size());layout();}
 @Test public void existingTilesAndManualPill(){a.tiles=Workbench.load(Workbench.save(Workbench.defaults()));a.tiles.add(new Workbench.Tile("action","开发环境",java.util.Arrays.asList("app1","app2")));String original=Workbench.save(a.tiles);assertNotNull(a.resumeAuto);tab("工作台");assertEquals(original,Workbench.save(a.tiles));assertEquals(a.tiles.size(),a.tileViews.size());for(java.util.Map.Entry<Button,Workbench.Tile> e:a.tileViews.entrySet())if(e.getValue().type.equals("key")&&e.getValue().ids.get(0).matches("up|down"))assertTrue(e.getKey().performClick());assertEquals(original,Workbench.save(a.tiles));}
 @Test public void warmthReflectsPCAndLegacy()throws Exception{
 a.update(new org.json.JSONObject());a.refresh();assertNotNull(a.warmSlider);assertFalse(a.warmSlider.isEnabled());
 Warmth.Profile p=new Warmth.Profile(true,"schedule",30,0,70,"06:30","18:30",40);
 org.json.JSONObject w=p.json().put("supported",true).put("remoteEnabled",true).put("effective",44);
 a.update(new org.json.JSONObject().put("warmth",w));a.refresh();assertTrue(a.warmSlider.isEnabled());assertEquals(44,a.warmSlider.getProgress());assertEquals("暖光 44%",a.warmRead.getText().toString());
 w.put("remoteEnabled",false);a.update(new org.json.JSONObject().put("warmth",w));a.refresh();assertFalse(a.warmSlider.isEnabled());
 }
 @Test public void emotionAndIdleTogglesPersist(){
 assertTrue(a.lampEmotion);assertTrue(a.lampIdle);a.openSettings(MainActivity.DISPLAY);assertEquals(1,a.page);
 View emotion=byText(a.body,"情绪灯效"),nap=byText(a.body,"闲置打瞌睡");
 assertTrue(emotion instanceof Switch);assertTrue(nap instanceof Switch);emotion.performClick();nap.performClick();
 assertFalse(a.lampEmotion);assertFalse(a.lampIdle);assertFalse(a.getPreferences(0).getBoolean("lamp_emotion",true));assertFalse(a.getPreferences(0).getBoolean("lamp_idle",true));
 tab("光照");assertEquals(0,a.page);assertNotNull(a.lamp);
 }
 @Test public void foregroundAndAodLifecycle()throws Exception{
 assertTrue(a.lampForeground);assertNotNull(a.lamp);LampViewer old=a.lamp;
 a.onPause();assertFalse(a.lampForeground);java.lang.reflect.Field paused=LampViewer.class.getDeclaredField("paused");paused.setAccessible(true);assertTrue(paused.getBoolean(old));a.refresh();assertTrue(paused.getBoolean(old));
 a.onResume();assertTrue(a.lampForeground);tab("工作台");assertNull(a.lamp);java.lang.reflect.Field closed=LampViewer.class.getDeclaredField("closed");closed.setAccessible(true);assertTrue(closed.getBoolean(old));
 }
 @Test public void immediatePhoneLightWhileOffline(){
 try{LuxService.running=true;LuxService.activeChannels=1;LuxService.lastLux=123f;a.online=false;a.refresh();assertEquals("123 lx",a.luxView.getText().toString());assertEquals("手机实时照度",a.lightSourceView.getText().toString());
 LuxService.lastLux=233f;a.refresh();assertEquals("233 lx",a.luxView.getText().toString());
 a.idle=true;a.renderAmbient();assertTrue(a.ambientLux.getText().toString().contains("233"));assertEquals(a.dp(AodPolicy.lampSize(a.getResources().getConfiguration().screenWidthDp,a.getResources().getConfiguration().screenHeightDp)),a.ambientLamp.getLayoutParams().width);assertTrue(a.ambientLamp.getAlpha()>.6f);}
 finally{LuxService.running=false;LuxService.activeChannels=0;LuxService.lastLux=Float.NaN;}
 }
 @Test public void chooseButtonSizeThroughSettingsAndBothPages(){
 assertEquals(1,a.workbenchSize);String order=Workbench.save(a.tiles);
 a.openSettings(MainActivity.DISPLAY);View button=byText(a.body,"工作台按钮大小 · 中");assertNotNull(button);button.performClick();
 android.app.AlertDialog dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();assertNotNull(dialog);ListView list=dialog.getListView();list.performItemClick(list.getChildAt(0),0,0);assertEquals(0,a.workbenchSize);assertEquals(0,a.getPreferences(0).getInt("workbench_size",1));
 tab("工作台");assertEquals(order,Workbench.save(a.tiles));Button tile=a.tileViews.keySet().iterator().next();int small=tile.getLayoutParams().height;a.idle=true;a.renderAmbient();assertEquals(a.dp(52),a.ambientTiles.keySet().iterator().next().getLayoutParams().height);
 a.showPanel();a.openSettings(MainActivity.DISPLAY);View size=byText(a.body,"工作台按钮大小 · 小");assertNotNull(size);size.performClick();dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();list=dialog.getListView();list.performItemClick(list.getChildAt(2),2,2);assertEquals(2,a.workbenchSize);tab("工作台");assertTrue(a.tileViews.keySet().iterator().next().getLayoutParams().height>small);assertEquals(order,Workbench.save(a.tiles));a.idle=true;a.renderAmbient();assertEquals(a.dp(80),a.ambientTiles.keySet().iterator().next().getLayoutParams().height);
 }
 @Test public void blackPageAllTiles(){tab("工作台");a.idle=true;a.renderAmbient();assertEquals(a.tiles.size(),a.ambientTiles.size());assertNotNull(a.ambientLamp);layout();}
}
