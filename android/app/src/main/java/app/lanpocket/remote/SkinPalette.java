package app.lanpocket.remote;

import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.*;
/** Local immutable palette, independent of device privileges and the custom-wallpaper selection. */
final class SkinPalette {
 static final String[] IDS={"original","porcelain","lunar","forest","midnight","obsidian"};
 static final String[] ZH={"原版","云瓷","羊年新春","松雾","暮蓝","黑曜"}, EN={"Original","Cloud Porcelain","Year of the Goat","Pine Mist","Midnight Blue","Obsidian"};
 static final String[] DESC_ZH={"珍珠白丝绸与经典白金台灯。","清晨瓷釉的一抹淡蓝，光线柔和而干净。","三阳开泰，朱漆与金纹寄托新岁的温暖。","松林晨雾，柔和的绿与温润金属让桌面安静下来。","蓝调时刻，深蓝与银色托住一盏暖灯。","黑曜石与铜，光在深色表面留下细微反射。"};
 static final String[] DESC_EN={"Pearl silk and the classic ivory lamp.","A wash of morning blue on porcelain, with soft silver light.","Red lacquer and golden horn curves welcome the new year.","Muted sage and satin brass recall a pine grove at dawn.","Blue hour in navy and silver, lit by a single warm lamp.","Copper catches the light against polished volcanic glass."};
 static int index(String id){for(int i=0;i<IDS.length;i++)if(IDS[i].equals(id))return i;return 0;}
 static String id(String s){return IDS[index(s)];}
 static String name(int i){return (UiLex.english?EN:ZH)[i];}
 static int mix(int a,int b,float f){float g=1-f;return Color.rgb(Math.round(Color.red(a)*g+Color.red(b)*f),Math.round(Color.green(a)*g+Color.green(b)*f),Math.round(Color.blue(a)*g+Color.blue(b)*f));}
 static int alpha(int color,int a){return (color&0xffffff)|(a<<24);}
 // Exact shared desktop palette in its signature appearance. Alternate values preserve the same hue.
 private static final int[][] LIGHT={
 {0xfff5f5f7,0xfffefefe,0xff191919,0xff484b50,0xffb89c68},
 {0xffedf2f4,0xfffafcfd,0xff1c3444,0xff456e88,0xff8097a4},
 {0xfff5ebe2,0xfffff8ee,0xff452723,0xff963a31,0xffa58241},
 {0xffe4ebe3,0xfff6f8f2,0xff263a31,0xff486b50,0xff8b794e},
 {0xffe2e7ee,0xfff0f3f9,0xff243447,0xff425c81,0xff828f9d},
 {0xffe7e4e2,0xfff7f5f3,0xff302928,0xff7d4a36,0xff9c7564}};
 private static final int[][] DARK={
 {0xff1b1d22,0xff30323a,0xfff1f2f5,0xffd2d6da,0xffa89a86},
 {0xff18262e,0xff293d47,0xffe9f2f6,0xffaecddd,0xff9fafb8},
 {0xff321e22,0xff422c2d,0xfff9eadd,0xffecae87,0xffcca26b},
 {0xff19251f,0xff293b31,0xffeaf1e9,0xffb0caa9,0xffb7a47e},
 {0xff131f32,0xff253448,0xffedf2fa,0xffa8bbd9,0xff959fae},
 {0xff1b1b1d,0xff2c2929,0xfff6efeb,0xffdea985,0xffb78b70}};
 final int index,base,surface,ink,accent,metal,muted,line;final boolean dark;
 SkinPalette(int i,boolean d){index=i>=0&&i<IDS.length?i:0;dark=d;int[] x=(d?DARK:LIGHT)[index];base=x[0];surface=x[1];ink=x[2];accent=x[3];metal=x[4];muted=mix(ink,base,d?.22f:.27f);line=mix(surface,ink,d?.19f:.15f);}
 static SkinPalette from(Context c){for(int i=0;i<10&&c!=null;i++){if(c instanceof MainActivity)return ((MainActivity)c).skin;if(!(c instanceof ContextWrapper))break;Context next=((ContextWrapper)c).getBaseContext();if(next==c)break;c=next;}return null;}
 static SkinPalette active(Context c){SkinPalette p=from(c);return p==null||p.index==0?null:p;}
 /** Original geometry. Draw once per palette, then the same texture is used under every lens.
  * Canvas paths are sparse: no extra animation, allocation per frame or capture of device content. */
 Bitmap artwork(int w,int h){
  Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);c.scale(w/384f,h/832f);
  Paint p=new Paint(3);int lo=mix(base,accent,dark?.13f:.095f),hi=mix(base,surface,.78f);
  p.setShader(new LinearGradient(0,0,384,800,new int[]{hi,base,lo,hi},new float[]{0,.37f,.72f,1},Shader.TileMode.CLAMP));c.drawRect(0,0,384,832,p);p.setShader(null);
  if(index==1){ // broad pale porcelain glaze meeting the silver rim
   for(int i=0;i<3;i++){p.setColor(alpha(i==1?surface:metal,i==1?70:32-i*6));p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(i==1?14:2);c.drawOval(-438+i*14,-212+i*14,345+i*14,562+i*14,p);}
  }else if(index==2){ // two opposing, open spirals, drawn as a single original ram-horn motif
   c.save();c.translate(319,144);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);
   for(int sign:new int[]{-1,1}){c.save();c.scale(sign,1);for(int i=0;i<2;i++){Path q=new Path();q.moveTo(0,47+i*5);q.cubicTo(20,51,51,31,53,5);q.cubicTo(56,-29,13,-44,13,-18);q.cubicTo(13,-4,30,-3,31,-14);p.setColor(alpha(metal,i==0?90:42));p.setStrokeWidth(i==0?2.4f:1);c.drawPath(q,p);c.translate(4,4);}c.restore();}c.restore();
   p.setStyle(Paint.Style.FILL);p.setColor(alpha(accent,22));Path sash=new Path();sash.moveTo(-20,660);sash.cubicTo(110,686,240,850,410,723);sash.lineTo(410,833);sash.lineTo(-20,833);c.drawPath(sash,p);
  }else if(index==3){ // overlapping fog ridgelines, no text or pictograms behind controls
   for(int i=0;i<3;i++){float y=550+i*52;Path q=new Path();q.moveTo(0,y+34);q.cubicTo(120,y-88,178,y+56,266,y-6);q.quadTo(323,y-49,384,y-23);q.lineTo(384,832);q.lineTo(0,832);q.close();p.setColor(alpha(i==1?surface:accent,28+i*5));c.drawPath(q,p);}
  }else if(index==4){p.setStyle(Paint.Style.STROKE);for(int i=0;i<3;i++){p.setColor(alpha(metal,38-i*6));p.setStrokeWidth(i==0?2.1f:1f);c.drawOval(35-i*48,90-i*54,700+i*64,780+i*56,p);}}
  else if(index==5){for(int i=0;i<3;i++){p.setColor(alpha(i==1?metal:accent,i==1?36:19));Path q=new Path();q.moveTo(384,35+i*135);q.lineTo(131+i*30,520+i*36);q.lineTo(384,420+i*96);q.close();c.drawPath(q,p);}p.setStrokeWidth(1f);p.setColor(alpha(metal,60));c.drawLine(384,170,161,556,p);}
  return b;
 }
}
