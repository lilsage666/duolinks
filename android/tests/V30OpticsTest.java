package app.lanpocket.remote;
import android.graphics.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.io.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=android.app.Application.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class V30OpticsTest{
 @Test public void physicsAndNonUniformBackground()throws Exception{
  int width=320,height=220;int[] source=new int[width*height];
  for(int y=0;y<height;y++)for(int x=0;x<width;x++){int val=(((x+y)/18)%2==0?220:96);source[y*width+x]=0xff000000|val<<16|val<<8|val;}
  OpticalGlass.Ray top=OpticalGlass.ray(100,3,200,100,24,1),left=OpticalGlass.ray(3,50,200,100,24,1),center=OpticalGlass.ray(100,50,200,100,24,1),corner=OpticalGlass.ray(10,10,200,100,24,1);
  Assert.assertTrue(top.y>3);Assert.assertTrue(left.x>3);Assert.assertEquals(100,center.x,0);Assert.assertEquals(50,center.y,0);Assert.assertTrue(corner.x>10&&corner.y>10);
  int[] mapped=OpticalGlass.raster(source,width,height,200,100,200,100,24,1,60,60,1,1,false);
  int altered=0;for(int y=0;y<100;y++)for(int x=0;x<200;x++){int original=source[(y+60)*width+x+60]&255;int actual=mapped[y*200+x]&255;if(Math.abs(original-actual)>65)altered++;}
  Assert.assertTrue("actual warped pixels "+altered,altered>100);
  int expected=OpticalGlass.opticalColor(source[(60+50)*width+60+100],center,false,1);Assert.assertEquals(expected,mapped[50*200+100]);
  Bitmap before=Bitmap.createBitmap(source,width,height,Bitmap.Config.ARGB_8888);Bitmap lens=Bitmap.createBitmap(mapped,200,100,Bitmap.Config.ARGB_8888);
  Bitmap result=Bitmap.createBitmap(680,260,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(result);c.drawColor(Color.WHITE);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(Color.BLACK);p.setTextSize(16);
  c.drawText("Source (test pattern)",10,18,p);c.drawText("Same source + optical glass",350,18,p);c.drawBitmap(before,10,28,null);c.drawBitmap(before,350,28,null);
  BitmapShader bs=new BitmapShader(lens,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);Matrix m=new Matrix();m.setTranslate(410,88);bs.setLocalMatrix(m);p.setShader(bs);c.drawRoundRect(new RectF(410,88,610,188),24,24,p);p.setShader(null);
  try(FileOutputStream f=new FileOutputStream(new File(System.getProperty("duo.preview.dir"),"optical-comparison.png"))){Assert.assertTrue(result.compress(Bitmap.CompressFormat.PNG,100,f));}
  // Android native Skia RuntimeShader compiles the AGSL source; no physical GPU claimed.
  RuntimeShader shader=new RuntimeShader(OpticalGlass.AGSL);Assert.assertNotNull(shader);
 }
 @Test public void convexDirectionAndSilk(){
  int base=0xffeeeeee;
  OpticalGlass.Ray top=OpticalGlass.ray(100,1,200,100,24,1), bottom=OpticalGlass.ray(100,99,200,100,24,1);
  OpticalGlass.Ray center=OpticalGlass.ray(100,50,200,100,24,1), shoulder=OpticalGlass.ray(100,8,200,100,24,1);
  int t=OpticalGlass.opticalColor(base,top,false,1)&255,b=OpticalGlass.opticalColor(base,bottom,false,1)&255,c=OpticalGlass.opticalColor(base,center,false,1)&255,sh=OpticalGlass.opticalColor(base,shoulder,false,1)&255;
  Assert.assertTrue("convex top glint",t>c);Assert.assertTrue("directional light",t>b);Assert.assertTrue("no inner dark trough",sh>=c-1);Assert.assertTrue("lower edge gentle",c-b<=15);
  Bitmap silk=OpticalGlass.texture();int[] p=new int[silk.getWidth()*silk.getHeight()];silk.getPixels(p,0,silk.getWidth(),0,0,silk.getWidth(),silk.getHeight());int min=255,max=0;
  for(int rgb:p){int r=(rgb>>16)&255,g=(rgb>>8)&255,bl=rgb&255;Assert.assertTrue(r-bl<=3);min=Math.min(min,g);max=Math.max(max,g);}
  Assert.assertTrue("white silk, not gray",min>=232);Assert.assertTrue("subtle discernible folds",max-min>=7);
 }
 @Test public void narrowEdgeAndBrightWhite(){
  OpticalGlass.Ray center=OpticalGlass.ray(100,50,200,100,24,1),deep=OpticalGlass.ray(100,8,200,100,24,1),edge=OpticalGlass.ray(100,1,200,100,24,1);
  Assert.assertEquals(8,deep.y,.001);Assert.assertEquals(0,deep.edge,.001);
  Assert.assertTrue(edge.y>4);Assert.assertTrue(edge.edge>0.8);
  int warm=0xfff1efed,result=OpticalGlass.opticalColor(warm,center,false,1);
  int r=(result>>16)&255,g=(result>>8)&255,b=result&255;
  Assert.assertTrue("pure white overlay is brighter without colored bias",r>=241&&g>=239&&b>=237);
  Assert.assertTrue(r>=g&&g>=b&&Math.abs(r-b)<=4);
  Assert.assertEquals(0xffffffff,OpticalGlass.opticalColor(0xffffffff,center,false,1));
  int expectedGreen=Math.round(239*.77f+255*.23f);Assert.assertTrue(Math.abs(g-expectedGreen)<=1);
  int selected=OpticalGlass.opticalColor(warm,center,true,1);
  Assert.assertTrue(((selected>>8)&255)>=g);
  int dark=OpticalGlass.opticalColor(0xffafaeac,center,false,1);
  Assert.assertTrue("actual source variation remains",g-((dark>>8)&255)>=48);
 }
}
