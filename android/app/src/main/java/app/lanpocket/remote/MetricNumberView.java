package app.lanpocket.remote;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.animation.DecelerateInterpolator;
import android.widget.TextView;
import java.util.regex.*;
/** Display-only numeric interpolation. One running animator; newest target wins. */
final class MetricNumberView extends TextView {
 static final int LUX=0,PERCENT=1,WARMTH=2;
 static final long DURATION_MS=180;
 private static final Pattern NUM=Pattern.compile("^(\\D*)([0-9]+)(\\D*)$");
 final int kind,muted;final float basePx;final String reserve;final Paint measure=new Paint();
 private ValueAnimator animator;private String target="";private Parsed shown;
 static final class Parsed {final String prefix,suffix;final long n;Parsed(String a,long b,String c){prefix=a;n=b;suffix=c;}boolean sameFormat(Parsed x){return x!=null&&prefix.equals(x.prefix)&&suffix.equals(x.suffix);}String format(long v){return prefix+v+suffix;}}
 static Parsed parse(String s){Matcher m=NUM.matcher(s);if(!m.matches())return null;try{return new Parsed(m.group(1),Long.parseLong(m.group(2)),m.group(3));}catch(NumberFormatException e){return null;}}
 MetricNumberView(Context c,Typeface face,int sp,int ink,int muted,int kind){super(c);this.kind=kind;this.muted=muted;setTypeface(face);setTextSize(sp);basePx=getTextSize();setTextColor(ink);setSingleLine(true);setMaxLines(1);setFontFeatureSettings("tnum");setGravity(Gravity.CENTER_VERTICAL|Gravity.START);setIncludeFontPadding(true);reserve=kind==LUX?"≈1000000 lx":kind==WARMTH?UiLex.s("暖光 ")+"100%":"100%";}
 void submit(CharSequence value,boolean motion){String next=value.toString();if(next.equals(target)){if(!motion)finish();return;}Parsed from=shown,to=parse(next);halt();target=next;setContentDescription(next);if(!motion||from==null||to==null||!from.sameFormat(to)||from.n==to.n){render(next);return;}
  ValueAnimator running=ValueAnimator.ofFloat(0,1);animator=running;running.setDuration(DURATION_MS);running.setInterpolator(new DecelerateInterpolator());running.addUpdateListener(frame->{if(animator!=running)return;long n=Math.round(from.n+(to.n-from.n)*(double)(float)frame.getAnimatedValue());String text=to.format(n);render(text);});running.addListener(new android.animation.AnimatorListenerAdapter(){@Override public void onAnimationEnd(android.animation.Animator a){if(animator==running){animator=null;render(target);}}});running.start();
 }
 void halt(){ValueAnimator old=animator;animator=null;if(old!=null){old.removeAllUpdateListeners();old.removeAllListeners();old.cancel();}}
 void finish(){halt();if(!target.equals(getText().toString()))render(target);}
 boolean animating(){return animator!=null;}
 String targetValue(){return target;}
 private void render(String s){shown=parse(s);if(s.contentEquals(getText()))return;if(kind==LUX&&s.endsWith(" lx")){SpannableString styled=new SpannableString(s);styled.setSpan(new RelativeSizeSpan(.45f),s.length()-2,s.length(),0);styled.setSpan(new ForegroundColorSpan(muted),s.length()-2,s.length(),0);setText(styled);}else setText(s);}
 @Override protected void onMeasure(int widthSpec,int heightSpec){int available=MeasureSpec.getSize(widthSpec)-getPaddingLeft()-getPaddingRight();if(available>0&&MeasureSpec.getMode(widthSpec)!=MeasureSpec.UNSPECIFIED){measure.set(getPaint());measure.setTextSize(basePx);float needed=measure.measureText(reserve);if(kind==LUX){needed=measure.measureText(reserve.substring(0,reserve.length()-2))+.45f*measure.measureText("lx");}float fit=Math.min(basePx,basePx*available/Math.max(1f,needed+2));if(Math.abs(fit-getTextSize())>.3f)setTextSize(TypedValue.COMPLEX_UNIT_PX,fit);}super.onMeasure(widthSpec,heightSpec);measure.set(getPaint());measure.setTextSize(basePx);Paint.FontMetricsInt fm=measure.getFontMetricsInt();int stable=fm.bottom-fm.top+getPaddingTop()+getPaddingBottom();if(MeasureSpec.getMode(heightSpec)!=MeasureSpec.EXACTLY)setMeasuredDimension(getMeasuredWidth(),resolveSize(stable,heightSpec));}
 @Override protected void onDetachedFromWindow(){finish();super.onDetachedFromWindow();}
}
