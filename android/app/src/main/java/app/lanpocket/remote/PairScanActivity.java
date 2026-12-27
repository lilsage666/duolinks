package app.lanpocket.remote;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.hardware.Camera;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.Gravity;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.IOException;
import java.util.List;

/** An isolated, explicitly opened, foreground-only camera QR scanner.
 * Camera frames exist only in RAM and are never logged, stored or transmitted. */
@SuppressWarnings("deprecation")
public final class PairScanActivity extends Activity implements SurfaceHolder.Callback {
 static final int REQUEST_SCAN=194;
 static final String EXTRA_INVITE="app.lanpocket.remote.PAIR_INVITE",EXTRA_PASTE="app.lanpocket.remote.PAIR_PASTE";
 private static final int CAMERA_PERMISSION=195;
 private volatile boolean resumed,complete,requesting;
 private volatile int generation;
 private volatile SurfaceHolder surface;
 private SurfaceHolder requestedSurface;
 private ScanPreviewGeometry.PreviewFrame previewFrame;
 private LinearLayout controls,content;
 private Button pasteButton,cancelButton;
 private HandlerThread workerThread;
 private Handler worker;
 private Camera camera; // Worker-thread ownership only.
 private int cameraId=-1,frameW,frameH;
 private long lastFrame;
 private boolean frontRequested;
 private TextView message;
 private Button switcher;
 private String ui(String zh,String en){return UiLex.english?en:zh;}
 private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  requesting=state!=null&&state.getBoolean("cameraRequested",false);
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE|WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  setResult(RESULT_CANCELED);
  content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);
  content.setPadding(dp(24),dp(16),dp(24),dp(16));content.setBackgroundColor(Color.rgb(21,24,27));
  TextView title=new TextView(this);title.setText(ui("扫码连接","Scan to connect"));title.setTextColor(Color.WHITE);title.setTextSize(26);title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);title.setPadding(0,0,0,dp(16));content.addView(title);
  previewFrame=new ScanPreviewGeometry.PreviewFrame(this);previewFrame.setBackgroundColor(Color.BLACK);
  SurfaceView preview=new SurfaceView(this);preview.getHolder().addCallback(this);
  View guide=new View(this);android.graphics.drawable.GradientDrawable border=new android.graphics.drawable.GradientDrawable();border.setColor(Color.TRANSPARENT);border.setStroke(dp(2),Color.WHITE);border.setCornerRadius(dp(16));guide.setBackground(border);
  guide.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);previewFrame.setViews(preview,guide);
  content.addView(previewFrame,new LinearLayout.LayoutParams(-1,0,1f));
  message=new TextView(this);message.setPadding(0,dp(16),0,dp(16));message.setTextColor(Color.WHITE);message.setTextSize(15);message.setGravity(Gravity.CENTER);message.setText(ui("扫描电脑端 duolinks 配对二维码","Scan the duolinks pairing QR on your PC"));content.addView(message);
  controls=new LinearLayout(this);
  switcher=scanButton();switcher.setText(ui("切换摄像头","Switch camera"));switcher.setOnClickListener(v->{frontRequested=!frontRequested;restart();});
  pasteButton=scanButton();pasteButton.setText(ui("粘贴配对信息","Paste invitation"));pasteButton.setOnClickListener(v->paste());content.addView(controls);
  cancelButton=scanButton();cancelButton.setText(ui("取消","Cancel"));cancelButton.setOnClickListener(v->finish());configureControls();
  setContentView(content);
  if(!getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)){
   DeviceCompatibility.event("NO_CAMERA");message.setText(ui("设备无摄像头，可粘贴配对信息。","No camera available. Paste an invitation instead."));switcher.setEnabled(false);
  }
 }
 private void configureControls(){Configuration c=getResources().getConfiguration();boolean shortScreen=c.screenHeightDp<460&&c.screenWidthDp>=460;controls.removeAllViews();if(cancelButton.getParent()==content)content.removeView(cancelButton);controls.setOrientation(!shortScreen&&(c.screenWidthDp<350||c.fontScale>1.2f)?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);addControl(controls,switcher);addControl(controls,pasteButton);if(shortScreen){addControl(controls,cancelButton);message.setPadding(0,dp(8),0,dp(8));}else{LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.topMargin=dp(8);content.addView(cancelButton,cp);message.setPadding(0,dp(16),0,dp(16));}}
 private Button scanButton(){Button b=new Button(this);b.setAllCaps(false);b.setTextSize(15);b.setTextColor(0xfff4f4f6);b.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setPadding(dp(12),dp(8),dp(12),dp(8));b.setStateListAnimator(null);android.graphics.drawable.GradientDrawable surface=new android.graphics.drawable.GradientDrawable();surface.setColor(0xff33363b);surface.setCornerRadius(dp(24));surface.setStroke(dp(1),0xff656a70);b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x30ffffff),surface,null));return b;}
 private void addControl(LinearLayout row,Button b){boolean stacked=row.getOrientation()==LinearLayout.VERTICAL;LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(stacked?-1:0,-2,stacked?0:1);if(row.getChildCount()>0){if(stacked)p.topMargin=dp(8);else p.leftMargin=dp(8);}row.addView(b,p);}
 @Override protected void onSaveInstanceState(Bundle out){out.putBoolean("cameraRequested",requesting);super.onSaveInstanceState(out);}
 @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);configureControls();if(resumed&&checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)restart();}
 @Override protected void onStart(){super.onStart();AppVisibility.start(this);}
 @Override protected void onStop(){AppVisibility.stop(this);super.onStop();}
 @Override protected void onResume(){super.onResume();resumed=true;maybeStart();}
 @Override protected void onPause(){resumed=false;shutdownCamera();super.onPause();}
 @Override protected void onDestroy(){resumed=false;shutdownCamera();if(workerThread!=null){workerThread.quitSafely();workerThread=null;}super.onDestroy();}
 private boolean hasCamera(){return getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY);}
 private void maybeStart(){
  if(!resumed||complete||!hasCamera())return;
  if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
   if(!requesting){requesting=true;requestPermissions(new String[]{Manifest.permission.CAMERA},CAMERA_PERMISSION);}return;
  }
  restart();
 }
 @Override public void onRequestPermissionsResult(int req,String[] perms,int[] grants){
  super.onRequestPermissionsResult(req,perms,grants);if(req!=CAMERA_PERMISSION)return;
  if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED){requesting=false;maybeStart();}
  else{requesting=true;DeviceCompatibility.event("CAMERA_PERMISSION_DENIED");message.setText(ui("未授权摄像头。可粘贴配对信息。","Camera permission denied. Paste an invitation instead."));switcher.setEnabled(false);}
 }
 @Override public void surfaceCreated(SurfaceHolder h){surface=h;if(resumed&&checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)restart();}
 @Override public void surfaceChanged(SurfaceHolder h,int format,int w,int height){surface=h;if(requestedSurface!=h&&resumed&&checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)restart();}
 @Override public void surfaceDestroyed(SurfaceHolder h){surface=null;shutdownCamera();}
 private boolean live(int gen){return resumed&&!complete&&generation==gen;}
 private void shutdownCamera(){requestedSurface=null;generation++;if(worker!=null)worker.post(this::release);}
 private void restart(){
  if(!resumed||complete||checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED||surface==null||!surface.getSurface().isValid())return;
  if(workerThread==null){workerThread=new HandlerThread("duolinks-local-qr");workerThread.start();worker=new Handler(workerThread.getLooper());}
  int gen=++generation;SurfaceHolder h=surface;requestedSurface=h;boolean front=frontRequested;int rotation=getWindowManager().getDefaultDisplay().getRotation(),vw=previewFrame.getWidth(),vh=previewFrame.getHeight();
  worker.post(()->{release();if(live(gen)&&h!=null&&h.getSurface().isValid())open(gen,h,front,rotation,vw,vh);});
 }
 private void release(){
  Camera c=camera;camera=null;cameraId=-1;
  if(c!=null){try{c.setPreviewCallback(null);}catch(RuntimeException ignored){}try{c.stopPreview();}catch(RuntimeException ignored){}try{c.release();}catch(RuntimeException ignored){}}
 }
 private int chooseCamera(boolean front){
  int count=Camera.getNumberOfCameras(),fallback=-1;
  for(int i=0;i<count;i++){Camera.CameraInfo info=new Camera.CameraInfo();Camera.getCameraInfo(i,info);if(fallback<0)fallback=i;if(info.facing==(front?Camera.CameraInfo.CAMERA_FACING_FRONT:Camera.CameraInfo.CAMERA_FACING_BACK))return i;}return fallback;
 }
 private void open(int gen,SurfaceHolder h,boolean front,int rotation,int viewportW,int viewportH){
  try{
   int id=chooseCamera(front);if(id<0)throw new IOException("No camera");
   Camera c=Camera.open(id);camera=c;cameraId=id;
   if(!live(gen)){release();return;}
   Camera.CameraInfo info=new Camera.CameraInfo();Camera.getCameraInfo(id,info);
   int degrees=rotation==Surface.ROTATION_90?90:rotation==Surface.ROTATION_180?180:rotation==Surface.ROTATION_270?270:0;
   int display=ScanPreviewGeometry.rotation(info.orientation,degrees,info.facing==Camera.CameraInfo.CAMERA_FACING_FRONT);
   Camera.Parameters p=c.getParameters();Camera.Size best=null;double rank=Double.POSITIVE_INFINITY;
   List<Camera.Size> sizes=p.getSupportedPreviewSizes();
   if(sizes!=null)for(Camera.Size size:sizes){double score=ScanPreviewGeometry.rank(size.width,size.height,display,viewportW,viewportH);if(score<rank){best=size;rank=score;}}
   if(best==null)throw new IOException("No bounded preview");
   p.setPreviewSize(best.width,best.height);p.setPreviewFormat(android.graphics.ImageFormat.NV21);
   List<String> focus=p.getSupportedFocusModes();if(focus!=null&&focus.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
   c.setParameters(p);Camera.Size actual=c.getParameters().getPreviewSize();frameW=actual.width;frameH=actual.height;
   final int fw=frameW,fh=frameH;runOnUiThread(()->{if(live(gen))previewFrame.setCameraGeometry(fw,fh,display);});
   c.setDisplayOrientation(display);c.setPreviewDisplay(h);c.startPreview();
   if(!live(gen)){release();return;}
   report(gen,ui("扫描电脑端 duolinks 配对二维码","Scan the duolinks pairing QR on your PC"));
   final boolean multi=Camera.getNumberOfCameras()>1;
   runOnUiThread(()->{if(live(gen))switcher.setEnabled(multi);});
   lastFrame=0;frame(gen,c);worker.postDelayed(()->{if(live(gen)&&lastFrame==0)report(gen,ui("尚未收到摄像头画面，可选择粘贴。","No camera frame yet. You can paste an invitation."));},6000);
  }catch(Exception e){release();report(gen,ui("无法使用摄像头，可粘贴配对信息。","Camera unavailable. Paste an invitation instead."));}
 }
 private void frame(int gen,Camera c){
  if(!live(gen)||camera!=c)return;
  try{c.setOneShotPreviewCallback((bytes,source)->{
   if(!live(gen)||camera!=source)return;
   lastFrame=android.os.SystemClock.elapsedRealtime();
   String text=null;
   try{text=InviteScanData.decodeGuided(bytes,frameW,frameH);}catch(Exception ignored){}
   if(text!=null){
    try {
     InviteScanData data=InviteScanData.parse(text);
     runOnUiThread(()->{if(live(gen)){complete=true;shutdownCamera();setResult(RESULT_OK,new Intent().putExtra(EXTRA_INVITE,data.text));finish();}});return;
    }catch(Exception invalid){report(gen,ui("不是有效的 duolinks 配对码，请重试或粘贴。","Not a valid duolinks pairing QR. Try again or paste."));}
   }
   worker.postDelayed(()->frame(gen,c),180);
  });}catch(RuntimeException e){release();report(gen,ui("摄像头已停止，可粘贴配对信息。","Camera stopped. Paste an invitation instead."));}
 }
 private void report(int gen,String text){runOnUiThread(()->{if(live(gen))message.setText(text);});}
 private void paste(){complete=true;shutdownCamera();setResult(RESULT_CANCELED,new Intent().putExtra(EXTRA_PASTE,true));finish();}
}
