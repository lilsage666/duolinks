package app.lanpocket.remote;
import java.util.*;
/** Stable sparse row-major packing. Width×height, no overlapping cells.
 * Both native workbench pages use this; preview is independent of persisted order. */
final class TileGrid {
 static final class Slot {
  final int column,row,width,height;
  Slot(int c,int r,int w,int h){column=c;row=r;width=w;height=h;}
  int left(int unit,int gap){return column*(unit+gap)+gap/2;}
  int top(int unit,int gap){return row*(unit+gap)+gap/2;}
  int pixelsW(int unit,int gap){return width*unit+(width-1)*gap;}
  int pixelsH(int unit,int gap){return height*unit+(height-1)*gap;}
 }
 final int cols,rows;final List<Slot> slots;
 private TileGrid(int c,int r,List<Slot> s){cols=c;rows=r;slots=Collections.unmodifiableList(s);}
 static TileGrid pack(List<Workbench.Tile> tiles,int desired){
  int cols=Math.max(2,Math.min(8,desired));boolean[][] used=new boolean[tiles.size()*2+3][cols];
  ArrayList<Slot> list=new ArrayList<>();int cursor=0,rows=0;
  for(Workbench.Tile t:tiles){
   int w=t.spanW==2?2:1,h=t.spanH==2?2:1;boolean fit=false;int row=0,col=0;
   for(int pos=cursor;pos<used.length*cols;pos++){row=pos/cols;col=pos%cols;if(col+w>cols||row+h>used.length)continue;fit=true;
    for(int y=row;y<row+h;y++)for(int x=col;x<col+w;x++)if(used[y][x])fit=false;
    if(fit){cursor=pos+1;break;}
   }
   if(!fit)throw new IllegalStateException(UiLex.s("工作台占位超出边界"));
   for(int y=row;y<row+h;y++)for(int x=col;x<col+w;x++)used[y][x]=true;
   rows=Math.max(rows,row+h);list.add(new Slot(col,row,w,h));
  }
  return new TileGrid(cols,rows,list);
 }
 static TileGrid preview(List<Workbench.Tile> tiles,TileDragPlan drag,int desired){List<Workbench.Tile> next=new ArrayList<>(Collections.nCopies(tiles.size(),null));for(int i=0;i<tiles.size();i++)next.set(drag.previewSlot(i),tiles.get(i));return pack(next,desired);}
 int nearest(float x,float y,int uw,int uh,int gap){
  int nearest=-1;double best=Double.POSITIVE_INFINITY;
  for(int i=0;i<slots.size();i++){Slot s=slots.get(i);float left=s.left(uw,gap),top=s.top(uh,gap),right=left+s.pixelsW(uw,gap),bottom=top+s.pixelsH(uh,gap);if(x>=left&&x<=right&&y>=top&&y<=bottom)return i;double dx=x<left?left-x:x>right?x-right:0,dy=y<top?top-y:y>bottom?y-bottom:0,d=dx*dx+dy*dy;if(d<best){nearest=i;best=d;}}
  return nearest;
 }
}
