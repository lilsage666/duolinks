package app.lanpocket.remote;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.webkit.*;
import android.view.*;
import android.widget.*;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

/** Isolated renderer of the bundled, reviewed WebGL asset. No web content bridges to native. */
final class LampViewer extends FrameLayout {
 private static final String LOCAL="file:///android_asset/lamp-standalone.html";
 private WebView web;private TextView error;private boolean ready=false,paused=false,closed=false;
 private final boolean entrance;private final java.util.function.Consumer<Boolean> entranceReady;private boolean entranceTriggered=false;
 private float lastSent=Float.NaN;private boolean hasSent=false;private Float lux=null;private String appearance=null,lastAppearance=null;
 private long touchGeneration,hostActivityAt=-1,lastHostSent=-1;private boolean ambientMode=false;private Runnable ambientTouch;private boolean emotion=true,idleMotion=true;private Boolean sentEmotion=null,sentIdle=null;
 LampViewer(Context context){this(context,false,null);}
 LampViewer(Context context,boolean intro,java.util.function.Consumer<Boolean> callback){
  super(context);entrance=intro;entranceReady=callback;setClipToPadding(false);setContentDescription(UiLex.s("可拖动旋转的三维台灯"));
  error=new TextView(context);error.setTextColor(context instanceof MainActivity&&((MainActivity)context).darkTheme?0xffc4c5cc:0xff606065);error.setTextSize(14);error.setGravity(Gravity.CENTER);error.setVisibility(GONE);
  try {WebView w=new WebView(context);web=w;w.setBackgroundColor(Color.TRANSPARENT);w.setVerticalScrollBarEnabled(false);w.setHorizontalScrollBarEnabled(false);w.setOverScrollMode(View.OVER_SCROLL_NEVER);
  w.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
  WebSettings s=w.getSettings();if(Build.VERSION.SDK_INT>=29)w.setForceDarkAllowed(false);if(Build.VERSION.SDK_INT>=33)s.setAlgorithmicDarkeningAllowed(false);else if(Build.VERSION.SDK_INT>=29)s.setForceDark(WebSettings.FORCE_DARK_OFF);s.setJavaScriptEnabled(true);s.setJavaScriptCanOpenWindowsAutomatically(false);s.setSupportMultipleWindows(false);
  s.setAllowContentAccess(false);s.setAllowFileAccess(false);s.setAllowFileAccessFromFileURLs(false);s.setAllowUniversalAccessFromFileURLs(false);s.setBlockNetworkLoads(true);
  s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setDomStorageEnabled(false);s.setDatabaseEnabled(false);s.setGeolocationEnabled(false);
  s.setSaveFormData(false);s.setSupportZoom(false);s.setBuiltInZoomControls(false);s.setDisplayZoomControls(false);
  if(Build.VERSION.SDK_INT>=26)s.setSafeBrowsingEnabled(true);
  w.setDownloadListener((url,userAgent,contentDisposition,mimetype,contentLength)->{});
  w.setWebChromeClient(new WebChromeClient(){@Override public void onPermissionRequest(PermissionRequest request){request.deny();}});
  w.setWebViewClient(new WebViewClient(){
    @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest q){return true;}
    @Override public boolean shouldOverrideUrlLoading(WebView v,String q){return true;}
    @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
      String u=r.getUrl().toString();if(LOCAL.equals(u))return null;
      return new WebResourceResponse("text/plain","UTF-8",403,"Blocked",Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
    }
    @Override public void onPageFinished(WebView v,String url){if(closed||!LOCAL.equals(url))return;ready=true;sendAmbient();flushHostActivity();sendInteractionOptions();applyPaused();sendAppearance();if(entrance&&!entranceTriggered){entranceTriggered=true;v.evaluateJavascript("(function(){return !!(window.DuoLamp&&typeof window.DuoLamp.playEntrance==='function'&&window.DuoLamp.playEntrance({force:true}))})()",result->{if(entranceReady!=null&&!closed)entranceReady.accept("true".equals(result));});}v.evaluateJavascript("(function(){return typeof window.DuoLamp !== 'undefined' && typeof window.DuoLamp.setAppearance === 'function' && typeof window.DuoLamp.noteActivity === 'function'})()",value->{if(!"true".equals(value))fallback(UiLex.s("此设备无法加载三维台灯"));});}
    @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){if(r.isForMainFrame())fallback(UiLex.s("此设备暂无法显示三维台灯"));}
    @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail d){if(closed||web!=v)return true;ready=false;removeView(v);web=null;v.destroy();error.setText(UiLex.s("三维渲染不可用 · 照度仍可正常使用"));error.setVisibility(ambientMode?GONE:VISIBLE);return true;}
  });
  w.setOnLongClickListener(v->true);
  w.setOnTouchListener((v,e)->{int a=e.getActionMasked();if(a==MotionEvent.ACTION_DOWN)touchGeneration++;if(a==MotionEvent.ACTION_DOWN||a==MotionEvent.ACTION_POINTER_DOWN||a==MotionEvent.ACTION_MOVE)requestDisallowInterceptTouchEvent(true);if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL){requestDisallowInterceptTouchEvent(false);final long g=touchGeneration;final boolean cancel=a==MotionEvent.ACTION_CANCEL;
   w.post(()->{if(g==touchGeneration&&ready&&!paused&&!closed&&web==w)w.evaluateJavascript("if(window.DuoLamp&&window.DuoLamp.finishTouch){window.DuoLamp.finishTouch("+cancel+")}",null);});
  }return false;});
  addView(w,new FrameLayout.LayoutParams(-1,-1));
  addView(error,new FrameLayout.LayoutParams(-1,-1));
  w.loadUrl(LOCAL);
  }catch(RuntimeException e){if(web!=null){try{removeView(web);web.destroy();}catch(Exception ignored){}web=null;}if(error.getParent()==null)addView(error,new FrameLayout.LayoutParams(-1,-1));error.setText(UiLex.s("此设备暂不支持三维渲染 · 照度仍可正常使用"));error.setVisibility(VISIBLE);}
 }
 void setLux(float value){
  lux=Float.isFinite(value)&&value>=0&&value<=1000000?value:null;
  sendLux(false);
 }
 private void sendLux(boolean force){
  if(!ready||paused||closed||web==null)return;float v=lux==null?Float.NaN:lux;
  if(!force&&hasSent&&(Float.isNaN(v)&&Float.isNaN(lastSent)||Float.isFinite(v)&&Float.isFinite(lastSent)&&Math.abs(v-lastSent)<Math.max(.1f,Math.abs(lastSent)*.005f)))return;
  hasSent=true;lastSent=v;
  // Numeric input strictly finite/bounded or null; no external string interpolation or message bridge.
  String arg=lux==null?"null":Float.toString(lux);
  web.evaluateJavascript("if(window.DuoLamp){window.DuoLamp.setLux("+arg+")}",null);
 }
 void setAppearance(LampAppearance value){appearance=value.json();sendAppearance();}
 private void sendAppearance(){if(!ready||paused||closed||web==null||appearance==null||appearance.equals(lastAppearance))return;lastAppearance=appearance;web.evaluateJavascript("if(window.DuoLamp&&window.DuoLamp.setAppearance){window.DuoLamp.setAppearance("+appearance+")}",null);}
 void setInteraction(boolean emotionEnabled,boolean idleEnabled){emotion=emotionEnabled;idleMotion=idleEnabled;sendInteractionOptions();}
 private void sendInteractionOptions(){if(!ready||closed||web==null)return;boolean changeA=sentEmotion==null||sentEmotion!=emotion,changeB=sentIdle==null||sentIdle!=idleMotion;if(!changeA&&!changeB)return;sentEmotion=emotion;sentIdle=idleMotion;
  web.evaluateJavascript("if(window.DuoLamp&&typeof window.DuoLamp.setEmotionEnabled==='function'&&typeof window.DuoLamp.setIdleEnabled==='function'){window.DuoLamp.setEmotionEnabled("+emotion+");window.DuoLamp.setIdleEnabled("+idleMotion+")}",null);}
 void setAmbient(boolean on){if(ambientMode==on)return;touchGeneration++;ambientMode=on;sendAmbient();if(error!=null){if(on)error.setVisibility(GONE);else if(error.getText().length()>0&&!renderReady())error.setVisibility(VISIBLE);}}
 void setAmbientTouch(Runnable action){ambientTouch=action;}
 private void sendAmbient(){if(ready&&web!=null&&!closed)web.evaluateJavascript("if(window.DuoLamp&&window.DuoLamp.setAmbientMode){window.DuoLamp.setAmbientMode("+ambientMode+")}",null);}
 boolean renderReady(){return ready&&!closed&&web!=null&&web.getVisibility()==View.VISIBLE;}
 boolean activeViewport(){return ready&&!paused&&!closed&&web!=null&&web.getVisibility()==View.VISIBLE&&isShown();}
 void noteHostActivity(long at){if(at<0||closed||at<=hostActivityAt)return;hostActivityAt=at;flushHostActivity();}
 private void flushHostActivity(){if(!ready||closed||paused||web==null||!isShown()||hostActivityAt<0||hostActivityAt<=lastHostSent)return;long age=Math.max(0,Math.min(24*3600000L,android.os.SystemClock.elapsedRealtime()-hostActivityAt));lastHostSent=hostActivityAt;web.evaluateJavascript("if(window.DuoLamp&&window.DuoLamp.noteHostActivity){window.DuoLamp.noteHostActivity("+age+")}",null);}
 void noteActivity(){if(activeViewport())web.evaluateJavascript("if(window.DuoLamp&&window.DuoLamp.noteActivity){window.DuoLamp.noteActivity()}",null);}
 void reactBrightness(){
  if(ready&&!paused&&!closed&&web!=null)web.evaluateJavascript("if(window.DuoLamp){window.DuoLamp.react('brightness')}",null);
 }
 void viewport(boolean pageVisible){Rect r=new Rect();boolean seen=pageVisible&&isShown()&&getGlobalVisibleRect(r)&&r.height()>12;setPaused(!seen);if(seen)flushHostActivity();}
 void setPaused(boolean pause){if(paused==pause)return;if(pause)touchGeneration++;paused=pause;applyPaused();}
 private void applyPaused(){
  if(closed||web==null||web.getVisibility()!=View.VISIBLE)return;
  if(!paused){web.onResume();flushHostActivity();}
  if(ready)web.evaluateJavascript("if(window.DuoLamp){window.DuoLamp.setPaused("+Boolean.toString(paused)+")}",null);
  if(paused)web.onPause();else{sendAppearance();if(appearance==null)sendLux(true);}
 }
 @Override public boolean dispatchTouchEvent(MotionEvent event){if(ambientTouch!=null)ambientTouch.run();return super.dispatchTouchEvent(event);}
 private void fallback(String message){
  if(closed)return;ready=false;paused=true;if(entrance&&entranceReady!=null)entranceReady.accept(false);error.setText(message);error.setVisibility(ambientMode?GONE:VISIBLE);if(web!=null){web.setVisibility(GONE);web.onPause();}
 }
 void dispose(){
  if(closed)return;touchGeneration++;closed=true;ready=false;WebView w=web;web=null;if(w==null)return;try{w.stopLoading();w.evaluateJavascript("if(window.DuoLamp){window.DuoLamp.dispose()}",null);w.onPause();w.clearHistory();removeView(w);w.destroy();}catch(Exception ignored){}
 }
}
