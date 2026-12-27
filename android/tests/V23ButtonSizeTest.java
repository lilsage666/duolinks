package app.lanpocket.remote;
public class V23ButtonSizeTest{
 static int n;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 public static void main(String[] args){
  ok(LayoutPolicy.size(-1)==1&&LayoutPolicy.size(5)==1,"invalid saved setting returns medium");
  for(int w:new int[]{240,300,320,390,420,600,840})for(int s=0;s<3;s++){int c=LayoutPolicy.columns(w,1,s),x=LayoutPolicy.tile(w,c,s);ok(x>=48&&c*(x+12)+48<=w,"white target fits "+w+" / "+s);int aw=AodPolicy.boardWidth(w),ac=Math.max(2,AodPolicy.boardCols(aw,s)),at=AodPolicy.tileSize(aw-8,ac,s);ok(at>=48&&ac*at+(ac-1)*8<=aw-8&&AodPolicy.tileHeight(s)>=48,"black target fits "+w+" / "+s);}
  int w=390;int small=LayoutPolicy.tile(w,LayoutPolicy.columns(w,1,0),0),middle=LayoutPolicy.tile(w,LayoutPolicy.columns(w,1,1),1),big=LayoutPolicy.tile(w,LayoutPolicy.columns(w,1,2),2);
  ok(small<middle&&middle<big,"three visibly distinct white sizes");
  ok(LayoutPolicy.columns(w,1,1)==LayoutPolicy.columns(w,1)&&middle==LayoutPolicy.tile(w,LayoutPolicy.columns(w,1)),"medium white retains V22 layout");
  int aw=AodPolicy.boardWidth(w);int ac=AodPolicy.boardCols(aw,1);ok(ac==AodPolicy.boardCols(aw)&&AodPolicy.tileSize(aw,ac,1)==AodPolicy.tileSize(aw,ac)&&AodPolicy.tileHeight(1)==82,"medium black retains columns with larger V0.91.5 row");
  ok(LayoutPolicy.icon(0)<LayoutPolicy.icon(1)&&LayoutPolicy.icon(1)<LayoutPolicy.icon(2),"icons scale with tiles");
  ok(LayoutPolicy.columns(390,1.5f,0)==2,"large accessibility text does not overcrowd small choice");
  System.out.println("TOTAL "+n+" PASS");
 }
}
