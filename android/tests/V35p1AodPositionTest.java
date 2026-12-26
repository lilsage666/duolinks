package app.lanpocket.remote;
import java.util.*;
public class V35p1AodPositionTest{
 static int count;static void ok(boolean cond,String s){if(!cond)throw new AssertionError(s);System.out.println("PASS "+s);count++;}
 public static void main(String[]args){for(int[] screen:new int[][]{{320,480},{360,640},{390,844},{280,400},{844,390}}){
  int w=screen[0],h=screen[1],lamp=AodPolicy.lampSize(w,h),top=AodPolicy.lampTopBand(lamp),b=AodPolicy.navReserve(),navW=AodPolicy.navWidth(w),navH=AodPolicy.navHeight(),groupH=Math.max(64,h-top-b-12),groupW=AodPolicy.boardWidth(w);Set<String> lampPositions=new HashSet<>(),navPositions=new HashSet<>();
  for(int s=0;s<9;s++){int lampX=w-lamp-16+AodPolicy.lampOffset(s%3),lampY=16+AodPolicy.lampOffset(s/3),navX=AodPolicy.location(w,navW,4,4,(s+1)%3,12),navY=h-navH-AodPolicy.navBottomMargin()+AodPolicy.navOffset((s/3+1)%3),groupX=AodPolicy.location(w,groupW,18,18,s%3,24),groupY=AodPolicy.location(h,groupH,top,b,s/3,24);
   lampPositions.add(lampX+","+lampY);navPositions.add(navX+","+navY);
   ok(lampX>=0&&lampY>=0&&lampX+lamp<=w&&lampY+lamp<=groupY,"lamp safe "+w+"x"+h+" step"+s);
   ok(navX>=0&&navY>=0&&navX+navW<=w&&navY+navH<=h&&groupY+groupH<=navY,"nav and content safe "+w+"x"+h+" step"+s);
   ok(groupX>=0&&groupX+groupW<=w,"core controls safe "+w+"x"+h+" step"+s);
  }ok(lampPositions.size()==9&&navPositions.size()==9,"nine distinct anchors "+w+"x"+h);
 }System.out.println("TOTAL "+count+" PASS");}
}
