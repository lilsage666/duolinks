package app.lanpocket.remote;
import android.app.*;import android.content.res.*;import android.graphics.*;import android.os.*;import android.view.*;import android.widget.*;import java.io.*;import org.json.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=Application.class) @LooperMode(LooperMode.Mode.PAUSED) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class V0911ModeLayoutNative {
 ActivityController<V46NativeWarmth.Fake> controller;V46NativeWarmth.Fake a;
 void make(int width,int height,float font,String language)throws Exception{
  controller=Robolectric.buildActivity(V46NativeWarmth.Fake.class);a=controller.get();Configuration c=new Configuration(a.getResources().getConfiguration());c.fontScale=font;a.getResources().updateConfiguration(c,a.getResources().getDisplayMetrics());
  Pair.prefs(a).edit().clear().apply();SyncIntent.stop(a);a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").apply();UiLanguage.set(a,language);controller.create().start().resume().visible().windowFocusChanged(true);
  Assert.assertEquals(font,a.getResources().getConfiguration().fontScale,.001f);a.mode="schedule";a.effective=100;a.update(a.status().put("light",new JSONObject().put("actual",66).put("recommended",66).put("sensorCount",1).put("lux",57).put("manualEnabled",true).put("manualSupported",true).put("manualOverride",false).put("autoEnabled",true).put("rangeMin",20).put("rangeMax",100)));a.cancelVisualMotion();a.refresh();layout(width,height);
 }
 void layout(int width,int height){View v=a.getWindow().getDecorView();v.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));v.layout(0,0,width,height);a.cancelVisualMotion();}
 void button(Button b){Assert.assertTrue(b.getWidth()>0);Assert.assertTrue(b.getHeight()>=a.dp(48));Assert.assertTrue(b.getPaddingStart()>=a.dp(14));Assert.assertTrue(b.getPaddingEnd()>=a.dp(14));Assert.assertTrue(b.getCompoundDrawablePadding()>=a.dp(10));Assert.assertTrue(b.getCompoundPaddingEnd()>=a.dp(40));Assert.assertNotNull(b.getLayout());for(int i=0;i<b.getLayout().getLineCount();i++)Assert.assertEquals("No text ellipsis in tested viewport: "+b.getText(),0,b.getLayout().getEllipsisCount(i));Assert.assertTrue(b.getLayout().getLineCount()<=2);}
 void inspect(String key,int width,int height)throws Exception{
  button(a.resumeAuto);button(a.homeWarmSelector);
  Assert.assertTrue("switch gap",a.warmEnabled.getLeft()-a.homeWarmSelector.getRight()>=a.dp(12));Assert.assertTrue("controls remain inside row",a.warmEnabled.getRight()<=a.homeWarmModeRow.getWidth());
  ScrollView scroll=(ScrollView)a.body.getParent();Assert.assertEquals("initial lighting page anchored at top",0,scroll.getScrollY());Assert.assertTrue(a.lampSlot.getTop()>=0);Assert.assertNotNull(a.lampSlot);
  a.resumeAuto.performClick();Assert.assertNotNull(a.modePopup);Assert.assertTrue(a.writes.isEmpty());a.dismissModeMenu();
  a.homeWarmSelector.performClick();Assert.assertNotNull(a.modePopup);Assert.assertTrue(a.homeWarmModes[1].isSelected());Assert.assertTrue(a.writes.isEmpty());
  saveControlPreview(key);a.dismissModeMenu();
  if(a.body.getHeight()>scroll.getHeight()+10){scroll.scrollTo(0,Math.min(80,a.body.getHeight()-scroll.getHeight()));int previous=scroll.getScrollY();Assert.assertTrue(previous>0);a.refresh();Assert.assertEquals("user scroll preserved on ordinary updates",previous,scroll.getScrollY());}
  a.authorized=false;a.update(a.status());a.refresh();Assert.assertFalse(a.homeWarmSelector.isEnabled());a.homeWarmSelector.performClick();Assert.assertNull(a.modePopup);Assert.assertTrue(a.writes.isEmpty());
 }
 void saveControlPreview(String key)throws Exception{
  String dir=System.getProperty("duo.preview.dir");if(dir==null)return;
  // Capture the actual two native control sections; WebView is not represented in this mock.
  View b=(View)a.resumeAuto.getParent(),w=(View)a.warmRead.getParent(),extra=a.homeWarmModeRow;
  View popup=a.modePopup.getContentView();int pw=a.modePopup.getWidth(),ph=a.modePopup.getHeight();popup.measure(View.MeasureSpec.makeMeasureSpec(pw,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(ph,View.MeasureSpec.EXACTLY));popup.layout(0,0,pw,ph);popup.setAlpha(1);
  int width=Math.max(b.getWidth(),w.getWidth())+24;int h=b.getHeight()+w.getHeight()+((extra.getParent()==w)?0:extra.getHeight())+ph+60;
  Bitmap image=Bitmap.createBitmap(width,h,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(image);canvas.drawColor(0xfff6f5f3);int y=10;
  for(View v:new View[]{b,w,extra}){if(v==extra&&extra.getParent()==w)continue;canvas.save();canvas.translate(12,y);v.draw(canvas);canvas.restore();y+=v.getHeight()+12;}
  canvas.save();canvas.translate(width-pw-12,y);a.modePopup.getBackground().setBounds(0,0,pw,ph);a.modePopup.getBackground().draw(canvas);popup.draw(canvas);canvas.restore();
  try(FileOutputStream out=new FileOutputStream(new File(dir,"mode-"+key+".png"))){image.compress(Bitmap.CompressFormat.PNG,100,out);}image.recycle();
 }
 @After public void stop(){if(controller!=null)controller.pause().stop().destroy();}
 @Test @Config(qualifiers="w320dp-h640dp-notnight-mdpi") public void smallEnglishLargeFont()throws Exception{make(320,640,1.4f,"en");inspect("320-en-1.4",320,640);}
 @Test @Config(qualifiers="w360dp-h810dp-notnight-mdpi") public void mediumChineseFontScale()throws Exception{make(360,810,1.2f,"zh");inspect("360-zh-1.2",360,810);}
 @Test @Config(qualifiers="w390dp-h844dp-notnight-mdpi") public void standardChinese()throws Exception{make(390,844,1f,"zh");inspect("390-zh-1.0",390,844);}
}
