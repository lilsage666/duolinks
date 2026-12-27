package app.lanpocket.remote;
import android.animation.*;import android.content.Context;import android.graphics.*;import android.graphics.drawable.GradientDrawable;import android.view.View;import android.view.animation.OvershootInterpolator;import android.widget.Switch;
/** Native Switch semantics and accessibility, with independent short visual thumb motion. */
final class GlassToggle extends Switch {
 private final boolean dark;private float position;private boolean ready;private ValueAnimator animator;private Paint pen;
 GlassToggle(Context c){this(c,false);}
 GlassToggle(Context c,boolean dark){super(c);setSoundEffectsEnabled(false);this.dark=dark;pen=new Paint(Paint.ANTI_ALIAS_FLAG);setTextColor(dark?0xfff2f2f5:0xff24282c);setTextSize(17);setShowText(false);setSwitchMinWidth(dp(54));setSwitchPadding(dp(10));setSplitTrack(false);
  GradientDrawable hiddenTrack=new GradientDrawable();hiddenTrack.setColor(Color.TRANSPARENT);hiddenTrack.setSize(dp(54),dp(32));setTrackDrawable(hiddenTrack);
  GradientDrawable hiddenThumb=new GradientDrawable();hiddenThumb.setColor(Color.TRANSPARENT);hiddenThumb.setSize(dp(28),dp(28));setThumbDrawable(hiddenThumb);setTrackTintList(null);setThumbTintList(null);setMinimumHeight(dp(48));position=isChecked()?1:0;ready=true;}
 @Override public boolean performClick(){boolean old=isChecked();boolean result=super.performClick();if(old!=isChecked()&&getContext() instanceof MainActivity)((MainActivity)getContext()).materialFeedback(this,isChecked()?"switch_on":"switch_off");return result;}
 int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
 @Override public void setChecked(boolean checked){
  boolean changed=checked!=isChecked();super.setChecked(checked);if(!ready)return;float end=checked?1f:0f;
  if(!changed)return;if(animator!=null)animator.cancel();
  if(!isAttachedToWindow()||!isShown()||!ValueAnimator.areAnimatorsEnabled()){position=end;invalidate();return;}
  animator=ValueAnimator.ofFloat(position,end);animator.setDuration(210);animator.setInterpolator(new OvershootInterpolator(.48f));animator.addUpdateListener(a->{position=(Float)a.getAnimatedValue();invalidate();});animator.start();
 }
 @Override protected void onDraw(Canvas c){super.onDraw(c);if(!ready||pen==null)return;int w=dp(54),h=dp(32);boolean rtl=getLayoutDirection()==View.LAYOUT_DIRECTION_RTL;float x=rtl?getPaddingLeft():getWidth()-getPaddingRight()-w;float y=(getHeight()-h)/2f;float p=Math.max(0,Math.min(1,position));
  int off=dark?0xff47494f:0xffdcdfe2,on=0xff83b98b;int color=(Integer)new ArgbEvaluator().evaluate(p,off,on);pen.setColor(color);pen.setAlpha(isEnabled()?255:125);c.drawRoundRect(new RectF(x,y,x+w,y+h),h/2f,h/2f,pen);
  float travel=w-h;float spring=Math.max(-.04f,Math.min(1.04f,position));float center=x+h/2f+travel*(rtl?1-spring:spring);pen.setColor(0x20000000);c.drawCircle(center,y+h/2f+dp(1),dp(13),pen);pen.setColor(0xfffdfdfd);pen.setAlpha(isEnabled()?255:170);c.drawCircle(center,y+h/2f,dp(13),pen);pen.setAlpha(255);
 }
 @Override protected void onDetachedFromWindow(){if(animator!=null)animator.cancel();position=isChecked()?1:0;super.onDetachedFromWindow();}
}
