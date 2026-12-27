package app.lanpocket.remote;
import android.app.*;import android.content.*;import android.graphics.*;import android.os.*;import android.view.*;import android.widget.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;import org.robolectric.util.ReflectionHelpers;import java.nio.file.*;import java.io.*;import java.util.*;import org.json.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=Application.class) @LooperMode(LooperMode.Mode.PAUSED) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class V0923ScanAspectNative {
 void layout(Activity a,int w,int h){View root=a.getWindow().getDecorView();root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);}
 @Test public void actualScanEntryRespectsAspectAndGuide()throws Exception{
  for(int[] wh:new int[][]{{320,640},{390,844},{640,360}}){
   RuntimeEnvironment.setQualifiers("zh-rCN-w"+wh[0]+"dp-h"+wh[1]+"dp-"+(wh[0]>wh[1]?"land-":"port-")+"mdpi");ActivityController<PairScanActivity> c=Robolectric.buildActivity(PairScanActivity.class);PairScanActivity a=c.get();UiLanguage.set(a,"zh");c.create().start().resume().visible();
   try{ScanPreviewGeometry.PreviewFrame f=ReflectionHelpers.getField(a,"previewFrame");int rotation=wh[0]>wh[1]?0:90;f.setCameraGeometry(1280,720,rotation);layout(a,wh[0],wh[1]);View prev=f.preview,guide=f.guide;
    Assert.assertTrue("preview visible",prev.getWidth()>30&&prev.getHeight()>30);Assert.assertEquals("native camera aspect",rotation==90?720d/1280:1280d/720,(double)prev.getWidth()/prev.getHeight(),.03);Assert.assertTrue(prev.getWidth()<=f.getWidth()&&prev.getHeight()<=f.getHeight());Assert.assertEquals(guide.getWidth(),guide.getHeight());Assert.assertTrue(guide.getWidth()<=Math.min(prev.getWidth(),prev.getHeight()));Assert.assertEquals((prev.getLeft()+prev.getRight())/2,(guide.getLeft()+guide.getRight())/2,1);Assert.assertEquals((prev.getTop()+prev.getBottom())/2,(guide.getTop()+guide.getBottom())/2,1);Assert.assertEquals(ScanPreviewGeometry.guide(prev.getWidth(),prev.getHeight()),guide.getWidth(),1);
    Assert.assertNull(ReflectionHelpers.getField(a,"workerThread")); // no camera permission/real acquisition
    Bitmap img=Bitmap.createBitmap(wh[0],wh[1],Bitmap.Config.ARGB_8888);a.getWindow().getDecorView().draw(new Canvas(img));try(FileOutputStream out=new FileOutputStream(new File(System.getProperty("duo.preview.dir"),"scan-"+wh[0]+"x"+wh[1]+".png"))){img.compress(Bitmap.CompressFormat.PNG,100,out);}img.recycle();
   }finally{c.pause().stop().destroy();}
  }
 }
 @Test public void orientationSizesAndDecodeCoordinates()throws Exception{
  Assert.assertEquals(90,ScanPreviewGeometry.rotation(90,0,false));Assert.assertEquals(0,ScanPreviewGeometry.rotation(90,90,false));Assert.assertEquals(270,ScanPreviewGeometry.rotation(90,0,true));Assert.assertEquals(180,ScanPreviewGeometry.rotation(90,90,true));Assert.assertArrayEquals(new int[]{225,400},ScanPreviewGeometry.fit(320,400,720,1280));Assert.assertTrue(ScanPreviewGeometry.rank(1280,720,90,320,560)<ScanPreviewGeometry.rank(640,480,90,320,560));Assert.assertTrue(Double.isInfinite(ScanPreviewGeometry.rank(4000,3000,90,320,560)));
  JSONObject f=new JSONObject(new String(Files.readAllBytes(Paths.get(System.getProperty("duo.fixture.dir"),"pair-v91.json")),java.nio.charset.StandardCharsets.UTF_8));int n=f.getInt("width");byte[] qr=Files.readAllBytes(Paths.get(System.getProperty("duo.fixture.dir"),"pair-v91.y"));String text=f.getString("text");
  for(int i=0;i<4;i++){int w=640,h=480;byte[] frame=new byte[w*h];Arrays.fill(frame,(byte)255);for(int y=0;y<n;y++)System.arraycopy(qr,y*n,frame,(y+(h-n)/2)*w+(w-n)/2,n);Assert.assertEquals(text,InviteScanData.decodeGuided(frame,w,h));Arrays.fill(frame,(byte)255);for(int y=0;y<n;y++)System.arraycopy(qr,y*n,frame,(y+4)*w+4,n);Assert.assertEquals(text,InviteScanData.decodeGuided(frame,w,h));byte[] next=new byte[n*n];for(int y=0;y<n;y++)for(int x=0;x<n;x++)next[x*n+n-1-y]=qr[y*n+x];qr=next;}
 }
}
