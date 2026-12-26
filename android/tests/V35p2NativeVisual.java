package app.lanpocket.remote;
import android.app.*;import android.content.*;import android.os.*;import android.graphics.*;import android.view.*;import android.widget.*;import java.io.*;import java.util.*;import java.time.Duration;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,qualifiers="w390dp-h844dp-notnight-mdpi",application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class V35p2NativeVisual{
 ActivityController<MainActivity> c;MainActivity a;
 @Before public void setup(){c=Robolectric.buildActivity(MainActivity.class);a=c.get();a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").apply();c.create().start().resume().visible().windowFocusChanged(true);}
 @After public void finish(){c.pause().stop().destroy();}
 void settle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(260));}
 Bitmap shot(String name)throws Exception{View root=a.getWindow().getDecorView();root.measure(View.MeasureSpec.makeMeasureSpec(390,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(844,View.MeasureSpec.EXACTLY));root.layout(0,0,390,844);Bitmap b=Bitmap.createBitmap(390,844,Bitmap.Config.ARGB_8888);root.draw(new Canvas(b));try(FileOutputStream o=new FileOutputStream(new File(System.getProperty("duo.preview.dir"),name))){b.compress(Bitmap.CompressFormat.PNG,100,o);}return b;}
 View find(View v,String text){if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View x=find(g.getChildAt(i),text);if(x!=null)return x;}}return null;}
 @Test public void actualTextureContrastAndAllPageTitles()throws Exception{
  Bitmap tex=OpticalGlass.texture();double sum=0,sq=0,prev=0,prevSq=0;int min=255,max=0;int n=tex.getWidth()*tex.getHeight();
  for(int y=0;y<tex.getHeight();y++)for(int x=0;x<tex.getWidth();x++){int g=Color.green(tex.getPixel(x,y));sum+=g;sq+=g*g;min=Math.min(min,g);max=Math.max(max,g);double u=(double)x/tex.getWidth(),v=(double)y/tex.getHeight(),t=u+.32*Math.sin(2*Math.PI*(v-.12))+.20*v;
   int old=(int)Math.round(255-14*Math.exp(-Math.pow((t-.24)/.22,2))-10*Math.exp(-Math.pow((t-.81)/.28,2))+5*Math.exp(-Math.pow((t-.50)/.19,2))-2.2*Math.sin(Math.PI*v));old=Math.max(232,Math.min(255,old));prev+=old;prevSq+=old*old;}
  double mean=sum/n,sd=Math.sqrt(sq/n-mean*mean),oldMean=prev/n,oldSd=Math.sqrt(prevSq/n-oldMean*oldMean);
  System.out.println("actual texture G="+min+".."+max+" mean="+mean+" sd="+sd+" previous mean="+oldMean+" sd="+oldSd);
  Assert.assertTrue(min>=228&&max==255&&mean>=244&&sd>oldSd*1.8);Assert.assertTrue(mean<oldMean);
  a.setBackgroundChoice("static",null);settle();Bitmap home=shot("v35p2-light-native.png");Assert.assertNotNull(find(a.root,"光照"));Assert.assertNotNull(find(a.root,"显示器亮度"));Assert.assertNotNull(a.holdButton);Assert.assertEquals(View.GONE,a.manualNotice.getVisibility());Assert.assertEquals(View.GONE,a.warmNotice.getVisibility());home.recycle();
  a.switchPage(2);settle();Bitmap desk=shot("v35p2-workbench-native.png");Assert.assertNotNull(find(a.root,"工作台"));Assert.assertNotNull(find(a.root,"编辑"));Assert.assertEquals(View.GONE,a.foregroundView.getVisibility());Assert.assertEquals(View.GONE,a.workbenchInfo.getVisibility());
  int white=0;for(int y=200;y<650;y+=7)for(int x=35;x<350;x+=7){int p=desk.getPixel(x,y);if(Color.red(p)>=242&&Color.green(p)>=242&&Color.blue(p)>=240)white++;}Assert.assertTrue(white>1000);desk.recycle();
  a.openSettings(MainActivity.DISPLAY);settle();Bitmap settings=shot("v35p2-settings-native.png");Assert.assertNotNull(find(a.root,"设置"));Assert.assertNotNull(find(a.body,"应用背景"));Assert.assertNotNull(find(a.body,"自动常亮（60秒后）"));Assert.assertEquals(View.GONE,a.settingsSummaries.get(MainActivity.DISPLAY).getVisibility());Assert.assertNotNull(find(a.body,"降低烧屏风险，不能完全防止烧屏。"));settings.recycle();
  a.openSettings(MainActivity.GESTURES);settle();Assert.assertNotNull(find(a.body,"手势触发说明"));((Button)find(a.body,"手势触发说明")).performClick();AlertDialog help=(AlertDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();Assert.assertTrue(help.isShowing());help.dismiss();
 }
}
