package app.lanpocket.remote;
import java.util.List;
/** Preview is non-mutating. Only a valid drop commits one move. */
final class TileDragPlan {
 final int count,from;private int target;private boolean ended=false;
 TileDragPlan(int count,int from){if(count<1||from<0||from>=count)throw new IllegalArgumentException("invalid drag");this.count=count;this.from=from;target=from;}
 int target(){return target;}
 boolean hover(int to){if(ended||to<0||to>=count)return false;boolean changed=target!=to;target=to;return changed;}
 int previewSlot(int original){if(original==from)return target;if(from<target&&original>from&&original<=target)return original-1;if(from>target&&original>=target&&original<from)return original+1;return original;}
 boolean drop(List<Workbench.Tile> tiles,int to){if(ended||to<0||to>=count||tiles.size()!=count)return false;target=to;ended=true;return Workbench.move(tiles,from,to);}
 void cancel(){ended=true;}
 static int edgeDirection(float y,int height,int threshold){if(height<=0||threshold<=0)return 0;if(y<threshold)return -1;if(y>height-threshold)return 1;return 0;}
}
