package app.lanpocket.remote;
import android.app.*;import android.content.res.Configuration;import android.graphics.*;import android.os.*;import android.view.*;import android.widget.*;import java.util.*;import java.io.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=Application.class) @LooperMode(LooperMode.Mode.PAUSED) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class V0913GridNative {
 ActivityController<V0915AodLargeNative.Fake> c;V0915AodLargeNative.Fake a;
 void start(int width,int height,float scale)throws Exception{c=Robolectric.buildActivity(V0915AodLargeNative.Fake.class);a=c.get();Configuration cfg=new Configuration(a.getResources().getConfiguration());cfg.fontScale=scale;a.getResources().updateConfiguration(cfg,a.getResources().getDisplayMetrics());a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putBoolean("always_on",true).putString("sound_profile","off").apply();Pair.prefs(a).edit().clear().apply();SyncIntent.stop(a);UiLanguage.set(a,"zh");c.create().start().resume().visible().windowFocusChanged(true);a.tiles=Workbench.template91();a.page=2;a.online=a.remote=a.ready=true;a.showPanel();layout(width,height);}
 @After public void stop(){if(c!=null)c.pause().stop().destroy();}
 void layout(int w,int h){View root=a.getWindow().getDecorView();root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);a.cancelVisualMotion();}
 void check(TileBoardFrame board){Assert.assertTrue(board.getWidth()>0);int n=board.getChildCount(),left=Integer.MAX_VALUE,right=0;Assert.assertEquals(a.tiles.size(),n);
  for(int i=0;i<n;i++){View cell=board.getChildAt(i);TileGrid.Slot slot=board.packing.slots.get(i);Assert.assertEquals(board.left(slot),cell.getLeft());Assert.assertEquals(board.width(slot),cell.getWidth());Assert.assertEquals(board.top(slot),cell.getTop());Assert.assertTrue("right border clipped "+i+" "+cell.getRight()+"/"+board.getWidth(),cell.getRight()<=board.getWidth());Assert.assertTrue(cell.getLeft()>=0&&cell.getBottom()<=board.getHeight());Assert.assertEquals(i,board.nearest(cell.getLeft()+cell.getWidth()/2f,cell.getTop()+cell.getHeight()/2f));left=Math.min(left,cell.getLeft());right=Math.max(right,cell.getRight());}
  if(n>0){Assert.assertTrue("asymmetric left/right margins",Math.abs(left-(board.getWidth()-right))<=1);Assert.assertTrue(board.packing.cols>=2);}
 }
 void save(String label,TileBoardFrame board)throws Exception{String dir=System.getProperty("duo.preview.dir");if(dir==null)return;int width=board.getWidth()+30,height=Math.min(board.getHeight()+18,1000);Bitmap bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(bitmap);canvas.drawColor(a.idle?Color.BLACK:0xfff5f4f2);canvas.translate(15,9);board.draw(canvas);try(FileOutputStream out=new FileOutputStream(new File(dir,label+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}bitmap.recycle();}
 void scenario(int w,int h,float scale,String label,boolean narrowInsets,boolean preview)throws Exception{
  start(w,h,scale);if(narrowInsets){a.root.setPadding(7,0,15,0);layout(w,h);}String template=Workbench.save(a.tiles);check(a.whiteGrid);Assert.assertTrue(a.whiteGrid.getWidth()<=a.body.getWidth()-a.body.getPaddingLeft()-a.body.getPaddingRight());if(w>=320)Assert.assertEquals(3,a.whiteCols);if(preview)save("grid-"+label+"-normal",a.whiteGrid);
  a.editing=true;a.showPanel();layout(w,h);check(a.whiteGrid);if(preview)save("grid-"+label+"-edit",a.whiteGrid);a.editing=false;a.showPanel();layout(w,h);check(a.whiteGrid);Assert.assertEquals(template,Workbench.save(a.tiles));
  a.showAmbient();Assert.assertTrue(a.idle);layout(w,h);
  for(int i=0;i<9;i++){a.positionAmbient(i);layout(w,h);a.positionAmbient(i);TileBoardFrame grid=(TileBoardFrame)a.ambientBoard.getChildAt(0);check(grid);Assert.assertTrue(grid.getWidth()<=a.ambientBoard.getWidth());Assert.assertTrue(a.ambientGroup.getTranslationX()>=0&&a.ambientGroup.getTranslationX()+a.ambientGroup.getWidth()<=w);}
  if(preview)save("grid-"+label+"-aod",(TileBoardFrame)a.ambientBoard.getChildAt(0));Assert.assertEquals(template,Workbench.save(a.tiles));Assert.assertEquals(0,a.clicks);
 }
 @Test @Config(qualifiers="w320dp-h640dp-notnight-mdpi") public void narrow320()throws Exception{scenario(320,640,1.2f,"320",true,true);}
 @Test @Config(qualifiers="w360dp-h810dp-notnight-mdpi") public void phone360()throws Exception{scenario(360,810,1f,"360",false,true);}
 @Test @Config(qualifiers="w390dp-h844dp-notnight-mdpi") public void bigText390()throws Exception{scenario(390,844,1.4f,"390",false,false);}
 @Test @Config(qualifiers="w640dp-h360dp-land-notnight-mdpi") public void landscape()throws Exception{scenario(640,360,1f,"landscape",true,false);}
 @Test @Config(qualifiers="w210dp-h300dp-notnight-mdpi") public void floatingWindow()throws Exception{scenario(210,300,1f,"floating",false,false);}
 @Test @Config(qualifiers="w400dp-h950dp-344dpi") public void physicalPixelRounding()throws Exception{scenario(860,2048,1.2f,"860px",true,true);}
}
