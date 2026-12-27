package app.lanpocket.remote;
public class V33p1AodIconTest{
 static int n;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 public static void main(String[]args){for(int w:new int[]{320,360,390})for(int choice=0;choice<3;choice++)for(int sw=1;sw<=2;sw++)for(int sh=1;sh<=2;sh++){
  int max=AodPolicy.boardWidth(w),cols=Math.max(2,AodPolicy.boardCols(max,choice)),uw=AodPolicy.tileSize(max-8,cols,choice),uh=AodPolicy.tileHeight(choice);
  int old=LayoutPolicy.icon(choice)+(sw*sh==4?12:sw*sh==2?5:0),tw=sw*uw+(sw-1)*8,th=sh*uh+(sh-1)*8,newSize=AodPolicy.iconSize(old,tw,th);
  ok(newSize>old&&newSize<=Math.min(tw,th)-8,"size increase and fit "+w+" "+choice+" "+sw+"x"+sh);
 }
 System.out.println("TOTAL "+n+" PASS");}
}
