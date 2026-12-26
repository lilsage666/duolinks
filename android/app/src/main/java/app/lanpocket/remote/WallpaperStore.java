package app.lanpocket.remote;
import android.content.Context;import android.graphics.*;import android.util.AtomicFile;import java.io.*;
/** Explicitly picked user image only. Bounded bytes and decode, local downscaled white-overlay copy. */
final class WallpaperStore{
 static final int MAX_ENCODED=16*1024*1024;
 static AtomicFile file(Context c){return new AtomicFile(new File(c.getFilesDir(),"duolinks-app-wallpaper.png"));}
 static Bitmap prepare(InputStream in)throws IOException{
  byte[] bytes;try(ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>MAX_ENCODED)throw new IOException(UiLex.s("图片超过16MB"));out.write(buf,0,n);}bytes=out.toByteArray();}
  BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);int w=options.outWidth,h=options.outHeight;
  if(w<1||h<1||w>12000||h>12000||(long)w*h>80000000L)throw new IOException(UiLex.s("图片格式或尺寸不支持"));
  options.inJustDecodeBounds=false;options.inSampleSize=1;while(Math.max(w,h)/options.inSampleSize>2048)options.inSampleSize*=2;
  Bitmap src=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);if(src==null)throw new IOException(UiLex.s("无法解码图片"));
  Bitmap dest=Bitmap.createBitmap(OpticalGlass.W,OpticalGlass.H,Bitmap.Config.ARGB_8888);
  Canvas canvas=new Canvas(dest);canvas.drawColor(Color.WHITE);float scale=Math.max((float)dest.getWidth()/src.getWidth(),(float)dest.getHeight()/src.getHeight());float dw=src.getWidth()*scale,dh=src.getHeight()*scale;Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  canvas.drawBitmap(src,null,new RectF((dest.getWidth()-dw)/2,(dest.getHeight()-dh)/2,(dest.getWidth()+dw)/2,(dest.getHeight()+dh)/2),p);canvas.drawColor(0xc2ffffff);src.recycle();return dest;
 }
 static void save(Context c,Bitmap bitmap)throws IOException{AtomicFile target=file(c);FileOutputStream out=null;try{out=target.startWrite();if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException(UiLex.s("无法保存壁纸"));target.finishWrite(out);}catch(IOException|RuntimeException e){if(out!=null)target.failWrite(out);throw e;}}
 static Bitmap load(Context c){try(InputStream in=file(c).openRead()){Bitmap b=BitmapFactory.decodeStream(in);return b!=null&&b.getWidth()==OpticalGlass.W&&b.getHeight()==OpticalGlass.H?b:null;}catch(Exception e){return null;}}
}
