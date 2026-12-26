package app.lanpocket.remote;
import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Static low-height color/reference track; never read on AOD. */
final class ComfortGauge extends View {
 private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
 private Comfort state=Comfort.unknown();
 ComfortGauge(Context c){super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);setContentDescription(UiLex.s("环境光参考，暂无数据"));}
 private float dp(float n){return n*getResources().getDisplayMetrics().density;}
 void set(Comfort value){if(value==null)value=Comfort.unknown();if(state.level==value.level&&java.util.Objects.equals(state.position,value.position)&&java.util.Objects.equals(state.lux,value.lux))return;state=value;setContentDescription(value.known()?UiLex.s("环境光 ")+Math.round(value.lux)+" lx，"+value.label()+"，"+value.advice():UiLex.s("环境光参考，暂无数据"));invalidate();}
 @Override protected void onDraw(Canvas c){super.onDraw(c);float l=dp(12),r=getWidth()-dp(12),y=getHeight()/2f;if(r<=l)return;
  float half=dp(4);paint.setStyle(Paint.Style.FILL);paint.setShader(null);
  if(state.known())paint.setShader(new LinearGradient(l,y,r,y,Comfort.COLORS,new float[]{0,.23f,.5f,.77f,1},Shader.TileMode.CLAMP));else paint.setColor(0xffdedee1);
  c.drawRoundRect(l,y-half,r,y+half,half,half,paint);paint.setShader(null);
  if(!state.known())return;float cx=l+(r-l)*state.position.floatValue(),radius=dp(10);
  paint.setColor(0x22000000);c.drawCircle(cx,y+dp(1.4f),radius+dp(1),paint);
  paint.setColor(Color.WHITE);c.drawCircle(cx,y,radius,paint);paint.setColor(0xff525259);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(1.7f));c.drawCircle(cx,y,radius-dp(.85f),paint);paint.setStyle(Paint.Style.FILL);
 }
}
