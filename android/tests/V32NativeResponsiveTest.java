package app.lanpocket.remote;
import android.view.*;import android.widget.*;import android.os.*;import android.graphics.*;
import java.io.*;import org.json.*;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class V32NativeResponsiveTest {
 void measure(View v,int w,int h){v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);}
 void nativePage(int w,int h,String name,boolean requireWarmVisible)throws Exception{
  ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class);MainActivity a=c.get();a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").apply();c.create().start().resume().visible();
  try{Warmth.Profile p=new Warmth.Profile(true,"schedule",30,10,75,"06:30","18:30",40);
   a.update(new JSONObject().put("remoteEnabled",true).put("voiceReady",true).put("light",new JSONObject().put("lux",326).put("recommended",58).put("actual",64).put("sensorCount",1).put("manualEnabled",true).put("manualSupported",true).put("manualOverride",false).put("autoEnabled",true)).put("warmth",p.json().put("supported",true).put("remoteEnabled",true).put("effective",44)));
   LuxService.running=true;LuxService.activeChannels=1;LuxService.lastLux=326f;LuxService.note="电脑已接收";a.refresh();
   View root=a.getWindow().getDecorView();for(int n=0;n<3;n++){measure(root,w,h);Shadows.shadowOf(Looper.getMainLooper()).idle();}
   ScrollView scroll=(ScrollView)a.body.getParent();Assert.assertTrue(a.lampSlot.getHeight()>=a.dp(92));Assert.assertTrue(a.manualSlider.getWidth()>a.dp(100));Assert.assertTrue(a.warmSlider.getWidth()>a.dp(100));
   int[] sa=new int[2],wa=new int[2];scroll.getLocationInWindow(sa);a.warmSlider.getLocationInWindow(wa);int bottom=sa[1]+scroll.getHeight();int warmBottom=wa[1]+a.warmSlider.getHeight();System.out.println(name+" viewport bottom="+bottom+" warm bottom="+warmBottom+" lamp="+a.lampSlot.getHeight()+" scroll="+scroll.getHeight()+" body="+a.body.getHeight());
   if(requireWarmVisible){Assert.assertTrue("warmth slider fully visible within normal viewport",warmBottom<=bottom+3);int[] sum=new int[2];a.warmSummary.getLocationInWindow(sum);Assert.assertTrue("day-night values also visible",sum[1]+a.warmSummary.getHeight()<=bottom+3);}
   Assert.assertTrue("warmth summary always reachable",a.warmSummary.getVisibility()==View.VISIBLE);
   Bitmap bmp=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(bmp);canvas.drawColor(Color.WHITE);root.draw(canvas);try(FileOutputStream out=new FileOutputStream(new File(System.getProperty("duo.preview.dir"),name+".png"))){Assert.assertTrue(bmp.compress(Bitmap.CompressFormat.PNG,100,out));}
   if(!requireWarmVisible){scroll.fullScroll(View.FOCUS_DOWN);Assert.assertTrue(scroll.getScrollY()>=0);}
  }finally{LuxService.running=false;LuxService.activeChannels=0;LuxService.lastLux=Float.NaN;LuxService.calibrating=false;LuxService.note="尚未启动";c.pause().stop().destroy();}
 }
 @Test @Config(sdk=35,qualifiers="w390dp-h844dp-mdpi",application=android.app.Application.class) public void normal390()throws Exception{nativePage(390,844,"light-390x844-native",true);}
 @Test @Config(sdk=35,qualifiers="w360dp-h640dp-mdpi",application=android.app.Application.class) public void compact360()throws Exception{nativePage(360,640,"light-360x640-native",true);}
 @Test @Config(sdk=35,qualifiers="w320dp-h480dp-mdpi",application=android.app.Application.class) public void small320Scrollable()throws Exception{nativePage(320,480,"light-320x480-native",false);}
}
