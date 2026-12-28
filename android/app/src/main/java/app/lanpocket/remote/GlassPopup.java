package app.lanpocket.remote;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.drawable.*;
import android.os.Build;
import android.view.*;
import android.widget.*;

/** Shared app-owned translucent choice surface. Text/rows stay opaque; system pickers are untouched. */
final class GlassPopup {
 private GlassPopup(){}
 static int dp(Context c,int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
 static int theme(Context c,boolean dark){int style=c.getResources().getIdentifier(dark?"DuolinksGlassDialogDark":"DuolinksGlassDialogLight","style",c.getPackageName());return style!=0?style:dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert;}
 static int ink(boolean dark){return dark?0xfff3f3f5:0xff252526;}
 static int[] colors(boolean dark){return dark?new int[]{0xe82a2c33,0xe824262b}:new int[]{0xd3ffffff,0xd9f9f8f7};}
 static GradientDrawable surface(Context c,boolean dark,int radius){
  SkinPalette s=SkinPalette.active(c);int[] fill=s==null?colors(dark):new int[]{SkinPalette.alpha(s.surface,dark?236:228),SkinPalette.alpha(SkinPalette.mix(s.surface,s.base,.4f),dark?230:222)};GradientDrawable glass=new GradientDrawable(GradientDrawable.Orientation.TL_BR,fill);
  glass.setCornerRadius(dp(c,radius));glass.setStroke(dp(c,1),s!=null?SkinPalette.alpha(s.line,211):dark?0xcc65676f:0xd6e3e1de);return glass;
 }
 static void window(Dialog dialog,boolean dark){
  Window w=dialog.getWindow();if(w==null)return;Context c=dialog.getContext();
  // Keep the native dialog inset and hit model. Only the window surface, dim and optional
  // system compositor blur change. No screenshots, render-to-bitmap or permission requests.
  int edge=dp(c,16);w.setBackgroundDrawable(new InsetDrawable(surface(c,dark,22),edge,dp(c,10),edge,dp(c,10)));
  w.setDimAmount(dark?.25f:.16f);
  if(Build.VERSION.SDK_INT>=31)try{
   WindowManager wm=c.getSystemService(WindowManager.class);
   if(wm!=null&&wm.isCrossWindowBlurEnabled())w.setBackgroundBlurRadius(dp(c,14));
  }catch(RuntimeException unavailable){/* translucent surface is the fallback */}
 }
 static AlertDialog.Builder builder(Context c,boolean dark){return new Builder(c,dark);}
 private static final class Builder extends AlertDialog.Builder{
  final boolean dark;
  Builder(Context c,boolean dark){super(c,theme(c,dark));this.dark=dark;}
  @Override public AlertDialog create(){AlertDialog dialog=super.create();window(dialog,dark);return dialog;}
 }
 static final class Time extends TimePickerDialog{
  Time(Context c,boolean dark,OnTimeSetListener listener,int hour,int minute,boolean use24){super(c,theme(c,dark),listener,hour,minute,use24);window(this,dark);}
 }
 static Spinner spinner(Context c,boolean dark){
  Spinner spinner=new Spinner(new ContextThemeWrapper(c,theme(c,dark)),Spinner.MODE_DROPDOWN);
  spinner.setPopupBackgroundDrawable(surface(c,dark,14));spinner.setMinimumHeight(dp(c,48));
  return spinner;
 }
 static ArrayAdapter<String> adapter(Context c,boolean dark,String[] labels){
  ArrayAdapter<String> adapter=new ArrayAdapter<String>(new ContextThemeWrapper(c,theme(c,dark)),android.R.layout.simple_spinner_item,labels){
   private View style(View view){if(view instanceof TextView){TextView text=(TextView)view;text.setTextColor(ink(dark));text.setMinHeight(dp(c,48));text.setSingleLine(false);text.setMaxLines(3);text.setPaddingRelative(dp(c,14),dp(c,6),dp(c,14),dp(c,6));}return view;}
   @Override public View getView(int position,View convert,ViewGroup parent){return style(super.getView(position,convert,parent));}
   @Override public View getDropDownView(int position,View convert,ViewGroup parent){return style(super.getDropDownView(position,convert,parent));}
  };
  adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);return adapter;
 }
}
