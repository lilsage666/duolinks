package app.lanpocket.remote;
import android.content.Context;import android.content.res.ColorStateList;import android.graphics.*;import android.graphics.drawable.*;import android.view.*;import android.widget.*;

/** Native anchored menu matching the white glass selector of the desktop control panel. */
final class ModeMenu {
 static int dp(Context c,int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
 static GradientDrawable shape(Context c,boolean dark,int radius,boolean menu){
  GradientDrawable d=menu?new GradientDrawable():new GradientDrawable(GradientDrawable.Orientation.TL_BR,dark?new int[]{0xff35373e,0xff292b31}:new int[]{0xffffffff,0xfff5f4f2});
  if(menu)d.setColor(dark?0xff2c2e34:0xffffffff);d.setCornerRadius(dp(c,radius));d.setStroke(dp(c,1),dark?0xff53565e:0xffe5e3df);return d;
 }
 static Drawable selector(Context c,boolean dark){return new RippleDrawable(ColorStateList.valueOf(dark?0x22ffffff:0x17333333),new InsetDrawable(shape(c,dark,24,false),0,dp(c,4),0,dp(c,4)),null);}
 static Drawable option(Context c,boolean dark){GradientDrawable hover=new GradientDrawable();hover.setColor(dark?0xff41434b:0xfff2f1ee);hover.setCornerRadius(dp(c,9));return new RippleDrawable(ColorStateList.valueOf(dark?0x22ffffff:0x25333333),null,hover);}
 static final class Mark extends Drawable {
  final int color,size;final boolean check;final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
  Mark(Context c,int color,boolean check){this.color=color;size=dp(c,16);this.check=check;}
  @Override public int getIntrinsicWidth(){return size;}@Override public int getIntrinsicHeight(){return size;}
  @Override public void draw(Canvas c){Rect b=getBounds();float scale=b.width()/18f;int save=c.save();c.translate(b.left,b.top);c.scale(scale,scale);pen.setColor(color);pen.setStyle(Paint.Style.STROKE);pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeJoin(Paint.Join.ROUND);pen.setStrokeWidth(1.9f);Path p=new Path();if(check){p.moveTo(3,9);p.lineTo(7,13);p.lineTo(15,5);}else{p.moveTo(4,7);p.lineTo(9,12);p.lineTo(14,7);}c.drawPath(p,pen);c.restoreToCount(save);}
  @Override public void setAlpha(int a){pen.setAlpha(a);}@Override public void setColorFilter(ColorFilter f){pen.setColorFilter(f);}@Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
 }
 static void styleTrigger(Button b,boolean dark,int ink){Context c=b.getContext();b.setAllCaps(false);b.setMinHeight(dp(c,48));b.setMinimumHeight(dp(c,48));b.setMinWidth(dp(c,84));b.setMinimumWidth(dp(c,84));b.setTextSize(14);b.setTypeface(Typeface.create("sans-serif-medium",0));b.setTextColor(ink);b.setPadding(dp(c,12),0,dp(c,10),0);b.setSingleLine(false);b.setMaxLines(2);b.setGravity(Gravity.CENTER_VERTICAL|Gravity.CENTER_HORIZONTAL);b.setCompoundDrawablePadding(dp(c,7));b.setCompoundDrawablesWithIntrinsicBounds(null,null,new Mark(c,ink,false),null);b.setBackground(selector(c,dark));b.setStateListAnimator(null);b.setElevation(dp(c,2));}
 static Button row(Context c,String label,boolean picked,boolean enabled,boolean dark,Runnable action){
  Button b=new Button(c);b.setAllCaps(false);b.setSoundEffectsEnabled(false);b.setText(label);b.setTextSize(14);b.setTextColor(dark?0xfff1f1f3:0xff252526);b.setTypeface(Typeface.create("sans-serif",0));b.setMinHeight(dp(c,48));b.setMinimumHeight(dp(c,48));b.setMinWidth(0);b.setMinimumWidth(0);b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);b.setPadding(dp(c,12),dp(c,6),dp(c,12),dp(c,6));b.setBackground(option(c,dark));b.setStateListAnimator(null);b.setElevation(0);b.setSelected(picked);b.setEnabled(enabled);b.setAlpha(enabled?1f:.42f);if(picked)b.setCompoundDrawablesWithIntrinsicBounds(null,null,new Mark(c,dark?0xfff1f1f3:0xff252526,true),null);b.setContentDescription(label+(picked?BackgroundSupport.tr("，已选中",", selected"):""));b.setOnClickListener(v->action.run());return b;
 }
}
