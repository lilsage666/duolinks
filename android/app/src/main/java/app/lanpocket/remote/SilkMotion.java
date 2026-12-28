package app.lanpocket.remote;
import android.graphics.Bitmap;
/** One app-authored texture phase shared by backdrop and optical lenses. */
final class SilkMotion{
 static final long PERIOD=32000,FRAME=125;
 float x,y;boolean gpuFailed,dark;private Bitmap darkSource,darkTexture;Bitmap custom;String mode="dynamic";private Bitmap cachedPixelsSource;private int[] cachedPixels;
 static String mode(String s){return "static".equals(s)||"wallpaper".equals(s)?s:"dynamic";}
 static float x(long time){return (float)(32*Math.sin(2*Math.PI*(time%PERIOD)/PERIOD));}
 static float y(long time){return (float)(20*(1-Math.cos(2*Math.PI*(time%PERIOD)/PERIOD)));}
 static boolean allowed(boolean dynamic,boolean visible,boolean hardware,boolean reduced,boolean saving,boolean protectedOp,boolean gpuFailed){return dynamic&&visible&&hardware&&!reduced&&!saving&&!protectedOp&&!gpuFailed;}
 static final class Viewport{final float inverse,offsetX,offsetY;
  Viewport(int tw,int th,int vw,int vh){float scale=Math.max(1f*Math.max(1,vw)/tw,1f*Math.max(1,vh)/th);inverse=1/scale;offsetX=(tw-vw*inverse)/2;offsetY=(th-vh*inverse)/2;}
 }
 boolean phase(long time){float nx=x(time),ny=y(time);if(Math.abs(nx-x)<.05f&&Math.abs(ny-y)<.05f)return false;x=nx;y=ny;return true;}
 void select(String s,Bitmap bitmap){mode=mode(s);custom=bitmap;gpuFailed=false;x=y=0;cachedPixels=null;cachedPixelsSource=null;darkSource=darkTexture=null;}
 void setDark(boolean value){if(dark==value)return;dark=value;cachedPixels=null;cachedPixelsSource=null;darkSource=darkTexture=null;gpuFailed=false;}
 private SkinPalette skin;private Bitmap skinTexture;
 void setSkin(SkinPalette next){if(skin!=null&&skin.index==next.index&&skin.dark==next.dark)return;skin=next;skinTexture=null;cachedPixels=null;cachedPixelsSource=null;gpuFailed=false;}
 Bitmap texture(){if(skin!=null&&skin.index!=0&&!("wallpaper".equals(mode)&&custom!=null)){if(skinTexture==null)skinTexture=skin.artwork(OpticalGlass.W,OpticalGlass.H);return skinTexture;}Bitmap source="wallpaper".equals(mode)&&custom!=null?custom:OpticalGlass.texture();if(!dark)return source;if(darkTexture!=null&&darkSource==source)return darkTexture;
  int width=source.getWidth(),height=source.getHeight();int[] pixels=new int[width*height];source.getPixels(pixels,0,width,0,0,width,height);boolean customMode="wallpaper".equals(mode)&&custom!=null;
  for(int i=0;i<pixels.length;i++){int p=pixels[i],r=(p>>16)&255,g=(p>>8)&255,b=p&255;if(customMode){r=(int)(r*.22);g=(int)(g*.22);b=(int)(b*.22);}else{r=Math.max(16,Math.min(44,18+(r-238)));g=Math.max(17,Math.min(45,19+(g-237)));b=Math.max(19,Math.min(47,21+(b-236)));}pixels[i]=0xff000000|(r<<16)|(g<<8)|b;}
  darkSource=source;darkTexture=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);darkTexture.setPixels(pixels,0,width,0,0,width,height);return darkTexture;
 }
 int[] pixels(){Bitmap b=texture();if(cachedPixelsSource!=b||cachedPixels==null){cachedPixelsSource=b;cachedPixels=new int[b.getWidth()*b.getHeight()];b.getPixels(cachedPixels,0,b.getWidth(),0,0,b.getWidth(),b.getHeight());}return cachedPixels;}
}
