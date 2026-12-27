package app.lanpocket.remote;
import android.app.*;import android.graphics.*;import android.os.*;import android.view.*;import android.widget.*;import java.io.*;import java.util.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;import org.robolectric.shadows.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=Application.class) @LooperMode(LooperMode.Mode.PAUSED) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class V0913DeleteNative {
 ActivityController<V0915QueuedNative.Fake> c;V0915QueuedNative.Fake a;
 Workbench.Tile tile(String name,String key,int w,int h){return new Workbench.Tile("key",name,Collections.singletonList(key),w,h);}
 void start(boolean clear)throws Exception{c=Robolectric.buildActivity(V0915QueuedNative.Fake.class);a=c.get();if(clear){Pair.prefs(a).edit().clear().apply();a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").apply();SyncIntent.stop(a);UiLanguage.set(a,"zh");}c.create().start().resume().visible().windowFocusChanged(true);a.page=2;a.editing=false;a.online=true;a.remote=true;a.showPanel();}
 @After public void close(){if(c!=null)c.pause().stop().destroy();}
 void display(int width,int height){View root=a.getWindow().getDecorView();root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));root.layout(0,0,width,height);a.cancelVisualMotion();}
 Button find(View root,String label){if(root instanceof Button&&((Button)root).getText().toString().equals(label))return (Button)root;if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int i=0;i<g.getChildCount();i++){Button b=find(g.getChildAt(i),label);if(b!=null)return b;}}return null;}
 Button tileButton(Workbench.Tile tile){for(Map.Entry<Button,Workbench.Tile> e:a.tileViews.entrySet())if(e.getValue()==tile)return e.getKey();throw new AssertionError("Missing tile");}
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
 void press(AlertDialog d,int which){d.getButton(which).performClick();idle();}
 AlertDialog latest(){idle();AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();Assert.assertNotNull(d);Assert.assertTrue(d.isShowing());return d;}
 AlertDialog edit(Workbench.Tile tile){tileButton(tile).performClick();AlertDialog d=latest();Assert.assertEquals("Size/reorder options unchanged",6,d.getListView().getCount());Button del=d.getButton(AlertDialog.BUTTON_NEUTRAL);Assert.assertEquals("删除组件",del.getText().toString());Assert.assertTrue(del.getMinHeight()>=a.dp(48));Assert.assertEquals(a.dangerText(),del.getCurrentTextColor());return d;}
 AlertDialog confirmDeletion(Workbench.Tile tile){AlertDialog d=edit(tile);press(d,AlertDialog.BUTTON_NEUTRAL);AlertDialog confirmation=latest();Assert.assertNotSame(d,confirmation);Assert.assertEquals("删除",confirmation.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());Assert.assertTrue(confirmation.getButton(AlertDialog.BUTTON_POSITIVE).getMinHeight()>=a.dp(48));Assert.assertTrue(a.tiles.contains(tile));return confirmation;}
 void preview(AlertDialog dialog,String name,int width,int height)throws Exception{View v=dialog.getWindow().getDecorView();v.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.AT_MOST));int h=v.getMeasuredHeight();v.layout(0,0,width,h);Button delete=dialog.getButton(AlertDialog.BUTTON_NEUTRAL);if(delete!=null&&delete.getVisibility()==View.VISIBLE){Assert.assertTrue(delete.getHeight()>=a.dp(48));int[] p=new int[2],q=new int[2];delete.getLocationInWindow(p);v.getLocationInWindow(q);Assert.assertTrue(p[1]-q[1]>=0&&p[1]-q[1]+delete.getHeight()<=h);}
  String dir=System.getProperty("duo.preview.dir");if(dir!=null){Bitmap image=Bitmap.createBitmap(width,h,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(image);canvas.drawColor(0xfff0eeeb);v.draw(canvas);try(FileOutputStream out=new FileOutputStream(new File(dir,name))){image.compress(Bitmap.CompressFormat.PNG,100,out);}image.recycle();}
 }
 @Test @Config(qualifiers="w320dp-h480dp-notnight-mdpi") public void visibleNarrowDeleteOnlySelectedAndCancel()throws Exception{
  start(true);Workbench.Tile one=tile("Enter","enter",1,1),large=tile("Esc","escape",2,2),keep=tile("Tab","tab",1,1);a.tiles=new ArrayList<>(Arrays.asList(one,large,keep));a.saveTiles();a.showPanel();display(320,480);
  Button editing=find(a.body,"编辑");Assert.assertNotNull(editing);editing.performClick();Assert.assertTrue(a.editing);display(320,480);
  AlertDialog d=edit(large);preview(d,"delete-editor-320.png",300,460);press(d,AlertDialog.BUTTON_NEGATIVE);Assert.assertEquals(3,a.tiles.size());
  d=confirmDeletion(large);preview(d,"delete-confirm-320.png",300,460);press(d,AlertDialog.BUTTON_NEGATIVE);Assert.assertEquals(3,a.tiles.size());
  d=confirmDeletion(large);press(d,AlertDialog.BUTTON_POSITIVE);Assert.assertEquals(Arrays.asList(one,keep),a.tiles);Assert.assertEquals(2,Workbench.load(a.getPreferences(0).getString("workbench_tiles",null)).size());Assert.assertEquals(0,a.sends.get());
  display(320,480);AlertDialog resize=edit(one);resize.getListView().performItemClick(resize.getListView().getAdapter().getView(1,null,resize.getListView()),1,1);idle();Assert.assertEquals(1,a.tiles.get(0).spanW);Assert.assertEquals(2,a.tiles.get(0).spanH);Assert.assertEquals(0,a.sends.get());
 }
 @Test @Config(qualifiers="w360dp-h720dp-notnight-mdpi") public void lastTileEmptyPersistsOnReopenAndStaleConfirmationDenied()throws Exception{
  start(true);Workbench.Tile only=tile("Enter","enter",1,1);a.tiles=new ArrayList<>(Collections.singletonList(only));a.saveTiles();a.showPanel();find(a.body,"编辑").performClick();display(360,720);
  AlertDialog stale=confirmDeletion(only);a.page=0;a.editing=false;press(stale,AlertDialog.BUTTON_POSITIVE);Assert.assertEquals(1,a.tiles.size());Assert.assertEquals(0,a.sends.get());
  a.page=2;a.editing=true;a.showPanel();display(360,720);a.idle=true;a.showTileEditor(0);Assert.assertFalse("AOD must not allow editor",ShadowAlertDialog.getLatestAlertDialog().isShowing());a.idle=false;
  AlertDialog d=confirmDeletion(only);press(d,AlertDialog.BUTTON_POSITIVE);Assert.assertTrue(a.tiles.isEmpty());Assert.assertEquals("[]",a.getPreferences(0).getString("workbench_tiles","missing"));Assert.assertEquals(0,a.sends.get());
  c.pause().stop().destroy();c=null;start(false);display(360,720);Assert.assertTrue(a.tiles.isEmpty());Assert.assertNotNull(find(a.body,"添加工作台组件"));Assert.assertEquals("[]",a.getPreferences(0).getString("workbench_tiles","missing"));Assert.assertEquals(0,a.sends.get());
 }
}
