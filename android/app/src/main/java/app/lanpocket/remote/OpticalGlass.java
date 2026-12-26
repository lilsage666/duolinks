package app.lanpocket.remote;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;

/** Original, local-only thin refractive glass. The source is an app-authored backdrop,
 * never a screen capture or another view's contents. CPU and AGSL share the lens model.
 */
final class OpticalGlass {
 static final int W=384,H=832;
 private static Bitmap bg;
 static Bitmap texture(){
  if(bg!=null)return bg;
  Bitmap b=Bitmap.createBitmap(W,H,Bitmap.Config.ARGB_8888);
  // Original pearly silk: wide curved luminance folds, not a photographic texture.
  // This exact app-owned buffer also is the lens input, so curves refract at edges.
  int[] field=new int[W*H];
  for(int y=0;y<H;y++)for(int x=0;x<W;x++){
   double u=(double)x/W,v=(double)y/H;
   double t=u+.32*Math.sin(2.0*Math.PI*(v-.12))+.20*v;
   double a=Math.exp(-Math.pow((t-.24)/.16,2));
   double c=Math.exp(-Math.pow((t-.81)/.21,2));
   double high=Math.exp(-Math.pow((t-.50)/.18,2));
   double sheen=Math.exp(-Math.pow((t-.35)/.045,2))*(.8+.2*Math.cos(2*Math.PI*(v-.2)));
   double ambient=2.2*Math.sin(Math.PI*v);
   int base=(int)Math.round(255-25*a-18*c+6*high+9*sheen-ambient);
   int r=Math.max(228,Math.min(255,base+1)),g=Math.max(228,Math.min(255,base)),bl=Math.max(228,Math.min(255,base-1));
   field[y*W+x]=0xff000000|r<<16|g<<8|bl;
  }
  b.setPixels(field,0,W,0,0,W,H);bg=b;return b;
 }
 static Drawable background(){return background(new SilkMotion());}
 static Drawable background(SilkMotion phase){return new Drawable(){
  final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);Bitmap last;BitmapShader source;
  public void draw(Canvas c){Bitmap t=phase.texture();if(source==null||last!=t){last=t;source=new BitmapShader(t,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);}Rect b=getBounds();SilkMotion.Viewport viewport=new SilkMotion.Viewport(t.getWidth(),t.getHeight(),b.width(),b.height());float s=1/viewport.inverse;Matrix m=new Matrix();m.setScale(s,s);m.postTranslate(b.left-(viewport.offsetX+phase.x)*s,b.top-(viewport.offsetY+phase.y)*s);source.setLocalMatrix(m);p.setShader(source);c.drawRect(b,p);p.setShader(null);}
  public void setAlpha(int a){p.setAlpha(a);}
  public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
  public int getOpacity(){return PixelFormat.OPAQUE;}
 };}
 // q is the vector to the closest point of a rounded rectangle's inner box.
 static float clamp(float x,float a,float b){return Math.max(a,Math.min(x,b));}
 static final class Ray{
  final float x,y,edge,light;Ray(float x,float y,float e,float l){this.x=x;this.y=y;edge=e;light=l;}
 }
 static Ray ray(float x,float y,float w,float h,float r,float density){
   float dx=x-w/2,dy=y-h/2;
   float qx=Math.abs(dx)-(w/2-r),qy=Math.abs(dy)-(h/2-r);
   float ox=Math.max(qx,0),oy=Math.max(qy,0),len=(float)Math.sqrt(ox*ox+oy*oy);
   float depth=r-len-Math.min(Math.max(qx,qy),0);
   float nx,ny;if(len>.0001f){nx=Math.copySign(ox/len,dx);ny=Math.copySign(oy/len,dy);}
   else if(qx>qy){nx=Math.copySign(1,dx);ny=0;}else{nx=0;ny=Math.copySign(1,dy);}
   float band=Math.min(6.5f*density,Math.min(w,h)*.20f);
   float z=clamp(1-depth/Math.max(1,band),0,1);
   float k=clamp(z/.42f,0,1);
   float bend=band*.92f*k*k*(3-2*k)*(.65f+.35f*z);
   return new Ray(x-nx*bend,y-ny*bend,z,-.62f*nx-.78f*ny);
 }
 private static int channel(float v,float white,float shade){return Math.round(clamp((v*(1-white)+255*white)-shade,0,255));}
 static int opticalColor(int rgb,Ray p,boolean selected,float density){return opticalColor(rgb,p,selected,density,false);}
 static int opticalColor(int rgb,Ray p,boolean selected,float density,boolean dark){
   // Tiny tint through the flat center; asymmetric caustic and rim confined to edge.
   float z=p.edge,light=p.light;
   float inner=(float)Math.exp(-Math.pow((z-.48f)/.12f,2));
   float outer=(float)Math.exp(-Math.pow((z-.86f)/.13f,2));
   float white=dark?(selected?.044f:.015f)+.32f*outer*Math.max(0,light)+.016f*inner*Math.max(0,-light):(selected?.045f:.015f)+.98f*outer*Math.max(0,light)+.035f*inner*Math.max(0,-light);
   float shade=(dark?2.0f:5.5f)*outer*Math.max(0,-light)+.15f*z;
   // Bright-white transmission; no gray/blue bias, no opaque paint.
   float smoothBias=1-.85f*z, tint=(dark?(selected?.16f:.10f):(selected?.29f:.23f))*smoothBias;
   float red=((rgb>>16)&255)*(1-tint)+255*tint,green=((rgb>>8)&255)*(1-tint)+255*tint,blue=(rgb&255)*(1-tint)+255*tint;
   return 0xff000000|(channel(red,white,shade)<<16)|(channel(green,white,shade)<<8)|channel(blue,white,shade);
 }
 static int mix(int[] pix,int tw,int th,float x,float y){
  x=clamp(x,0,tw-1);y=clamp(y,0,th-1);
  int l=(int)x,t=(int)y,r=Math.min(tw-1,l+1),b=Math.min(th-1,t+1);float u=x-l,v=y-t;
  int c=0xff000000;
  for(int s=0;s<24;s+=8){float p0=((pix[t*tw+l]>>s)&255)*(1-u)+((pix[t*tw+r]>>s)&255)*u;float p1=((pix[b*tw+l]>>s)&255)*(1-u)+((pix[b*tw+r]>>s)&255)*u;c|=Math.round(p0*(1-v)+p1*v)<<s;}
  return c;
 }
 static int[] raster(int[] src,int tw,int th,int rw,int rh,float w,float h,float radius,float density,float bx,float by,float sx,float sy,boolean selected){return raster(src,tw,th,rw,rh,w,h,radius,density,bx,by,sx,sy,selected,false);}
 static int[] raster(int[] src,int tw,int th,int rw,int rh,float w,float h,float radius,float density,float bx,float by,float sx,float sy,boolean selected,boolean dark){
   int[] out=new int[rw*rh];for(int j=0;j<rh;j++)for(int i=0;i<rw;i++){
    float x=(i+.5f)*w/rw,y=(j+.5f)*h/rh;
    Ray p=ray(x,y,w,h,radius,density);
    out[j*rw+i]=opticalColor(mix(src,tw,th,bx+p.x*sx,by+p.y*sy),p,selected,density,dark);
   }return out;
 }
 static final String AGSL=
 "uniform shader source; uniform float2 size,origin,scale; uniform float radius,density,selected,dark;"+
 "half4 main(float2 p){float2 d=p-size*.5; float2 q=abs(d)-(size*.5-radius); float2 v=max(q,0.0); float len=length(v);"+
 "float depth=radius-len-min(max(q.x,q.y),0.0); float2 n=len>0.0001?sign(d)*v/max(len,0.0001):(q.x>q.y?float2(d.x>=0.0?1.0:-1.0,0.0):float2(0.0,d.y>=0.0?1.0:-1.0));"+
 "float band=min(6.5*density,min(size.x,size.y)*.20);float z=clamp(1.0-depth/max(1.0,band),0.0,1.0);"+
 "float k=clamp(z/.42,0.0,1.0);float bend=band*.92*k*k*(3.0-2.0*k)*(.65+.35*z);float2 uv=origin+(p-n*bend)*scale;half4 c=source.eval(uv); float light=dot(n,float2(-.62,-.78));"+
 "float a=(z-.48)/.12,b=(z-.86)/.13;float inner=exp(-a*a),outer=exp(-b*b);"+
 "float white=mix(.015,mix(.045,.044,dark),selected)+mix(.98,.32,dark)*outer*max(0.0,light)+mix(.035,.016,dark)*inner*max(0.0,-light);"+
 "float shade=(mix(5.5,2.0,dark)*outer*max(0.0,-light)+.15*z)/255.0;"+
 "float smoothBias=1.0-.85*z;float tint=mix(mix(.23,.29,selected),mix(.10,.16,selected),dark)*smoothBias;float3 base=mix(float3(c.rgb),float3(1.0),tint);return half4(clamp(mix(base,float3(1.0),white)-shade,0.0,1.0),1.0);}";
 static final class Lens extends Drawable{
  private final View source,host;private final float radius;private final boolean selected;private final SilkMotion phase;
  private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  private final Paint shadow=new Paint(Paint.ANTI_ALIAS_FLAG);
  private final RectF rect=new RectF();private final int[] a=new int[2],b=new int[2];
  private Bitmap cache,lastTexture;private float lastPhaseX=Float.NaN,lastPhaseY=Float.NaN;private int lastX=Integer.MIN_VALUE,lastY,lastW,lastH,lastRootW,lastRootH;
  private RuntimeShader shader;private boolean noGpu;private int alpha=255;private ColorFilter filter;
  Lens(View root,View view,float r,boolean selected){this(root,view,r,selected,new SilkMotion());}
  Lens(View root,View view,float r,boolean selected,SilkMotion phase){source=root;host=view;radius=r;this.selected=selected;this.phase=phase;}
  @Override public void draw(Canvas canvas){
   Rect bounds=getBounds();if(bounds.width()<2||bounds.height()<2)return;
   float density=host.getResources().getDisplayMetrics().density;
   // Leave a small real transparent margin for shadow. A rounded outer clip avoids
   // the rectangular cutoff seen when a shader paints directly up to View bounds.
   float inset=Math.min(2.5f*density,Math.min(bounds.width(),bounds.height())*.05f);
   float w=bounds.width()-2*inset,h=bounds.height()-2*inset,r=Math.min(radius,Math.min(w,h)/2);
   int rootW=source==null?0:source.getWidth(),rootH=source==null?0:source.getHeight();
   if(rootW<=0||rootH<=0){rootW=Math.max((int)w,1);rootH=Math.max((int)h,1);a[0]=a[1]=b[0]=b[1]=0;}else{source.getLocationInWindow(a);host.getLocationInWindow(b);}
   int x=b[0]-a[0]+bounds.left+Math.round(inset),y=b[1]-a[1]+bounds.top+Math.round(inset);
   Bitmap texture=phase.texture();SilkMotion.Viewport viewport=new SilkMotion.Viewport(texture.getWidth(),texture.getHeight(),rootW,rootH);float sx=viewport.inverse,sy=viewport.inverse,bx=viewport.offsetX+x*sx+phase.x,by=viewport.offsetY+y*sy+phase.y;
   int save=canvas.save();canvas.translate(bounds.left+inset,bounds.top+inset);rect.set(0,0,w,h);
   Path shadowClip=new Path();shadowClip.addRoundRect(new RectF(-inset,-inset,w+inset,h+inset),r+inset,r+inset,Path.Direction.CW);canvas.clipPath(shadowClip);
   // A restrained local ambient shadow falls below the convex glass. Draw only on demand.
   // No content capture, no animated shader loop. Native elevation remains a small fallback.
   if(alpha==255 && (!canvas.isHardwareAccelerated()||Build.VERSION.SDK_INT>=28)){
    shadow.setColor(phase.dark?0xff202126:0xfff9f8f7);float k=selected?1.20f:1f;
    shadow.setShadowLayer(2.8f*density*k,0,2.1f*density*k,0x17413730);canvas.drawRoundRect(rect,r,r,shadow);shadow.clearShadowLayer();
   }
   p.setAlpha(alpha);p.setColorFilter(filter);
   boolean drawn=false;
   if(Build.VERSION.SDK_INT>=33&&canvas.isHardwareAccelerated()&&!noGpu){
    try{
     if(shader==null||lastTexture!=texture){shader=new RuntimeShader(AGSL);BitmapShader bitmapShader=new BitmapShader(texture,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);bitmapShader.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);shader.setInputShader("source",bitmapShader);lastTexture=texture;}
     shader.setFloatUniform("size",w,h);shader.setFloatUniform("origin",bx,by);shader.setFloatUniform("scale",sx,sy);
     shader.setFloatUniform("radius",r);shader.setFloatUniform("density",density);shader.setFloatUniform("selected",selected?1:0);shader.setFloatUniform("dark",phase.dark?1:0);
     p.setShader(shader);canvas.drawRoundRect(rect,r,r,p);drawn=true;
    }catch(RuntimeException e){noGpu=true;phase.gpuFailed=true;shader=null;}finally{p.setShader(null);}
   }
   if(!drawn){
    if(cache==null||lastX!=x||lastY!=y||lastW!=(int)w||lastH!=(int)h||lastRootW!=rootW||lastRootH!=rootH||lastPhaseX!=phase.x||lastPhaseY!=phase.y||lastTexture!=texture){
     int[] pixels=phase.pixels();lastTexture=texture;lastPhaseX=phase.x;lastPhaseY=phase.y;
     float reduction=Math.max(1,Math.max(w,h)/("dynamic".equals(phase.mode)&&(phase.gpuFailed||!canvas.isHardwareAccelerated()||Build.VERSION.SDK_INT<33)?88f:220f));
     int rw=Math.max(2,Math.round(w/reduction)),rh=Math.max(2,Math.round(h/reduction));
     if(cache==null||cache.getWidth()!=rw||cache.getHeight()!=rh)cache=Bitmap.createBitmap(rw,rh,Bitmap.Config.ARGB_8888);
     cache.setPixels(raster(pixels,texture.getWidth(),texture.getHeight(),rw,rh,w,h,r,density,bx,by,sx,sy,selected,phase.dark),0,rw,0,0,rw,rh);
     lastX=x;lastY=y;lastW=(int)w;lastH=(int)h;lastRootW=rootW;lastRootH=rootH;
    }
    BitmapShader bs=new BitmapShader(cache,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
    Matrix m=new Matrix();m.setScale(w/cache.getWidth(),h/cache.getHeight());bs.setLocalMatrix(m);p.setShader(bs);canvas.drawRoundRect(rect,r,r,p);p.setShader(null);
   }
   canvas.restoreToCount(save);
  }
  @Override public void getOutline(Outline o){Rect b=getBounds();o.setRoundRect(b,Math.min(radius,Math.min(b.width(),b.height())/2f));o.setAlpha(.30f);}
  public void setAlpha(int v){alpha=v;invalidateSelf();}
  public void setColorFilter(ColorFilter f){filter=f;invalidateSelf();}
  public int getOpacity(){return PixelFormat.TRANSLUCENT;}
 }
}
