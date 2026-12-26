package app.lanpocket.remote;
import android.graphics.*;import android.graphics.drawable.*;import android.content.res.ColorStateList;
final class GlassMaterial {
 static Drawable surface(int radius,boolean selected,boolean dark){
  GradientDrawable base=new GradientDrawable(GradientDrawable.Orientation.TL_BR,dark?new int[]{0x801e1f21,0x18000000,0x7026292b}:selected?new int[]{0xefffffff,0x80f7f8f9,0xaaffffff}:new int[]{0xf2ffffff,0x4affffff,0x88e4e5e8,0xbcffffff});
  base.setCornerRadius(radius);base.setStroke(1,dark?0xff434548:0xd9ffffff);
  GradientDrawable rim=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{dark?0x281e2225:0x55ffffff,0x00ffffff,0x00000000,dark?0x111b1f22:0x22ffffff});
  rim.setCornerRadius(Math.max(0,radius-1));LayerDrawable layers=new LayerDrawable(new Drawable[]{base,rim});layers.setLayerInset(1,1,1,1,1);return layers;
 }
 static Drawable control(int radius,boolean selected,boolean dark){return new RippleDrawable(ColorStateList.valueOf(dark?0x183f4143:0x18333333),surface(radius,selected,dark),null);}
}
