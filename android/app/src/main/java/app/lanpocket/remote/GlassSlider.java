package app.lanpocket.remote;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.widget.SeekBar;
import android.view.View;

/** Apple HIG-inspired neutral optical slider, retaining native SeekBar accessibility and keyboard behavior. */
final class GlassSlider extends SeekBar {
 private final float density;private boolean canceled;
 GlassSlider(Context c,int max){this(c,max,false);}
 GlassSlider(Context c,int max,boolean warm){this(c,max,warm,false);}
 GlassSlider(Context c,int max,boolean warm,boolean dark){
  super(c);density=c.getResources().getDisplayMetrics().density;setMax(max);setMinimumHeight(px(48));setPadding(px(12),px(8),px(12),px(8));
  setSplitTrack(false);setProgressTintList(null);setProgressBackgroundTintList(null);setThumbTintList(null);
  setProgressDrawable(new Track(density,warm,dark,SkinPalette.active(c)));setThumb(new Knob(density));setThumbOffset(px(16));
 }
 int px(float v){return Math.round(v*density);}
 boolean wasCancelled(){return canceled;}
 @Override public boolean onTouchEvent(MotionEvent e){int action=e.getActionMasked();if(action==MotionEvent.ACTION_DOWN)canceled=false;if(action==MotionEvent.ACTION_CANCEL)canceled=true;return super.onTouchEvent(e);}
 static final class Track extends Drawable{
  private final float d;private final boolean warm,dark; private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  private final SkinPalette skin;Track(float d,boolean warm,boolean dark){this(d,warm,dark,null);} Track(float d,boolean warm,boolean dark,SkinPalette s){skin=s;this.d=d;this.warm=warm;this.dark=dark;}
  @Override public int getIntrinsicHeight(){return Math.round(8*d);}
  @Override public void draw(Canvas c){Rect b=getBounds();float h=Math.min(b.height(),8*d),r=h/2,mid=(b.top+b.bottom)/2f;RectF bar=new RectF(b.left,mid-r,b.right,mid+r);p.setColor(skin!=null?skin.line:dark?0xff41434a:0xffe1e1e5);c.drawRoundRect(bar,r,r,p);float end=b.left+(b.width()*getLevel()/10000f);if(end>b.left){int saved=c.save();c.clipRect(b.left,bar.top,end,bar.bottom);if(warm)p.setShader(new LinearGradient(bar.left,0,bar.right,0,0xfff4dcad,0xffcf8a36,Shader.TileMode.CLAMP));else p.setColor(skin!=null?skin.accent:dark?0xffb9bac2:0xff56575b);c.drawRoundRect(bar,r,r,p);p.setShader(null);c.restoreToCount(saved);}}
  @Override protected boolean onLevelChange(int level){invalidateSelf();return true;}
  @Override public void setAlpha(int a){p.setAlpha(a);}
  @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
  @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
 }
 static final class Knob extends Drawable{
  private final float d;private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private boolean pressed;
  Knob(float d){this.d=d;}
  @Override public int getIntrinsicWidth(){return Math.round(32*d);}@Override public int getIntrinsicHeight(){return Math.round(32*d);}
  @Override public boolean isStateful(){return true;}
  @Override protected boolean onStateChange(int[] states){boolean now=false;for(int state:states)if(state==android.R.attr.state_pressed)now=true;if(now!=pressed){pressed=now;invalidateSelf();return true;}return false;}
  @Override public void draw(Canvas c){Rect b=getBounds();float x=b.exactCenterX(),y=b.exactCenterY(),r=(pressed?13.2f:12f)*d,shadow=r+3*d;
   p.setStyle(Paint.Style.FILL);p.setShader(new RadialGradient(x,y+1.5f*d,shadow,new int[]{0x22000000,0x19000000,0x07000000,0x00000000},new float[]{0,.65f,.86f,1},Shader.TileMode.CLAMP));c.drawCircle(x,y+1.5f*d,shadow,p);
   p.setShader(new LinearGradient(x-r,y-r,x+r,y+r,new int[]{0xffffffff,0xfffcfcfc,0xffffffff},new float[]{0,.58f,1},Shader.TileMode.CLAMP));c.drawCircle(x,y,r,p);p.setShader(null);
   p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1,.75f*d));p.setShader(new LinearGradient(x-r,y-r,x+r,y+r,new int[]{0xffffffff,0xc9ffffff,0x5c8c8c92,0xcfffffff},new float[]{0,.35f,.75f,1},Shader.TileMode.CLAMP));c.drawCircle(x,y,r-.4f*d,p);p.setShader(null);
   p.setStrokeWidth(Math.max(1,.8f*d));p.setColor(0xd6ffffff);c.drawArc(new RectF(x-r+1.5f*d,y-r+1.5f*d,x+r-1.5f*d,y+r-1.5f*d),195,120,false,p);p.setStyle(Paint.Style.FILL);
  }
  @Override public void setAlpha(int a){p.setAlpha(a);}@Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}@Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
 }
 static final class Sun extends Drawable{
  final float d;final int size;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  Sun(Context c,int size){d=c.getResources().getDisplayMetrics().density;this.size=size;}
  @Override public int getIntrinsicWidth(){return Math.round(size*d);}@Override public int getIntrinsicHeight(){return Math.round(size*d);}
  @Override public void draw(Canvas c){Rect b=getBounds();float x=b.exactCenterX(),y=b.exactCenterY(),r=Math.min(b.width(),b.height())*.22f;float inner=r*1.45f,outer=r*2.05f;p.setColor(0xff56575b);p.setStrokeWidth(Math.max(1,1.35f*d));p.setStrokeCap(Paint.Cap.ROUND);p.setStyle(Paint.Style.STROKE);c.drawCircle(x,y,r,p);for(int i=0;i<8;i++){double a=i*Math.PI/4;c.drawLine(x+(float)Math.cos(a)*inner,y+(float)Math.sin(a)*inner,x+(float)Math.cos(a)*outer,y+(float)Math.sin(a)*outer,p);}}
  @Override public void setAlpha(int a){p.setAlpha(a);}@Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}@Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
 }
}
