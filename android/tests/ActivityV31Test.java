package app.lanpocket.remote;
import android.view.*;import android.widget.*;import android.content.*;import android.graphics.*;import android.os.*;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class ActivityV31Test {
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
 try{LuxService.running=true;LuxService.activeChannels=1;LuxService.lastLux=123f;a.online=false;a.refresh();assertEquals("123 lx",a.luxView.getText().toString());assertTrue(a.lightSourceView.getContentDescription().toString().contains("手机实时照度"));
 LuxService.lastLux=233f;a.refresh();assertEquals("233 lx",a.luxView.getText().toString());
 a.idle=true;a.renderAmbient();assertTrue(a.ambientLux.getText().toString().contains("233"));assertEquals(a.dp(AodPolicy.lampSize(a.getResources().getConfiguration().screenWidthDp,a.getResources().getConfiguration().screenHeightDp)),a.ambientLamp.getLayoutParams().width);assertTrue(a.ambientLamp.getAlpha()>.6f);}
 finally{LuxService.running=false;LuxService.activeChannels=0;LuxService.lastLux=Float.NaN;LuxService.calibrating=false;}
 }
 @Test public void chooseButtonSizeThroughSettingsAndBothPages(){
 assertEquals(1,a.workbenchSize);String order=Workbench.save(a.tiles);
 a.openSettings(MainActivity.DISPLAY);View button=byText(a.body,"工作台基础格大小 · 中");assertNotNull(button);button.performClick();
 android.app.AlertDialog dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();assertNotNull(dialog);ListView list=dialog.getListView();list.performItemClick(list.getChildAt(0),0,0);assertEquals(0,a.workbenchSize);assertEquals(0,a.getPreferences(0).getInt("workbench_size",1));
 tab("工作台");assertEquals(order,Workbench.save(a.tiles));Button tile=a.tileViews.keySet().iterator().next();int small=tile.getLayoutParams().height;a.idle=true;a.renderAmbient();assertEquals(a.dp(52),a.ambientTiles.keySet().iterator().next().getLayoutParams().height);
 a.showPanel();a.openSettings(MainActivity.DISPLAY);View size=byText(a.body,"工作台基础格大小 · 小");assertNotNull(size);size.performClick();dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();list=dialog.getListView();list.performItemClick(list.getChildAt(2),2,2);assertEquals(2,a.workbenchSize);tab("工作台");assertTrue(a.tileViews.keySet().iterator().next().getLayoutParams().height>small);assertEquals(order,Workbench.save(a.tiles));a.idle=true;a.renderAmbient();assertEquals(a.dp(80),a.ambientTiles.keySet().iterator().next().getLayoutParams().height);
 }
 void chooseSpan(Button tile,int choice){assertTrue(tile.performClick());android.app.AlertDialog dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();assertNotNull(dialog);ListView list=dialog.getListView();list.performItemClick(list.getChildAt(choice),choice,choice);}
 Button indexTile(int i){return new java.util.ArrayList<Button>(a.tileViews.keySet()).get(i);}
 @Test public void mixedSpanActualEditorAndBlack(){
 tab("工作台");assertNotNull(byText(a.body,"编辑"));byText(a.body,"编辑").performClick();assertTrue(a.editing);
 chooseSpan(indexTile(0),3);chooseSpan(indexTile(1),1);chooseSpan(indexTile(2),2);
 assertEquals("2×2",a.tiles.get(0).spanLabel());assertEquals("1×2",a.tiles.get(1).spanLabel());assertEquals("2×1",a.tiles.get(2).spanLabel());String saved=Workbench.save(a.tiles);
 assertEquals(a.dp(2*a.whiteUnit+a.whiteGap),indexTile(0).getLayoutParams().width);assertEquals(a.dp(2*a.whiteUnit+a.whiteGap),indexTile(1).getLayoutParams().height);
 assertTrue(a.whitePacking.slots.get(0).height==2);byText(a.body,"完成").performClick();assertFalse(a.editing);assertEquals(saved,Workbench.save(a.tiles));a.idle=true;a.renderAmbient();assertEquals(a.tiles.size(),a.ambientTiles.size());
 int boardW=AodPolicy.boardWidth(a.getResources().getConfiguration().screenWidthDp),cols=Math.max(2,AodPolicy.boardCols(boardW,a.workbenchSize)),unit=AodPolicy.tileSize(boardW,cols,a.workbenchSize);
 Button big=new java.util.ArrayList<Button>(a.ambientTiles.keySet()).get(0);assertEquals(a.dp(2*unit+8),big.getLayoutParams().width);assertEquals(a.dp(2*AodPolicy.tileHeight(a.workbenchSize)+8),big.getLayoutParams().height);
 assertEquals(saved,Workbench.save(Workbench.load(a.getPreferences(0).getString("workbench_tiles","[]"))));
 }
 @Test public void dragMixedPreviewAndDropThroughSlotListener(){
 tab("工作台");a.tiles.set(0,a.tiles.get(0).withSpan(2,2));a.tiles.set(1,a.tiles.get(1).withSpan(1,2));a.showPanel();layout();String old=Workbench.save(a.tiles);
 // Dispatch native DragEvents with the same production localState plan. Robolectric does not simulate platform drag shadow.
 a.editing=true;a.dragActive=true;a.dragPlan=new TileDragPlan(a.tiles.size(),0);TileDragPlan plan=a.dragPlan;
 FrameLayout target=(FrameLayout)indexTile(4).getParent();
 DragEvent start=DragEvent.obtain(DragEvent.ACTION_DRAG_STARTED,0,0,0,0,0,plan,null,null,null,null,false);assertTrue(target.dispatchDragEvent(start));start.recycle();
 DragEvent location=DragEvent.obtain(DragEvent.ACTION_DRAG_LOCATION,4,4,0,0,0,plan,null,null,null,null,false);assertTrue(target.dispatchDragEvent(location));location.recycle();assertEquals(old,Workbench.save(a.tiles));assertEquals(4,plan.target());
 DragEvent drop=DragEvent.obtain(DragEvent.ACTION_DROP,4,4,0,0,0,plan,null,null,null,null,true);assertTrue(target.dispatchDragEvent(drop));drop.recycle();assertEquals("2×2",a.tiles.get(4).spanLabel());assertEquals("语音输入",a.tiles.get(4).label);
 DragEvent end=DragEvent.obtain(DragEvent.ACTION_DRAG_ENDED,0,0,0,0,0,plan,null,null,null,null,true);target.dispatchDragEvent(end);end.recycle();org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idle();assertFalse(a.dragActive);assertEquals(a.tiles.size(),a.tileViews.size());
 }
 @Test public void animatedToggleKeepsNativeSemantics()throws Exception{
 a.openSettings(MainActivity.DISPLAY);View v=byText(a.body,"情绪灯效");assertTrue(v instanceof GlassToggle);GlassToggle t=(GlassToggle)v;assertTrue(t.isChecked());t.performClick();assertFalse(t.isChecked());assertFalse(a.getPreferences(0).getBoolean("lamp_emotion",true));org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(350));java.lang.reflect.Field state=GlassToggle.class.getDeclaredField("position");state.setAccessible(true);assertEquals(0f,state.getFloat(t),.03f);
 }
 @Test public void blackPageAllTiles(){tab("工作台");a.idle=true;a.renderAmbient();assertEquals(a.tiles.size(),a.ambientTiles.size());assertNotNull(a.ambientLamp);layout();}
 @Test public void referenceLightPageWithRealStatus()throws Exception{
  org.json.JSONObject l=new org.json.JSONObject().put("lux",326).put("recommended",58).put("actual",64).put("sensorCount",1).put("manualEnabled",true).put("manualSupported",true).put("manualOverride",false).put("autoEnabled",true);
  a.update(new org.json.JSONObject().put("light",l));a.refresh();layout();
  assertEquals("326 lx",a.luxView.getText().toString());assertEquals("58%",a.recommendView.getText().toString());assertEquals("64%",a.actualView.getText().toString());assertEquals("64%",a.manualValue.getText().toString());assertEquals("显示器亮度",a.manualLabel.getText().toString());
  assertEquals("自动",a.resumeAuto.getText().toString());assertEquals(Color.WHITE,a.resumeAuto.getCurrentTextColor());assertNotNull(a.warmSlider);
  assertTrue(a.lampSlot.getHeight()>=164);assertTrue(a.comfortGauge.getWidth()>250);assertNotNull(byText(a.body,"校准"));assertNotNull(byText(a.body,"连接"));assertTrue(byText(a.body,"校准").performClick());assertEquals(MainActivity.CALIBRATION,a.settingsExpanded);a.switchPage(0);assertNotNull(a.warmSettings);
 }
 @Test public void gaugeMatchesDisplayedSensorAndCalibration()throws Exception{
  try{LuxService.running=true;LuxService.activeChannels=1;LuxService.lastLux=10f;
  a.update(new org.json.JSONObject().put("light",new org.json.JSONObject().put("lux",500).put("sensorCount",1)));a.refresh();assertEquals("10 lx",a.luxView.getText().toString());assertTrue(a.displayLocalComfort);assertEquals(10,a.displayComfort.lux,0);assertEquals(0,a.displayComfort.level);assertTrue(a.comfortGauge.getContentDescription().toString().contains("10 lx"));
  a.online=false;a.refresh();assertEquals(10,a.displayComfort.lux,0);LuxService.lastLux=345;a.refresh();assertEquals(345,a.displayComfort.lux,0);
  a.update(new org.json.JSONObject().put("light",new org.json.JSONObject().put("lux",500).put("calibrating",true)));a.refresh();assertFalse(a.displayComfort.known());
  }finally{LuxService.running=false;LuxService.activeChannels=0;LuxService.lastLux=Float.NaN;LuxService.calibrating=false;}
 }
 @Test public void voiceBusyBlocksOtherControls(){
  tab("工作台");a.online=a.remote=a.ready=true;a.voicePreparing=true;a.refresh();Button enter=null;
  for(java.util.Map.Entry<Button,Workbench.Tile> e:a.tileViews.entrySet())if(e.getValue().type.equals("key")&&e.getValue().ids.get(0).equals("enter"))enter=e.getKey();
  assertNotNull(enter);assertTrue(enter.getAlpha()<.5);enter.performClick();assertFalse(a.keyBusy);assertTrue(a.status.contains("语音操作"));
  a.voicePreparing=false;a.transcribing=true;enter.performClick();assertFalse(a.keyBusy);a.transcribing=false;a.keyBusy=true;a.toggleVoice();assertFalse(a.voicePreparing);assertTrue(a.status.contains("遥控操作"));a.keyBusy=false;
  a.idle=true;a.renderAmbient();a.voicePreparing=true;a.refreshAmbient();for(java.util.Map.Entry<Button,Workbench.Tile> e:a.ambientTiles.entrySet())if(!e.getValue().type.equals("voice"))assertFalse(e.getKey().isEnabled());a.voicePreparing=false;
 }
 @Test @Config(sdk=35,qualifiers="w320dp-h680dp-mdpi",application=android.app.Application.class)
 public void narrowReferenceLayout(){
   View root=a.getWindow().getDecorView();root.measure(View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(680,View.MeasureSpec.EXACTLY));root.layout(0,0,320,680);
   assertTrue(a.lampSlot.getWidth()>200);assertTrue(a.luxView.getWidth()>100);assertTrue(a.manualSlider.getWidth()>125);assertNotNull(a.warmSlider);int[] loc=new int[2];a.manualValue.getLocationOnScreen(loc);assertTrue(loc[0]+a.manualValue.getWidth()<=320);assertFalse(a.idle);
 }
}
