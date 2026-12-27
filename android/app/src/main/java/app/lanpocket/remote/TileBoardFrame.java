package app.lanpocket.remote;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import java.util.List;

/** The grid fits the parent's measured CONTENT width in physical pixels, not a configuration dp estimate. */
final class TileBoardFrame extends FrameLayout {
 interface LayoutObserver {void resized(TileBoardFrame board);}
 final List<Workbench.Tile> tiles;
 final int preferredCols,maxUnitPx,preferredGapPx,fixedHeightPx,minTouchPx;
 TileGrid packing;
 int unitPx=1,gapPx,unitHeightPx=1,offsetX,previewRows;
 private int lastWidth=-1,lastCols=-1,lastUnit=-1,lastGap=-1;
 LayoutObserver observer;
 TileBoardFrame(Context c,List<Workbench.Tile> tiles,int cols,int capDp,int gapDp,int fixedHeightDp){
  super(c);this.tiles=tiles;preferredCols=Math.max(2,cols);maxUnitPx=dp(capDp);preferredGapPx=dp(gapDp);fixedHeightPx=fixedHeightDp>0?dp(fixedHeightDp):0;minTouchPx=dp(48);
  packing=TileGrid.pack(tiles,preferredCols);setClipChildren(false);setClipToPadding(false);
 }
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 int logical(int px){return Math.max(1,Math.round(px/getResources().getDisplayMetrics().density));}
 int left(TileGrid.Slot slot){return offsetX+slot.left(unitPx,gapPx);}
 int top(TileGrid.Slot slot){return slot.top(unitHeightPx,gapPx);}
 int width(TileGrid.Slot slot){return slot.pixelsW(unitPx,gapPx);}
 int height(TileGrid.Slot slot){return slot.pixelsH(unitHeightPx,gapPx);}
 int nearest(float x,float y){return packing.nearest(x-offsetX,y,unitPx,unitHeightPx,gapPx);}
 void previewRows(int rows){if(previewRows!=rows){previewRows=rows;requestLayout();}}
 @Override protected void onMeasure(int ws,int hs){
  int available=View.MeasureSpec.getSize(ws);
  if(View.MeasureSpec.getMode(ws)==View.MeasureSpec.UNSPECIFIED)available=Math.max(2,Math.min(getResources().getDisplayMetrics().widthPixels,preferredCols*maxUnitPx+(preferredCols-1)*preferredGapPx));
  available=Math.max(2,available);
  int cols=preferredCols;
  // Preserve three columns on normal phones, but repack in order if a very narrow floating
  // window cannot even fit the touch targets. Never extend off the edge to preserve columns.
  while(cols>2&&available<cols*minTouchPx+(cols-1)*preferredGapPx)cols--;
  int gap=Math.max(0,Math.min(preferredGapPx,(available-cols)/(cols-1)));
  int u=Math.max(1,Math.min(maxUnitPx,(available-(cols-1)*gap)/cols));
  int uh=fixedHeightPx>0?fixedHeightPx:u;
  int width=cols*u+(cols-1)*gap;
  if(cols!=packing.cols)packing=TileGrid.pack(tiles,cols);
  unitPx=u;gapPx=gap;unitHeightPx=uh;offsetX=Math.max(0,(available-width)/2);
  boolean changed=lastWidth!=available||lastCols!=cols||lastUnit!=u||lastGap!=gap;
  lastWidth=available;lastCols=cols;lastUnit=u;lastGap=gap;
  for(int i=0;i<Math.min(getChildCount(),packing.slots.size());i++){
   View v=getChildAt(i);FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)v.getLayoutParams();TileGrid.Slot s=packing.slots.get(i);
   lp.gravity=android.view.Gravity.TOP|android.view.Gravity.LEFT;lp.width=width(s);lp.height=height(s);lp.leftMargin=left(s);lp.topMargin=top(s);
  }
  if(changed&&observer!=null)observer.resized(this);
  int rows=Math.max(packing.rows,previewRows);int h=rows==0?0:rows*unitHeightPx+(rows-1)*gapPx;
  super.onMeasure(View.MeasureSpec.makeMeasureSpec(available,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
 }
}
