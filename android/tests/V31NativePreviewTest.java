package app.lanpocket.remote;
import android.view.*;import android.widget.*;import android.graphics.*;import java.io.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,qualifiers="w390dp-h844dp-mdpi",application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class V31NativePreviewTest{
 void capture(MainActivity a,String name)throws Exception{
  View root=a.getWindow().getDecorView();int w=390,h=844;root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);if(a.idle){a.positionAmbient(4);root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);a.positionAmbient(4);}
  Bitmap bmp=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(bmp);canvas.drawColor(Color.WHITE);root.draw(canvas);try(FileOutputStream out=new FileOutputStream(new File(System.getProperty("duo.preview.dir"),name))){Assert.assertTrue(bmp.compress(Bitmap.CompressFormat.PNG,100,out));}bmp.recycle();
 }
 @Test public void renderActualNativeViews()throws Exception{
  ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class);MainActivity a=c.get();a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").apply();c.create().start().resume().visible();
  try{org.json.JSONObject l=new org.json.JSONObject().put("lux",326).put("recommended",58).put("actual",64).put("sensorCount",1).put("manualEnabled",true).put("manualSupported",true).put("manualOverride",false).put("autoEnabled",true);
  Warmth.Profile w=new Warmth.Profile(true,"schedule",30,0,70,"06:30","18:30",40);
  a.update(new org.json.JSONObject().put("remoteEnabled",true).put("voiceReady",true).put("light",l).put("warmth",w.json().put("supported",true).put("remoteEnabled",true).put("effective",44)));
  LuxService.running=true;LuxService.activeChannels=1;LuxService.lastLux=326f;LuxService.note="电脑已接收";a.refresh();capture(a,"light-reference-native.png");
  LuxService.running=false;LuxService.activeChannels=0;LuxService.lastLux=Float.NaN;LuxService.note="尚未启动";
  a.tiles.set(0,a.tiles.get(0).withSpan(2,2));a.tiles.set(1,a.tiles.get(1).withSpan(1,2));a.tiles.set(3,a.tiles.get(3).withSpan(2,1));a.switchPage(2);a.online=a.remote=true;a.refresh();capture(a,"workbench-mixed-native.png");
  a.editing=true;a.showPanel();capture(a,"workbench-edit-native.png");
  a.openSettings(MainActivity.DISPLAY);capture(a,"appearance-settings-native.png");
  a.switchPage(2);a.idle=true;a.renderAmbient();capture(a,"workbench-aod-native.png");}finally{c.pause().stop().destroy();}
 }
}
