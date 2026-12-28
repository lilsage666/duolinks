package app.lanpocket.remote;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
/** Accessible app-owned selector: each row includes a small production artwork sample and its story. */
final class SkinPicker {
 static void show(MainActivity a){
  final int chosen=a.skin.index;
  BaseAdapter rows=new BaseAdapter(){
   public int getCount(){return SkinPalette.IDS.length;} public Object getItem(int pos){return SkinPalette.IDS[pos];}public long getItemId(int pos){return pos;}
   final Bitmap[] thumbs=new Bitmap[getCount()];
   public View getView(int i,View recycled,ViewGroup parent){
    LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);row.setPaddingRelative(a.dp(16),a.dp(9),a.dp(12),a.dp(9));row.setMinimumHeight(a.dp(68));
    boolean dark="dark".equals(a.themeMode)||("system".equals(a.themeMode)&&a.systemNight);
    SkinPalette s=new SkinPalette(i,dark);if(thumbs[i]==null)thumbs[i]=s.artwork(64,80);
    ImageView swatch=new ImageView(a);swatch.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);swatch.setScaleType(ImageView.ScaleType.CENTER_CROP);swatch.setImageBitmap(thumbs[i]);GradientDrawable border=new GradientDrawable();border.setColor(s.base);border.setCornerRadius(a.dp(10));swatch.setBackground(border);swatch.setClipToOutline(true);
    row.addView(swatch,new LinearLayout.LayoutParams(a.dp(40),a.dp(48)));
    LinearLayout words=new LinearLayout(a);words.setOrientation(1);words.setPaddingRelative(a.dp(12),0,a.dp(5),0);TextView title=a.txt(SkinPalette.name(i),16,a.INK,true);title.setPadding(0,0,0,0);words.addView(title);
    TextView story=a.txt((UiLex.english?SkinPalette.DESC_EN:SkinPalette.DESC_ZH)[i],13,a.MUTED,false);story.setPadding(0,a.dp(3),0,0);words.addView(story);row.addView(words,new LinearLayout.LayoutParams(0,-2,1));
    TextView mark=a.txt(i==chosen?"✓":"",18,a.skin.index==0?a.INK:a.skin.accent,true);mark.setGravity(Gravity.CENTER);row.addView(mark,new LinearLayout.LayoutParams(a.dp(21),-2));
    row.setContentDescription(SkinPalette.name(i)+(i==chosen?(UiLex.english?", selected":"，已选"):"")+". "+story.getText());return row;
   }};
  GlassPopup.builder(a,a.darkTheme).setTitle(UiLex.english?"Skin":"皮肤").setAdapter(rows,(dialog,i)->a.selectSkin(SkinPalette.IDS[i])).setNegativeButton(UiLex.english?"Cancel":"取消",null).show();
 }
}
