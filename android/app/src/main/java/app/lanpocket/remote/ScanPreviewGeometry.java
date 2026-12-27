package app.lanpocket.remote;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;

/** Camera1 reports raw sensor dimensions. Fit the oriented preview without stretching
 * or clipping; the centered guide maps to a square in raw coordinates for every rotation. */
final class ScanPreviewGeometry {
 static final float GUIDE=.78f;
 static int rotation(int sensorDegrees,int screenDegrees,boolean front){
  int result=front?(360-(sensorDegrees+screenDegrees)%360)%360:(sensorDegrees-screenDegrees+360)%360;
  return (result+360)%360;
 }
 static boolean swaps(int orientation){return orientation%180!=0;}
 static int[] oriented(int w,int h,int rotation){return swaps(rotation)?new int[]{h,w}:new int[]{w,h};}
 static int[] fit(int availableW,int availableH,int srcW,int srcH){
  if(availableW<=0||availableH<=0||srcW<=0||srcH<=0)return new int[]{0,0};
  double k=Math.min((double)availableW/srcW,(double)availableH/srcH);
  return new int[]{Math.max(1,Math.min(availableW,(int)Math.round(srcW*k))),Math.max(1,Math.min(availableH,(int)Math.round(srcH*k)))};
 }
 static int guide(int w,int h){return Math.max(0,Math.round(Math.min(w,h)*GUIDE));}
 static int[] crop(int rawW,int rawH){int n=guide(rawW,rawH);return new int[]{(rawW-n)/2,(rawH-n)/2,n,n};}
 /** Aspect proximity matters more than resolution; prefer sharper previews within 4% of best aspect. */
 static double rank(int w,int h,int rotation,int viewportW,int viewportH){
  long pixels=(long)w*h;if(w<=0||h<=0||pixels>1280L*960||Math.min(w,h)<240)return Double.POSITIVE_INFINITY;
  int[] display=oriented(w,h,rotation);double error=viewportW>0&&viewportH>0?Math.abs(Math.log(((double)display[0]/display[1])/((double)viewportW/viewportH))):0;
  return Math.floor(error/.04)*2.0-(double)pixels/(1280L*960);
 }
 static final class PreviewFrame extends FrameLayout {
  View preview,guide;int rawW=4,rawH=3,rotation=90;
  PreviewFrame(Context c){super(c);setClipChildren(true);setClipToPadding(true);}
  void setViews(View p,View g){preview=p;guide=g;addView(p,new LayoutParams(-1,-1,Gravity.CENTER));addView(g,new LayoutParams(-1,-1,Gravity.CENTER));}
  void setCameraGeometry(int w,int h,int d){if(w<=0||h<=0)return;if(rawW==w&&rawH==h&&rotation==d)return;rawW=w;rawH=h;rotation=d;requestLayout();}
  @Override protected void onMeasure(int w,int h){
   super.onMeasure(w,h);if(preview==null||guide==null)return;int[] oriented=oriented(rawW,rawH,rotation);int[] bounds=fit(getMeasuredWidth(),getMeasuredHeight(),oriented[0],oriented[1]);int square=guide(bounds[0],bounds[1]);preview.measure(MeasureSpec.makeMeasureSpec(bounds[0],MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(bounds[1],MeasureSpec.EXACTLY));guide.measure(MeasureSpec.makeMeasureSpec(square,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(square,MeasureSpec.EXACTLY));
  }
  @Override protected void onLayout(boolean c,int l,int t,int r,int b){int w=r-l,h=b-t;for(int i=0;i<getChildCount();i++){View v=getChildAt(i);int x=(w-v.getMeasuredWidth())/2,y=(h-v.getMeasuredHeight())/2;v.layout(x,y,x+v.getMeasuredWidth(),y+v.getMeasuredHeight());}}
 }
}
