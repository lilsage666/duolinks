package app.lanpocket.remote;
import android.graphics.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.io.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=android.app.Application.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class V25OpticsTest{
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
}
