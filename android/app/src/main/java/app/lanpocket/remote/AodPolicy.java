package app.lanpocket.remote;
/** Foreground-only 60-second timeout. No lockscreen bypass. */
final class AodPolicy {
 static final long TIMEOUT=60000,SHIFT=40000; // milliseconds
 static boolean enter(boolean enabled,boolean visible,boolean idle,boolean protectedInteraction,long now,long lastInput){return enabled&&visible&&!idle&&!protectedInteraction&&now-lastInput>=TIMEOUT;}
 static final class BlankTap {
  private long previous=-10000;private float px,py;
  void reset(){previous=-10000;}
  boolean tap(long now,float x,float y,float radius){boolean hit=now-previous>=50&&now-previous<=350&&Math.abs(x-px)<=radius&&Math.abs(y-py)<=radius;previous=hit?-10000:now;px=x;py=y;return hit;}
 }
 static int boardWidth(int screen){return Math.max(132,Math.min(380,screen-40));}
 static int boardCols(int width){return width>=240?3:2;}
 static int tileSize(int width,int cols){return Math.max(48,Math.min(104,(width-(cols-1)*8)/cols));}
 static int boardCols(int width,int choice){choice=LayoutPolicy.size(choice);return choice==0?width>=260?4:width>=196?3:2:choice==2?width>=220?2:1:boardCols(width);}
 static int tileSize(int width,int cols,int choice){choice=LayoutPolicy.size(choice);return Math.max(48,Math.min(choice==0?82:choice==2?140:104,(width-(cols-1)*8)/cols));}
 static int tileHeight(int choice){return LayoutPolicy.size(choice)==0?72:LayoutPolicy.size(choice)==2?100:82;}
 static int rows(int count,int cols){return count<=0?0:(count+cols-1)/cols;}
 static int lampSize(int screenWidth,int screenHeight){return Math.min(92,Math.max(60,Math.min(screenWidth*29/100,screenHeight/5)));}
 static int iconSize(int base,int width,int height){return Math.min(Math.max(16,Math.min(width,height)-8),Math.round(base*1.65f));}
 static int lampTopBand(int size){return size+40;}
 static float lampAlpha(Double lux){return lux!=null&&Double.isFinite(lux)&&lux>=0?(float)(.66+.22*Math.min(1,Math.log1p(lux)/Math.log1p(1000))):.66f;}
 static int groupHeight(int screenHeight){return Math.max(64,screenHeight-lampTopBand(lampSize(360,screenHeight))-navReserve()-12);}
 static int navWidth(int screenWidth){return Math.min(192,Math.max(112,screenWidth-52));}
 static int navHeight(){return 64;}
 // Separate anchor bands prevent the content, lamp and navigation from sharing or doubling translations.
 static int lampOffset(int axisStep){return (Math.floorMod(axisStep,3)-1)*12;}
 static int navOffset(int axisStep){return (Math.floorMod(axisStep,3)-1)*12;}
 static int navBottomMargin(){return 18;}
 static int navReserve(){return navHeight()+navBottomMargin()+12+8;}
 static int location(int bound,int content,int insetStart,int insetEnd,int step,int maxOffset){
  int lo=Math.min(bound,Math.max(0,insetStart));int hi=Math.max(lo,bound-Math.max(0,insetEnd)-Math.max(0,content));
  int center=lo+(hi-lo)/2;int offset=(step%3-1)*Math.max(0,maxOffset);return Math.max(lo,Math.min(hi,center+offset));
 }
}
