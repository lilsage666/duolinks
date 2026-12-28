package app.lanpocket.remote;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.hardware.*;
import android.location.*;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.text.SimpleDateFormat;
import org.json.JSONObject;

public class MainActivity extends Activity implements SensorEventListener {
 int BG=0xfff5f5f7,CARD=0x00ffffff,INK=0xff191919,MUTED=0xff606065,TEAL=0xffdedede,DARK=0xff202020,RED=0xffe1e1e1,GLASS=0xfff2f2f2;
 String skinId="original";SkinPalette skin=new SkinPalette(0,false);
 boolean darkTheme=false,systemNight=false,themePending=false;String themeMode="system";
 Typeface regular=Typeface.DEFAULT,bold=Typeface.DEFAULT_BOLD;
 Button copyButton,luxButton,coverButton;List<Workbench.Tile> tiles=new ArrayList<>();volatile Workbench.Catalogue catalogue=new Workbench.Catalogue(null);
 TileBoardFrame whiteGrid;TileGrid whitePacking;int whiteUnit,whiteGap,whiteCols;final Map<Button,Workbench.Tile> tileViews=new LinkedHashMap<>();final Map<Integer,View> dragSlots=new LinkedHashMap<>();final Map<Integer,Point> dragOrigins=new HashMap<>();TileDragPlan dragPlan;ScrollView workbenchScroll;boolean dragActive=false;int dragScroll=0;float dragPointerX,dragPointerY;volatile boolean editing=false;boolean workbenchFetch=false,workbenchBusy=false,dialEnabled=true,hapticEnabled=true;String soundProfile="thock";int soundLevel=100,hapticLevel=50,workbenchSize=1,aodBrightness=5;boolean lampEmotion=true,lampIdle=true;volatile boolean lampForeground=false;final LampActivityGate lampActivityGate=new LampActivityGate();final SoundProfile.Dial dialSound=new SoundProfile.Dial();long lastCatalogue=0;TextView workbenchInfo;long observedLuxAck=0;
 UiEffects effects;Switch presenceSwitch;TextView presenceView;boolean updatingPresenceSwitch=false;long presencePendingUntil=0;PresenceProtocol.Status presenceStatus=new PresenceProtocol.Status(new JSONObject());TextView luxState,lampHint,voiceCaption;LampViewer lamp,entranceLamp;FrameLayout panelHost,lampSlot;
 static boolean introHandled=false;boolean needsIntro=false;long introGeneration=0;TextView recommendView,actualView,sensorModeView,manualLabel,manualValue,manualNotice,profileRange,comfortLabel,comfortAdvice,lightSourceView;View lightSyncDot;final LightSyncIndicator lightSyncIndicator=new LightSyncIndicator();ComfortGauge comfortGauge;Comfort displayComfort=Comfort.unknown();boolean displayLocalComfort;ImageButton ambientLamp;FrameLayout ambientLampHost;LinearLayout ambientMetrics;LampViewer ambientViewer;
 SeekBar manualSlider;Button resumeAuto,profileSave,profileReset,holdButton;TextView holdDetail,nightlyDetail;Button nightlySettings,nightlyCapture;Switch nightlyToggle;boolean updatingNightly,holdModernBusy;volatile int holdGeneration;final SeekBar[] offsets=new SeekBar[3];final TextView[] offsetValues=new TextView[3];
 boolean isDragging=false,manualDebounced=false,brightnessBusy=false,profileDirty=false,brightnessMissing=false;
 final BrightnessGesture brightnessGesture=new BrightnessGesture();int manualDraft=50,sliderMin=20,sliderMax=100;final int[] profileDraft={0,0,0};String localLightMessage="";
 final Runnable commitManual=()->{manualDebounced=false;}; volatile LightProtocol.Status lightStatus=new LightProtocol.Status(new JSONObject());
 final Map<String,TextView> sensorValues=new LinkedHashMap<>();final Map<String,RadioButton> primaryButtons=new LinkedHashMap<>();
 void loadFonts(){
   // Only use a font provided by the device; no Apple font files distributed.
   String[] existing={"/system/fonts/PingFangSC-Regular.otf","/system/fonts/PingFangSC-Regular.ttf","/system/fonts/PingFang.ttc","/product/fonts/PingFangSC-Regular.otf"};
   for(String f:existing)try{if(new java.io.File(f).isFile()){regular=Typeface.createFromFile(f);bold=Typeface.create(regular,Typeface.BOLD);return;}}catch(Exception ignored){}
   regular=Typeface.create("sans-serif",Typeface.NORMAL);bold=Typeface.create("sans-serif",Typeface.BOLD);
 }

 final Handler ui=new Handler(Looper.getMainLooper());
 final ExecutorService net=Executors.newSingleThreadExecutor(),statusNet=Executors.newSingleThreadExecutor(),voice=Executors.newSingleThreadExecutor(),brightnessNet=Executors.newSingleThreadExecutor(),wallpaperIo=Executors.newSingleThreadExecutor();
 volatile boolean visible=false; volatile boolean actionsEnabled=false;boolean actionBusy=false; volatile boolean shake=false; String shakeId="";long lastShake=0; float lastAccel=0;int impulse=0;long firstImpulse=0;
 volatile org.json.JSONArray actions=new org.json.JSONArray(); SensorManager sensorManager;Sensor accelSensor;final GestureEngine gestures=new GestureEngine();final Set<String> motionEnabled=new HashSet<>();final Map<String,String> motionBindings=new HashMap<>();boolean touchHeld=false;volatile long motionEpoch=0; 
 final LinkHealth statusHealth=new LinkHealth();LanApi.Config failingStatusPeer;boolean checkingConnection=false;volatile boolean alive=true,paired=false,online=false,remote=false,ready=false,pairBusy=false,statusBusy=false,keyBusy=false,transcribing=false,aod=false,idle=false;
 long lastTap,recStart,lastPoll,lastShift,lastKey;int page=0,lastMainPage=0;volatile int epoch=0;volatile long commandGeneration=0;
 boolean commandCurrent(int gen,long gate){return alive&&visible&&lampForeground&&online&&!pairBusy&&gen==epoch&&gate==commandGeneration&&(lastStatusAck<=0||SystemClock.elapsedRealtime()-lastStatusAck<15000)&&!Pair.authRequired(this);}
 void commandInvalidate(){commandGeneration++;}
 String status="",target="",result="",voiceState="";
 VoiceCapture capture;LanApi.Config recordingConfig;VoiceTarget recordingTarget;volatile boolean voicePreparing=false,followForeground=false;volatile long voiceGeneration=0;String foregroundApp="";
 LinearLayout root,body,layout; FrameLayout ambient;LinearLayout ambientGroup,ambientNav;TextView ambientLux,ambientPC,ambientConnection,ambientMessage,ambientRecording;Button ambientMinus,ambientPlus,ambientAuto,ambientSync;int shiftStep=0,ambientReturnPage=-1,ambientConfigWidth,ambientConfigHeight;ScrollView ambientBoard;boolean aodTouching=false,wasStopped=false;
 final AodPolicy.BlankTap blankTap=new AodPolicy.BlankTap();final Map<Button,Workbench.Tile> ambientTiles=new LinkedHashMap<>();float blankX,blankY;TextView statusView,foregroundView,feedbackView,voiceView,luxView,clockView,ambientClock,resultView;Button record;
 EditText host,port,token; boolean secondary91;TextView phoneSummary91;
 float originalBrightness;
 long aodLastWake=-1000;boolean aodAutoBrightness=true;AodLocalLight aodLocalLight;final AodBrightness aodCurve=new AodBrightness();
 final Runnable aodBrightnessTick=new Runnable(){public void run(){if(!idle||!visible||!lampForeground||!aodAutoBrightness||!aod)return;
  PowerManager pm=getSystemService(PowerManager.class);
  boolean saving=pm!=null&&pm.isPowerSaveMode();
  long now=SystemClock.elapsedRealtime();float lux=aodLocalLight==null?Float.NaN:aodLocalLight.value(now);
  applyAodWindow(aodCurve.update(lux,aodBrightness/100f,saving,now));
  ui.removeCallbacks(this);ui.postDelayed(this,aodCurve.moving(saving)?250:2000);
 }};
 void applyAodWindow(float value){WindowManager.LayoutParams p=getWindow().getAttributes();if(Math.abs(p.screenBrightness-value)>.001f){p.screenBrightness=value;getWindow().setAttributes(p);}}
 void stopAodLight(){ui.removeCallbacks(aodBrightnessTick);if(aodLocalLight!=null){aodLocalLight.stop();aodLocalLight=null;}}
 void startAodLight(){if(aodLocalLight!=null)return;
  aodCurve.reset(aodBrightness/100f,SystemClock.elapsedRealtime());aodLocalLight=new AodLocalLight(this,()->{long now=SystemClock.elapsedRealtime();if(now-aodLastWake>=250){aodLastWake=now;ui.removeCallbacks(aodBrightnessTick);ui.post(aodBrightnessTick);}});
  aodLocalLight.start();ui.removeCallbacks(aodBrightnessTick);ui.post(aodBrightnessTick);
 }
 boolean connectionNotice=true;final ConnectionEdge connectionEdge=new ConnectionEdge();NfcLaunchTag.Writer nfcWriter;AlertDialog nfcWriteDialog;
 final Runnable tick=new Runnable(){public void run(){if(!visible||!alive||!lampForeground)return;if(Pair.authRequired(MainActivity.this)&&online)authLost();long now=SystemClock.elapsedRealtime();
   if(capture!=null&&capture.complete())finishVoice(true);
   if(themePending&&applyThemeIfReady()){ui.postDelayed(this,500);return;}
   boolean protectedInput=protectedAod();if(protectedInput&&!idle)lastTap=now;if(AodPolicy.enter(aod,visible,idle,protectedInput,now,lastTap))showAmbient();
   if(idle&&!aodTouching&&!touchHeld&&!dragActive&&capture==null&&!voicePreparing&&!transcribing&&now-lastShift>=AodPolicy.SHIFT)shift();
   if(idle)refreshAmbient();
   long ack=LuxService.lastAck;if(ack>observedLuxAck){observedLuxAck=ack;if((page==0||idle)&&now-lastPoll>=1000&&!statusBusy)poll();}else if(ack==0)observedLuxAck=0;
   if(page==3&&!idle&&now-lastStatsPoll>30000)fetchStats(false);if(now-lastPoll>=(page==2&&!idle&&followForeground?1500:page==0||idle?2000:5000))poll();if((page==2||page==1)&&now-lastCatalogue>=5000)fetchWorkbench(false);
   refresh();ui.postDelayed(this,idle?2000:500);
 }};
 @Override public void onCreate(Bundle b){skinId=SkinPalette.id(getPreferences(0).getString("visual_skin","original"));themeMode=normalizeTheme(getPreferences(0).getString("theme_mode","system"));systemNight=night(getResources().getConfiguration());applyPalette(resolveTheme());super.onCreate(b);UiLanguage.sync(this);shownEnglish=UiLex.english;
  originalBrightness=getWindow().getAttributes().screenBrightness;loadFonts();if(!introHandled){needsIntro=getPreferences(0).getBoolean("launch_entrance",true);if(!needsIntro)introHandled=true;}
  silkOverride=getPreferences(0).getBoolean("silk_override",false);String backgroundMode=SilkMotion.mode(getPreferences(0).getString("background_mode","dynamic"));silkDynamic=getPreferences(0).getBoolean("silk_dynamic",!"static".equals(backgroundMode));if(!"wallpaper".equals(backgroundMode))backgroundMode=silkDynamic?"dynamic":"static";Bitmap savedWallpaper="wallpaper".equals(backgroundMode)?WallpaperStore.load(this):null;silk.select("wallpaper".equals(backgroundMode)&&savedWallpaper==null?"static":backgroundMode,savedWallpaper);connectionNotice=getPreferences(0).getBoolean("connection_notice",true);aod=getPreferences(0).getBoolean("always_on",true);aodBrightness=Math.max(2,Math.min(70,getPreferences(0).getInt("aod_brightness",5)));aodAutoBrightness=getPreferences(0).getBoolean("aod_auto_brightness",true);tiles=Workbench.savedOrTemplate(getPreferences(0).getString("workbench_tiles",null));getPreferences(0).edit().putBoolean("app_voice_v41_added",true).putBoolean("capture_v16_migrated",true).apply();soundProfile=SoundProfile.normalize(getPreferences(0).getString("sound_profile",getPreferences(0).getBoolean("effects",true)?"thock":"off"));dialEnabled=getPreferences(0).getBoolean("dial_sound",true);hapticEnabled=getPreferences(0).getBoolean("key_haptic",true);soundLevel=FeedbackLevel.clamp(getPreferences(0).getInt("sound_strength",100));hapticLevel=FeedbackLevel.clamp(getPreferences(0).getInt("haptic_strength",50));workbenchSize=LayoutPolicy.size(getPreferences(0).getInt("workbench_size",1));lampEmotion=getPreferences(0).getBoolean("lamp_emotion",true);lampIdle=getPreferences(0).getBoolean("lamp_idle",true);effects=new UiEffects(this);
  paired=Pair.prefs(this).contains("enc");page=SyncIntent.page(getPreferences(0).getInt("last_page",0));lastMainPage=SyncIntent.page(getPreferences(0).getInt("last_main_page",0));if(lastMainPage==1)lastMainPage=0;if(page==1)settingsExpanded=canonicalSection(getPreferences(0).getString("last_settings_group",""));if(!SyncIntent.hasLux(this)&&LuxService.running)SyncIntent.lux(this,true);shake=getPreferences(0).getBoolean("shake",false);shakeId=getPreferences(0).getString("shake_id","");sensorManager=getSystemService(SensorManager.class);loadGestures();
  getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
  // Remove old V1 audio cache; no durable recording in V2.
  for(String name:new String[]{"clip.partial","clip.m4a"})new java.io.File(getFilesDir(),name).delete();
  showPanel();
 }
 int screenWidth(){return getResources().getConfiguration().screenWidthDp;}
 int screenHeight(){return getResources().getConfiguration().screenHeightDp;}
 int outerSpace(){return LayoutPolicy.outer(screenWidth());}
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 GradientDrawable bg(int c,int r){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(r));return d;}
 final SilkMotion silk=new SilkMotion();long silkTime,silkLast;boolean wallpaperBusy,silkOverride;TextView silkState;
 Drawable glass(View v,boolean prominent,int radius){return new OpticalGlass.Lens(root,v,dp(radius),prominent,silk);}
 Drawable stableGlass(int radius,boolean active){return skin.index!=0?GlassPopup.surface(this,darkTheme,radius):GlassMaterial.surface(dp(radius),active,false);}
 Drawable autoPill(boolean active){int[] colors=darkTheme?(active?new int[]{0xffe5e6eb,0xffc7c9d0}:new int[]{0xff33353c,0xff292b31}):(active?new int[]{0xff303135,0xff26272a}:new int[]{0xffffffff,0xfffafafa});GradientDrawable shape=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,colors);shape.setCornerRadius(dp(24));shape.setStroke(dp(1),darkTheme?(active?0xffd6d7dd:0xff555760):active?0xff535459:0xffeeeeef);return new RippleDrawable(ColorStateList.valueOf(active?0x25ffffff:0x15333333),shape,null);}
 int selectedText(){return darkTheme?0xff18191c:Color.WHITE;}
 int dangerText(){return darkTheme?0xfff39a9e:0xffac4147;}
 String lastUiFault="";
 LampViewer parkedLamp;boolean panelMotionPending=false,ambientMotionPending=false;long visualGeneration=0;final List<View> fadingViews=new ArrayList<>();View slidingView;
 boolean visualMotionAllowed(){PowerManager p=getSystemService(PowerManager.class);return visible&&lampForeground&&hasWindowFocus()&&android.animation.ValueAnimator.areAnimatorsEnabled()&&!(p!=null&&p.isPowerSaveMode())&&!voiceInProgress()&&!lightStatus.calibrating&&!dragActive&&!isDragging&&!warmDragging;}
 void cancelVisualMotion(){for(TextView m:new TextView[]{luxView,recommendView,actualView,manualValue,warmRead})if(m instanceof MetricNumberView)((MetricNumberView)m).finish();visualGeneration++;for(View v:fadingViews){v.animate().cancel();v.setAlpha(1f);}fadingViews.clear();if(slidingView!=null){slidingView.setTranslationY(0);slidingView=null;}}
 void animateContent(View v,boolean slide){animateContent(v,slide,.55f);}
 void animateContent(View v,boolean slide,float startAlpha){if(v==null||!visualMotionAllowed())return;long gen=visualGeneration;fadingViews.add(v);v.setAlpha(startAlpha);if(slide){slidingView=v;v.setTranslationY(dp(6));}
  android.view.ViewPropertyAnimator a=v.animate().alpha(1f).setDuration(180).setInterpolator(new android.view.animation.PathInterpolator(.2f,0f,0f,1f));if(slide)a.translationY(0);a.start();
  ui.postDelayed(()->{if(gen!=visualGeneration)return;v.animate().cancel();v.setAlpha(1f);if(slide){v.setTranslationY(0);if(slidingView==v)slidingView=null;}fadingViews.remove(v);},200);
 }
 void parkMainLamp(){LampViewer old=lamp;lamp=null;if(old!=null){old.viewport(false);if(old.getParent() instanceof ViewGroup)((ViewGroup)old.getParent()).removeView(old);if(parkedLamp!=null&&parkedLamp!=old)parkedLamp.dispose();parkedLamp=old;}}
 void parkAmbientLamp(){LampViewer old=ambientViewer;ambientViewer=null;if(old!=null){old.setPaused(true);old.setAmbient(false);old.setAmbientTouch(null);old.setAlpha(1f);if(old.getParent() instanceof ViewGroup)((ViewGroup)old.getParent()).removeView(old);if(parkedLamp!=null&&parkedLamp!=old)parkedLamp.dispose();parkedLamp=old;}ambientLampHost=null;}
 void disposeMainLamp(){parkAmbientLamp();parkMainLamp();if(parkedLamp!=null){parkedLamp.dispose();parkedLamp=null;}}
 void rememberUiFault(RuntimeException e){String kind=e.getClass().getSimpleName();String location="";for(StackTraceElement x:e.getStackTrace())if(x.getClassName().startsWith("app.lanpocket.remote.")){location=x.getClassName().substring(x.getClassName().lastIndexOf('.')+1)+"."+x.getMethodName()+":"+x.getLineNumber();break;}lastUiFault=kind+" "+location;getPreferences(0).edit().putString("recent_ui_fault",lastUiFault).apply();}

 Drawable backdrop(){return OpticalGlass.background(silk);}
 void invalidateOptical(View v){if(v.getBackground() instanceof RippleDrawable||v.getBackground() instanceof OpticalGlass.Lens)v.invalidate();if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)invalidateOptical(g.getChildAt(i));}}
 TextView txt(String s,int size,int color,boolean strong){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setTypeface(strong?bold:regular);t.setPadding(0,dp(4),0,dp(4));return t;}
 void add(LinearLayout l,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);if(page==1&&!idle&&settingsBodies.containsValue(l)){if(v instanceof CompoundButton){v.setMinimumHeight(dp(56));v.setPadding(v.getPaddingLeft(),dp(8),v.getPaddingRight(),dp(8));}if(v instanceof Button||v instanceof Spinner){p.bottomMargin=dp(LayoutPolicy.SM);v.setMinimumHeight(dp(52));}}l.addView(v,p);}
 void gap(LinearLayout l,int n){l.addView(new View(this),new LinearLayout.LayoutParams(1,dp(n)));}
 LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setOrientation(0);return r;}
 void cell(LinearLayout r,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(8),dp(8),dp(8),dp(8));r.addView(v,p);}
 Drawable control(View v,int c,int radius){return new RippleDrawable(ColorStateList.valueOf(0x18333333),glass(v,c==TEAL,radius),null);}
 void floating(View v,int radius,float elevation){
  v.setBackground(glass(v,false,radius));v.setElevation(dp((int)elevation));
  v.setOutlineProvider(new ViewOutlineProvider(){@Override public void getOutline(View view,Outline outline){outline.setRoundRect(0,0,view.getWidth(),view.getHeight(),dp(radius));outline.setAlpha(.16f);}});
 }
 Button button(String s,int c,Runnable run){Button b=new Button(this);b.setSoundEffectsEnabled(false);b.setAllCaps(false);b.setText(s);b.setTextSize(15);b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));b.setMinHeight(dp(52));b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(12),dp(8),dp(12),dp(8));b.setTextColor(c==RED?dangerText():INK);b.setBackground(control(b,c,27));b.setStateListAnimator(null);b.setElevation(dp(3));b.setOutlineProvider(new ViewOutlineProvider(){@Override public void getOutline(View v,Outline o){o.setRoundRect(0,0,v.getWidth(),v.getHeight(),Math.min(v.getHeight()/2f,dp(29)));o.setAlpha(.14f);}});b.setOnClickListener(v->{noteLampUserActivity();if(!(b.getTag() instanceof String&&"tile".equals(b.getTag())))materialFeedback(b,"key_round");run.run();});return b;}
 static final String COMPATIBILITY="设备兼容性",BACKGROUND="后台连接",CONNECTION="连接与权限",CALIBRATION="光照与暖光",GESTURES="工作台与手势",APPEARANCE="应用外观",DISPLAY="常亮与离席",SOUND="台灯与音效",PRESENCE="离席氛围屏",ABOUT="高级与关于";
 static final String[] SECTION_NAMES={CONNECTION,CALIBRATION,GESTURES,APPEARANCE,DISPLAY,SOUND,COMPATIBILITY,ABOUT},SECTION_IDS={"connection","light","workbench","appearance","always-on","lamp","compatibility","advanced"},SECTION_EN={"Connection & permissions","Light & warmth","Workbench & gestures","Appearance","Always-on & away","Lamp & feedback","Device compatibility","Advanced & about"};
 static String canonicalSection(String value){if(BACKGROUND.equals(value))return CONNECTION;if(PRESENCE.equals(value))return DISPLAY;if("台灯互动、音效与震动".equals(value))return SOUND;if("诊断与关于".equals(value))return ABOUT;for(int i=0;i<SECTION_NAMES.length;i++)if(SECTION_NAMES[i].equals(value)||SECTION_IDS[i].equals(value))return SECTION_NAMES[i];return "";}
 static String sectionId(String value){for(int i=0;i<SECTION_NAMES.length;i++)if(SECTION_NAMES[i].equals(value))return SECTION_IDS[i];return "";}
 static String sectionLabel(String value){for(int i=0;i<SECTION_NAMES.length;i++)if(SECTION_NAMES[i].equals(value))return BackgroundSupport.tr(value,SECTION_EN[i]);return value;}
 String cachedAppVersion;
 String appVersion(){if(cachedAppVersion==null){try{cachedAppVersion=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(android.content.pm.PackageManager.NameNotFoundException ignored){}if(cachedAppVersion==null||cachedAppVersion.isEmpty())cachedAppVersion="—";}return cachedAppVersion;}
 TextView connectionGrantView;
 String settingsExpanded="";int settingsRootScroll=0;ScrollView settingsScroll;final Map<String,LinearLayout> settingsBodies=new LinkedHashMap<>();final Map<String,TextView> settingsSummaries=new LinkedHashMap<>();final Map<String,TextView> settingsChevrons=new LinkedHashMap<>();
 LinearLayout card(String title,String subtitle){if(page==1&&!title.isEmpty())return settingSection(title);LinearLayout c=new LinearLayout(this);c.setOrientation(1);c.setPadding(0,0,0,0);add(body,c);if(!title.isEmpty())add(c,txt(title,20,INK,true));if(!subtitle.isEmpty())add(c,txt(subtitle,15,MUTED,false));if(!title.isEmpty()||!subtitle.isEmpty())gap(c,12);gap(body,24);return c;}
 LinearLayout settingSection(String title){
  LinearLayout shell=new LinearLayout(this);shell.setOrientation(1);shell.setPadding(dp(16),dp(4),dp(16),dp(4));GradientDrawable surface=bg(0xefffffff,24);surface.setStroke(dp(1),0xffe0e2e5);shell.setBackground(skin.index==0?GlassMaterial.surface(dp(24),false,darkTheme):GlassPopup.surface(this,darkTheme,24));add(body,shell);gap(body,Math.min(12,LayoutPolicy.settingGap(screenHeight())));
  LinearLayout header=row();header.setGravity(Gravity.CENTER_VERTICAL);header.setMinimumHeight(dp(60));add(shell,header);
  ImageView icon=new ImageView(this);String glyph=title.equals(CONNECTION)?"link":title.equals(COMPATIBILITY)?"settings":title.equals(APPEARANCE)?"appearance":title.equals(CALIBRATION)?"light":title.equals(GESTURES)?"remote":title.equals(DISPLAY)?"moon":title.equals(SOUND)?"sys.volume_up":title.equals(PRESENCE)?"sync":"apps";icon.setImageDrawable(iconDrawable(glyph,22,INK));header.addView(icon,new LinearLayout.LayoutParams(dp(32),dp(40)));
  LinearLayout label=new LinearLayout(this);label.setOrientation(1);label.setPadding(dp(12),dp(4),dp(8),dp(4));header.addView(label,new LinearLayout.LayoutParams(0,-2,1));add(label,txt(sectionLabel(title),16,INK,true));TextView summary=txt("",13,MUTED,false);summary.setMaxLines(1);summary.setEllipsize(android.text.TextUtils.TruncateAt.END);add(label,summary);settingsSummaries.put(title,summary);
  TextView arrow=txt(settingsExpanded.equals(title)?"⌄":"›",22,MUTED,true);arrow.setGravity(Gravity.CENTER);header.addView(arrow,new LinearLayout.LayoutParams(dp(30),dp(48)));settingsChevrons.put(title,arrow);
  LinearLayout c=new LinearLayout(this);c.setOrientation(1);c.setPadding(0,dp(16),0,dp(16));add(shell,c);settingsBodies.put(title,c);c.setVisibility(settingsExpanded.equals(title)?View.VISIBLE:View.GONE);
  header.setClickable(true);header.setFocusable(true);header.setContentDescription((sectionLabel(title))+UiLex.s("，点按展开或收起"));header.setOnClickListener(v->{playEffect(0);if(settingsExpanded.isEmpty()&&settingsScroll!=null)settingsRootScroll=settingsScroll.getScrollY();if(settingsExpanded.equals(title))collapseSettingsGroup();else{settingsExpanded=title;savePageState();updateSettingsGroups();if(settingsScroll!=null)settingsScroll.scrollTo(0,0);cancelVisualMotion();animateContent(c,true);}});
  return c;
 }
 void refreshSettingsSummary(){if(page!=1)return;for(Map.Entry<String,TextView> e:settingsSummaries.entrySet()){String k=e.getKey(),v="";
  if(k.equals(CONNECTION))v=online?(remote?UiLex.s("已连接 · 遥控已授权"):UiLex.s("已连接 · 遥控未授权")):paired?UiLex.s("已配对 · 电脑离线"):UiLex.s("未配对");
  else if(k.equals(APPEARANCE))v=SkinPalette.name(skin.index)+" · "+themeTitle();
  else if(k.equals(CALIBRATION))v=(lightStatus.calibrating?UiLex.s("校准中"):LuxService.running?UiLex.s("照度同步中"):UiLex.s("未同步"))+(warmth.profile!=null&&warmth.profile.enabled?UiLex.s(" · 暖光")+warmModeLabel(warmth.profile.mode):"");
  else if(k.equals(GESTURES))v=shakeEnabled()?UiLex.s("摇一摇已启用"):UiLex.s("未启用");
  else if(k.equals(DISPLAY))v=(aod?UiLex.s("常亮 60秒"):UiLex.s("常亮已关"))+(PresenceLoop.running?UiLex.s(" · 离席已开"):"");
  else if(k.equals(SOUND))v=UiLex.s(SoundProfile.LABELS[SoundProfile.index(soundProfile)])+(hapticEnabled?UiLex.s(" · 震动"):"");
  else if(k.equals(PRESENCE))v=PresenceLoop.running?Boolean.TRUE.equals(presenceStatus.overlayActive)?UiLex.s("氛围屏显示中"):UiLex.s("手机同步运行中"):UiLex.s("未启用");
  else if(k.equals(COMPATIBILITY))v=BackgroundSupport.tr("硬件、权限与诊断","Hardware, permissions & diagnostics");
  else if(k.equals(ABOUT))v="v"+appVersion()+" · "+BackgroundSupport.tr("使用与隐私","Usage & privacy");
  e.getValue().setText(v);e.getValue().setVisibility(k.equals(settingsExpanded)?View.GONE:View.VISIBLE);}
 }
 void updateSettingsGroups(){refreshSettingsSummary();refreshCompatibility();for(Map.Entry<String,LinearLayout> entry:settingsBodies.entrySet()){LinearLayout panel=entry.getValue();boolean active=entry.getKey().equals(settingsExpanded);panel.setVisibility(active?View.VISIBLE:View.GONE);View shell=(View)panel.getParent();int visibility=settingsExpanded.isEmpty()||active?View.VISIBLE:View.GONE;shell.setVisibility(visibility);if(shell.getParent() instanceof LinearLayout){LinearLayout host=(LinearLayout)shell.getParent();int n=host.indexOfChild(shell)+1;if(n<host.getChildCount()&&host.getChildAt(n).getClass()==View.class)host.getChildAt(n).setVisibility(visibility);}}for(Map.Entry<String,TextView> entry:settingsChevrons.entrySet())entry.getValue().setText(entry.getKey().equals(settingsExpanded)?"⌄":"›");refreshBackground();}
 void collapseSettingsGroup(){cancelVisualMotion();settingsExpanded="";savePageState();updateSettingsGroups();if(settingsScroll!=null)settingsScroll.post(()->{if(settingsScroll!=null&&page==1&&settingsExpanded.isEmpty())settingsScroll.scrollTo(0,settingsRootScroll);});}
 void savePageState(){if(!idle)getPreferences(0).edit().putInt("last_page",SyncIntent.page(page)).putInt("last_main_page",lastMainPage).putString("last_settings_group",sectionId(settingsExpanded)).apply();}
 void settingsBack(){if(voiceInProgress()){say(UiLex.s("请先完成语音操作"));return;}if(!settingsExpanded.isEmpty()){collapseSettingsGroup();return;}switchPage(lastMainPage);}
 void openSettings(String section){if(page!=1)settingsRootScroll=0;settingsExpanded=canonicalSection(section);if(page==1){savePageState();updateSettingsGroups();cancelVisualMotion();animateContent(settingsBodies.get(settingsExpanded),true);}else switchPage(1);if(BACKGROUND.equals(section)&&settingsScroll!=null){final ScrollView sc=settingsScroll;final TextView anchor=backgroundStatus;sc.post(()->{if(anchor==null||sc!=settingsScroll||!CONNECTION.equals(settingsExpanded)||!anchor.isShown())return;android.graphics.Rect rect=new android.graphics.Rect();anchor.getDrawingRect(rect);sc.offsetDescendantRectToMyCoords(anchor,rect);sc.scrollTo(0,Math.max(0,rect.top-dp(44)));});}}
 void configureBars(boolean low){getWindow().setStatusBarColor(low?Color.BLACK:BG);getWindow().setNavigationBarColor(low?Color.BLACK:BG);
  getWindow().getDecorView().setSystemUiVisibility(low?View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY:darkTheme?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
  if(low&&visible&&lampForeground&&aod&&aodAutoBrightness){startAodLight();applyAodWindow(aodCurve.current());}
  else {stopAodLight();applyAodWindow(low&&visible&&lampForeground?aodBrightness/100f:originalBrightness);}
  if(aod&&visible)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
 }
 static String normalizeTheme(String s){return "light".equals(s)||"dark".equals(s)?s:"system";}
 static boolean night(android.content.res.Configuration c){return (c.uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;}
 boolean resolveTheme(){return themeMode.equals("dark")||themeMode.equals("system")&&systemNight;}
 void applyPalette(boolean dark){darkTheme=dark;BG=dark?0xff1b1d22:0xfff5f5f7;CARD=dark?0x001e2025:0x00ffffff;INK=dark?0xfff1f2f5:0xff191919;MUTED=dark?0xffb8bac2:0xff606065;TEAL=dark?0xff40434b:0xffdedede;DARK=dark?0xffe1e2e7:0xff202020;RED=dark?0xff4b3036:0xffe1e1e1;GLASS=dark?0xff30323a:0xfff2f2f2;skin=new SkinPalette(SkinPalette.index(skinId),dark);
  if(skin.index!=0){BG=skin.base;CARD=SkinPalette.alpha(skin.surface,0);INK=skin.ink;MUTED=skin.muted;TEAL=SkinPalette.mix(skin.surface,skin.accent,.14f);DARK=skin.ink;GLASS=skin.surface;}
  silk.setSkin(skin);silk.setDark(dark);int id=getResources().getIdentifier(dark?"DuolinksDarkTheme":"DuolinksTheme","style",getPackageName());if(id!=0)setTheme(id);}
 String themeTitle(){return themeMode.equals("dark")?UiLex.s("深色"):themeMode.equals("light")?UiLex.s("浅色"):UiLex.s("跟随系统");}
 void selectSkin(String raw){String normalized=SkinPalette.id(raw);if(normalized.equals(skinId))return;skinId=normalized;getPreferences(0).edit().putString("visual_skin",skinId).apply();applyPalette(resolveTheme());for(LampViewer v:new LampViewer[]{lamp,ambientViewer,parkedLamp})if(v!=null)v.setSkin(skinId);showPanel();}
 void chooseSkin(){SkinPicker.show(this);}
 void chooseTheme(){String[] ids={"system","light","dark"};int index=themeMode.equals("dark")?2:themeMode.equals("light")?1:0;GlassPopup.builder(this,darkTheme).setTitle(BackgroundSupport.tr("明暗模式","Color mode")).setSingleChoiceItems(new String[]{UiLex.s("跟随系统"),UiLex.s("浅色"),UiLex.s("深色")},index,(d,i)->{d.dismiss();themeMode=ids[i];getPreferences(0).edit().putString("theme_mode",themeMode).apply();themePending=true;ui.post(()->applyThemeIfReady());}).setNegativeButton(UiLex.s("取消"),null).show();}
 boolean applyThemeIfReady(){if(!themePending||!visible||!alive||idle||protectedAod()||wallpaperBusy||!hasWindowFocus())return false;themePending=false;boolean desired=resolveTheme();if(darkTheme!=desired)applyPalette(desired);showPanel();return true;}
 boolean silkDynamic=true;
 String backgroundTitle(){return silk.mode.equals("wallpaper")?UiLex.s("本机壁纸"):UiLex.s("丝绸");}
 void chooseBackground(){GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("应用背景")).setSingleChoiceItems(new String[]{UiLex.s("丝绸"),UiLex.s("本机壁纸")},silk.mode.equals("wallpaper")?1:0,(dialog,i)->{dialog.dismiss();if(i==0){setBackgroundChoice(silkDynamic?"dynamic":"static",null);}else{if(wallpaperBusy)return;Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT);picker.addCategory(Intent.CATEGORY_OPENABLE);picker.setType("image/*");try{startActivityForResult(picker,45);}catch(ActivityNotFoundException e){say(UiLex.s("本机没有图片选择器"));}}}).setNegativeButton(UiLex.s("取消"),null).show();}
 void setBackgroundChoice(String mode,Bitmap bitmap){if(!"wallpaper".equals(mode))silkDynamic="dynamic".equals(mode);silk.select(mode,bitmap);silkTime=0;silkLast=0;getPreferences(0).edit().putString("background_mode",silk.mode).putBoolean("silk_dynamic",silkDynamic).apply();showPanel();scheduleSilk();}
 @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==196){saveCompatibilityResult(result,data);return;}if(req==PairScanActivity.REQUEST_SCAN){handleScannedInvitation91(result,data);return;}if(req!=45||result!=RESULT_OK||data==null||data.getData()==null||wallpaperBusy)return;android.net.Uri uri=data.getData();wallpaperBusy=true;wallpaperIo.execute(()->{Bitmap bitmap=null;String issue="";try(java.io.InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new java.io.IOException(UiLex.s("无法读取图片"));bitmap=WallpaperStore.prepare(in);if(alive)WallpaperStore.save(this,bitmap);}catch(Exception e){issue=UiLex.s("图像无效或超过16MB");bitmap=null;}final Bitmap b=bitmap;final String msg=issue;ui.post(()->{wallpaperBusy=false;if(!alive)return;if(b!=null){setBackgroundChoice("wallpaper",b);say(UiLex.s("已应用本机壁纸"));}else say(msg);});});}
 void animateOptical(View v){if(v==null||!v.isShown()||!v.getLocalVisibleRect(new Rect()))return;if(v.getBackground() instanceof RippleDrawable||v.getBackground() instanceof OpticalGlass.Lens)v.invalidate();if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)animateOptical(g.getChildAt(i));}}
 String silkPauseReason(){PowerManager p=getSystemService(PowerManager.class);if(!"dynamic".equals(silk.mode))return UiLex.s("使用静态背景");if(!lampForeground||idle||!hasWindowFocus())return UiLex.s("动态丝绸 · 界面未在前台");if(p!=null&&p.isPowerSaveMode())return UiLex.s("动态丝绸 · 省电模式暂停");if(!silkOverride&&!android.animation.ValueAnimator.areAnimatorsEnabled())return UiLex.s("动态丝绸 · 减少动态效果暂停");if(lightStatus.calibrating||touchHeld||dragActive||isDragging||warmDragging||voiceInProgress())return UiLex.s("动态丝绸 · 操作时暂停");return "";}
 final Runnable silkTick=new Runnable(){public void run(){if(!alive||!visible)return;long now=SystemClock.elapsedRealtime();String reason=silkPauseReason();boolean active=reason.isEmpty()&&root!=null;boolean fast=Build.VERSION.SDK_INT>=33&&root!=null&&root.isHardwareAccelerated()&&!silk.gpuFailed;
  if(active){if(silkLast!=0)silkTime+=Math.min(1500,Math.max(0,now-silkLast));silkLast=now;if(silk.phase(silkTime)){root.invalidate();animateOptical(root);}}else silkLast=0;
  if(silkState!=null){String label=active?(fast?"":UiLex.s("低频播放")):("dynamic".equals(silk.mode)?reason:"");setIfChanged(silkState,label);silkState.setVisibility(label.isEmpty()?View.GONE:View.VISIBLE);}
  ui.postDelayed(this,active?(fast?SilkMotion.FRAME:750):1000);
 }};
 void scheduleSilk(){ui.removeCallbacks(silkTick);if(visible&&alive)ui.post(silkTick);}
 void showPanel(){
  try{showPanelUnsafe();}
  catch(RuntimeException ex){
    if(page!=2)throw ex;
    rememberUiFault(ex);editing=false;page=0;
    status=UiLex.s("工作台加载异常，布局已保留。可重试或在设置查看错误摘要。");
    showPanelUnsafe();
  }
 }
 void showPanelUnsafe(){if(dragActive)return;dismissModeMenu();boolean transition=panelMotionPending||idle;panelMotionPending=false;cancelVisualMotion();if(isDragging)cancelLiveBrightness();cancelNfcWrite();dragSlots.clear();dragOrigins.clear();settingsBodies.clear();settingsSummaries.clear();settingsChevrons.clear();foregroundView=feedbackView=null;if(idle&&ambientReturnPage>=0){page=ambientReturnPage;ambientReturnPage=-1;}blankTap.reset();aodTouching=false;ambientTiles.clear();ambientGroup=null;ambientNav=null;ambientMetrics=null;parkAmbientLamp();ambientLamp=null;ambientMessage=ambientRecording=null;ambientMinus=ambientPlus=ambientAuto=ambientSync=null;disposeEntrance();lampSlot=null;parkMainLamp();idle=false;lastTap=SystemClock.elapsedRealtime();if(themePending&&!voiceInProgress()&&!lightStatus.calibrating&&!editing&&!brightnessBusy&&!warmBusy){themePending=false;if(darkTheme!=resolveTheme())applyPalette(resolveTheme());}configureBars(false);
  root=new LinearLayout(this);if(Build.VERSION.SDK_INT>=29)root.setForceDarkAllowed(false);root.setBackground(backdrop());root.setOrientation(1);panelHost=new FrameLayout(this);panelHost.addView(root,new FrameLayout.LayoutParams(-1,-1));setContentView(panelHost);
  root.setOnApplyWindowInsetsListener((v,i)->{if(Build.VERSION.SDK_INT>=30){android.graphics.Insets x=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(x.left,x.top,x.right,x.bottom);}return i;});root.requestApplyInsets();
  LinearLayout top=new LinearLayout(this);top.setOrientation(1);top.setPadding(dp(outerSpace()),dp(12),dp(outerSpace()),dp(8));add(root,top);
  LinearLayout heading=row();heading.setGravity(Gravity.CENTER_VERTICAL);if(page==1){Button back=button("",GLASS,this::settingsBack);back.setMinHeight(0);back.setMinWidth(0);back.setPadding(0,0,0,0);back.setForeground(iconDrawable("back",24,INK));back.setForegroundGravity(Gravity.CENTER);back.setContentDescription(UiLex.s("返回"));LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(dp(48),dp(48));bp.setMargins(0,0,dp(8),0);heading.addView(back,bp);}TextView title=txt(page==1?UiLex.s("设置"):"duolinks",getResources().getConfiguration().screenWidthDp<300?21:27,INK,true);title.setSingleLine(true);if(screenWidth()<300)title.setTextSize(16);title.setEllipsize(android.text.TextUtils.TruncateAt.END);heading.addView(title,new LinearLayout.LayoutParams(0,-2,1));
  statusView=txt("",13,MUTED,true);statusView.setGravity(Gravity.CENTER);statusView.setPadding(dp(screenWidth()<300?2:10),dp(4),dp(screenWidth()<300?2:10),dp(4));statusView.setMaxLines(1);statusView.setBackgroundColor(Color.TRANSPARENT);LinearLayout.LayoutParams stp=new LinearLayout.LayoutParams(-2,dp(36));stp.setMargins(dp(6),0,dp(8),0);heading.addView(statusView,stp);
  if(page!=1){Button gear=button("",GLASS,()->openSettings(""));gear.setMinHeight(0);gear.setMinWidth(0);gear.setPadding(0,0,0,0);gear.setForeground(iconDrawable(page==1?"back":"settings",24,INK));gear.setForegroundGravity(Gravity.CENTER);gear.setContentDescription(page==1?UiLex.s("返回"):UiLex.s("设置"));heading.addView(gear,new LinearLayout.LayoutParams(dp(48),dp(48)));}add(top,heading);
  feedbackView=txt("",13,MUTED,false);feedbackView.setMaxLines(3);feedbackView.setVisibility(View.GONE);add(top,feedbackView);
  ScrollView sv=new ScrollView(this);settingsScroll=page==1?sv:null;workbenchScroll=page==2?sv:null;sv.setClipToPadding(false);sv.setFillViewport(false);root.addView(sv,new LinearLayout.LayoutParams(-1,0,1));body=new LinearLayout(this);body.setOrientation(1);body.setClipChildren(false);body.setPadding(dp(outerSpace()),dp(LayoutPolicy.headerGap(screenHeight())),dp(outerSpace()),dp(LayoutPolicy.headerGap(screenHeight())));sv.addView(body);sv.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->fitLightViewport(sv));body.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->fitLightViewport(sv));sv.setOnScrollChangeListener((v,x,y,ox,oy)->{if(y!=oy){invalidateOptical(body);}});
  backgroundStatus=null;compatibilityStatus=null;connectionGrantView=null;statsDateView=statsComputer=statsPhone=statsIdle=statsSlacking=statsCoverage=statsNote=statsAverage=statsLightDetail=statsUsageDetail=null;dailyChart=null;usageChart=null;statConsent=null;tileViews.clear();appIconFingerprints.clear();whiteGrid=null;whitePacking=null;workbenchInfo=null;comfortGauge=null;lightSyncDot=null;lightSyncIndicator.reset();displayComfort=Comfort.unknown();displayLocalComfort=false;comfortLabel=comfortAdvice=lightSourceView=null;presenceSwitch=null;presenceView=null;voiceView=clockView=luxView=luxState=lampHint=resultView=voiceCaption=recommendView=actualView=sensorModeView=null;record=copyButton=luxButton=coverButton=null;lamp=null;sensorValues.clear();primaryButtons.clear();manualSlider=null;ui.removeCallbacks(commitWarm);warmSlider=null;warmRead=warmNotice=warmSummary=null;warmSettings=warmManualMode=warmAmbientMode=solarSettingsButton=warmthParams=warmAmbientParams=null;Arrays.fill(homeWarmModes,null);homeWarmModeRow=null;homeWarmSelector=null;warmEnabled=null;warmModeBadge=null;warmDragging=false;warmPending=false;manualLabel=manualValue=manualNotice=profileRange=null;resumeAuto=profileSave=profileReset=holdButton=null;holdDetail=nightlyDetail=null;nightlySettings=nightlyCapture=null;nightlyToggle=null;silkState=null;Arrays.fill(offsets,null);Arrays.fill(offsetValues,null);isDragging=false;manualDebounced=false;brightnessGesture.cancel();dialSound.end();ui.removeCallbacks(commitManual);
  if(page==0){body.setFocusableInTouchMode(true);body.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);body.requestFocus();lightPage();}else if(page==1)settings();else if(page==3)statsPage();else {workspace();actionPage();sv.setOnDragListener((v,e)->{if(e.getLocalState()!=dragPlan)return false;switch(e.getAction()){case DragEvent.ACTION_DRAG_STARTED:return dragActive;case DragEvent.ACTION_DRAG_LOCATION:edgeScroll(v,e);return true;case DragEvent.ACTION_DRAG_ENDED:finishTileDrag();return true;case DragEvent.ACTION_DROP:return false;default:return true;}});}
  // Glass control layer floats above the static content background, no Apple API required.
  LinearLayout dock=row();dock.setGravity(Gravity.CENTER);dock.setPadding(dp(6),dp(5),dp(6),dp(5));floating(dock,35,6);
  LinearLayout.LayoutParams dockParams=new LinearLayout.LayoutParams(dp(screenWidth()<300?Math.max(1,screenWidth()-12):Math.min(380,Math.max(210,screenWidth()-outerSpace()*2))),dp(screenWidth()<300?58:getResources().getConfiguration().fontScale>1.2f?80:64));dockParams.gravity=Gravity.CENTER_HORIZONTAL;dockParams.setMargins(0,dp(8),0,dp(12));root.addView(dock,dockParams);
  navItem(dock,UiLex.s("光照"),0);navItem(dock,UiLex.s("工作台"),2);navItem(dock,UiLex.s("统计"),3);
  refresh();watchShake();if(transition){animateContent(body,true);if(page==0||page==2||page==3)animateContent(dock.getChildAt(page==0?0:page==2?1:2),false,.82f);}
 }
 void navItem(LinearLayout parent,String title,int p){
  Button b=button(title,page==p?TEAL:GLASS,()->switchPage(p));b.setElevation(0);
  if(page==p){b.setBackground(control(b,TEAL,28));}else b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x15333333),null,bg(Color.WHITE,28)));
  b.setTextSize(UiLex.english?13:14);b.setGravity(Gravity.CENTER);b.setPadding(dp(2),0,dp(2),0);b.setMinimumHeight(0);b.setMinHeight(0);int lampIcon=getResources().getIdentifier("lamp_tab","drawable",getPackageName());
  Drawable icon=p==0&&lampIcon!=0?getDrawable(lampIcon):iconDrawable(p==0?"home":p==3?"chart":"remote",21,INK);int iz=UiLex.english&&screenWidth()<390?16:p==0?28:20;icon.setBounds(0,0,dp(iz),dp(iz));if(screenWidth()<300){b.setText("");b.setPadding(0,0,0,0);int iconPx=dp(p==0?26:20);Bitmap glyph=Bitmap.createBitmap(iconPx,iconPx,Bitmap.Config.ARGB_8888);glyph.setDensity(getResources().getDisplayMetrics().densityDpi);icon.setBounds(0,0,iconPx,iconPx);icon.draw(new Canvas(glyph));b.setForeground(new android.graphics.drawable.BitmapDrawable(getResources(),glyph));b.setForegroundGravity(Gravity.CENTER);}else if(UiLex.english&&screenWidth()<390||getResources().getConfiguration().fontScale>1.2f){b.setCompoundDrawables(null,icon,null,null);b.setCompoundDrawablePadding(dp(1));b.setSingleLine(true);b.setAutoSizeTextTypeUniformWithConfiguration(12,14,1,android.util.TypedValue.COMPLEX_UNIT_DIP);}else {b.setCompoundDrawables(icon,null,null,null);b.setCompoundDrawablePadding(dp(screenWidth()<350?4:6));centerInlineGroup(b);}b.setSelected(page==p);b.setContentDescription(title+(page==p?UiLex.s("，已选中"):""));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);lp.setMargins(dp(2),0,dp(2),0);parent.addView(b,lp);
 }
 void inlineIcon(Button b,String glyph,int size){Drawable icon=iconDrawable(glyph,size,INK);icon.setBounds(0,0,dp(size),dp(size));b.setCompoundDrawables(icon,null,null,null);b.setCompoundDrawablePadding(dp(6));b.setGravity(Gravity.CENTER);centerInlineGroup(b);}
 void centerInlineGroup(Button b){b.addOnLayoutChangeListener((v,l,t,r,bot,ol,ot,or,ob)->{Drawable d=b.getCompoundDrawables()[0];if(d==null)return;int w=r-l;int cluster=d.getBounds().width()+b.getCompoundDrawablePadding()+(int)Math.ceil(b.getPaint().measureText(b.getText().toString()));int pad=Math.max(dp(7),(w-cluster)/2);if(b.getPaddingLeft()!=pad||b.getPaddingRight()!=pad)b.setPadding(pad,b.getPaddingTop(),pad,b.getPaddingBottom());});}
 void separator(LinearLayout c){View line=new View(this);line.setBackgroundColor(darkTheme?0xff3b3d44:0xffececee);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(1));boolean compact=page==0&&LayoutPolicy.compactLight(getResources().getConfiguration().screenHeightDp);p.setMargins(0,dp(compact?4:12),0,dp(compact?4:12));c.addView(line,p);}
 TextView metric(LinearLayout parent,String heading){
  LinearLayout column=new LinearLayout(this);column.setOrientation(1);column.setGravity(Gravity.CENTER);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(screenWidth()<340?56:68),-2);lp.setMargins(dp(LayoutPolicy.SM),0,0,0);parent.addView(column,lp);
  TextView name=txt(heading,12,MUTED,false);name.setPadding(0,0,0,0);name.setGravity(Gravity.CENTER);add(column,name);
  MetricNumberView value=numberMetric("—",20,MetricNumberView.PERCENT);value.setGravity(Gravity.CENTER);value.setPadding(0,dp(2),0,0);value.setSingleLine(true);value.setFontFeatureSettings("tnum");add(column,value);return value;
 }
 MetricNumberView numberMetric(String initial,int size,int kind){MetricNumberView text=new MetricNumberView(this,bold,size,INK,MUTED,kind);text.setPadding(0,0,0,0);text.submit(initial,false);return text;}
 void luxMetric(String value){if(luxView!=null)animateMetric(luxView,value);}
 void immediateMetric(TextView text,String value){if(text instanceof MetricNumberView)((MetricNumberView)text).submit(value,false);else if(text!=null)text.setText(value);}
 Drawable iconDrawable(String kind,int size,int tint){
  String name;switch(kind){
   case "link":name="duo_link";break;case "appearance":name="duo_appearance";break;case "chart":name="duo_chart";break;case "moon":name="duo_moon";break;case "monitor":name="duo_monitor";break;case "calibrate":name="duo_calibrate";break;case "home":name="duo_home";break;case "settings":name="duo_settings";break;case "back":name="duo_back";break;case "remote":name="duo_remote";break;case "light":name="duo_sun";break;
   case "plus":name="duo_wb_add";break;case "minus":name="duo_wb_delete";break;case "auto":name="duo_sync";break;case "auto_on":name="duo_auto_on";break;case "sync":name="duo_sync";break;
   case "mic":name="duo_mic";break;case "stop":name="duo_stop";break;case "up":name="duo_up";break;case "down":name="duo_down";break;
   case "tab":name="duo_tab";break;case "escape":name="duo_cancel";break;case "enter":name="duo_enter";break;case "apps":name="duo_wb_app_group";break;case "mouse":name="duo_mouse";break;
   case "sys.screenshot_window":name="duo_sys_screenshot_window";break;case "sys.screenshot_full":name="duo_sys_screenshot_full";break;case "sys.play_pause":name="duo_sys_play_pause";break;case "sys.prev_track":name="duo_sys_prev_track";break;case "sys.next_track":name="duo_sys_next_track";break;
   case "sys.alt_tab":name="duo_sys_alt_tab";break;case "sys.task_view":name="duo_sys_task_view";break;case "sys.show_desktop":name="duo_sys_show_desktop";break;
   case "sys.win_e":name="duo_sys_win_e";break;case "sys.win_left":name="duo_sys_win_left";break;case "sys.win_right":name="duo_sys_win_right";break;case "sys.win_up":name="duo_sys_win_up";break;case "sys.task_manager":name="duo_sys_task_manager";break;
   case "edit.app_voice":name="duo_app_voice";break;case "edit.save":name="duo_edit_save";break;case "edit.undo":name="duo_edit_undo";break;case "edit.redo":name="duo_edit_redo";break;case "edit.find":name="duo_edit_find";break;case "edit.command_palette":name="duo_edit_command_palette";break;case "edit.quick_open":name="duo_edit_quick_open";break;
   case "sys.win":name="duo_wb_win";break;case "sys.screenshot":name="duo_wb_screenshot";break;case "sys.mute":name="duo_wb_mute";break;case "sys.volume_down":name="duo_wb_volume_down";break;case "sys.volume_up":name="duo_wb_volume_up";break;default:return new Glyph(kind,size,tint);
  }
  int res=getResources().getIdentifier(name,"drawable",getPackageName());
  if(res==0)return new Glyph(kind,size,tint);
  try{Drawable original=getDrawable(res);if(original==null)return new Glyph(kind,size,tint);Drawable d=original.mutate();d.setTint(tint);return new SizedDrawable(d,dp(size));}
  catch(RuntimeException malformed){rememberUiFault(malformed);return new Glyph(kind,size,tint);}
 }
 private final class SizedDrawable extends Drawable {
  final Drawable child;final int pixels;SizedDrawable(Drawable d,int p){child=d;pixels=p;}
  public int getIntrinsicWidth(){return pixels;}public int getIntrinsicHeight(){return pixels;}
  public void draw(Canvas c){child.setBounds(getBounds());child.draw(c);}public void setAlpha(int a){child.setAlpha(a);}public void setColorFilter(ColorFilter f){child.setColorFilter(f);}public int getOpacity(){return PixelFormat.TRANSLUCENT;}
 }
 private final class Glyph extends Drawable {
  final String kind;final int size,color;final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);Glyph(String k){this(k,23);}Glyph(String k,int size){this(k,size,0xff161616);}Glyph(String k,int size,int color){kind=k;this.size=size;this.color=color;}
  @Override public int getIntrinsicWidth(){return dp(size);}@Override public int getIntrinsicHeight(){return dp(size);}
  @Override public void draw(Canvas canvas){Rect b=getBounds();canvas.save();canvas.translate(b.left,b.top);canvas.scale(b.width()/24f,b.height()/24f);
   paint.setColor(color);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2.2f);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
   if(kind.equals("home")){Path p=new Path();p.moveTo(3,11);p.lineTo(12,4);p.lineTo(21,11);p.lineTo(19,11);p.lineTo(19,20);p.lineTo(14.5f,20);p.lineTo(14.5f,15);p.lineTo(9.5f,15);p.lineTo(9.5f,20);p.lineTo(5,20);p.lineTo(5,11);canvas.drawPath(p,paint);}
   else if(kind.equals("back")){canvas.drawLine(14,5,7,12,paint);canvas.drawLine(7,12,14,19,paint);}
   else if(kind.equals("remote")){canvas.drawRoundRect(6.5f,2.5f,17.5f,21.5f,4,4,paint);canvas.drawCircle(12,8,2.7f,paint);canvas.drawLine(10,15,14,15,paint);canvas.drawLine(12,13,12,17,paint);}
   else if(kind.equals("plus")||kind.equals("minus")){canvas.drawLine(5,12,19,12,paint);if(kind.equals("plus"))canvas.drawLine(12,5,12,19,paint);}
   else if(kind.equals("auto")||kind.equals("sync")){canvas.drawArc(4,4,20,20,40,280,false,paint);Path p=new Path();p.moveTo(20,4);p.lineTo(20,10);p.lineTo(14,10);canvas.drawPath(p,paint);}
   else if(kind.equals("auto_on")){canvas.drawCircle(12,12,8,paint);canvas.drawLine(8,12,11,15,paint);canvas.drawLine(11,15,17,8,paint);}
   else if(kind.equals("apps")){canvas.drawRoundRect(4,7,16,20,2,2,paint);canvas.drawLine(8,4,20,4,paint);canvas.drawLine(20,4,20,16,paint);}
   else if(kind.equals("mouse")){canvas.drawRoundRect(6,3,18,21,6,6,paint);canvas.drawLine(12,3,12,11,paint);}
   else if(kind.equals("sys.win")){for(int x=4;x<=13;x+=9)for(int y=4;y<=13;y+=9)canvas.drawRoundRect(x,y,x+7,y+7,1,1,paint);}
   else if(kind.equals("sys.screenshot")){for(int x=0;x<2;x++)for(int y=0;y<2;y++){float cx=x==0?4:20,cy=y==0?4:20;canvas.drawLine(cx,cy,cx+(x==0?4:-4),cy,paint);canvas.drawLine(cx,cy,cx,cy+(y==0?4:-4),paint);}canvas.drawLine(9,12,15,12,paint);}
   else if(kind.startsWith("sys.volume")||kind.equals("sys.mute")){Path p=new Path();p.moveTo(3,9);p.lineTo(7,9);p.lineTo(12,5);p.lineTo(12,19);p.lineTo(7,15);p.lineTo(3,15);p.close();canvas.drawPath(p,paint);if(kind.equals("sys.mute")){canvas.drawLine(16,9,21,14,paint);canvas.drawLine(21,9,16,14,paint);}else{canvas.drawLine(16,12,22,12,paint);if(kind.endsWith("up"))canvas.drawLine(19,9,19,15,paint);}}
   else if(kind.equals("mic")){canvas.drawRoundRect(9,3,15,14,3,3,paint);canvas.drawArc(6,6,18,17,0,180,false,paint);canvas.drawLine(12,17,12,21,paint);canvas.drawLine(9,21,15,21,paint);}
   else if(kind.equals("stop")){canvas.drawRoundRect(7,7,17,17,1.5f,1.5f,paint);}
   else if(kind.equals("up")||kind.equals("down")){boolean up=kind.equals("up");canvas.drawLine(12,up?5:19,12,up?19:5,paint);Path p=new Path();p.moveTo(6,up?11:13);p.lineTo(12,up?5:19);p.lineTo(18,up?11:13);canvas.drawPath(p,paint);}
   else if(kind.equals("enter")){canvas.drawLine(19,5,19,12,paint);canvas.drawLine(19,12,5,12,paint);canvas.drawLine(5,12,10,7,paint);canvas.drawLine(5,12,10,17,paint);}
   else if(kind.equals("escape")){canvas.drawLine(6,6,18,18,paint);canvas.drawLine(18,6,6,18,paint);}
   else if(kind.equals("tab")){canvas.drawLine(5,12,17,12,paint);canvas.drawLine(17,12,12,7,paint);canvas.drawLine(17,12,12,17,paint);canvas.drawLine(20,6,20,18,paint);}
   else if(kind.equals("bolt")){Path p=new Path();p.moveTo(13,3);p.lineTo(5,13);p.lineTo(11,13);p.lineTo(9,21);p.lineTo(19,10);p.lineTo(13,10);p.close();canvas.drawPath(p,paint);}
   else{canvas.drawCircle(12,12,3.4f,paint);canvas.drawCircle(12,12,7.7f,paint);for(int i=0;i<8;i++){double a=i*Math.PI/4;canvas.drawLine((float)(12+Math.cos(a)*8),(float)(12+Math.sin(a)*8),(float)(12+Math.cos(a)*10.6),(float)(12+Math.sin(a)*10.6),paint);}}
   canvas.restore();
  }
  @Override public void setAlpha(int a){paint.setAlpha(a);}@Override public void setColorFilter(ColorFilter f){paint.setColorFilter(f);}@Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
 }
 void mountLamp(){if(!lampForeground||lampSlot==null||lamp!=null||idle||page!=0)return;
  if(parkedLamp!=null){lamp=parkedLamp;parkedLamp=null;lamp.setAmbient(false);lamp.setAmbientTouch(null);lamp.setInteraction(lampEmotion,lampIdle);lampSlot.addView(lamp,new FrameLayout.LayoutParams(-1,-1));LampViewer restored=lamp;lampSlot.post(()->{if(lamp==restored)restored.viewport(visible&&lampForeground&&page==0&&!idle);});refreshLampAppearance();return;}
  boolean animate=needsIntro&&!introHandled&&getPreferences(0).getBoolean("launch_entrance",true)&&motionAllowed();
  if(needsIntro){needsIntro=false;introHandled=true;}
  lamp=animate?new LampViewer(this,true,played->{}):new LampViewer(this);attachLampUserActivity(lamp);
  lamp.setInteraction(lampEmotion,lampIdle);lampSlot.addView(lamp,new FrameLayout.LayoutParams(-1,-1));LampViewer fresh=lamp;lampSlot.post(()->{if(lamp==fresh)fresh.viewport(visible&&lampForeground&&page==0&&!idle);});refreshLampAppearance();
 }
 void disposeEntrance(){introGeneration++;if(entranceLamp!=null){LampViewer e=entranceLamp;entranceLamp=null;if(e.getParent() instanceof ViewGroup)((ViewGroup)e.getParent()).removeView(e);e.dispose();}}
 void switchPage(int p){if(page==p||dragActive)return;closeInstalledApps();cancelNfcWrite();
  if(capture!=null||voicePreparing){say(UiLex.s("请先结束当前语音操作"));return;}
  if(page!=1)lastMainPage=page;
  editing=false;holdGeneration++;panelMotionPending=true;page=p;savePageState();showPanel();if(page!=p)return;if(p==2){fetchActions();fetchWorkbench(false);}else if(p==3)fetchStats(true);else if(p==1)fetchWorkbench(false);
 }
 @Override public void onBackPressed(){if(capture!=null||voicePreparing){say(UiLex.s("请先结束当前语音操作"));return;}if(idle){say(UiLex.s("双击黑底空白返回"));return;}if(page==1){settingsBack();return;}if(page==2||page==3){if(!dragActive)switchPage(0);return;}super.onBackPressed();}
 void workspace(){
  LinearLayout h=row();h.setGravity(Gravity.CENTER_VERTICAL);boolean tiny=getResources().getConfiguration().screenWidthDp<320;TextView title=txt(UiLex.s("工作台"),tiny?20:26,INK,true);title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);h.addView(title,new LinearLayout.LayoutParams(0,-2,1));Button edit=button(editing?UiLex.s("完成"):UiLex.s("编辑"),GLASS,()->{if(capture!=null||voicePreparing||transcribing||workbenchBusy||keyBusy||dragActive){say(UiLex.s("请先完成当前操作"));return;}editing=!editing;saveTiles();showPanel();});h.addView(edit,new LinearLayout.LayoutParams(dp(tiny?62:84),dp(48)));if(editing){Button addTile=button(UiLex.s("添加"),GLASS,this::showAdd);LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(dp(tiny?60:74),dp(48));ap.setMargins(dp(tiny?4:8),0,0,0);h.addView(addTile,ap);}add(body,h);
  foregroundView=txt("",14,MUTED,true);foregroundView.setMaxLines(1);foregroundView.setEllipsize(android.text.TextUtils.TruncateAt.END);add(body,foregroundView);gap(body,LayoutPolicy.headerGap(screenHeight()));
  voiceView=txt(voiceState,15,MUTED,false);voiceView.setGravity(Gravity.CENTER);add(body,voiceView);clockView=txt("00:00",24,INK,true);clockView.setGravity(Gravity.CENTER);add(body,clockView);
  resultView=txt(result,16,INK,false);resultView.setTextIsSelectable(true);resultView.setVisibility(View.GONE);add(body,resultView);
  copyButton=button(UiLex.s("复制文字"),GLASS,()->{if(!result.isEmpty()){((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText(UiLex.s("duolinks 转写"),result));say(UiLex.s("已复制文字"));}});copyButton.setVisibility(View.GONE);add(body,copyButton);
  {TextView help=txt(editing?BackgroundSupport.tr("短按组件调整或删除 · 长按排序","Tap a tile to edit or delete · Hold to reorder"):(screenWidth()<350||getResources().getConfiguration().fontScale>1.2f?BackgroundSupport.tr("编辑 → 短按调整或删除，长按排序","Edit → Tap to edit or delete; hold to reorder"):BackgroundSupport.tr("编辑 → 短按组件调整或删除，长按拖动排序","Edit → Tap to adjust or delete; hold to reorder")),12,MUTED,false);help.setMaxLines(1);help.setEllipsize(android.text.TextUtils.TruncateAt.END);add(body,help);gap(body,6);}
  whiteCols=workbenchSize==1&&Workbench.isTemplate91(tiles)?3:Math.max(2,LayoutPolicy.columns(getResources().getConfiguration().screenWidthDp,getResources().getConfiguration().fontScale,workbenchSize));
  whiteUnit=LayoutPolicy.fittingTile(screenWidth(),whiteCols,workbenchSize);whiteGap=LayoutPolicy.tileGap(screenWidth());
  int cap=workbenchSize==0?96:workbenchSize==2?180:136;
  whiteGrid=new TileBoardFrame(this,tiles,whiteCols,cap,whiteGap,0);whitePacking=whiteGrid.packing;
  LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(-1,-2);gp.gravity=Gravity.CENTER_HORIZONTAL;body.addView(whiteGrid,gp);
  whiteGrid.observer=grid->{if(whiteGrid!=grid)return;whitePacking=grid.packing;whiteCols=whitePacking.cols;whiteUnit=grid.logical(grid.unitPx);whiteGap=grid.logical(grid.gapPx);if(dragActive){grid.post(()->{if(whiteGrid==grid&&dragActive)finishTileDrag();});return;}
   for(Map.Entry<Integer,View> entry:dragSlots.entrySet()){int i=entry.getKey();if(i>=whitePacking.slots.size()||!(entry.getValue() instanceof Button))continue;Button key=(Button)entry.getValue();Workbench.Tile tile=tiles.get(i);TileGrid.Slot place=whitePacking.slots.get(i);int w=grid.logical(grid.width(place)),tileHeightDp=grid.logical(grid.height(place));key.setTextSize(w<72?11:LayoutPolicy.label(workbenchSize));styleTileContents(key,tile,w,tileHeightDp);}
  };
  for(int i=0;i<tiles.size();i++){
   final int index=i;Workbench.Tile t=tiles.get(i);TileGrid.Slot slot=whitePacking.slots.get(i);
   int width=slot.pixelsW(whiteUnit,whiteGap),height=slot.pixelsH(whiteUnit,whiteGap);
   FrameLayout cluster=new FrameLayout(this);cluster.setClipChildren(false);cluster.setClipToPadding(false);FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(dp(width),dp(height));cp.leftMargin=dp(slot.left(whiteUnit,whiteGap));cp.topMargin=dp(slot.top(whiteUnit,whiteGap));whiteGrid.addView(cluster,cp);
   Button b=tileButton(Workbench.tileName(t,catalogue),tileGlyph(t),width,()->{if(editing)showTileEditor(index);else activate(t);});
   styleTileContents(b,t,width,height);cluster.addView(b,new FrameLayout.LayoutParams(-1,-1));tileViews.put(b,t);
   if(t.type.equals("voice")){record=b;voiceCaption=null;}
   dragSlots.put(index,b);
   b.setOnLongClickListener(v->{if(capture!=null||voicePreparing||transcribing||dragActive)return true;beginTileDrag(b,index);return true;});
   if(editing){
    b.setContentDescription(Workbench.tileName(t,catalogue)+"，"+t.spanLabel()+BackgroundSupport.tr("，点按编辑或删除，长按拖动",", tap to edit or delete, hold to reorder"));TextView badge=txt(t.spanLabel(),12,MUTED,true);badge.setGravity(Gravity.CENTER);badge.setPadding(dp(6),0,dp(6),0);badge.setBackground(GlassMaterial.surface(dp(10),false,false));badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    FrameLayout.LayoutParams badgeParams=new FrameLayout.LayoutParams(-2,dp(24),Gravity.TOP|Gravity.RIGHT);badgeParams.topMargin=dp(4);badgeParams.rightMargin=dp(4);cluster.addView(badge,badgeParams);
   }
   cluster.setOnDragListener((v,event)->{if(event.getLocalState()!=dragPlan)return false;switch(event.getAction()){
    case DragEvent.ACTION_DRAG_STARTED:return dragActive;
    case DragEvent.ACTION_DRAG_ENTERED:case DragEvent.ACTION_DRAG_LOCATION:if(dragActive&&dragPlan.hover(index))previewTileDrag();edgeScroll(v,event);return true;
    case DragEvent.ACTION_DROP:return commitTileDrop(index);
    case DragEvent.ACTION_DRAG_ENDED:finishTileDrag();return true;
    default:return true;
   }});
  }
  whiteGrid.setOnDragListener((v,event)->{if(event.getLocalState()!=dragPlan)return false;switch(event.getAction()){
   case DragEvent.ACTION_DRAG_STARTED:return dragActive;
   case DragEvent.ACTION_DRAG_LOCATION:if(dragActive){int target=whiteGrid.nearest(event.getX(),event.getY());if(target>=0&&dragPlan.hover(target))previewTileDrag();edgeScroll(v,event);}return true;
   case DragEvent.ACTION_DROP:if(!dragActive)return false;int target=whiteGrid.nearest(event.getX(),event.getY());return commitTileDrop(target);
   case DragEvent.ACTION_DRAG_ENDED:finishTileDrag();return true;
   default:return true;
  }});
  if(tiles.isEmpty()&&!editing)add(body,button(UiLex.s("添加工作台组件"),GLASS,()->{editing=true;showPanel();showAdd();}));
  gap(body,24);if(editing){add(body,button(UiLex.s("恢复默认布局"),GLASS,()->confirm(UiLex.s("恢复默认布局"),UiLex.s("会移除自定义组件。"),()->{tiles=Workbench.template91();saveTiles();showPanel();})));gap(body,8);}
  add(body,button(UiLex.s("刷新电脑动作"),GLASS,()->{fetchActions();fetchWorkbench(true);}));gap(body,8);workbenchInfo=txt("",13,MUTED,false);add(body,workbenchInfo);
 }
 // Selection is always local, tied to the exact tile instance and current visible edit page.
 boolean editableTile(int index,Workbench.Tile selected){
  return alive&&visible&&lampForeground&&page==2&&!idle&&editing&&!dragActive&&!voiceInProgress()&&!otherActionBusy()&&index>=0&&index<tiles.size()&&tiles.get(index)==selected;
 }
 void showTileEditor(int index){
  if(index<0||index>=tiles.size())return;Workbench.Tile tile=tiles.get(index);if(!editableTile(index,tile))return;
  String title=Workbench.tileName(tile,catalogue)+UiLex.s(" · 当前占位 ")+tile.spanLabel();
  String[] options={UiLex.s("1×1  标准"),UiLex.s("1×2  纵向"),UiLex.s("2×1  横向"),UiLex.s("2×2  扩展"),UiLex.s("上移"),UiLex.s("下移")};
  AlertDialog editor=GlassPopup.builder(this,darkTheme).setTitle(title).setItems(options,(d,which)->{
   if(!editableTile(index,tile))return;
   if(which<4){int w=which>=2?2:1,h=which%2==1?2:1;tiles.set(index,tile.withSpan(w,h));saveTiles();playEffect(2);showPanel();}
   else if(which==4)moveTile(index,index-1);else if(which==5)moveTile(index,index+1);
  }).setNeutralButton(BackgroundSupport.tr("删除组件","Delete tile"),(d,w)->confirmTileDelete(index,tile)).setNegativeButton(UiLex.s("取消"),null).create();
  editor.setOnShowListener(d->{Button remove=editor.getButton(AlertDialog.BUTTON_NEUTRAL);remove.setAllCaps(false);remove.setMinHeight(dp(48));remove.setMinimumHeight(dp(48));remove.setTextColor(dangerText());});editor.show();
 }
 void confirmTileDelete(int index,Workbench.Tile tile){
  if(!editableTile(index,tile))return;
  AlertDialog confirmation=GlassPopup.builder(this,darkTheme).setTitle(BackgroundSupport.tr("删除组件","Delete tile"))
   .setMessage(BackgroundSupport.tr("从工作台删除「","Remove “")+Workbench.tileName(tile,catalogue)+BackgroundSupport.tr("」？","” from the workbench?"))
   .setNegativeButton(UiLex.s("取消"),null).setPositiveButton(BackgroundSupport.tr("删除","Delete"),(d,w)->{
    if(!editableTile(index,tile))return;tiles.remove(index);saveTiles();playEffect(2);showPanel();
   }).create();
  confirmation.setOnShowListener(d->{Button remove=confirmation.getButton(AlertDialog.BUTTON_POSITIVE);remove.setAllCaps(false);remove.setMinHeight(dp(48));remove.setMinimumHeight(dp(48));remove.setTextColor(dangerText());});confirmation.show();
 }
 boolean commitTileDrop(int target){if(!dragActive||dragPlan==null||target<0||target>=tiles.size())return false;if(dragPlan.drop(tiles,target)){saveTiles();lastTap=SystemClock.elapsedRealtime();playEffect(2);}return true;}
 final Runnable edgeRepeat=new Runnable(){public void run(){if(!dragActive||dragScroll==0||workbenchScroll==null)return;workbenchScroll.scrollBy(0,dp(18)*dragScroll);for(Map.Entry<Integer,View> item:dragSlots.entrySet()){View v=item.getValue();int[] xy=new int[2];v.getLocationOnScreen(xy);float x=xy[0]-v.getTranslationX(),y=xy[1]-v.getTranslationY();if(dragPointerX>=x&&dragPointerX<x+v.getWidth()&&dragPointerY>=y&&dragPointerY<y+v.getHeight()){if(dragPlan.hover(item.getKey()))previewTileDrag();break;}}ui.postDelayed(this,65);}};
 void beginTileDrag(Button b,int index){
  if(dragActive||idle||tiles.size()<1)return;editing=true;dragActive=true;dragScroll=0;dragPlan=new TileDragPlan(tiles.size(),index);dragOrigins.clear();
  for(Map.Entry<Integer,View> item:dragSlots.entrySet()){int[] xy=new int[2];item.getValue().getLocationOnScreen(xy);dragOrigins.put(item.getKey(),new Point(xy[0],xy[1]));}
  for(View slot:dragSlots.values())if(slot.getParent() instanceof FrameLayout){FrameLayout frame=(FrameLayout)slot.getParent();for(int j=0;j<frame.getChildCount();j++)if(frame.getChildAt(j)!=slot)frame.getChildAt(j).setVisibility(View.INVISIBLE);}
  b.animate().cancel();b.setScaleX(1);b.setScaleY(1);
  boolean started=b.startDragAndDrop(ClipData.newPlainText("duolinks tile",""),new View.DragShadowBuilder(b),dragPlan,0);
  if(!started){finishTileDrag();return;}b.setAlpha(.24f);touchHaptic(b,HapticFeedbackConstants.LONG_PRESS);
 }
 void previewTileDrag(){if(!dragActive||dragPlan==null||whitePacking==null||whiteGrid==null)return;TileGrid next=TileGrid.preview(tiles,dragPlan,whiteCols);
  whiteGrid.previewRows(Math.max(whitePacking.rows,next.rows));
  for(Map.Entry<Integer,View> e:dragSlots.entrySet()){int i=e.getKey();View v=e.getValue();if(i==dragPlan.from)continue;TileGrid.Slot a=whitePacking.slots.get(i),b=next.slots.get(dragPlan.previewSlot(i));float dx=whiteGrid.left(b)-whiteGrid.left(a),dy=whiteGrid.top(b)-whiteGrid.top(a);v.animate().cancel();if(motionAllowed())v.animate().translationX(dx).translationY(dy).setDuration(160).start();else{v.setTranslationX(dx);v.setTranslationY(dy);}}
 }
 void edgeScroll(View v,DragEvent e){if(workbenchScroll==null||!dragActive)return;int[] xy=new int[2],sc=new int[2];v.getLocationOnScreen(xy);workbenchScroll.getLocationOnScreen(sc);dragPointerX=xy[0]+e.getX();dragPointerY=xy[1]+e.getY();int dir=TileDragPlan.edgeDirection(dragPointerY-sc[1],workbenchScroll.getHeight(),dp(58));if(dir!=dragScroll){ui.removeCallbacks(edgeRepeat);dragScroll=dir;if(dir!=0)ui.post(edgeRepeat);}}
 void finishTileDrag(){if(!dragActive)return;dragActive=false;dragScroll=0;ui.removeCallbacks(edgeRepeat);if(dragPlan!=null)dragPlan.cancel();dragPlan=null;for(View v:dragSlots.values()){v.animate().cancel();v.setTranslationX(0);v.setTranslationY(0);v.setAlpha(1);if(v.getParent() instanceof FrameLayout){FrameLayout frame=(FrameLayout)v.getParent();for(int k=0;k<frame.getChildCount();k++)if(frame.getChildAt(k)!=v)frame.getChildAt(k).setVisibility(View.VISIBLE);}}ui.post(()->{if(alive&&visible&&!idle&&page==2)showPanel();});}
 final Map<String,Bitmap> appIconCache=new LinkedHashMap<>();final Map<Button,String> appIconFingerprints=new HashMap<>();
 Bitmap appBitmap(Workbench.Action a,boolean ambientMode){if(a==null||a.icon.isEmpty()||!catalogue.launchEnabled||!online)return null;String key=a.id+":"+a.icon+":"+ambientMode;Bitmap cached=appIconCache.get(key);if(cached!=null)return cached;
  try{byte[] bytes=android.util.Base64.decode(a.icon,android.util.Base64.DEFAULT);BitmapFactory.Options meta=new BitmapFactory.Options();meta.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,meta);if(!"image/png".equals(meta.outMimeType)||meta.outWidth<1||meta.outHeight<1||meta.outWidth>128||meta.outHeight>128)return null;Bitmap original=BitmapFactory.decodeByteArray(bytes,0,bytes.length);if(original==null)return null;Bitmap out=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(out);float k=60f/Math.max(original.getWidth(),original.getHeight());float w=original.getWidth()*k,h=original.getHeight()*k;canvas.drawBitmap(original,null,new RectF((64-w)/2,(64-h)/2,(64+w)/2,(64+h)/2),new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG));if(ambientMode){for(int y=0;y<64;y++)for(int x=0;x<64;x++){int px=out.getPixel(x,y);int v=145+(int)(110*(.2126*Color.red(px)+.7152*Color.green(px)+.0722*Color.blue(px))/255);out.setPixel(x,y,Color.argb(Color.alpha(px),v,v,v));}}if(appIconCache.size()>=64)appIconCache.clear();appIconCache.put(key,out);return out;}catch(Exception e){return null;}
 }
 Drawable workbenchIcon(Workbench.Tile t,int size,boolean ambientMode){Bitmap bmp=appBitmap(Workbench.launch(t,catalogue),ambientMode);if(bmp==null)return iconDrawable(tileGlyph(t),size,ambientMode?0xfffafafa:INK);android.graphics.drawable.BitmapDrawable d=new android.graphics.drawable.BitmapDrawable(getResources(),bmp);d.setBounds(0,0,dp(size),dp(size));return new SizedIcon(d,dp(size));}
 static final class SizedIcon extends Drawable{final Drawable image;final int size;SizedIcon(Drawable image,int size){this.image=image;this.size=size;}public int getIntrinsicWidth(){return size;}public int getIntrinsicHeight(){return size;}public void draw(Canvas c){image.setBounds(getBounds());image.draw(c);}public void setAlpha(int a){image.setAlpha(a);}public void setColorFilter(ColorFilter f){image.setColorFilter(f);}public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}}
 int tileIconSize(Workbench.Tile t){int base=workbenchSize==0?22:workbenchSize==2?32:26;int area=t.spanW*t.spanH;return base+(area==4?12:area==2?5:0);}
 void styleTileContents(Button b,Workbench.Tile t,int width,int height){
  int icon=tileIconSize(t),gap=LayoutPolicy.tileLabelGap(workbenchSize,height);float fontScale=getResources().getConfiguration().fontScale;int lines=b.getPaint().measureText(b.getText().toString())>dp(width-8)?2:1;
  int titleHeight=Math.round((width<72?11:LayoutPolicy.label(workbenchSize))*fontScale*1.3f*lines);
  icon=Math.max(16,Math.min(icon,height-gap-titleHeight-8));int pad=Math.max(4,(height-icon-gap-titleHeight)/2);
  b.setPadding(dp(6),dp(pad),dp(6),dp(pad));b.setCompoundDrawablePadding(dp(gap));
  b.setCompoundDrawablesWithIntrinsicBounds(null,workbenchIcon(t,icon,false),null,null);
 }
 Button tileButton(String label,String glyph,int width,Runnable task){
  Button b=button(label,GLASS,task);b.setStateListAnimator(null);b.setTextSize(width<72?11:LayoutPolicy.label(workbenchSize));b.setPadding(dp(4),dp(4),dp(4),dp(4));b.setMinimumHeight(dp(48));b.setMinHeight(dp(48));b.setMaxLines(2);b.setGravity(Gravity.CENTER);
  b.setBackground(control(b,GLASS,24));b.setCompoundDrawablesWithIntrinsicBounds(null,iconDrawable(glyph,LayoutPolicy.icon(workbenchSize),INK),null,null);b.setCompoundDrawablePadding(dp(workbenchSize==0?4:8));b.setElevation(dp(4));
  b.setTag("tile");b.setSoundEffectsEnabled(false);b.setOnClickListener(v->{noteLampUserActivity();if(!editing)materialFeedback(b,shapeCue(tileViews.get(b)));task.run();});b.setContentDescription(label);b.setOnTouchListener((v,e)->{int a=e.getActionMasked();if(a==MotionEvent.ACTION_DOWN&&b.isEnabled()){if(motionAllowed())b.animate().scaleX(.96f).scaleY(.96f).setDuration(100).start();}else if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL){b.animate().cancel();if(motionAllowed())b.animate().scaleX(1).scaleY(1).setDuration(160).start();else{b.setScaleX(1);b.setScaleY(1);}}return false;});return b;
 }
 String tileGlyph(Workbench.Tile t){if(t.type.equals("voice"))return "mic";if(t.type.equals("key"))return t.ids.get(0).equals("ctrl_c")?"stop":t.ids.get(0);String id=t.ids.get(0);if(Workbench.fixedSystem(id)||Workbench.fixedEditor(id))return id;Workbench.Action a=catalogue.actions.get(id);return a!=null&&a.kind.equals("mouse")?"mouse":"apps";}
 void moveTile(int from,int to){if(Workbench.move(tiles,from,to)){lastTap=SystemClock.elapsedRealtime();saveTiles();playEffect(2);showPanel();}}
 void saveTiles(){getPreferences(0).edit().putString("workbench_tiles",Workbench.save(tiles)).apply();boolean invalid=false;for(String id:new HashSet<>(motionEnabled))if(boundTile(id)==null){motionEnabled.remove(id);invalid=true;}if(invalid)saveGestures();}
 boolean voiceInProgress(){return capture!=null||voicePreparing||transcribing;}
 boolean otherActionBusy(){return keyBusy||workbenchBusy||actionBusy;}
 void activate(Workbench.Tile t){if(editing||dragActive)return;if(t.type.equals("voice")){toggleVoice();return;}if(voiceInProgress()){say(UiLex.s("请先结束当前语音操作"));return;}if(t.type.equals("key")){if(!online||!remote){say(UiLex.s("电脑编辑器遥控未授权"));return;}if(keyBusy){say(UiLex.s("上一条按键处理中"));return;}String key=t.ids.get(0);if(key.equals("ctrl_c"))confirm(UiLex.s("停止当前电脑任务？"),UiLex.s("发送 Ctrl+C 可能中断工作。"),()->sendKey(key));else sendKey(key);return;}if(!online||!tilePermitted(t)){say(UiLex.s("请在电脑端授权并配置此操作"));return;}runWorkbench(t);}
 boolean tilePermitted(Workbench.Tile t){if(!t.ids.isEmpty()&&Workbench.fixedEditor(t.ids.get(0))&&!followForeground)return false;return catalogue.permitted(t,remote);}
 void refreshWorkbench(){if(idle){refreshAmbient();return;}if(page!=2)return;for(Map.Entry<Button,Workbench.Tile> e:tileViews.entrySet()){Button b=e.getKey();Workbench.Tile t=e.getValue();boolean allowed=editing||t.type.equals("voice")&&(capture!=null||online&&remote&&ready&&!voicePreparing&&!transcribing&&!otherActionBusy())||!voiceInProgress()&&(t.type.equals("key")&&online&&remote&&!keyBusy||t.type.equals("action")&&online&&!workbenchBusy&&tilePermitted(t));b.setEnabled(true);if(!dragActive)b.setAlpha(allowed?1f:.48f);if(Build.VERSION.SDK_INT>=30)b.setStateDescription((editing?BackgroundSupport.tr("点按编辑或删除，","Tap to edit or delete, "):allowed?UiLex.s("可用，"):UiLex.s("暂不可用，"))+UiLex.s("占位 ")+t.spanLabel()+UiLex.s("，长按排序"));if(!t.type.equals("voice")){String name=Workbench.tileName(t,catalogue);if(!name.contentEquals(b.getText()))b.setText(name);Workbench.Action app=Workbench.launch(t,catalogue);String signature=app==null?"":(catalogue.launchEnabled&&online?app.icon:"")+":"+name;String prior=appIconFingerprints.get(b);if(!signature.equals(prior)){appIconFingerprints.put(b,signature);int width=b.getWidth()>0?Math.round(b.getWidth()/getResources().getDisplayMetrics().density):whiteUnit*t.spanW+whiteGap*(t.spanW-1);int height=b.getHeight()>0?Math.round(b.getHeight()/getResources().getDisplayMetrics().density):whiteUnit*t.spanH+whiteGap*(t.spanH-1);styleTileContents(b,t,width,height);b.setContentDescription(editing?name+"，"+t.spanLabel()+BackgroundSupport.tr("，点按编辑或删除，长按拖动",", tap to edit or delete, hold to reorder"):name);}}if(t.type.equals("voice")){String label=capture!=null?UiLex.s("结束录音"):voicePreparing?UiLex.s("确认目标…"):transcribing?UiLex.s("正在转写…"):Workbench.tileName(t,catalogue);String glyph=capture!=null?"stop":"mic";if(!label.contentEquals(b.getText())){b.setText(label);b.setContentDescription(editing?label+"，"+t.spanLabel()+BackgroundSupport.tr("，点按编辑或删除，长按拖动",", tap to edit or delete, hold to reorder"):label);b.setCompoundDrawablesWithIntrinsicBounds(null,iconDrawable(glyph,tileIconSize(t),INK),null,null);}}}
  if(workbenchInfo!=null){String v=!online?"":!catalogue.available?UiLex.s("电脑端未提供工作台动作"):!catalogue.sysEnabled&&!catalogue.launchEnabled?UiLex.s("系统操作与软件启动尚未授权"):!catalogue.sysEnabled?UiLex.s("系统操作尚未授权"):!catalogue.launchEnabled?UiLex.s("软件启动尚未授权"):"";workbenchInfo.setText(v);workbenchInfo.setVisibility(v.isEmpty()?View.GONE:View.VISIBLE);}
 }
 volatile boolean installedSupported=false,installedEnabled=false;
 final ExecutorService appsNet=Executors.newSingleThreadExecutor();
 volatile int appGeneration=0;AlertDialog appPanel;EditText appSearch;TextView appListStatus;ListView appList;Button appMore,appRetry;String appRevision="";int appNext=-1,appTotal=0,appLoadRetries=0;boolean appAdding=false;final ArrayList<InstalledApps.Item> appRows=new ArrayList<>();
 final Runnable appSearchTask=()->fetchInstalledApps(false);
 final Runnable appLoadingTask=()->fetchInstalledApps(false);
 boolean appContext(int generation,int connection){return alive&&visible&&lampForeground&&!idle&&editing&&page==2&&paired&&online&&installedEnabled&&generation==appGeneration&&connection==epoch;}
 LanApi.Config appConfig()throws Exception{return Pair.read(this);}
 LanApi appApi(LanApi.Config c){return Pair.api(this,c);}
 void closeInstalledApps(){appGeneration++;ui.removeCallbacks(appSearchTask);ui.removeCallbacks(appLoadingTask);appAdding=false;AlertDialog old=appPanel;appPanel=null;appRows.clear();if(old!=null&&old.isShowing())old.dismiss();}
 void setAppPermission(boolean support,boolean enabled){installedSupported=support;installedEnabled=support&&enabled;if(!installedEnabled&&appPanel!=null){closeInstalledApps();say(UiLex.s("应用目录已停用，请在电脑确认授权"));}}
 void installedGuide(){GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("添加电脑应用")).setMessage(UiLex.s("在电脑 duolinks 的工作台中选择添加应用。如目录中没有所需软件，请在电脑端手动选择应用位置。")).setPositiveButton(UiLex.s("完成"),null).setNegativeButton(UiLex.s("已配置应用"),(d,w)->showLegacyCategory(4)).show();}
 void openInstalledApps(){if(!editing||page!=2||idle)return;if(!online||!paired||!installedSupported||!installedEnabled){GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("已安装应用")).setMessage(!online?UiLex.s("电脑未连接。"):!installedSupported?UiLex.s("电脑端不支持应用目录。请更新电脑 duolinks。"):UiLex.s("请在电脑端授权手机浏览并添加已安装应用，同时启用软件启动权限。")).setPositiveButton(UiLex.s("已配置应用"),(d,w)->showLegacyCategory(4)).setNegativeButton(UiLex.s("手动选择位置"),(d,w)->installedGuide()).show();return;}
  closeInstalledApps();lastTap=SystemClock.elapsedRealtime();
  LinearLayout c=new LinearLayout(this);c.setOrientation(1);c.setPadding(dp(20),dp(8),dp(20),dp(8));
  appSearch=new EditText(this);appSearch.setSingleLine(true);appSearch.setHint(UiLex.s("搜索应用名称"));appSearch.setTextColor(INK);appSearch.setHintTextColor(MUTED);appSearch.setInputType(InputType.TYPE_CLASS_TEXT);appSearch.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(80)});appSearch.setContentDescription(UiLex.s("搜索已安装电脑应用"));add(c,appSearch);gap(c,8);
  appListStatus=txt(UiLex.s("加载应用目录…"),13,MUTED,false);add(c,appListStatus);
  appList=new ListView(this);appList.setDivider(new android.graphics.drawable.ColorDrawable(darkTheme?0xff38383a:0xffe8e8ea));appList.setDividerHeight(dp(1));int h=Math.max(100,Math.min(360,screenHeight()-315));c.addView(appList,new LinearLayout.LayoutParams(-1,dp(h)));appList.setAdapter(new BaseAdapter(){public int getCount(){return appRows.size();}public Object getItem(int p){return appRows.get(p);}public long getItemId(int p){return p;}public View getView(int p,View recycled,ViewGroup parent){InstalledApps.Item item=appRows.get(p);LinearLayout line=row();line.setGravity(Gravity.CENTER_VERTICAL);line.setMinimumHeight(dp(56));line.setPadding(0,dp(4),0,dp(4));
    ImageView icon=new ImageView(MainActivity.this);icon.setImageDrawable(iconDrawable("apps",24,INK));if(!item.icon.isEmpty())try{byte[] raw=android.util.Base64.decode(item.icon,android.util.Base64.DEFAULT);BitmapFactory.Options check=new BitmapFactory.Options();check.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(raw,0,raw.length,check);if("image/png".equals(check.outMimeType)&&check.outWidth>0&&check.outHeight>0&&check.outWidth<=128&&check.outHeight<=128){Bitmap bmp=BitmapFactory.decodeByteArray(raw,0,raw.length);if(bmp!=null)icon.setImageBitmap(bmp);}}catch(Exception ignored){}line.addView(icon,new LinearLayout.LayoutParams(dp(32),dp(32)));
    TextView t=txt(item.label,15,INK,true);t.setMaxLines(2);t.setEllipsize(android.text.TextUtils.TruncateAt.END);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(12);line.addView(t,lp);boolean already=appItemPresent(item);TextView marker=txt(already?UiLex.s("已添加"):!item.available?UiLex.s("不可用"):"＋",13,MUTED,false);marker.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);line.addView(marker,new LinearLayout.LayoutParams(-2,-2));line.setAlpha(item.available||already?1f:.5f);return line;}});
  appList.setOnItemClickListener((v,r,index,id)->{if(index>=0&&index<appRows.size())selectInstalledApp(appRows.get(index));});
  LinearLayout tools=row();appRetry=button(UiLex.s("刷新"),GLASS,()->{appLoadRetries=0;fetchInstalledApps(false);});appMore=button(UiLex.s("下一页"),GLASS,()->fetchInstalledApps(true));tools.addView(appRetry,new LinearLayout.LayoutParams(0,dp(48),1));LinearLayout.LayoutParams more=new LinearLayout.LayoutParams(0,dp(48),1);more.leftMargin=dp(8);tools.addView(appMore,more);add(c,tools);gap(c,8);
  appPanel=GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("已安装应用")).setView(c).setPositiveButton(UiLex.s("关闭"),null).setNeutralButton(UiLex.s("手动选择位置"),(d,w)->installedGuide()).setNegativeButton(UiLex.s("已配置应用"),(d,w)->showLegacyCategory(4)).create();AlertDialog active=appPanel;active.setOnDismissListener(d->{if(appPanel==active){appPanel=null;appGeneration++;ui.removeCallbacks(appSearchTask);ui.removeCallbacks(appLoadingTask);appAdding=false;appRows.clear();}});active.show();
  appSearch.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){if(appPanel!=active||appAdding)return;appGeneration++;appLoadRetries=0;ui.removeCallbacks(appLoadingTask);appRows.clear();appRevision="";appNext=-1;updateAppList(UiLex.s("搜索中…"));ui.removeCallbacks(appSearchTask);ui.postDelayed(appSearchTask,250);}public void afterTextChanged(android.text.Editable e){}});
  appLoadRetries=0;fetchInstalledApps(false);
 }
 boolean appItemPresent(InstalledApps.Item item){if(item.actionId.isEmpty())return false;for(Workbench.Tile t:tiles)if(t.type.equals("action")&&t.ids.size()==1&&t.ids.get(0).equals(item.actionId))return true;return false;}
 void updateAppList(String statusText){if(appPanel==null)return;appListStatus.setText(statusText);((BaseAdapter)appList.getAdapter()).notifyDataSetChanged();appMore.setEnabled(appNext>=0&&!appAdding);appSearch.setEnabled(!appAdding);appRetry.setEnabled(!appAdding);}
 void fetchInstalledApps(boolean next){if(appPanel==null||appAdding)return;ui.removeCallbacks(appLoadingTask);if(!installedEnabled||!online){closeInstalledApps();return;}if(next&&appNext<0)return;final int connection=epoch,generation=++appGeneration,offset=next?appNext:0;final String query=appSearch.getText().toString(),priorRevision=appRevision;final LanApi.Config cfg;try{cfg=appConfig();}catch(Exception e){updateAppList(Pair.hint(e));return;}
  if(!next){appRows.clear();appRevision="";}appNext=-1;updateAppList(UiLex.s("加载应用目录…"));
  appsNet.execute(()->{InstalledApps.Page data=null;String failure="";boolean revoked=false;try{if(!appContext(generation,connection))return;data=appApi(cfg).installedApps(query,offset);}catch(Exception e){failure=Pair.hint(e);revoked=e instanceof LanApi.Fault&&(((LanApi.Fault)e).code==401||((LanApi.Fault)e).code==403);}final InstalledApps.Page response=data;final String error=failure;final boolean denied=revoked;ui.post(()->{if(appPanel==null||!appContext(generation,connection))return;if(denied){setAppPermission(installedSupported,false);return;}if(response==null){updateAppList(error);return;}if(next&&!priorRevision.equals(response.revision)){appRows.clear();appNext=-1;appRevision="";updateAppList(UiLex.s("目录已更新，请刷新"));return;}appRevision=response.revision;appTotal=response.total;appNext=response.next;Set<String> seen=new HashSet<>();for(InstalledApps.Item item:appRows)seen.add(item.id);for(InstalledApps.Item item:response.items)if(seen.add(item.id))appRows.add(item);updateAppList(response.loading?UiLex.s("电脑正在扫描应用…"):appRows.isEmpty()?UiLex.s("未找到应用，可在电脑端手动选择位置"):appRows.size()+" / "+appTotal+UiLex.s(" 项"));if(response.loading&&appLoadRetries++<5)ui.postDelayed(appLoadingTask,1000);});});
 }
 void selectInstalledApp(InstalledApps.Item item){if(appPanel==null||appAdding||appItemPresent(item))return;if(!item.available){updateAppList(UiLex.s("未找到可靠启动入口，请在电脑端手动选择位置"));return;}if(tiles.size()>=Workbench.MAX_TILES){updateAppList(UiLex.s("工作台已满"));return;}if(!appContext(appGeneration,epoch)||!InstalledApps.opaque(appRevision))return;final int generation=++appGeneration,connection=epoch;final String revision=appRevision;final LanApi.Config cfg;try{cfg=appConfig();}catch(Exception e){updateAppList(Pair.hint(e));return;}appAdding=true;updateAppList(UiLex.s("正在登记 · ")+item.label);
  appsNet.execute(()->{Workbench.Action result=null;String failure="";boolean revoked=false;try{if(!appContext(generation,connection))return;result=appApi(cfg).addInstalledApp(item.id,revision);}catch(Exception e){failure=Pair.hint(e);revoked=e instanceof LanApi.Fault&&(((LanApi.Fault)e).code==401||((LanApi.Fault)e).code==403);}final Workbench.Action action=result;final String error=failure;final boolean denied=revoked;ui.post(()->{if(appPanel==null||!appContext(generation,connection))return;appAdding=false;if(denied){setAppPermission(installedSupported,false);return;}if(action==null){updateAppList(error);return;}Workbench.Tile tile=InstalledApps.tile(action);if(Workbench.add(tiles,tile)){catalogue.actions.put(action.id,action);saveTiles();playEffect(2);}closeInstalledApps();showPanel();fetchWorkbench(true);say(UiLex.s("已添加 · ")+Workbench.tileName(tile,catalogue));});});
 }
 void showAdd(){if(!editing)return;
  String[] names=UiLex.list(Workbench.CATEGORIES);for(int i=0;i<names.length;i++){int n=Workbench.availableTiles(tiles,catalogue,i).size();names[i]=i==4?UiLex.s("软件与自定义"):names[i]+" · "+n+UiLex.s(" 项");}
  GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("添加组件")).setItems(names,(d,i)->showAddCategory(i)).setNegativeButton(UiLex.s("取消"),null).show();
 }
 void showAddCategory(int category){if(!editing)return;if(category==4){GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("软件与自定义")).setItems(new String[]{UiLex.s("添加已安装应用"),UiLex.s("已配置应用与组合"),UiLex.s("手动选择应用位置")},(d,i)->{if(i==0)openInstalledApps();else if(i==1)showLegacyCategory(4);else installedGuide();}).setNegativeButton(UiLex.s("返回分类"),(d,w)->showAdd()).show();return;}showLegacyCategory(category);}
 void showLegacyCategory(int category){if(!editing)return;
  List<Workbench.Tile> choices=Workbench.availableTiles(tiles,catalogue,category);boolean combo=category==4;List<String> names=new ArrayList<>();
  for(Workbench.Tile t:choices){boolean permitted=t.type.equals("voice")||t.type.equals("key")||tilePermitted(t);names.add(Workbench.tileName(t,catalogue)+(permitted?"":UiLex.s(" · 需电脑授权")));}
  if(combo)names.add(UiLex.s("组合启动多个软件…"));
  if(names.isEmpty()){GlassPopup.builder(this,darkTheme).setTitle(UiLex.s(Workbench.CATEGORIES[category])).setMessage(category==3||category==1||category==2?UiLex.s("尚无更多项目。请连接并更新电脑端 duolinks，刷新动作列表。"):UiLex.s("此分类没有可添加的组件。")).setPositiveButton(UiLex.s("返回分类"),(d,w)->showAdd()).show();return;}
  GlassPopup.builder(this,darkTheme).setTitle(UiLex.s(Workbench.CATEGORIES[category])).setItems(names.toArray(new String[0]),(dialog,index)->{
   if(combo&&index==choices.size()){showCombination();return;}Workbench.Tile chosen=choices.get(index);
   // Dynamic extension must still exist in the authenticated current directory; no action is executed by adding.
   if(chosen.type.equals("action")&&!Workbench.originalSystem(chosen.ids.get(0))&&!catalogue.actions.containsKey(chosen.ids.get(0))){say(UiLex.s("电脑动作已改变，请刷新后再添加"));return;}
   if(!Workbench.add(tiles,chosen)){say(UiLex.s("工作台已满或动作已存在"));return;}saveTiles();playEffect(2);showPanel();
  }).setNegativeButton(UiLex.s("返回分类"),(d,w)->showAdd()).show();
 }
 void showCombination(){List<Workbench.Action> apps=new ArrayList<>();for(Workbench.Action a:catalogue.actions.values())if(a.kind.equals("launch"))apps.add(a);if(apps.size()<2){say(UiLex.s("请先在电脑配置至少两个允许的软件"));return;}String[] labels=new String[apps.size()];boolean[] selected=new boolean[apps.size()];for(int i=0;i<apps.size();i++)labels[i]=apps.get(i).label;
  GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("选择软件（最多8个）")).setMultiChoiceItems(labels,selected,(d,i,on)->selected[i]=on).setPositiveButton(UiLex.s("下一步"),(d,w)->{List<String> ids=new ArrayList<>();for(int i=0;i<apps.size();i++)if(selected[i])ids.add(apps.get(i).id);if(ids.size()<2||ids.size()>8){say(UiLex.s("请选择2–8个软件"));return;}EditText name=new EditText(this);name.setSingleLine(true);name.setText(UiLex.s("启动软件组"));name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(40)});GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("组合名称")).setView(name).setPositiveButton(UiLex.s("添加"),(x,y)->{try{Workbench.Tile t=Workbench.combination(name.getText().toString(),ids,catalogue);if(!Workbench.add(tiles,t)){say(UiLex.s("组件已存在或已满"));return;}saveTiles();playEffect(2);showPanel();}catch(Exception e){say(UiLex.s("请重新选择电脑允许的软件"));}}).setNegativeButton(UiLex.s("取消"),null).show();}).setNegativeButton(UiLex.s("取消"),null).show();
 }
 void fetchWorkbench(boolean announce){if(!paired||!online||Pair.authRequired(this)||pairBusy||workbenchFetch)return;workbenchFetch=true;lastCatalogue=SystemClock.elapsedRealtime();int gen=epoch;final LanApi.Config cfg;try{cfg=stateConfig();}catch(Exception e){workbenchFetch=false;return;}
  net.execute(()->{Workbench.Catalogue c;try{if(gen!=epoch||!alive||Pair.authRequired(this))throw new java.io.IOException(UiLex.s("已取消"));c=new Workbench.Catalogue(stateApi(cfg).workbench());}catch(Exception e){c=new Workbench.Catalogue(null);}final Workbench.Catalogue result=c;ui.post(()->{workbenchFetch=false;if(!alive||gen!=epoch)return;catalogue=result;if(!result.launchEnabled)appIconCache.clear();boolean addAppVoice=false;if(result.actions.containsKey("edit.app_voice")&&!getPreferences(0).getBoolean("app_voice_v41_added",false)&&!editing&&!dragActive&&!aodTouching&&!voiceInProgress()){addAppVoice=Workbench.addAppVoice(tiles,result);getPreferences(0).edit().putBoolean("app_voice_v41_added",true).apply();if(addAppVoice)saveTiles();}if(Workbench.supportsQuickCapture(result)&&!getPreferences(0).getBoolean("capture_v16_migrated",false)&&!editing&&!dragActive&&(!idle||!aodTouching)&&capture==null&&!voicePreparing&&!transcribing){boolean changed=Workbench.migrateCapture(tiles,result);getPreferences(0).edit().putBoolean("capture_v16_migrated",true).apply();if(changed){saveTiles();if(idle&&page==2)renderAmbient();else if(page==2)showPanel();}}if(addAppVoice){if(idle&&page==2)renderAmbient();else if(page==2)showPanel();}refreshWorkbench();if(announce&&!result.available)say(UiLex.s("请更新或重新连接电脑端"));});});
 }
 void runWorkbench(Workbench.Tile t){if(!lampForeground)return;if(voiceInProgress()){say(UiLex.s("请先结束当前语音操作"));return;}if(workbenchBusy||editing||!online||!tilePermitted(t))return;final LanApi.Config cfg;try{cfg=stateConfig();}catch(Exception e){say(Pair.hint(e));return;}workbenchBusy=true;int gen=epoch;long gate=commandGeneration;refreshWorkbench();net.execute(()->{boolean ok=false;String message;
  try{if(!commandCurrent(gen,gate)||editing||!tilePermitted(t))throw new LanApi.Cancelled();boolean screenshot=t.ids.size()==1&&Workbench.quickCapture(t.ids.get(0));boolean appVoice=t.ids.size()==1&&Workbench.appVoice(t.ids.get(0));stateApi(cfg).guarded(()->commandCurrent(gen,gate)&&!editing&&tilePermitted(t)).workbenchRun(t.ids,Workbench.supportsQuickCapture(catalogue)||screenshot||appVoice?"tap":null);ok=true;message=screenshot?UiLex.s("已保存到电脑"):appVoice?UiLex.s("电脑应用已接收语音启动请求"):UiLex.s("电脑已确认 · ")+Workbench.tileName(t,catalogue);}catch(Exception e){message=t.ids.size()==1&&Workbench.appVoice(t.ids.get(0))&&e instanceof LanApi.Fault&&((LanApi.Fault)e).code==409?UiLex.s("当前电脑应用未确认语音入口，请在电脑设置"):Pair.hint(e);}final boolean success=ok;final String m=message;ui.post(()->{workbenchBusy=false;if(!alive||gen!=epoch)return;if(success)playEffect(1);else fetchWorkbench(false);say(m);refreshWorkbench();});});
 }
 void fitLightViewport(ScrollView sv){
  if(page!=0||idle||lampSlot==null||sv.getHeight()<=0||body==null||body.getHeight()<=0)return;
  final FrameLayout target=lampSlot;int reserve=Math.round(8*getResources().getDisplayMetrics().density);
  int overflow=Math.max(0,body.getHeight()-sv.getHeight()-reserve);
  int old=target.getLayoutParams().height,minimum=dp(LayoutPolicy.lightLampHeight(screenHeight()));
  if(overflow>reserve&&old>minimum){final int next=Math.max(minimum,old-overflow);if(next<old)target.post(()->{if(lampSlot!=target||page!=0)return;ViewGroup.LayoutParams lp=target.getLayoutParams();if(lp.height>next){lp.height=next;target.setLayoutParams(lp);}});}
 }
 final ExecutorService statsNet=Executors.newSingleThreadExecutor();
 DailyStats.Capability statsCapability=new DailyStats.Capability(null);DailyStats statsDay;String statsDate=null,statsToday=null,statsError="";volatile int statsGeneration=0;boolean statsBusy=false,statsAgain=false;long lastStatsPoll=0;TextView statsDateView,statsComputer,statsPhone,statsIdle,statsSlacking,statsCoverage,statsNote,statsAverage,statsLightDetail,statsUsageDetail;DayLightChart dailyChart;DayUsageChart usageChart;Switch statConsent;boolean updatingStatConsent=false;
 void statsPage(){LinearLayout group=new LinearLayout(this);group.setOrientation(1);add(body,group);LinearLayout title=row();title.setGravity(Gravity.CENTER_VERTICAL);add(group,title);TextView h=txt(UiLex.s("统计"),screenWidth()<340?26:30,INK,true);title.addView(h,new LinearLayout.LayoutParams(0,-2,1));Button reload=button(UiLex.s("刷新"),GLASS,()->fetchStats(true));title.addView(reload,new LinearLayout.LayoutParams(dp(UiLex.english?94:76),dp(48)));gap(group,16);
  LinearLayout dates=row();dates.setGravity(Gravity.CENTER_VERTICAL);dates.setPadding(dp(4),0,dp(4),0);dates.setBackground(GlassMaterial.surface(dp(26),false,darkTheme));Button prev=button("‹",GLASS,()->changeStatsDay(-1)),next=button("›",GLASS,()->changeStatsDay(1));prev.setContentDescription(UiLex.s("上一日"));next.setContentDescription(UiLex.s("下一日"));dates.addView(prev,new LinearLayout.LayoutParams(dp(48),dp(48)));statsDateView=txt(UiLex.s("今日"),16,INK,true);statsDateView.setGravity(Gravity.CENTER);dates.addView(statsDateView,new LinearLayout.LayoutParams(0,-2,1));dates.addView(next,new LinearLayout.LayoutParams(dp(48),dp(48)));add(group,dates);gap(group,16);
  LinearLayout overview=statsCard();add(group,overview);
  TextView caption=txt(UiLex.s("平均环境光"),14,MUTED,true);add(overview,caption);statsAverage=txt("—",screenWidth()<340?31:36,darkTheme?0xffe9bb64:0xff8d5d0d,true);statsAverage.setFontFeatureSettings("tnum");add(overview,statsAverage);gap(overview,12);
  LinearLayout summaries=row();statsComputer=statsMetric(summaries,"电脑使用",darkTheme?0xffa9c4e5:0xff4e6788,false);statsSlacking=statsMetric(summaries,"可能摸鱼时间（估算）",darkTheme?0xffefb778:0xff9a632b,true);add(overview,summaries);gap(overview,12);
  LinearLayout components=row();statsPhone=statsMetric(components,"手机重叠",darkTheme?0xffefb778:0xff9a632b,false);statsIdle=statsMetric(components,"电脑空闲（可能摸鱼）",darkTheme?0xffc4b1e5:0xff705b9e,true);add(overview,components);gap(overview,8);statsCoverage=txt("",12,MUTED,false);add(overview,statsCoverage);gap(group,24);
  LinearLayout light=statsCard();add(group,light);add(light,txt(UiLex.s("环境光趋势"),19,INK,true));add(light,txt(UiLex.s("照度 · lx"),12,MUTED,false));gap(light,8);dailyChart=new DayLightChart(this,darkTheme);add(light,dailyChart);dailyChart.getLayoutParams().height=dp(178);statsLightDetail=txt(UiLex.s("暂无环境光记录"),12,MUTED,false);add(light,statsLightDetail);dailyChart.onSelect(t->setIfChanged(statsLightDetail,t));gap(group,24);
  LinearLayout usage=statsCard();add(group,usage);add(usage,txt(UiLex.s("使用时段"),19,INK,true));add(usage,txt(UiLex.s("每小时 · 分钟"),12,MUTED,false));gap(usage,8);
  LinearLayout legends=row();TextView computerLegend=txt(UiLex.s("● 电脑"),12,darkTheme?0xff8cafd3:0xff526d91,true),phoneLegend=txt(UiLex.s("● 手机重叠"),12,darkTheme?0xffe9ab67:0xff91591e,true),idleLegend=txt(UiLex.s("● 电脑空闲"),12,darkTheme?0xffc4b1e5:0xff705b9e,true);legends.addView(computerLegend,new LinearLayout.LayoutParams(0,-2,1));legends.addView(phoneLegend,new LinearLayout.LayoutParams(0,-2,1.3f));legends.addView(idleLegend,new LinearLayout.LayoutParams(0,-2,1.3f));add(usage,legends);
  usageChart=new DayUsageChart(this,darkTheme);add(usage,usageChart);usageChart.getLayoutParams().height=dp(152);statsUsageDetail=txt(UiLex.s("手机重叠属于电脑使用时间；空闲单独统计"),12,MUTED,false);add(usage,statsUsageDetail);usageChart.onSelect(t->setIfChanged(statsUsageDetail,t));gap(group,12);
  phoneSummary91=txt("",14,INK,false);add(group,phoneSummary91);statsNote=txt("",13,MUTED,false);add(group,statsNote);gap(group,16);statConsent=new GlassToggle(this,darkTheme);statConsent.setText(UiLex.s("参与手机活动估算"));statConsent.setTextColor(INK);statConsent.setMinimumHeight(dp(56));statConsent.setChecked(SyncIntent.stats(this));statConsent.setOnCheckedChangeListener((b,on)->{if(updatingStatConsent)return;if(on){GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("启用摸鱼时间估算")).setMessage(UiLex.s("仅发送屏幕互动及持拿状态两个布尔值，不读取其他应用名称、内容或记录。仅电脑活跃时累计，断连、锁屏停止。")).setPositiveButton(UiLex.s("启用"),(d,w)->{setStatsConsent(true);refreshStats();}).setNegativeButton(UiLex.s("取消"),(d,w)->refreshStats()).setOnCancelListener(d->refreshStats()).show();}else setStatsConsent(false);});add(group,statConsent);
  add(group,txt(UiLex.s("电脑空闲不等于实际摸鱼。仅统计本人使用情况。"),12,MUTED,false));refreshStats();fetchStats(false);
 }
 TextView statsMetric(LinearLayout row,String label,int color,boolean right){LinearLayout card=new LinearLayout(this);card.setOrientation(1);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);if(right)lp.leftMargin=dp(12);row.addView(card,lp);TextView title=txt(UiLex.s(label),12,MUTED,true);title.setMinHeight(dp(40));add(card,title);TextView num=txt("—",screenWidth()<350?19:22,color,true);num.setFontFeatureSettings("tnum");add(card,num);return num;}
 LinearLayout statsCard(){LinearLayout c=new LinearLayout(this);c.setOrientation(1);c.setPadding(dp(16),dp(16),dp(16),dp(16));c.setBackground(GlassMaterial.surface(dp(24),false,darkTheme));return c;}
 void changeStatsDay(int delta){String basis=statsDay!=null?statsDay.date:statsDate;if(basis==null)return;try{java.time.LocalDate d=java.time.LocalDate.parse(basis).plusDays(delta);if(statsToday!=null){java.time.LocalDate today=java.time.LocalDate.parse(statsToday);if(d.isAfter(today)||d.isBefore(today.minusDays(29)))return;}statsDate=d.toString();statsDay=null;statsGeneration++;refreshStats();fetchStats(true);}catch(Exception ignored){}}
 void setStatsConsent(boolean enabled){if(!enabled){boolean was=SyncIntent.stats(this);SyncIntent.stats(this,false);if(was||UsageStatsLoop.running)startService(new Intent(this,LuxService.class).setAction("stop_stats"));refreshStats();return;}if(!paired||!online||!statsCapability.enabled){refreshStats();say(UiLex.s("请在电脑启用统计并连接设备"));return;}if(sensorManager==null||LightSensors.safeDefault(sensorManager,Sensor.TYPE_ACCELEROMETER)==null){refreshStats();say(UiLex.s("本机不支持持拿检测"));return;}if(!syncPermission()){requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},45);return;}startStats();}
 void startStats(){SyncIntent.stats(this,true);restoredStats=true;try{startForegroundService(new Intent(this,LuxService.class).setAction("start_stats"));}catch(Exception e){UsageStatsLoop.note=Pair.hint(e);}refreshStats();}
 void refreshStats(){if(page!=3||statsDateView==null)return;if(statConsent!=null){updatingStatConsent=true;statConsent.setChecked(SyncIntent.stats(this));updatingStatConsent=false;}DailyStats day=statsCapability.remote&&online?statsDay:null;statsDateView.setText(day!=null?day.date:statsDate!=null?statsDate:UiLex.s("今日"));
  animateMetric(statsComputer,day==null||day.coverage<=0&&day.computer==0?"—":DailyStats.duration(day.computer));animateMetric(statsPhone,day==null||!day.phoneObserved?"—":DailyStats.duration(day.phone));animateMetric(statsIdle,day==null?"—":StatsVisual.idleDuration(day,false));animateMetric(statsSlacking,day==null?"—":StatsVisual.idleDuration(day,true));if(statsCoverage!=null)statsCoverage.setText(day==null?"":UiLex.s(day.idle.available?"仅已观测时段，实际时间可能更长。":"电脑空闲未统计；手机重叠单独显示。"));if(statsCoverage!=null)statsCoverage.setVisibility(day==null?View.GONE:View.VISIBLE);Double average=StatsVisual.average(day);animateMetric(statsAverage,average==null?"—":StatsVisual.lux(average)+" lx");dailyChart.show(day);if(usageChart!=null)usageChart.show(day);
  if(phoneSummary91!=null){String own=day==null?"":day.ownSummary(UiLex.english);setIfChanged(phoneSummary91,own);phoneSummary91.setVisibility(own.isEmpty()?View.GONE:View.VISIBLE);}
  String note=!online?UiLex.s("电脑未连接"):!statsCapability.supported?UiLex.s("电脑端需要更新"):!statsCapability.enabled?UiLex.s("电脑端统计未启用"):!statsCapability.remote?UiLex.s("请在电脑端授权手机查看统计"):!statsError.isEmpty()?statsError:statsBusy?UiLex.s("正在同步…"):SyncIntent.stats(this)?UsageStatsLoop.note:"";statsNote.setText(note);statsNote.setVisibility(note.isEmpty()?View.GONE:View.VISIBLE);}
 LanApi.Config statsConfig()throws Exception{return Pair.read(this);}
 LanApi statsApi(LanApi.Config cfg){return Pair.api(this,cfg);}
 void fetchStats(boolean explicit){if(page!=3||idle||!paired||!online||Pair.authRequired(this)||!statsCapability.remote){refreshStats();return;}if(statsBusy){statsAgain|=explicit;return;}lastStatsPoll=SystemClock.elapsedRealtime();statsBusy=true;final int generation=statsGeneration,connection=epoch;final String date=statsDate;final LanApi.Config cfg;try{cfg=statsConfig();}catch(Exception e){statsBusy=false;statsError=Pair.hint(e);refreshStats();return;}statsNet.execute(()->{DailyStats day=null;String failure="";try{if(!alive||connection!=epoch||generation!=statsGeneration)throw new java.io.IOException(UiLex.s("已取消"));day=statsApi(cfg).stats(date);}catch(Exception e){failure=Pair.hint(e);}final String error=failure;final DailyStats result=day;ui.post(()->{statsBusy=false;if(alive&&connection==epoch&&generation==statsGeneration&&statsCapability.remote){statsDay=result;if(result!=null&&date==null)statsToday=result.date;statsError=error;refreshStats();}if(statsAgain){statsAgain=false;fetchStats(false);}});});}
 void lightPage(){
  final int width=getResources().getConfiguration().screenWidthDp,height=getResources().getConfiguration().screenHeightDp;boolean compact=LayoutPolicy.compactLight(height);
  LinearLayout light=new LinearLayout(this);light.setOrientation(1);add(body,light);
  LinearLayout header=row();header.setGravity(Gravity.CENTER_VERTICAL);add(light,header);TextView heading=txt(UiLex.s("光照"),width<340||compact?26:30,INK,true);heading.setPadding(0,0,0,0);header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
  luxButton=button(UiLex.s("开启同步"),GLASS,this::toggleLux);luxButton.setElevation(dp(2));luxButton.setMinimumHeight(dp(48));luxButton.setMinHeight(dp(48));luxButton.setTextSize(width<340?14:16);inlineIcon(luxButton,"sync",20);header.addView(luxButton,new LinearLayout.LayoutParams(dp(Math.min(width/2,width<340?130:144)),-2));
  gap(light,compact?LayoutPolicy.SM:LayoutPolicy.LG);lampSlot=new FrameLayout(this);int lampH=LayoutPolicy.lightLampHeight(height);light.addView(lampSlot,new LinearLayout.LayoutParams(-1,dp(lampH)));if(visible)mountLamp();gap(light,compact?LayoutPolicy.SM:LayoutPolicy.LG);
  LinearLayout readings=new LinearLayout(this);readings.setOrientation(1);add(light,readings);
  LinearLayout meter=row();meter.setGravity(Gravity.BOTTOM);add(readings,meter);
  LinearLayout luxStack=new LinearLayout(this);luxStack.setOrientation(1);meter.addView(luxStack,new LinearLayout.LayoutParams(0,-2,1));LinearLayout sourceRow=row();sourceRow.setGravity(Gravity.CENTER_VERTICAL);lightSourceView=txt(UiLex.s("环境光"),14,MUTED,true);lightSourceView.setPadding(0,0,0,0);lightSourceView.setSingleLine(true);sourceRow.addView(lightSourceView,new LinearLayout.LayoutParams(-2,-2));lightSyncDot=new View(this);LinearLayout.LayoutParams dotParams=new LinearLayout.LayoutParams(dp(6),dp(6));dotParams.leftMargin=dp(6);sourceRow.addView(lightSyncDot,dotParams);lightSyncDot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);lightSyncDot.setBackground(bg(0xffa6aaa8,6));add(luxStack,sourceRow);
  luxView=numberMetric("— lx",width<340||compact?34:40,MetricNumberView.LUX);luxView.setPadding(0,0,0,0);luxView.setSingleLine(true);luxView.setEllipsize(android.text.TextUtils.TruncateAt.END);add(luxStack,luxView);luxMetric("— lx");
  recommendView=metric(meter,UiLex.s("推荐"));actualView=metric(meter,UiLex.s("实际"));
  gap(readings,compact?4:8);comfortGauge=new ComfortGauge(this);readings.addView(comfortGauge,new LinearLayout.LayoutParams(-1,dp(compact?26:30)));comfortGauge.setContentDescription(UiLex.s("环境光"));comfortGauge.setOnLongClickListener(v->{Comfort x=displayComfort;GlassPopup.builder(this,darkTheme).setTitle(x.label()).setMessage(x.known()?(displayLocalComfort?UiLex.s("手机实时照度"):UiLex.s("电脑融合照度"))+" "+Math.round(x.lux)+" lx · "+x.advice()+UiLex.s("，仅为桌面参考。"):UiLex.s("暂时没有有效照度。")).setPositiveButton(UiLex.s("完成"),null).show();return true;});
  luxState=txt("",12,MUTED,false);luxState.setPadding(0,0,0,0);luxState.setGravity(Gravity.CENTER_VERTICAL);luxState.setMaxLines(2);luxState.setEllipsize(android.text.TextUtils.TruncateAt.END);readings.addView(luxState,new LinearLayout.LayoutParams(-1,dp(getResources().getConfiguration().fontScale>1.25f?44:34)));lampHint=null;
  separator(light);addManualControls(light);
  separator(light);addWarmth(light);gap(light,compact?4:8);
 }
 EditText field(LinearLayout c,String label,String val,int type){add(c,txt(label,15,MUTED,true));EditText e=new EditText(this);e.setTextColor(INK);e.setTextSize(17);e.setTypeface(regular);e.setHintTextColor(MUTED);e.setSingleLine(true);e.setInputType(type);e.setText(val);e.setPadding(dp(14),dp(10),dp(14),dp(10));e.setMinHeight(dp(52));GradientDrawable edit=bg(darkTheme?0xff25272e:0xffffffff,18);edit.setStroke(dp(1),darkTheme?0xff484a52:0xffdedede);e.setBackground(edit);add(c,e);gap(c,8);return e;}
 boolean shownEnglish;
 void chooseLanguage(){String[] values={"system","zh","en"};int current=java.util.Arrays.asList(values).indexOf(UiLanguage.choice(this));
 GlassPopup.builder(this,darkTheme).setTitle(UiLex.english?"Language":"语言").setSingleChoiceItems(new String[]{UiLex.s("跟随系统"),"简体中文","English"},Math.max(0,current),(dialog,which)->{dialog.dismiss();UiLanguage.set(this,values[which]);shownEnglish=UiLex.english;status=UiLex.relabel(status);voiceState=UiLex.relabel(voiceState);showPanel();}).setNegativeButton(UiLex.s("取消"),null).show();}
 void settings(){
 String choice=UiLanguage.choice(this);String selected="system".equals(choice)?UiLex.s("跟随系统"):"zh".equals(choice)?"简体中文":"English";

  LinearLayout c=card(CONNECTION,"");connectionGrantView=txt("",13,MUTED,false);add(c,connectionGrantView);gap(c,8);
  add(c,button(UiLex.english?"Scan to connect":"扫码连接",TEAL,this::scanInvite91));gap(c,8);add(c,button(UiLex.english?"Paste PC invitation":"粘贴电脑配对信息",GLASS,this::invite91));gap(c,8);LinearLayout manual=new LinearLayout(this);manual.setOrientation(1);manual.setVisibility(View.GONE);add(c,button(UiLex.english?"Manual connection":"手动连接",GLASS,()->manual.setVisibility(manual.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE)));add(c,manual);SharedPreferences p=Pair.prefs(this);host=field(manual,UiLex.s("电脑地址"),p.getString("host",""),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);port=field(manual,UiLex.s("端口"),""+p.getInt("port",8765),InputType.TYPE_CLASS_NUMBER);token=field(manual,UiLex.s("配对令牌"),"",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);token.setHint(paired?UiLex.s("已保存，可留空"):UiLex.s("首次配对填写"));
  add(manual,button(UiLex.s("设备配对"),TEAL,this::pair));gap(c,8);
  add(c,button(UiLex.s("解除配对"),GLASS,()->confirm(UiLex.s("解除设备配对"),UiLex.s("停止采光并删除本地加密凭证。"),()->{if(voiceInProgress()||otherActionBusy()||pairBusy||brightnessBusy||warmBusy){say(UiLex.s("当前操作尚未完成"));return;}epoch++;stopAllSync();try{Pair.clear(this);resetPcBindings();paired=online=remote=ready=false;statsCapability=new DailyStats.Capability(null);statsDay=null;statsGeneration++;refreshStats();setAppPermission(false,false);appIconCache.clear();followForeground=false;foregroundApp="";catalogue=new Workbench.Catalogue(null);brightnessMissing=false;profileDirty=false;localLightMessage="";lightStatus=new LightProtocol.Status(new JSONObject());LuxService.modernFusion=false;actionsEnabled=shake=false;shakeId="";motionEnabled.clear();motionBindings.clear();saveGestures();getPreferences(0).edit().remove("shake").remove("shake_id").apply();actions=new org.json.JSONArray();watchShake();status=UiLex.s("未配对");target="";result="";showPanel();}catch(Exception e){say(Pair.hint(e));}})));
  gap(c,12);Switch notify=new GlassToggle(this,darkTheme);notify.setText(UiLex.s("连接状态提示"));notify.setChecked(connectionNotice);notify.setOnCheckedChangeListener((v,on)->{connectionNotice=on;getPreferences(0).edit().putBoolean("connection_notice",on).apply();});add(c,notify);
  add(c,button(UiLex.s("NFC 启动标签"),GLASS,this::prepareNfcTag));
  backgroundSettings(c);
  c=card(CALIBRATION,"");luxView=txt("— lx",24,INK,true);add(c,luxView);luxState=txt("",15,MUTED,false);add(c,luxState);luxButton=button(UiLex.s("开启同步"),GLASS,this::toggleLux);add(c,luxButton);gap(c,8);add(c,button(UiLex.s("重新采样"),GLASS,()->{if(!LuxService.recheckSensor())say(LuxService.running?UiLex.s("校准、遮挡测试中或刚已重新监听，请稍候"):UiLex.s("请启用光照同步"));else say(UiLex.s("重新采样请求已提交"));}));add(c,button(UiLex.s("采样状态"),GLASS,()->GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("采样状态")).setMessage(LuxService.diagnosis(SystemClock.elapsedRealtime())).setPositiveButton(UiLex.s("完成"),null).show()));gap(c,16);
  add(c,button(UiLex.s("传感器诊断 · 前后光感"),GLASS,()->startActivity(new Intent(this,SensorDiagnosticsActivity.class).putExtra("dark",darkTheme).putExtra("theme",themeMode))));
  List<LightSensors.Channel> channels=LightSensors.list(this);sensorModeView=txt(channels.isEmpty()?UiLex.s("系统没有开放光感通道"):channels.size()==1?UiLex.s("单光感模式"):channels.size()+UiLex.s(" 路光感"),15,MUTED,false);add(c,sensorModeView);
  if(!channels.isEmpty()){
    coverButton=button(UiLex.s("遮挡测试（20秒）"),GLASS,()->{if(!LuxService.running){say(UiLex.s("请启用光照同步"));return;}if(LuxService.covering())LuxService.stopCover();else if(lightStatus.calibrating)say(UiLex.s("请完成电脑校准后操作"));else{LuxService.startCover();say(UiLex.s("遮挡一个感光区域，观察照度变化"));}refresh();});add(c,coverButton);
  }
  if(channels.size()>1){
   add(c,txt(UiLex.s("照度参考方式"),15,INK,true));Spinner fusion=GlassPopup.spinner(this,darkTheme);ArrayAdapter<String> opts=GlassPopup.adapter(this,darkTheme,new String[]{UiLex.s("双路取高"),UiLex.s("仅主传感器")});opts.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);fusion.setAdapter(opts);fusion.setMinimumHeight(dp(48));fusion.setSelection("primary".equals(LightSensors.fusionMode(this))?1:0);add(c,fusion);
   fusion.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> a){}public void onItemSelected(android.widget.AdapterView<?> a,View v,int index,long id){String mode=index==1?"primary":"max";if(mode.equals(LightSensors.fusionMode(MainActivity.this)))return;if(lightStatus.calibrating||LuxService.covering()||LuxService.diagnosticPaused()){fusion.post(()->fusion.setSelection("primary".equals(LightSensors.fusionMode(MainActivity.this))?1:0));return;}LightSensors.setFusionMode(MainActivity.this,mode);LuxService.selectionChanged();refresh();}});
   add(c,txt(UiLex.s("校准仅使用所选主传感器。"),13,MUTED,false));
  }
  String main=LightSensors.roomId(this,channels);
  for(int i=0;i<channels.size();i++){LightSensors.Channel x=channels.get(i);gap(c,16);add(c,txt((i+1)+" · "+x.name,15,INK,true));TextView current=txt(x.rear?UiLex.s("—（估算照度）"):"— lx",17,MUTED,false);sensorValues.put(x.id,current);add(c,current);
    if(x.rear){add(c,txt(UiLex.s("厂商单位未公开确认，按1:1估算；未经授权不参与调光。"),13,MUTED,false));
      Switch rearSwitch=new GlassToggle(this,darkTheme);rearSwitch.setText(UiLex.s("启用后置估算照度调光"));rearSwitch.setChecked(LightSensors.rearEnabled(this));add(c,rearSwitch);rearSwitch.setOnCheckedChangeListener((v,on)->{
       if(lightStatus.calibrating||LuxService.covering()||LuxService.diagnosticPaused()){if(on!=LightSensors.rearEnabled(this))rearSwitch.post(()->rearSwitch.setChecked(LightSensors.rearEnabled(this)));return;}
       LightSensors.enableRear(this,on);LuxService.selectionChanged();RadioButton r=primaryButtons.get(x.id);if(r!=null){r.setEnabled(on);if(!on)r.setChecked(false);}
      });
    }else{
    Spinner role=GlassPopup.spinner(this,darkTheme);String[] values={"unknown","front","rear"};ArrayAdapter<String> adapter=GlassPopup.adapter(this,darkTheme,new String[]{UiLex.s("未标记位置"),UiLex.s("前置光感"),UiLex.s("后置光感")});adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);role.setAdapter(adapter);String r=LightSensors.role(this,x.id);role.setSelection(r.equals("front")?1:r.equals("rear")?2:0);role.setMinimumHeight(dp(48));add(c,role);
    role.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(android.widget.AdapterView<?> a,View v,int index,long id){if(!LightSensors.role(MainActivity.this,x.id).equals(values[index]))LightSensors.role(MainActivity.this,x.id,values[index]);}public void onNothingSelected(android.widget.AdapterView<?> a){}});}
    RadioButton rb=new RadioButton(this);rb.setText(UiLex.s("设为主传感器"));rb.setTextColor(INK);rb.setMinHeight(dp(48));rb.setChecked(main.equals(x.id));rb.setEnabled(!x.rear||LightSensors.rearEnabled(this));primaryButtons.put(x.id,rb);add(c,rb);
    rb.setOnClickListener(v->{if(lightStatus.calibrating||LuxService.covering()||LuxService.diagnosticPaused()){rb.setChecked(LightSensors.roomId(this,channels).equals(x.id));say(UiLex.s("采光测试中，请稍候"));return;}if(!LightSensors.allowed(this,x)){rb.setChecked(false);return;}LightSensors.prefs(this).edit().putString("primary",x.id).apply();LuxService.selectionChanged();for(Map.Entry<String,RadioButton> e:primaryButtons.entrySet())e.getValue().setChecked(e.getKey().equals(x.id));});
  }
  if(channels.size()>1)add(c,button(UiLex.s("清除主传感器设置"),GLASS,()->{if(lightStatus.calibrating||LuxService.covering()||LuxService.diagnosticPaused())return;LightSensors.prefs(this).edit().remove("primary").apply();LuxService.selectionChanged();for(RadioButton v:primaryButtons.values())v.setChecked(false);}));
  add(c,button(UiLex.s("屏幕亮度校准说明"),GLASS,()->GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("屏幕亮度校准")).setMessage(UiLex.s("开启照度同步，在电脑端启动校准。按电脑向导将手机固定并让主感光区域朝向屏幕，不移动或遮挡。完成后把手机放回日常位置并朝房间。测试为相对响应校准，不是绝对屏幕亮度（nits）标定，无需摄像头权限。")).setPositiveButton(UiLex.s("完成"),null).show()));
  gap(c,20);add(c,txt(UiLex.s("亮度偏移"),17,INK,true));profileRange=txt("",14,MUTED,false);add(c,profileRange);String[] labels={UiLex.s("整体偏移"),UiLex.s("最低亮度偏移"),UiLex.s("最高亮度偏移")};
  for(int i=0;i<3;i++){final int k=i;LinearLayout r=row();TextView title=txt(labels[i],16,INK,false);r.addView(title,new LinearLayout.LayoutParams(0,-2,1));offsetValues[i]=txt("",16,INK,true);r.addView(offsetValues[i],new LinearLayout.LayoutParams(-2,-2));add(c,r);SeekBar bar=glassSlider(60);offsets[i]=bar;add(c,bar);gap(c,12);bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int value,boolean user){if(user){profileDraft[k]=value-30;profileDirty=true;refreshBrightness();}}});}
  profileSave=button(UiLex.s("保存偏移"),TEAL,()->sendProfile(false));add(c,profileSave);gap(c,8);profileReset=button(UiLex.s("恢复默认偏移"),GLASS,()->confirm(UiLex.s("恢复默认偏移"),UiLex.s("将三项设置恢复为0，不会删除校准曲线。"),()->sendProfile(true)));add(c,profileReset);
  addNightlySettings(c);addWarmSettings(c);
  add(c,button(UiLex.s("环境照度参考  ›"),GLASS,()->{TextView info=txt(UiLex.s("CCOHS电脑任务参考75–300 lx、办公室300–500 lx（不是强制）。本应用综合电脑和桌面活动设置五档参考：<75 过暗，75–<200 偏暗，200–500 舒适，>500–1000 偏亮，>1000 过亮。高照度需要关注眩光/反光；不能代替专业照度计或健康评估。\n\nhttps://www.ccohs.ca/oshanswers/ergonomics/lighting/lighting_survey.html\n\nhttps://www.ccohs.ca/oshanswers/ergonomics/office/eye_discomfort.html"),14,INK,false);info.setPadding(dp(24),dp(12),dp(24),dp(12));android.text.util.Linkify.addLinks(info,android.text.util.Linkify.WEB_URLS);info.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("环境照度参考")).setView(info).setPositiveButton(UiLex.s("完成"),null).show();}));gap(c,8);
  gestureSettings();
  c=card(APPEARANCE,"");
  add(c,button((UiLex.english?"Skin · ":"皮肤 · ")+SkinPalette.name(skin.index),GLASS,this::chooseSkin));add(c,button(BackgroundSupport.tr("明暗模式 · ","Color mode · ")+themeTitle(),GLASS,this::chooseTheme));gap(c,8);add(c,txt(UiLex.s("应用背景"),17,INK,true));add(c,button(UiLex.s("背景 · ")+backgroundTitle(),GLASS,this::chooseBackground));silkState=txt("",12,MUTED,false);add(c,silkState);
  Switch dynamicSilk=new GlassToggle(this,darkTheme);dynamicSilk.setText(UiLex.s("丝绸流动"));dynamicSilk.setChecked(silkDynamic);dynamicSilk.setEnabled(!"wallpaper".equals(silk.mode));add(c,dynamicSilk);dynamicSilk.setOnCheckedChangeListener((v,on)->{if(!"wallpaper".equals(silk.mode))setBackgroundChoice(on?"dynamic":"static",null);});
  Switch silkToggle=new GlassToggle(this,darkTheme);silkToggle.setText(UiLex.s("减少动态效果时仍播放丝绸"));silkToggle.setChecked(silkOverride);silkToggle.setEnabled("dynamic".equals(silk.mode));add(c,silkToggle);silkToggle.setOnCheckedChangeListener((v,on)->{silkOverride=on;getPreferences(0).edit().putBoolean("silk_override",on).apply();scheduleSilk();});gap(c,12);
  add(c,button(BackgroundSupport.tr("界面语言 · ","Language · ")+selected,GLASS,this::chooseLanguage));
  c=card(DISPLAY,"");
  Switch sw=new GlassToggle(this,darkTheme);sw.setText(UiLex.s("自动常亮（60秒后）"));sw.setTextSize(17);sw.setTypeface(regular);sw.setTextColor(INK);sw.setMinHeight(dp(52));sw.setChecked(aod);add(c,sw);
  Switch aodAutomatic=new GlassToggle(this,darkTheme);aodAutomatic.setText(UiLex.s("常亮亮度自动调节"));aodAutomatic.setChecked(aodAutoBrightness);aodAutomatic.setEnabled(aod);add(c,aodAutomatic);
  LinearLayout sub=row();TextView aodLabel=txt(aodAutoBrightness?UiLex.s("无光感数据时的亮度"):UiLex.s("常亮屏幕亮度"),15,INK,true),aodValue=txt(aodBrightness+"%",14,INK,true);sub.addView(aodLabel,new LinearLayout.LayoutParams(0,-2,1));sub.addView(aodValue);add(c,sub);SeekBar aodLevel=glassSlider(68);aodLevel.setContentDescription(UiLex.s("常亮屏幕亮度，2至70百分比"));aodLevel.setProgress(aodBrightness-2);add(c,aodLevel);aodLevel.setEnabled(aod);aodLevel.setAlpha(aod?1f:.42f);aodLevel.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int n,boolean user){if(user){aodBrightness=n+2;aodValue.setText(aodBrightness+"%");getPreferences(0).edit().putInt("aod_brightness",aodBrightness).apply();if(idle)configureBars(true);}}});
  aodAutomatic.setOnCheckedChangeListener((v,on)->{aodAutoBrightness=on;getPreferences(0).edit().putBoolean("aod_auto_brightness",on).apply();aodLabel.setText(on?UiLex.s("无光感数据时的亮度"):UiLex.s("常亮屏幕亮度"));if(idle)configureBars(true);});
  Button aodPreview=button(UiLex.s("常亮屏预览"),GLASS,()->{if(!aod){say(UiLex.s("先开启常亮开关"));return;}if(!protectedAod())showAmbient();else say(UiLex.s("请先完成当前操作"));});aodPreview.setEnabled(aod);add(c,aodPreview);add(c,txt(UiLex.s("降低烧屏风险，不能完全防止烧屏。"),12,MUTED,false));
  sw.setOnCheckedChangeListener((b,on)->{aod=on;getPreferences(0).edit().putBoolean("always_on",on).apply();lastTap=SystemClock.elapsedRealtime();configureBars(false);aodAutomatic.setEnabled(on);aodLevel.setEnabled(on);aodLevel.setAlpha(on?1f:.42f);aodPreview.setEnabled(on);refreshSettingsSummary();});
  gap(c,16);add(c,txt(UiLex.s("离席氛围屏"),17,INK,true));
  presenceSwitch=new GlassToggle(this,darkTheme);presenceSwitch.setText(BackgroundSupport.tr("发送离席状态","Share away status"));presenceSwitch.setTextColor(INK);presenceSwitch.setTextSize(17);presenceSwitch.setMinHeight(dp(52));presenceSwitch.setChecked(PresenceLoop.running);add(c,presenceSwitch);
  presenceView=txt("",14,MUTED,false);add(c,presenceView);
  presenceSwitch.setOnCheckedChangeListener((button,on)->{if(!updatingPresenceSwitch)setPresence(on);});
  add(c,txt(BackgroundSupport.tr("手机解锁并切到其他应用后，电脑连续空闲 1 分钟进入离席模式。","While the phone is unlocked in another app, the PC enters away mode after one minute of inactivity."),13,MUTED,false));
  c=card(SOUND,"");
  add(c,txt(UiLex.s("台灯互动"),17,INK,true));
  Switch introSwitch=new GlassToggle(this,darkTheme);introSwitch.setText(UiLex.s("开场动画"));introSwitch.setTextSize(17);introSwitch.setTypeface(regular);introSwitch.setTextColor(INK);introSwitch.setMinHeight(dp(52));introSwitch.setChecked(getPreferences(0).getBoolean("launch_entrance",true));add(c,introSwitch);introSwitch.setOnCheckedChangeListener((b,on)->{getPreferences(0).edit().putBoolean("launch_entrance",on).apply();if(!on){needsIntro=false;introHandled=true;disposeEntrance();mountLamp();}});gap(c,8);
  Switch em=new GlassToggle(this,darkTheme);em.setText(UiLex.s("情绪反馈"));em.setTextSize(17);em.setMinHeight(dp(52));em.setChecked(lampEmotion);add(c,em);em.setOnCheckedChangeListener((b,on)->{lampEmotion=on;getPreferences(0).edit().putBoolean("lamp_emotion",on).apply();if(lamp!=null)lamp.setInteraction(lampEmotion,lampIdle);});
  Switch nap=new GlassToggle(this,darkTheme);nap.setText(UiLex.s("闲置休眠"));nap.setTextSize(17);nap.setMinHeight(dp(52));nap.setChecked(lampIdle);add(c,nap);nap.setOnCheckedChangeListener((b,on)->{lampIdle=on;getPreferences(0).edit().putBoolean("lamp_idle",on).apply();if(lamp!=null)lamp.setInteraction(lampEmotion,lampIdle);});nap.setContentDescription(UiLex.s("闲置休眠，10至30分钟无操作后随机进入休眠，触控唤醒；情绪灯光仅作用于模型"));gap(c,8);
  gap(c,16);add(c,txt(UiLex.s("音效与震动"),17,INK,true));
  add(c,button(UiLex.s("操作音效 · ")+UiLex.s(SoundProfile.LABELS[SoundProfile.index(soundProfile)]),GLASS,()->{
   GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("键盘音色")).setSingleChoiceItems(UiLex.list(SoundProfile.LABELS),SoundProfile.index(soundProfile),(d,i)->{soundProfile=SoundProfile.IDS[i];if("off".equals(soundProfile)&&effects!=null)effects.silence();getPreferences(0).edit().putString("sound_profile",soundProfile).apply();playEffect(0);d.dismiss();showPanel();}).setNegativeButton(UiLex.s("取消"),null).show();}));
  Button soundTest=button(UiLex.s("音色预览"),GLASS,()->{});soundTest.setEnabled(!soundProfile.equals("off"));add(c,soundTest);SeekBar soundStrength=addStrength(c,UiLex.s("音效强度"),soundLevel,true);soundStrength.setEnabled(!soundProfile.equals("off"));
  Switch dial=new GlassToggle(this,darkTheme);dial.setText(UiLex.s("亮度旋钮音效"));dial.setTextColor(INK);dial.setTypeface(bold);dial.setTextSize(17);dial.setMinHeight(dp(52));dial.setChecked(dialEnabled);dial.setEnabled(!soundProfile.equals("off"));add(c,dial);dial.setOnCheckedChangeListener((v,on)->{dialEnabled=on;getPreferences(0).edit().putBoolean("dial_sound",on).apply();soundStrength.setEnabled(!soundProfile.equals("off"));});
  Switch haptic=new GlassToggle(this,darkTheme);haptic.setText(UiLex.s("轻触震动"));haptic.setTextColor(INK);haptic.setTypeface(bold);haptic.setTextSize(17);haptic.setMinHeight(dp(52));haptic.setChecked(hapticEnabled);add(c,haptic);SeekBar hapticStrength=addStrength(c,UiLex.s("震动强度"),hapticLevel,false);Button hapticTest=button(UiLex.s("震动预览"),GLASS,()->touchHaptic(body,HapticFeedbackConstants.KEYBOARD_TAP));hapticStrength.setEnabled(hapticEnabled);hapticTest.setEnabled(hapticEnabled);add(c,hapticTest);haptic.setOnCheckedChangeListener((v,on)->{hapticEnabled=on;getPreferences(0).edit().putBoolean("key_haptic",on).apply();hapticStrength.setEnabled(on);hapticTest.setEnabled(on);});
  compatibilitySettings();
  c=card(ABOUT,"");

  add(c,button(UiLex.s("使用与隐私  ›"),GLASS,()->GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("使用与隐私")).setMessage(BackgroundSupport.tr("扫码配对会验证电脑身份，并使用加密连接。旧版 HTTP 连接不加密，仅在可信局域网使用。\n\n语音须手动开始，由电脑本地转写，不保留录音。前台语音输入会先确认目标，焦点切换后不自动提交。\n\n常亮模式仅在前台运行；低亮与像素偏移不能完全避免烧屏。离席判断使用亮屏、锁定和应用前后台状态，以及电脑空闲时长，不读取其他应用名称，也不依赖动作传感器。","QR pairing verifies the PC and uses an encrypted connection. Legacy HTTP is unencrypted; use it only on a trusted LAN.\n\nDictation starts only on request, is transcribed on the PC, and does not keep an audio file. Foreground input confirms its target and never automatically submits after a focus change.\n\nAlways-on mode runs in the foreground. Dimming and pixel shift cannot eliminate burn-in. Away mode uses screen, lock, app foreground/background and PC idle states, not other app names or motion sensors.")).setPositiveButton(UiLex.s("完成"),null).show()));gap(c,8);

  add(c,button(UiLex.s("关于 duolinks  ›"),GLASS,()->GlassPopup.builder(this,darkTheme).setTitle("duolinks").setMessage(BackgroundSupport.tr("版本 ","Version ")+appVersion()).setPositiveButton(UiLex.s("完成"),null).show()));
  updateSettingsGroups();
 }
 TextView compatibilityStatus;String pendingCompatibility;
 void compatibilitySettings(){
  LinearLayout c=card(COMPATIBILITY,"");compatibilityStatus=txt("",14,INK,false);add(c,compatibilityStatus);
  add(c,button(BackgroundSupport.tr("刷新检测","Refresh checks"),GLASS,this::refreshCompatibility));
  add(c,button(BackgroundSupport.tr("生成诊断报告","Generate report"),TEAL,this::previewCompatibility));
  add(c,txt(BackgroundSupport.tr("仅在本机生成。预览后自行选择复制、保存或分享。","Generated on this device. Preview before choosing Copy, Save or Share."),13,MUTED,false));
  add(c,button(UiLex.s("界面错误记录"),GLASS,()->GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("界面错误记录")).setMessage(getPreferences(0).getString("recent_ui_fault",UiLex.s("没有记录。"))).setPositiveButton(UiLex.s("完成"),null).show()));
  refreshCompatibility();
 }
 void refreshCompatibility(){if(compatibilityStatus==null||page!=1||!COMPATIBILITY.equals(settingsExpanded))return;setIfChanged(compatibilityStatus,DeviceCompatibility.human(DeviceCompatibility.snapshot(this)));}
 @Override protected void onRestart(){super.onRestart();refreshCompatibility();}
 void previewCompatibility(){
  final String report=DeviceCompatibility.snapshot(this).report();
  ScrollView sc=new ScrollView(this);TextView preview=txt(report,13,INK,false);preview.setTypeface(Typeface.MONOSPACE);preview.setTextIsSelectable(true);preview.setPadding(dp(20),dp(12),dp(20),dp(12));sc.addView(preview);
  AlertDialog dialog=GlassPopup.builder(this,darkTheme).setTitle(BackgroundSupport.tr("诊断报告","Diagnostic report")).setView(sc).setNegativeButton(BackgroundSupport.tr("取消","Cancel"),null).setPositiveButton(BackgroundSupport.tr("保存","Save"),(d,w)->saveCompatibility(report)).setNeutralButton(BackgroundSupport.tr("更多","More"),(d,w)->GlassPopup.builder(this,darkTheme).setItems(new String[]{BackgroundSupport.tr("复制","Copy"),BackgroundSupport.tr("分享","Share")},(which,i)->{if(i==0){((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("duolinks diagnostic report",report));say(BackgroundSupport.tr("已复制","Copied"));}else try{startActivity(DeviceCompatibility.shareIntent(report));}catch(RuntimeException e){say(BackgroundSupport.tr("无法打开分享","Sharing unavailable"));}}).show()).create();dialog.show();
 }
 void saveCompatibility(String report){pendingCompatibility=report;try{startActivityForResult(DeviceCompatibility.saveIntent(),196);}catch(RuntimeException e){pendingCompatibility=null;DeviceCompatibility.event("SAF_UNAVAILABLE");say(BackgroundSupport.tr("系统文件选择器不可用","File picker unavailable"));}}
 void saveCompatibilityResult(int result,Intent data){String report=pendingCompatibility;pendingCompatibility=null;if(result!=RESULT_OK||data==null||data.getData()==null||report==null)return;android.net.Uri uri=data.getData();wallpaperIo.execute(()->{boolean ok=false;try(java.io.OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out!=null){out.write(report.getBytes(java.nio.charset.StandardCharsets.UTF_8));ok=true;}}catch(Exception e){DeviceCompatibility.event("SAVE_FAILED");}final boolean saved=ok;ui.post(()->{if(alive)say(saved?BackgroundSupport.tr("报告已保存","Report saved"):BackgroundSupport.tr("保存失败","Save failed"));});});}
 TextView backgroundStatus;volatile long lastStatusAck;
 void refreshBackground(){if(backgroundStatus==null||page!=1||!CONNECTION.equals(settingsExpanded))return;boolean battery=BackgroundSupport.batteryUnrestricted(this),notify=BackgroundSupport.notificationsAllowed(this);long ack=LuxService.lastAck,age=ack<=0?-1:Math.max(0,(SystemClock.elapsedRealtime()-ack)/1000);
  String service=LuxService.current==null?BackgroundSupport.tr("未运行","Inactive"):LuxService.restoring?BackgroundSupport.tr("等待验证电脑","Verifying PC"):BackgroundSupport.tr("运行中","Running");
  String last=age<0?BackgroundSupport.tr("暂无确认","No ACK yet"):age+BackgroundSupport.tr(" 秒前","s ago");
  setIfChanged(backgroundStatus,BackgroundSupport.tr("系统电池优化","Android battery optimization")+" · "+(battery?BackgroundSupport.tr("已豁免","Exempt"):BackgroundSupport.tr("未豁免","Not exempt"))+"\n"+BackgroundSupport.tr("通知","Notification")+" · "+(notify?BackgroundSupport.tr("已允许","Allowed"):BackgroundSupport.tr("未允许","Not allowed"))+"\n"+BackgroundSupport.tr("后台服务","Background service")+" · "+service+"\n"+BackgroundSupport.tr("电脑连接","PC connection")+" · "+(online&&lastStatusAck>0&&SystemClock.elapsedRealtime()-lastStatusAck<12000?BackgroundSupport.tr("已认证","Verified"):BackgroundSupport.tr("待确认","Unconfirmed"))+"\n"+BackgroundSupport.tr("本机光照确认","This phone light ACK")+" · "+last);
 }
 void backgroundSettings(LinearLayout c){
  gap(c,16);add(c,txt(BackgroundSupport.tr("后台连接","Background connection"),17,INK,true));backgroundStatus=txt("",15,INK,true);add(c,backgroundStatus);refreshBackground();gap(c,16);
  add(c,txt(BackgroundSupport.tr("1. 电池策略","1. Battery policy"),17,INK,true));
  add(c,txt(BackgroundSupport.tr("系统电池优化列表中选择 duolinks，允许不受限制。","Select duolinks in Android battery optimization settings and allow unrestricted use."),14,MUTED,false));
  add(c,button(BackgroundSupport.tr("电池优化设置","Battery settings"),GLASS,()->BackgroundSupport.open(this,BackgroundSupport.battery())));gap(c,16);
  add(c,txt(BackgroundSupport.tr("2. 后台自启动（部分机型）","2. Background autostart (select devices)"),17,INK,true));
  add(c,txt(BackgroundSupport.tr("如系统提供后台自启动（例如 HyperOS），在应用详情或权限页允许 duolinks 自启动。","If your system offers autostart (for example HyperOS), enable it for duolinks in App info or Permissions."),14,MUTED,false));
  add(c,button(BackgroundSupport.tr("应用详情","App info"),GLASS,()->BackgroundSupport.open(this,BackgroundSupport.details(this))));gap(c,16);
  add(c,txt(BackgroundSupport.tr("3. 最近任务锁定","3. Lock in Recents"),17,INK,true));
  add(c,txt(BackgroundSupport.tr("在最近任务中长按 duolinks 卡片，点锁定（若系统提供）。需要手动确认。","In Recents, long-press the duolinks card and lock it if supported. Verify manually."),14,MUTED,false));gap(c,16);
  add(c,txt(BackgroundSupport.tr("4. 保留环境光检测通知","4. Keep ambient light notification"),17,INK,true));
  add(c,button(BackgroundSupport.tr("通知设置","Notification settings"),GLASS,()->BackgroundSupport.open(this,BackgroundSupport.notifications(this))));gap(c,12);
  add(c,txt(BackgroundSupport.tr("系统强制停止、重启或深度休眠可能中断连接，请重新打开应用。","Force stop, reboot, or deep sleep may interrupt syncing. Reopen the app when needed."),13,MUTED,false));
 }
 SeekBar addStrength(LinearLayout c,String label,int initial,boolean sound){
  LinearLayout r=row();TextView name=txt(label,16,INK,true),v=txt(initial+"%",16,INK,true);r.addView(name,new LinearLayout.LayoutParams(0,-2,1));r.addView(v,new LinearLayout.LayoutParams(-2,-2));add(c,r);
  SeekBar slider=glassSlider(100);slider.setContentDescription(label);slider.setProgress(initial);add(c,slider);slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onStartTrackingTouch(SeekBar b){}
   public void onProgressChanged(SeekBar b,int n,boolean user){if(!user)return;v.setText(n+"%");if(sound){soundLevel=n;if(n==0&&effects!=null)effects.silence();}else hapticLevel=n;getPreferences(0).edit().putInt(sound?"sound_strength":"haptic_strength",n).apply();}
   public void onStopTrackingTouch(SeekBar b){}
  });return slider;
 }
 void actionPage(){gap(body,4);add(body,button(UiLex.s("动作与手势  ·  ")+(shakeEnabled()?1:0)+UiLex.s(" 项  ›"),GLASS,()->openSettings(GESTURES)));}
 void loadGestures(){
  if(sensorManager!=null)accelSensor=LightSensors.safeDefault(sensorManager,Sensor.TYPE_ACCELEROMETER);
  motionBindings.clear();motionEnabled.clear();
  org.json.JSONObject j;try{j=new JSONObject(getPreferences(0).getString("motion_bindings","{}"));}catch(Exception e){j=new JSONObject();}
  JSONObject b=j.optJSONObject(GestureEngine.SHAKE);
  if(b!=null){String ref=b.optString("tile","");if(!ref.isEmpty()){motionBindings.put(GestureEngine.SHAKE,ref);if(b.optBoolean("enabled",false)&&boundTile(GestureEngine.SHAKE)!=null)motionEnabled.add(GestureEngine.SHAKE);shake=false;shakeId="";}}
  if(shakeId.isEmpty()||Workbench.capture(shakeId)){shake=false;shakeId="";}
  persistShakeBindings(); // safely remove retired tilt/flip keys and old neutral pose
 }
 void persistShakeBindings(){JSONObject j=new JSONObject();try{String ref=motionBindings.get(GestureEngine.SHAKE);if(ref!=null)j.put(GestureEngine.SHAKE,new JSONObject().put("tile",ref).put("enabled",motionEnabled.contains(GestureEngine.SHAKE)));getPreferences(0).edit().putString("motion_bindings",j.toString()).remove("motion_neutral").putBoolean("shake",shake).putString("shake_id",shakeId).apply();}catch(Exception ignored){}}
 void saveGestures(){motionEpoch++;motionEnabled.retainAll(Collections.singleton(GestureEngine.SHAKE));motionBindings.keySet().retainAll(Collections.singleton(GestureEngine.SHAKE));persistShakeBindings();gestures.reset();watchShake();}
 Workbench.Tile boundTile(String id){if(!GestureEngine.SHAKE.equals(id))return null;String ref=motionBindings.get(id);if(ref==null)return null;for(Workbench.Tile t:tiles)if(t.identity().equals(ref)&&Workbench.motionAllowed(t))return t;return null;}
 boolean tileForMotion(Workbench.Tile t){if(!Workbench.motionAllowed(t))return false;if(t.type.equals("key"))return online&&remote;return online&&tilePermitted(t);}
 boolean legacyShakeAllowed(){return !shakeId.isEmpty()&&!Workbench.directOnly(shakeId)&&online&&actionsEnabled&&knownAction(shakeId);}
 boolean shakeEnabled(){return motionEnabled.contains(GestureEngine.SHAKE)||shake;}
 String legacyShakeLabel(){for(int i=0;i<actions.length();i++){JSONObject j=actions.optJSONObject(i);if(j!=null&&shakeId.equals(j.optString("id"))){String n=j.optString("label",j.optString("name",""));if(!n.isEmpty())return n.length()>40?n.substring(0,40):n;}}return UiLex.s("旧版快捷操作");}
 void gestureSettings(){
  LinearLayout c=card(GESTURES,"");
  add(c,button(UiLex.s("工作台网格尺寸 · ")+UiLex.s(LayoutPolicy.SIZES[workbenchSize]),GLASS,()->GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("工作台网格尺寸")).setSingleChoiceItems(UiLex.list(LayoutPolicy.SIZES),workbenchSize,(d,which)->{workbenchSize=LayoutPolicy.size(which);getPreferences(0).edit().putInt("workbench_size",which).apply();d.dismiss();showPanel();}).setNegativeButton(UiLex.s("取消"),null).show()));gap(c,12);add(c,txt(UiLex.s("动作手势"),17,INK,true));
  Switch sw=new GlassToggle(this,darkTheme);sw.setText(UiLex.s("摇一摇"));sw.setTypeface(bold);sw.setTextColor(INK);sw.setMinHeight(dp(52));sw.setChecked(shakeEnabled());sw.setEnabled(accelSensor!=null);sw.setContentDescription(UiLex.s("摇一摇动作手势，仅前台有效，间隔至少3秒"));add(c,sw);
  Workbench.Tile bound=boundTile(GestureEngine.SHAKE);String caption=bound==null?(!shakeId.isEmpty()?legacyShakeLabel():UiLex.s("选择工作台组件")):bound.label;
  Button bind=button(caption,GLASS,()->chooseMotion(GestureEngine.SHAKE,UiLex.s("摇一摇")));bind.setEnabled(accelSensor!=null);add(c,bind);
  if(accelSensor==null)add(c,txt(UiLex.s("加速度传感器不可用"),13,MUTED,false));
  sw.setOnCheckedChangeListener((v,on)->{
   if(on&&!(tileForMotion(boundTile(GestureEngine.SHAKE))||!motionBindings.containsKey(GestureEngine.SHAKE)&&legacyShakeAllowed())){sw.setChecked(false);say(UiLex.s("请绑定已授权的工作台组件"));return;}
   if(motionBindings.containsKey(GestureEngine.SHAKE)){shake=false;if(on)motionEnabled.add(GestureEngine.SHAKE);else motionEnabled.remove(GestureEngine.SHAKE);}
   else shake=on;
   saveGestures();refreshSettingsSummary();
  });
 }
 void chooseMotion(String id,String label){if(!GestureEngine.SHAKE.equals(id))return;List<Workbench.Tile> candidates=new ArrayList<>();List<String> labels=new ArrayList<>();for(Workbench.Tile t:tiles)if(Workbench.motionAllowed(t)){candidates.add(t);labels.add(Workbench.tileName(t,catalogue)+(tileForMotion(t)?"":UiLex.s(" · 暂未授权")));}
  labels.add(UiLex.s("解除绑定"));
  GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("摇一摇 · 绑定组件")).setItems(labels.toArray(new String[0]),(d,i)->{
   if(i!=candidates.size()&&!tileForMotion(candidates.get(i))){say(UiLex.s("请先在电脑端授权此组件"));return;}
   motionEnabled.remove(GestureEngine.SHAKE);motionBindings.remove(GestureEngine.SHAKE);shake=false;shakeId="";
   if(i!=candidates.size())motionBindings.put(GestureEngine.SHAKE,candidates.get(i).identity());
   saveGestures();showPanel();
  }).setNegativeButton(UiLex.s("取消"),null).show();
 }
 void saveShake(){persistShakeBindings();watchShake();} 
 boolean knownAction(String id){for(int i=0;i<actions.length();i++){JSONObject j=actions.optJSONObject(i);if(j!=null&&id.equals(j.optString("id")))return true;}return false;}
 boolean actionsFetch=false;
 void fetchActions(){if(!paired||!online||Pair.authRequired(this)||pairBusy||actionsFetch)return;final int gen=epoch;final LanApi.Config cfg;try{cfg=stateConfig();}catch(Exception e){return;}actionsFetch=true;net.execute(()->{try{if(!alive||gen!=epoch||Pair.authRequired(this))throw new java.io.IOException(UiLex.s("已取消"));JSONObject j=stateApi(cfg).actions();ui.post(()->{actionsFetch=false;if(!alive||gen!=epoch)return;actionsEnabled=j.optBoolean("enabled");actions=j.optJSONArray("actions");if(actions==null)actions=new org.json.JSONArray();if(!idle&&page==2&&!dragActive)refreshWorkbench();});}catch(Exception e){ui.post(()->{actionsFetch=false;if(gen==epoch){if(e instanceof LanApi.Fault&&((LanApi.Fault)e).code==401){Pair.markInvalid(this,cfg);authLost();}actionsEnabled=false;actions=new org.json.JSONArray();if(!idle&&page==2&&!dragActive)refreshWorkbench();}});}});}

 void runAction(String id){runAction(id,false);}
 void runAction(String id,boolean gesture){if(voiceInProgress()||Workbench.appVoice(id))return;if(actionBusy||!visible||!online||!actionsEnabled||!knownAction(id))return;final LanApi.Config cfg;try{cfg=motionConfig();}catch(Exception e){say(Pair.hint(e));return;}actionBusy=true;int gen=epoch;long motionGate=motionEpoch,commandGate=commandGeneration;net.execute(()->{String m;try{if(!commandCurrent(gen,commandGate)||!actionsEnabled||!knownAction(id)||gesture&&(!shake||motionGate!=motionEpoch||!id.equals(shakeId)||!legacyShakeAllowed()||!gestureContextAllowed()))throw new java.io.IOException(UiLex.s("已取消快捷指令"));motionApi(cfg).guarded(()->commandCurrent(gen,commandGate)&&actionsEnabled&&knownAction(id)&&(!gesture||motionGate==motionEpoch&&legacyShakeAllowed()&&gestureContextAllowed())).action(id);m=UiLex.s("电脑已确认执行快捷指令");}catch(Exception e){m=Pair.hint(e);}final String msg=m;ui.post(()->{actionBusy=false;if(alive&&gen==epoch)say(msg);});});}
 void watchShake(){motionEpoch++;if(sensorManager==null)return;sensorManager.unregisterListener(this);gestures.reset();
  if(visible&&lampForeground&&page!=1&&shakeEnabled()&&accelSensor!=null)try{sensorManager.registerListener(this,accelSensor,SensorManager.SENSOR_DELAY_GAME);}catch(RuntimeException ignored){}
 }
 boolean gestureContextAllowed(){PowerManager power=getSystemService(PowerManager.class);KeyguardManager guard=getSystemService(KeyguardManager.class);return alive&&visible&&lampForeground&&online&&power!=null&&power.isInteractive()&&(guard==null||!guard.isKeyguardLocked())&&hasWindowFocus()&&page!=1&&!touchHeld&&!aodTouching&&!editing&&!dragActive&&!isDragging&&!warmDragging&&!warmBusy&&!voicePreparing&&capture==null&&!transcribing&&!lightStatus.calibrating&&!pairBusy;}
 boolean gestureAllowed(){return gestureContextAllowed()&&!actionBusy&&!workbenchBusy&&!keyBusy;}
 void dispatchGesture(String id){if(!GestureEngine.SHAKE.equals(id)||!gestureAllowed())return;Workbench.Tile t=boundTile(GestureEngine.SHAKE);if(motionEnabled.contains(GestureEngine.SHAKE)){if(!tileForMotion(t)){say(UiLex.s("动作绑定已失效或电脑未授权"));return;}lastTap=SystemClock.elapsedRealtime();runMotionTile(t);}
  else if(shake&&legacyShakeAllowed()){lastTap=SystemClock.elapsedRealtime();runAction(shakeId,true);}
 }
 void runMotionTile(Workbench.Tile tile){
  if(!gestureAllowed()||!motionEnabled.contains(GestureEngine.SHAKE)||!tileForMotion(tile)||tile!=boundTile(GestureEngine.SHAKE))return;
  if(tile.type.equals("key")&&tile.ids.get(0).equals("ctrl_c")){confirm(UiLex.s("停止当前电脑任务？"),UiLex.s("动作触发了 Ctrl+C，需确认才发送。"),()->sendKey("ctrl_c"));return;}
  final LanApi.Config cfg;try{cfg=motionConfig();}catch(Exception e){say(Pair.hint(e));return;}boolean key=tile.type.equals("key");if(key)keyBusy=true;else workbenchBusy=true;final int gen=epoch;final long gate=motionEpoch,commandGate=commandGeneration;
  net.execute(()->{String m;boolean ok=false;
   try{if(!commandCurrent(gen,commandGate)||gate!=motionEpoch||!gestureContextAllowed()||!motionEnabled.contains(GestureEngine.SHAKE)||tile!=boundTile(GestureEngine.SHAKE)||!tileForMotion(tile))throw new java.io.IOException(UiLex.s("动作已取消"));
    LanApi api=motionApi(cfg).guarded(()->commandCurrent(gen,commandGate)&&gate==motionEpoch&&gestureContextAllowed()&&motionEnabled.contains(GestureEngine.SHAKE)&&tile==boundTile(GestureEngine.SHAKE)&&tileForMotion(tile));if(!Workbench.motionAllowed(tile))throw new java.io.IOException(UiLex.s("截图与语音只能直接点击"));if(key)api.key(tile.ids.get(0));else api.workbenchRun(tile.ids,Workbench.supportsQuickCapture(catalogue)?"gesture":null);ok=true;m=UiLex.s("动作已确认 · ")+Workbench.tileName(tile,catalogue);}
   catch(Exception e){m=Pair.hint(e);}final String text=m;final boolean success=ok;ui.post(()->{if(key)keyBusy=false;else workbenchBusy=false;if(alive&&gen==epoch){if(!success)fetchWorkbench(false);say(text);refresh();}});});
 }
 LanApi.Config motionConfig()throws Exception{return Pair.read(this);}
 LanApi motionApi(LanApi.Config cfg){return Pair.api(this,cfg);}
 @Override public void onSensorChanged(SensorEvent e){if(e==null||e.sensor!=accelSensor||e.values.length<3)return;long now=SystemClock.elapsedRealtime();
  Set<String> active=shakeEnabled()?Collections.singleton(GestureEngine.SHAKE):Collections.emptySet();
  String event=gestures.acceleration(e.values[0],e.values[1],e.values[2],now,active,gestureAllowed());if(GestureEngine.SHAKE.equals(event))dispatchGesture(event);
 }
 @Override public void onAccuracyChanged(Sensor s,int i){}
 void resetPcBindings(){commandInvalidate();tiles=Workbench.genericLayout(tiles);saveTiles();actions=new org.json.JSONArray();actionsEnabled=false;shake=false;shakeId="";motionEnabled.clear();motionBindings.clear();saveGestures();getPreferences(0).edit().remove("shake").remove("shake_id").apply();statsDay=null;statsGeneration++;}
 void acceptPair(LanApi.Config cfg,LanApi.Config prior,String alias,JSONObject statusResult)throws Exception{
  boolean samePc=Pair.samePeer(prior,cfg),sameCredential=Pair.same(prior,cfg);
  Pair.save(this,cfg);
  if(alias!=null)PeerNetwork.saveAlias(this,alias);
  if(!samePc){stopAllSync();resetPcBindings();}
  else if(!sameCredential&&LuxService.current!=null)stopService(new Intent(this,LuxService.class));
  restoredLux=restoredPresence=restoredStats=false;pairBusy=false;paired=true;brightnessMissing=false;profileDirty=false;localLightMessage="";
  awaitingCurrentPermission();watchShake();page=0;savePageState();showPanel();if(statusResult!=null){update(statusResult);refresh();}else poll();
 }
 void scanInvite91(){
  if(pairBusy||voiceInProgress()||otherActionBusy()||brightnessBusy||warmBusy)return;
  startActivityForResult(new Intent(this,PairScanActivity.class),PairScanActivity.REQUEST_SCAN);
 }
 void handleScannedInvitation91(int result,Intent data){
  if(!alive||data==null)return;
  if(result==RESULT_OK){try{InviteScanData scan=InviteScanData.parse(data.getStringExtra(PairScanActivity.EXTRA_INVITE));invite91(scan);}catch(Exception invalid){say(UiLex.english?"Invalid PC QR":"无效电脑配对码");}}
  else if(data.getBooleanExtra(PairScanActivity.EXTRA_PASTE,false))invite91();
 }
 void invite91(){invite91(null);}
 void invite91(InviteScanData scanned){
  if(pairBusy||voiceInProgress()||otherActionBusy()||brightnessBusy||warmBusy)return;
  LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(20),dp(8),dp(20),0);
  EditText invite=scanned==null?field(box,UiLex.english?"Pairing information from PC":"电脑端配对信息","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD):null;
  if(scanned!=null){TextView identity=new TextView(this);identity.setText((UiLex.english?"Confirm the PC identity shown on your computer.":"请核对电脑端显示的身份后再配对。")+"\n"+scanned.host+":"+scanned.port+"\nID "+scanned.serverId+"\n"+(UiLex.english?"Fingerprint: ":"指纹：")+scanned.pin);identity.setTextSize(13);identity.setTextColor(INK);identity.setPadding(0,dp(8),0,dp(8));add(box,identity);}

  EditText alias=field(box,UiLex.english?"Phone name":"手机名称",PeerNetwork.label(this),InputType.TYPE_CLASS_TEXT);
  GlassPopup.builder(this,darkTheme).setTitle(UiLex.english?"Pair phone":"配对手机").setView(box).setNegativeButton(UiLex.s("取消"),null).setPositiveButton(UiLex.english?"Pair":"配对",(dlg,w)->{
   if(!alive||!lampForeground||pairBusy||voiceInProgress()||otherActionBusy()||brightnessBusy||warmBusy)return;final String text=scanned==null?invite.getText().toString().trim():scanned.text,name=alias.getText().toString().trim();pairBusy=true;final int gen=++epoch;final long gate=commandGeneration;
   final LanApi.Config prior=storedPairOrNull();net.execute(()->{try{if(!alive||!lampForeground||gen!=epoch||gate!=commandGeneration)throw new LanApi.Cancelled();LanApi.Config cfg=PeerNetwork.exchange(this,text,name);ui.post(()->{if(!alive||gen!=epoch)return;if(!lampForeground||gate!=commandGeneration){pairBusy=false;say(UiLex.english?"Pairing cancelled":"配对已取消");return;}try{acceptPair(cfg,prior,name,null);}catch(Exception e){pairBusy=false;say(Pair.hint(e));}});}catch(Exception e){ui.post(()->{if(alive&&gen==epoch){pairBusy=false;say(Pair.hint(e));}});}});}).show();
 }
 LanApi.Config storedPairOrNull(){try{return Pair.read(this);}catch(Exception ignored){return null;}}
 void pair(){if(pairBusy||voiceInProgress()||otherActionBusy()||brightnessBusy||warmBusy){say(UiLex.s("当前操作尚未完成"));return;}
  try{String h=host.getText().toString(),t=token.getText().toString();int p=Integer.parseInt(port.getText().toString());
   LanApi.Config entry;
   if(t.trim().isEmpty()){LanApi.Config old=Pair.read(this);if(old.secure())entry=new LanApi.Config(h,p,old.token,old.pin,old.serverId,old.deviceId);else if(old.host.equals(h.trim())&&old.port==p)entry=old;else throw new IllegalArgumentException(UiLex.english?"Enter the token again for this address":"更改旧版电脑地址后，请重新输入配对令牌");}else{entry=new LanApi.Config(h,p,t);}
   LanApi.Config cfg=entry;final LanApi.Config prior=storedPairOrNull();pairBusy=true;status=UiLex.s("正在连接");int gen=++epoch;final long gate=commandGeneration;
   net.execute(()->{try{JSONObject j=(cfg.secure()?new LanApi(cfg,u->PeerNetwork.open(this,cfg,u)):Pair.legacyProbe(this,cfg)).guarded(()->alive&&lampForeground&&gen==epoch&&gate==commandGeneration).status();if(cfg.secure()&&!BackgroundSupport.verified(cfg,j))throw new java.io.IOException("Unexpected PC identity");ui.post(()->{if(!alive||gen!=epoch)return;if(!lampForeground||gate!=commandGeneration){pairBusy=false;say(UiLex.english?"Pairing cancelled":"配对已取消");return;}try{acceptPair(cfg,prior,null,j);}catch(Exception e){pairBusy=false;say(Pair.hint(e));}});}catch(Exception e){ui.post(()->{if(alive&&gen==epoch){pairBusy=false;say(Pair.hint(e));}});}});
  }catch(Exception e){say(Pair.hint(e));}
 }
 void update(JSONObject j){lastStatusAck=SystemClock.elapsedRealtime();if(statusHealth.recovered())DeviceCompatibility.event("STATUS_RECOVERED");failingStatusPeer=null;JSONObject peer91=j.optJSONObject("deviceV91");secondary91=peer91!=null&&!peer91.optBoolean("primary");checkingConnection=false;statsCapability=new DailyStats.Capability(j);if(!statsCapability.remote){statsDay=null;statsGeneration++;}if(!statsCapability.enabled){restoredStats=false;if(UsageStatsLoop.running)startService(new Intent(this,LuxService.class).setAction("pause_stats"));}setAppPermission(InstalledApps.support(j),InstalledApps.allowed(j));boolean priorOnline=online,priorRemote=remote,priorCal=lightStatus.calibrating;localLightMessage="";warmth=new Warmth(j);solar=new Solar(j);lightStatus=new LightProtocol.Status(j);LuxService.modernFusion=lightStatus.supportsFusion();presenceStatus=new PresenceProtocol.Status(j);LuxService.calibrating=lightStatus.calibrating;online=true;remote=j.optBoolean("remoteEnabled");ready=j.optBoolean("voiceReady");if(priorOnline!=online||priorRemote!=remote||priorCal!=lightStatus.calibrating){commandInvalidate();motionEpoch++;gestures.reset();}try{followForeground=VoiceTarget.follow(j);}catch(Exception malformed){followForeground=false;remote=false;}foregroundApp=VoiceTarget.app(j);target=followForeground?foregroundApp:j.optString("target",j.optString("targetTitle",""));status=UiLex.s("已连接");restoreRequestedSync();if(!priorOnline){if(page==1||page==2)fetchWorkbench(false);if(page==2||shake)fetchActions();}refreshStats();if(page==3&&statsCapability.remote&&statsDay==null&&SystemClock.elapsedRealtime()-lastStatsPoll>1000)fetchStats(false);refreshSolarDialog();if(connectionEdge.authenticated(epoch,SystemClock.elapsedRealtime())&&connectionNotice&&visible&&lampForeground)connectionConnected();}
 void authLost(){DeviceCompatibility.event("PAIR_REAUTH");statusHealth.failed(LinkHealth.Code.AUTH);failingStatusPeer=null;commandInvalidate();SyncIntent.stop(this);checkingConnection=false;online=remote=ready=false;actionsEnabled=false;catalogue=new Workbench.Catalogue(null);appIconCache.clear();statsCapability=new DailyStats.Capability(null);statsDay=null;statsGeneration++;motionEpoch++;gestures.reset();setAppPermission(false,false);if(LuxService.current!=null)startService(new Intent(this,LuxService.class).setAction("pause_auth"));status=UiLex.s("配对令牌失效，请重新配对");refreshStats();refresh();}
 LanApi.Config stateConfig()throws Exception{return Pair.read(this);}
 LanApi stateApi(LanApi.Config cfg){return Pair.api(this,cfg);}
 void poll(){if(!lampForeground||!paired||Pair.authRequired(this)||pairBusy||statusBusy||brightnessBusy||warmBusy)return;lastPoll=SystemClock.elapsedRealtime();statusBusy=true;int gen=epoch;long revision=brightnessRevision,foregroundGate=commandGeneration;final LanApi.Config cfg;try{cfg=stateConfig();}catch(Exception e){statusBusy=false;checkingConnection=false;status=Pair.hint(e);refresh();return;}statusNet.execute(()->{try{if(gen!=epoch||!alive||Pair.authRequired(this))throw new java.io.IOException(UiLex.s("已取消"));JSONObject j=stateApi(cfg).status();ui.post(()->{statusBusy=false;if(alive&&lampForeground&&gen==epoch&&foregroundGate==commandGeneration&&revision==brightnessRevision&&!Pair.authRequired(this)){boolean recover=!online;if(recover){brightnessMissing=false;LuxService.retryNetwork();}update(j);if(recover&&shake)fetchActions();refresh();}});}catch(Exception e){ui.post(()->{statusBusy=false;if(alive&&lampForeground&&gen==epoch&&foregroundGate==commandGeneration&&revision==brightnessRevision){checkingConnection=false;LinkHealth.Code cause=LinkHealth.classify(e);failingStatusPeer=cfg;if(statusHealth.failed(cause))DeviceCompatibility.event("STATUS_"+cause.name());if(e instanceof LanApi.Fault&&((LanApi.Fault)e).code==401){try{Pair.markInvalid(this,cfg);}catch(Exception ignored){}SyncIntent.stop(this);if(LuxService.current!=null)startService(new Intent(this,LuxService.class).setAction("pause_auth"));}connectionEdge.failed(gen,SystemClock.elapsedRealtime());commandInvalidate();motionEpoch++;gestures.reset();online=remote=ready=false;statsCapability=new DailyStats.Capability(null);statsDay=null;statsGeneration++;refreshStats();setAppPermission(false,false);appIconCache.clear();followForeground=false;foregroundApp="";catalogue=new Workbench.Catalogue(null);warmth=new Warmth(null);solar=new Solar(null);lightStatus=new LightProtocol.Status(new JSONObject());presenceStatus=new PresenceProtocol.Status(new JSONObject());LuxService.calibrating=false;status=Pair.authRequired(this)?UiLex.s("配对令牌失效，请重新配对"):statusConfirming()?BackgroundSupport.tr("电脑状态暂未确认 · 遥控已暂停","PC status pending · controls paused"):Pair.hint(e)+UiLex.s(" · 自动重连");refreshSolarDialog();refresh();}});}});}
 LanApi.Config readKeyConfig()throws Exception{return Pair.read(this);}
 LanApi keyApi(LanApi.Config c){return Pair.api(this,c);}
 void sendKey(String key){if(voiceInProgress()){say(UiLex.s("请先结束当前语音操作"));return;}if(keyBusy){say(UiLex.s("上一条按键处理中"));return;}if(pairBusy||!visible||!lampForeground||lightStatus.calibrating){say(UiLex.s("当前无法遥控，请稍候"));return;}if(!LayoutPolicy.availableKey(online,remote,keyBusy)){say(UiLex.s("电脑未启用遥控"));return;}
  final LanApi.Config cfg;try{cfg=readKeyConfig();}catch(Exception e){say(Pair.hint(e));return;}
  lastKey=SystemClock.elapsedRealtime();keyBusy=true;int gen=epoch;long gate=commandGeneration;refreshWorkbench();
  net.execute(()->{String m;boolean ok=false;try{if(!commandCurrent(gen,gate)||!remote||lightStatus.calibrating)throw new LanApi.Cancelled();keyApi(cfg).guarded(()->commandCurrent(gen,gate)&&remote&&!lightStatus.calibrating).key(key);m=UiLex.s("电脑已接收 · ")+(key.equals("up")?"↑":key.equals("down")?"↓":key);ok=true;}catch(Exception e){m=Pair.hint(e);}String v=m;final boolean success=ok;ui.post(()->{keyBusy=false;if(gen==epoch&&alive){if(success)playEffect(1);say(v);}else if(alive)refreshWorkbench();});});}
 void toggleVoice(){if(capture!=null){finishVoice(true);return;}if(voicePreparing||transcribing){say(voicePreparing?UiLex.s("正在确认电脑目标"):UiLex.s("正在转写"));return;}if(otherActionBusy()){say(UiLex.s("请等待当前遥控操作完成"));return;}if(!visible||!lampForeground||editing||!online||!remote||!ready){say(UiLex.s("请确认电脑已授权遥控并配置语音识别"));return;}if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},42);return;}
  final LanApi.Config cfg;try{cfg=Pair.read(this);}catch(Exception e){say(Pair.hint(e));return;}
  motionEpoch++;if(effects!=null)effects.silence();voicePreparing=true;voiceState=UiLex.s("正在确认电脑目标…");lastTap=SystemClock.elapsedRealtime();final long attempt=++voiceGeneration,gate=commandGeneration;final int gen=epoch;refresh();
  voice.execute(()->{VoiceTarget ticket=null;String error=null;JSONObject fresh=null;
   try{LanApi api=Pair.api(getApplicationContext(),cfg).guarded(()->commandCurrent(gen,gate)&&remote&&ready&&attempt==voiceGeneration);fresh=api.status();if(!fresh.optBoolean("remoteEnabled")||!fresh.optBoolean("voiceReady"))throw new java.io.IOException(UiLex.s("电脑语音或遥控未启用"));if(VoiceTarget.follow(fresh))ticket=api.voiceTarget();}
   catch(Exception e){error=Pair.hint(e);}
   final VoiceTarget lease=ticket;final String err=error;final JSONObject snapshot=fresh;
   ui.post(()->{if(!alive||attempt!=voiceGeneration||gen!=epoch)return;
    voicePreparing=false;if(!commandCurrent(gen,gate)||!remote||!ready||!hasWindowFocus()||page!=2||editing){voiceState=UiLex.s("已取消未开始的录音");refresh();return;}if(snapshot!=null)update(snapshot);if(err!=null){voiceState=UiLex.s("未开始录音：")+err;lastTap=SystemClock.elapsedRealtime();say(voiceState);refresh();return;}
    try{if(effects!=null)effects.silence();VoiceCapture v=new VoiceCapture(lease==null?120:105);v.start();capture=v;recordingConfig=cfg;recordingTarget=lease;recStart=SystemClock.elapsedRealtime();voiceState=UiLex.s("● 正在使用麦克风")+(lease==null?"":" · "+lease.app);result="";refresh();}
    catch(Exception e){recordingConfig=null;recordingTarget=null;voiceState=UiLex.s("无法录音：")+Pair.hint(e);say(voiceState);refresh();}
   });
  });
 }
 void finishVoice(boolean send){VoiceCapture v=capture;if(v==null)return;capture=null;lastTap=SystemClock.elapsedRealtime();LanApi.Config cfg=recordingConfig;recordingConfig=null;VoiceTarget lease=recordingTarget;recordingTarget=null;
  send=send&&lampForeground&&visible&&online&&remote&&ready&&!Pair.authRequired(this);
  try{byte[] wav=v.stop(send);if(!send){voiceState=UiLex.s("录音已丢弃（离开录音界面）");refresh();return;}
   transcribing=true;voiceState=UiLex.s("正在转写…");result="";refresh();
   final int gen=epoch;final long gate=commandGeneration;voice.execute(()->{String m,r="";try{JSONObject j=Pair.api(getApplicationContext(),cfg).guarded(()->commandCurrent(gen,gate)&&remote&&ready).voice(wav,lease);r=j.optString("text");m=j.optBoolean("inserted")?UiLex.s("✓ 已输入电脑对话框"):UiLex.s("未输入电脑：")+j.optString("reason",UiLex.s("请确认目标对话框，可复制文字"));}
   catch(Exception e){m=UiLex.s("语音请求未确认：")+Pair.hint(e)+UiLex.s("，请检查电脑，不会自动重试");}finally{Arrays.fill(wav,(byte)0);}
   final String msg=m,text=r;ui.post(()->{transcribing=false;if(alive){voiceState=msg;result=text;if(idle&&ambientMessage!=null){ambientMessage.setText(msg);ambientMessage.setVisibility(View.VISIBLE);}if(msg.startsWith("✓"))playEffect(1);lastTap=SystemClock.elapsedRealtime();refresh();}});});
  }catch(Exception e){voiceState=Pair.hint(e);refresh();}
 }
 boolean restoredLux=false,restoredPresence=false,restoredStats=false;
 boolean syncPermission(){return Build.VERSION.SDK_INT<33||checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED;}
 void restoreRequestedSync(){if(LuxService.restoring)return;if(SyncIntent.restore(paired,online,visible&&lampForeground,syncPermission(),SyncIntent.lux(this),LuxService.running,restoredLux)){restoredLux=true;if(!LightSensors.list(this).isEmpty())startLux();}if(SyncIntent.restore(paired,online,visible&&lampForeground,syncPermission(),SyncIntent.presence(this),PresenceLoop.running,restoredPresence)){restoredPresence=true;startPresence();}if(SyncIntent.restore(paired,online&&statsCapability.enabled,visible&&lampForeground,syncPermission(),SyncIntent.stats(this),UsageStatsLoop.running,restoredStats)){restoredStats=true;if(sensorManager!=null&&LightSensors.safeDefault(sensorManager,Sensor.TYPE_ACCELEROMETER)!=null)startStats();}}
 void toggleLux(){if(LuxService.running||SyncIntent.lux(this)){stopLux();return;}try{Pair.read(this);if(LightSensors.list(this).isEmpty()){say(LightSensors.enumerationUnavailable.get()?BackgroundSupport.tr("光照传感器暂不可访问","Light sensors unavailable"):UiLex.s("本机未提供标准光照传感器"));return;}
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},41);return;}startLux();}catch(Exception e){say(Pair.hint(e));}}
 void startLux(){try{SyncIntent.lux(this,true);restoredLux=true;startForegroundService(new Intent(this,LuxService.class).setAction("start_lux"));}catch(Exception e){say(Pair.hint(e));}}
 void stopLux(){boolean requested=SyncIntent.lux(this);SyncIntent.lux(this,false);LuxService.note=UiLex.s("已停止");if(requested||LuxService.running||LuxService.current!=null)startService(new Intent(this,LuxService.class).setAction("stop_lux"));}
 void stopAllSync(){boolean requested=SyncIntent.lux(this)||SyncIntent.presence(this)||SyncIntent.stats(this);LuxService.note=UiLex.s("已停止");SyncIntent.stop(this);if(requested||LuxService.current!=null||LuxService.running||PresenceLoop.running||UsageStatsLoop.running)startService(new Intent(this,LuxService.class).setAction("stop"));}
 void setPresence(boolean on){if(!on){boolean requested=SyncIntent.presence(this);SyncIntent.presence(this,false);presencePendingUntil=0;if(requested||PresenceLoop.running)startService(new Intent(this,LuxService.class).setAction("stop_presence"));refresh();return;}
  try{Pair.read(this);if(Pair.authRequired(this))throw new IllegalStateException(UiLex.s("请重新配对"));
   if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){presencePendingUntil=SystemClock.elapsedRealtime()+5000;requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},43);return;}startPresence();
  }catch(Exception e){presencePendingUntil=0;PresenceLoop.note=Pair.hint(e);say(PresenceLoop.note);refresh();}
 }
 void startPresence(){try{restoredPresence=true;presencePendingUntil=SystemClock.elapsedRealtime()+5000;SyncIntent.presence(this,true);startForegroundService(new Intent(this,LuxService.class).setAction("start_presence"));}catch(Exception e){presencePendingUntil=0;PresenceLoop.note=Pair.hint(e);say(PresenceLoop.note);}}
 void refreshPresence(){if(presenceSwitch==null||presenceView==null)return;boolean running=PresenceLoop.running;if(running)presencePendingUntil=0;boolean pending=SystemClock.elapsedRealtime()<presencePendingUntil;
  updatingPresenceSwitch=true;presenceSwitch.setChecked(running||pending||SyncIntent.presence(this));presenceSwitch.setEnabled(!pending);updatingPresenceSwitch=false;
  String local=pending&&!running?UiLex.s("正在启动…"):running?PresenceLoop.note:SyncIntent.presence(this)?!syncPermission()?UiLex.s("等待恢复 · 通知权限未开启"):!online?UiLex.s("等待恢复 · 电脑尚未连接"):UiLex.s("等待恢复 · ")+PresenceLoop.note:UiLex.s("未启用");
  String pc=!online?UiLex.s("电脑未连接"):presenceStatus.enabled==null||!presenceStatus.backgroundOnly?UiLex.s("请同步更新电脑端至 V39.0.1"):!presenceStatus.enabled?UiLex.s("请在电脑端开启氛围屏"):Boolean.TRUE.equals(presenceStatus.overlayActive)?UiLex.s("电脑氛围屏显示中"):UiLex.s("电脑氛围屏已就绪");presenceView.setText(local+"\n"+pc);
 }
 boolean manualPreviewBusy,warmPreviewBusy;
 ReferenceLight displayReference(){Double local=LuxService.running&&!LuxService.diagnosticPaused()&&!LuxService.covering()&&LightRecovery.valid(LuxService.lastLux)?(double)LuxService.lastLux:null;if(secondary91&&online)return ReferenceLight.choose(false,new LightProtocol.Status(new JSONObject()),local,LuxService.primaryEstimated,LuxService.localReferenceMode,LuxService.localReferenceId);return ReferenceLight.choose(online,lightStatus,local,LuxService.primaryEstimated,LuxService.localReferenceMode,LuxService.localReferenceId);}
 void refreshLampAppearance(){if(lamp==null||idle||page!=0)return;ReferenceLight reference=displayReference();
  Integer b=(isDragging||manualDebounced||manualPreviewBusy)?manualDraft:null;
  Integer w=(warmDragging||warmPending||warmPreviewBusy)?warmDraft:null;
  lamp.setAppearance(LampAppearance.ofReference(online,lightStatus,warmth,reference.lux,b,w));
 }
 volatile Warmth warmth=new Warmth(null);SeekBar warmSlider;TextView warmRead,warmNotice,warmSummary;Button warmSettings,warmManualMode,warmAmbientMode,solarSettingsButton,warmthParams,warmAmbientParams;final Button[] homeWarmModes=new Button[3];LinearLayout homeWarmModeRow;Button homeWarmSelector;PopupWindow modePopup;Button modeAnchor;Switch warmEnabled;TextView warmModeBadge;boolean updatingWarmEnabled;boolean warmDragging,warmPending,warmBusy;int warmDraft,warmStart;
 final Runnable commitWarm=()->{if(warmPending){warmPending=false;if(warmth.profile!=null&&(warmDraft!=warmStart||!"manual".equals(warmth.profile.mode)))requestWarmth(warmth.profile.manual(warmDraft),true);else{refreshWarmth();refreshLampAppearance();}}};
 void addWarmth(LinearLayout light){
  LinearLayout c=new LinearLayout(this);c.setOrientation(1);c.setPadding(0,0,0,0);add(light,c);
  LinearLayout head=row();head.setGravity(Gravity.CENTER_VERTICAL);add(c,head);warmRead=numberMetric(UiLex.s("暖光 —"),15,MetricNumberView.WARMTH);head.addView(warmRead,new LinearLayout.LayoutParams(0,-2,1));
  homeWarmModeRow=row();homeWarmModeRow.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
  homeWarmSelector=button(UiLex.s("手动"),GLASS,this::openWarmModeMenu);ModeMenu.styleTrigger(homeWarmSelector,darkTheme,INK);
  int contentWidth=dp(Math.max(1,screenWidth()-outerSpace()*2));
  int needed=ModeMenu.preferredWidth(homeWarmSelector,warmModeLabel("manual"),warmModeLabel("schedule"),warmModeLabel("ambient"));
  int titleRoom=(int)Math.ceil(warmRead.getPaint().measureText(UiLex.s("暖光 ")+ "100%"))+dp(16);
  boolean inline=contentWidth>=titleRoom+needed+dp(76);
  homeWarmSelector.setMaxWidth(Math.max(dp(90),contentWidth-dp(76)));
  LinearLayout.LayoutParams modeParams=new LinearLayout.LayoutParams(-2,-2);modeParams.setMarginEnd(dp(12));homeWarmModeRow.addView(homeWarmSelector,modeParams);
  warmModeBadge=null;warmEnabled=new GlassToggle(this,darkTheme);warmEnabled.setText("");warmEnabled.setContentDescription(UiLex.s("开启或关闭屏幕暖光"));warmEnabled.setMinimumHeight(dp(48));homeWarmModeRow.addView(warmEnabled,new LinearLayout.LayoutParams(dp(64),dp(48)));warmEnabled.setOnCheckedChangeListener((v,on)->{if(updatingWarmEnabled)return;Warmth.Profile p=warmth.profile;if(p!=null&&p.enabled!=on)requestWarmth(p.enabled(on));refreshWarmth();});
  if(inline)head.addView(homeWarmModeRow,new LinearLayout.LayoutParams(-2,-2));else add(c,homeWarmModeRow);
  LinearLayout rail=row();rail.setGravity(Gravity.CENTER_VERTICAL);add(c,rail);ImageView sun=new ImageView(this);sun.setImageDrawable(iconDrawable("light",18,INK));sun.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);rail.addView(sun,new LinearLayout.LayoutParams(dp(20),dp(24)));
  warmSlider=new GlassSlider(this,100,true,darkTheme);warmSlider.setContentDescription(UiLex.s("电脑屏幕暖光强度 0至100，拖动切换手动"));rail.addView(warmSlider,new LinearLayout.LayoutParams(0,dp(48),1));
  ImageView moon=new ImageView(this);moon.setImageDrawable(iconDrawable("moon",20,INK));moon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);rail.addView(moon,new LinearLayout.LayoutParams(dp(22),dp(24)));
  warmNotice=txt("",12,MUTED,false);warmNotice.setPadding(0,0,0,0);add(c,warmNotice);
  warmSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onStartTrackingTouch(SeekBar b){ui.removeCallbacks(commitWarm);warmPending=false;warmDragging=true;warmStart=b.getProgress();warmDraft=warmStart;}
   public void onProgressChanged(SeekBar b,int n,boolean user){if(!user)return;noteLampUserActivity();if(!warmDragging&&!warmPending){warmStart=warmth.effective==null?warmth.profile==null?0:warmth.profile.strength:warmth.effective;}warmDraft=n;immediateMetric(warmRead,UiLex.s("暖光 ")+n+"%");if(!warmDragging){warmPending=true;ui.removeCallbacks(commitWarm);ui.postDelayed(commitWarm,350);}refreshLampAppearance();}
   public void onStopTrackingTouch(SeekBar b){warmDragging=false;warmPending=false;ui.removeCallbacks(commitWarm);if(!((GlassSlider)b).wasCancelled()&&warmth.profile!=null&&(warmDraft!=warmStart||!"manual".equals(warmth.profile.mode)))requestWarmth(warmth.profile.manual(warmDraft),true);else{refreshWarmth();refreshLampAppearance();}}
  });refreshWarmth();
 }
 String warmModeLabel(String mode){return "schedule".equals(mode)?BackgroundSupport.tr("日出日落","Sunrise & sunset"):"ambient".equals(mode)?BackgroundSupport.tr("自动暖光","Auto warmth"):UiLex.s("手动");}
 String brightnessModeLabel(){return !online||lightStatus.autoEnabled==null?"—":lightStatus.hold.active?UiLex.s("锁定"):UiLex.s(lightStatus.isAuto()?"自动":"手动");}
 void dismissModeMenu(){PopupWindow old=modePopup;modePopup=null;modeAnchor=null;if(old!=null&&old.isShowing())old.dismiss();}
 boolean modeClickCurrent(int connection,long gate){return page==0&&!idle&&commandCurrent(connection,gate);}
 void openBrightnessModeMenu(){
  if(resumeAuto==null||!resumeAuto.isEnabled()||!manualAllowed()||brightnessBusy||isDragging)return;
  final int connection=epoch;final long gate=commandGeneration;
  boolean automatic=lightStatus.isAuto(),locked=lightStatus.hold.active;
  LinearLayout rows=new LinearLayout(this);rows.setOrientation(1);
  rows.addView(ModeMenu.row(this,UiLex.s("自动"),automatic,!locked&&automatic||lightStatus.canEnableAuto(),darkTheme,()->{dismissModeMenu();if(modeClickCurrent(connection,gate)&&manualAllowed()&&!brightnessBusy&&!isDragging&&!lightStatus.isAuto()&&lightStatus.canEnableAuto())resumeBrightness();}),new LinearLayout.LayoutParams(-1,-2));
  rows.addView(ModeMenu.row(this,UiLex.s("手动"),!automatic&&!locked,!locked&&lightStatus.actual!=null,darkTheme,()->{dismissModeMenu();if(!modeClickCurrent(connection,gate)||!manualAllowed()||brightnessBusy||isDragging||lightStatus.hold.active||!lightStatus.isAuto())return;int current=Math.round(lightStatus.actual.floatValue());if(current<lightStatus.rangeMin||current>lightStatus.rangeMax){say(BackgroundSupport.tr("请使用亮度滑块调整到有效范围","Adjust to the allowed range with the brightness slider"));return;}sendManualBrightness(current);}),new LinearLayout.LayoutParams(-1,-2));
  showModeMenu(resumeAuto,rows);
 }
 void openWarmModeMenu(){
  if(homeWarmSelector==null||!homeWarmSelector.isEnabled()||!warmth.allowed(online,lightStatus.calibrating||lightStatus.recovering,warmBusy)||warmth.profile==null||!warmth.profile.enabled)return;
  final int connection=epoch;final long gate=commandGeneration;
  LinearLayout rows=new LinearLayout(this);rows.setOrientation(1);String[] ids={"manual","schedule","ambient"};
  for(int i=0;i<ids.length;i++){final String mode=ids[i];boolean available=i!=2||warmth.ambientSupported;Button item=ModeMenu.row(this,warmModeLabel(mode),mode.equals(warmth.profile.mode),available,darkTheme,()->{dismissModeMenu();if(modeClickCurrent(connection,gate))selectWarmMode(mode);});homeWarmModes[i]=item;rows.addView(item,new LinearLayout.LayoutParams(-1,-2));if(!available)item.setVisibility(View.GONE);}
  showModeMenu(homeWarmSelector,rows);
 }
 void showModeMenu(Button anchor,LinearLayout rows){
  dismissModeMenu();if(!visible||!lampForeground||!anchor.isEnabled()||!anchor.isAttachedToWindow())return;
  ScrollView scroll=new ScrollView(this);scroll.setPadding(dp(5),dp(5),dp(5),dp(5));scroll.setFillViewport(false);scroll.setClipToPadding(false);scroll.addView(rows,new ScrollView.LayoutParams(-1,-2));
  int width=dp(Math.min(Math.max(112,screenWidth()-24),getResources().getConfiguration().fontScale>1.2f?240:200));int maxHeight=dp(Math.max(64,screenHeight()-80));rows.measure(View.MeasureSpec.makeMeasureSpec(width-dp(10),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));int height=Math.min(maxHeight,rows.getMeasuredHeight()+dp(10));
  PopupWindow p=new PopupWindow(scroll,width,height,true);p.setBackgroundDrawable(ModeMenu.shape(this,darkTheme,14,true));p.setOutsideTouchable(true);p.setElevation(dp(8));p.setClippingEnabled(true);p.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);p.setAnimationStyle(0);modePopup=p;modeAnchor=anchor;anchor.setActivated(true);p.setOnDismissListener(()->{anchor.setActivated(false);if(modePopup==p){modePopup=null;modeAnchor=null;}lastTap=SystemClock.elapsedRealtime();});
  try{p.showAsDropDown(anchor,0,dp(5),Gravity.RIGHT);lastTap=SystemClock.elapsedRealtime();if(motionAllowed()){scroll.setAlpha(.92f);scroll.animate().alpha(1f).setDuration(120).start();}}catch(RuntimeException unavailable){dismissModeMenu();}
 }
 void selectManualWarmth(){
  if(!warmth.allowed(online,lightStatus.calibrating,warmBusy)){say(warmth.unavailable(online,lightStatus.calibrating));return;}
  Warmth.Profile p=warmth.profile;if(p.mode.equals("manual")){if(!warmth.ambientSupported)warmDialog(false);return;}
  int n=warmth.effective==null?p.strength:warmth.effective;
  requestWarmth(p.mode("manual",n));
 }
 void selectWarmMode(String mode){if(!warmth.allowed(online,lightStatus.calibrating||lightStatus.recovering,warmBusy))return;Warmth.Profile p=warmth.profile;if(p==null||!p.enabled||mode.equals(p.mode)||"ambient".equals(mode)&&!warmth.ambientSupported)return;int n="manual".equals(mode)&&warmth.effective!=null?warmth.effective:p.strength;requestWarmth(p.mode(mode,n));}
 void addWarmSettings(LinearLayout c){
  gap(c,20);add(c,txt(UiLex.s("暖光模式"),17,INK,true));LinearLayout modes=row();modes.setGravity(Gravity.CENTER_VERTICAL);add(c,modes);
  warmManualMode=button(UiLex.s("手动"),GLASS,this::selectManualWarmth);warmSettings=button(UiLex.s("日夜"),GLASS,()->{if(warmth.ambientSupported)selectWarmMode("schedule");else warmDialog(true);});
  warmAmbientMode=button(UiLex.s("自动暖光"),GLASS,()->selectWarmMode("ambient"));
  for(Button mode:new Button[]{warmManualMode,warmSettings,warmAmbientMode}){mode.setMinimumHeight(0);mode.setMinHeight(0);mode.setTextSize(15);mode.setElevation(0);mode.setBackground(autoPill(false));LinearLayout.LayoutParams qp=new LinearLayout.LayoutParams(0,dp(48),1);qp.setMargins(dp(3),0,dp(3),0);modes.addView(mode,qp);}
  warmSummary=txt("",13,MUTED,false);add(c,warmSummary);
  warmthParams=button(UiLex.s("日夜暖光设置"),GLASS,this::warmDialog);add(c,warmthParams);
  warmAmbientParams=button(UiLex.s("自动暖光设置"),GLASS,this::ambientWarmDialog);add(c,warmAmbientParams);
  solarSettingsButton=button(UiLex.s("联网日出日落"),GLASS,this::solarDialog);add(c,solarSettingsButton);refreshWarmth();
 }
 String warmthUnavailable(){return online&&lightStatus.recovering?UiLex.s("显示器等待恢复"):warmth.unavailable(online,lightStatus.calibrating);}
 void refreshWarmth(){boolean allowed=warmth.allowed(online,lightStatus.calibrating||lightStatus.recovering,warmBusy);Warmth.Profile p=warmth.profile;boolean on=p!=null&&p.enabled,schedule=p!=null&&p.mode.equals("schedule"),ambient=p!=null&&p.mode.equals("ambient");
  if(homeWarmSelector!=null){String current=p==null?"—":warmModeLabel(p.mode);homeWarmSelector.setText(current);boolean enabled=allowed&&on;homeWarmSelector.setEnabled(enabled);homeWarmSelector.setAlpha(enabled?1f:.58f);homeWarmSelector.setContentDescription(BackgroundSupport.tr("色温模式：","Color temperature mode: ")+current);if(!enabled&&modeAnchor==homeWarmSelector)dismissModeMenu();}
  if(warmAmbientParams!=null){warmAmbientParams.setVisibility(warmth.ambientSupported?View.VISIBLE:View.GONE);warmAmbientParams.setEnabled(allowed);}
  if(warmSettings!=null&&warmManualMode!=null){for(Button b:new Button[]{warmManualMode,warmSettings,warmAmbientMode}){if(b==null)continue;boolean selected=b==warmAmbientMode?ambient:b==warmSettings?schedule:p!=null&&!schedule&&!ambient;boolean enabled=allowed&&on;if(b==warmAmbientMode)b.setVisibility(warmth.ambientSupported?View.VISIBLE:View.GONE);b.setEnabled(enabled);b.setAlpha(enabled?1f:.55f);b.setTextColor(selected?selectedText():INK);b.setBackground(autoPill(selected));b.setSelected(selected);}warmSettings.setContentDescription(UiLex.s("日夜模式，设置日间、夜间及渐变时长"));warmManualMode.setContentDescription(UiLex.s("手动暖光模式"));}
  if(solarSettingsButton!=null)solarSettingsButton.setEnabled(allowed&&solar.available);if(warmthParams!=null)warmthParams.setEnabled(allowed);
  if(warmSummary!=null){warmSummary.setText(p==null?UiLex.s("等待电脑状态"):!online?UiLex.s("电脑未连接"):ambient?UiLex.s("自动暖光 · 偏移 ")+String.format(Locale.US,"%+d",p.ambientOffset)+"% · "+p.ambientMin+"–"+p.ambientMax+"%":(!on?UiLex.s("暖光已关闭 · "):"")+UiLex.s("日间 ")+p.day+UiLex.s("% · 夜间 ")+p.night+"% · "+p.transition+UiLex.s(" 分钟渐变")+(solar.enabled?UiLex.s(" · 联网"):"")+(warmth.continuous?"":UiLex.s(" · 旧版电脑暖光范围")));warmSummary.setContentDescription(p==null?UiLex.s("等待电脑状态"):UiLex.s("电脑本地手动备用日出 ")+p.sunrise+UiLex.s("、日落 ")+p.sunset+UiLex.s("，日间 ")+p.day+UiLex.s("%，夜间 ")+p.night+"%，"+p.transition+UiLex.s("分钟自动渐变"));}
  if(warmSlider==null)return;
  if(warmEnabled!=null){updatingWarmEnabled=true;warmEnabled.setChecked(on);warmEnabled.setEnabled(allowed);updatingWarmEnabled=false;}
  if(warmModeBadge!=null)warmModeBadge.setText("");
  warmSlider.setEnabled(allowed&&on);warmSlider.setAlpha(allowed&&on?1f:.42f);if(warmDragging||warmPending)return;
  Integer actual=online&&warmth.supported?warmth.effective:null;
  if(actual!=null)warmSlider.setProgress(actual);else if(p!=null&&online&&warmth.supported)warmSlider.setProgress(p.enabled?p.strength:0);else warmSlider.setProgress(0);
  animateMetric(warmRead,UiLex.s("暖光 ")+(actual==null?"—":actual+"%"));String msg=warmBusy?UiLex.s("应用暖光…"):online&&!allowed?warmthUnavailable():ambient&&on&&!warmth.ambientFresh?(warmth.reason.isEmpty()?UiLex.s("等待环境光"):warmth.reason):"";
  warmNotice.setText(msg);warmNotice.setVisibility(msg.isEmpty()?View.GONE:View.VISIBLE);
 }
 LanApi.Config readWarmthConfig()throws Exception{return Pair.read(this);}
 LanApi warmthApi(LanApi.Config c){return Pair.api(this,c);}
 void requestWarmth(Warmth.Profile profile){requestWarmth(profile,false);}
 void requestWarmth(Warmth.Profile profile,boolean preview){
  if(!lampForeground||!warmth.allowed(online,lightStatus.calibrating||lightStatus.recovering,warmBusy)){say(warmthUnavailable());return;}
  final LanApi.Config cfg;try{cfg=readWarmthConfig();}catch(Exception e){say(Pair.hint(e));return;}warmBusy=true;warmPreviewBusy=preview;refreshWarmth();refreshLampAppearance();int gen=epoch;long gate=commandGeneration;
  net.execute(()->{JSONObject fresh=null;String msg=UiLex.s("电脑已接收暖光设置");boolean success=false;try{if(!commandCurrent(gen,gate)||!warmth.allowed(online,lightStatus.calibrating||lightStatus.recovering,false))throw new LanApi.Cancelled();LanApi api=warmthApi(cfg).guarded(()->commandCurrent(gen,gate)&&warmth.allowed(online,lightStatus.calibrating||lightStatus.recovering,false));api.warmth(profile);success=true;try{fresh=api.status();}catch(Exception e){msg=UiLex.s("已提交暖光 · 等待电脑状态");}}catch(Exception e){msg=Pair.hint(e);}final JSONObject statusResult=fresh;final String resultMessage=msg;final boolean ok=success;ui.post(()->{warmBusy=false;warmPreviewBusy=false;if(!alive||gen!=epoch)return;if(statusResult!=null)update(statusResult);if(ok)playEffect(1);say(resultMessage);refreshWarmth();refreshLampAppearance();lastPoll=0;});});
 }
 EditText warmInput(LinearLayout group,String label,String value,boolean time){
  add(group,txt(label,14,MUTED,true));EditText e=new EditText(this);e.setTextColor(INK);e.setSingleLine(true);e.setTextSize(16);e.setInputType(time?android.text.InputType.TYPE_CLASS_DATETIME|android.text.InputType.TYPE_DATETIME_VARIATION_TIME:android.text.InputType.TYPE_CLASS_NUMBER);e.setText(value);add(group,e);return e;
 }
 void ambientWarmDialog(){Warmth.Profile p=warmth.profile;if(!warmth.ambientSupported||!warmth.allowed(online,lightStatus.calibrating||lightStatus.recovering,warmBusy)||p==null)return;
  LinearLayout c=new LinearLayout(this);c.setOrientation(1);c.setPadding(dp(22),dp(10),dp(22),dp(10));EditText offset=warmInput(c,UiLex.s("暖光偏移（-20 至 +20）"),String.valueOf(p.ambientOffset),false);offset.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_SIGNED);EditText min=warmInput(c,UiLex.s("最低暖光（0–100）"),String.valueOf(p.ambientMin),false),max=warmInput(c,UiLex.s("最高暖光（0–100）"),String.valueOf(p.ambientMax),false);add(c,txt(UiLex.s("依据电脑收到的有效环境光自动调节，百分比是可调整的经验设定。"),12,MUTED,false));
  AlertDialog dialog=GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("自动暖光设置")).setView(c).setPositiveButton(UiLex.s("保存"),null).setNegativeButton(UiLex.s("取消"),null).create();dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(x->{try{Warmth.Profile current=warmth.profile;if(current==null||!current.ambient)throw new IllegalStateException(UiLex.s("电脑状态已改变"));Warmth.Profile edited=current.automatic(Integer.parseInt(offset.getText().toString()),Integer.parseInt(min.getText().toString()),Integer.parseInt(max.getText().toString()));dialog.dismiss();requestWarmth(edited);}catch(Exception e){max.setError(UiLex.s("最低必须低于最高，偏移范围 ±20"));}}));dialog.show();
 }
 void warmDialog(){if(warmth.ambientSupported)editModernSchedule();else warmDialog(null);}
 void editModernSchedule(){Warmth.Profile p=warmth.profile;if(!warmth.allowed(online,lightStatus.calibrating||lightStatus.recovering,warmBusy)||p==null)return;LinearLayout c=new LinearLayout(this);c.setOrientation(1);c.setPadding(dp(22),dp(10),dp(22),dp(10));ScrollView sv=new ScrollView(this);sv.addView(c);EditText day=warmInput(c,UiLex.s("日间强度"),String.valueOf(p.day),false),night=warmInput(c,UiLex.s("夜间强度"),String.valueOf(p.night),false),rise=warmInput(c,UiLex.s("日出 HH:mm"),p.sunrise,true),set=warmInput(c,UiLex.s("日落 HH:mm"),p.sunset,true),t=warmInput(c,UiLex.s("过渡分钟"),String.valueOf(p.transition),false);AlertDialog d=GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("日夜暖光设置")).setView(sv).setPositiveButton(UiLex.s("保存"),null).setNegativeButton(UiLex.s("取消"),null).create();d.setOnShowListener(v->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(x->{try{Warmth.Profile current=warmth.profile;if(current==null||!current.ambient)throw new IllegalStateException();Warmth.Profile edit=current.editSchedule(Integer.parseInt(day.getText().toString()),Integer.parseInt(night.getText().toString()),rise.getText().toString(),set.getText().toString(),Integer.parseInt(t.getText().toString()));d.dismiss();requestWarmth(edit);}catch(Exception e){t.setError(UiLex.s("请检查强度和时间"));}}));d.show();}

 void warmDialog(Boolean desiredSchedule){
  if(!warmth.allowed(online,lightStatus.calibrating,warmBusy)){say(warmth.unavailable(online,lightStatus.calibrating));return;}
  Warmth.Profile p=warmth.profile;ScrollView scroll=new ScrollView(this);LinearLayout c=new LinearLayout(this);c.setOrientation(1);c.setPadding(dp(24),dp(12),dp(24),dp(12));scroll.addView(c);
  Switch enabled=new GlassToggle(this,darkTheme);enabled.setText(UiLex.s("开启屏幕暖光"));enabled.setChecked(p.enabled);enabled.setMinHeight(dp(48));add(c,enabled);Switch schedule=new GlassToggle(this,darkTheme);schedule.setText(UiLex.s("日夜自动过渡"));schedule.setChecked(desiredSchedule!=null?desiredSchedule:p.mode.equals("schedule"));schedule.setMinHeight(dp(48));add(c,schedule);add(c,txt(UiLex.s("手动时间是联网不可用时的备用设置。"),13,MUTED,false));
  EditText strength=warmInput(c,UiLex.s("手动强度（0–100）"),Integer.toString(p.strength),false);
  EditText day=warmInput(c,UiLex.s("日间强度（0–100）"),Integer.toString(p.day),false);EditText night=warmInput(c,UiLex.s("夜间强度（0–100）"),Integer.toString(p.night),false);
  EditText rise=warmInput(c,UiLex.s("日出 HH:mm"),p.sunrise,true);EditText set=warmInput(c,UiLex.s("日落 HH:mm"),p.sunset,true);EditText minutes=warmInput(c,UiLex.s("过渡分钟（0–120）"),Integer.toString(p.transition),false);
  Runnable gates=()->{boolean on=enabled.isChecked(),timed=schedule.isChecked();schedule.setEnabled(on);strength.setEnabled(on&&!timed);for(EditText input:new EditText[]{day,night,rise,set,minutes})input.setEnabled(on&&timed);};enabled.setOnCheckedChangeListener((v,on)->gates.run());schedule.setOnCheckedChangeListener((v,on)->gates.run());gates.run();
  AlertDialog dialog=GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("暖光 · 日夜设置")).setView(scroll).setNegativeButton(UiLex.s("取消"),null).setPositiveButton(UiLex.s("保存"),null).create();
  dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{Warmth.Profile edited=new Warmth.Profile(enabled.isChecked(),schedule.isChecked()?"schedule":"manual",Integer.parseInt(strength.getText().toString().trim()),Integer.parseInt(day.getText().toString().trim()),Integer.parseInt(night.getText().toString().trim()),rise.getText().toString().trim(),set.getText().toString().trim(),Integer.parseInt(minutes.getText().toString().trim()));dialog.dismiss();requestWarmth(edited);}catch(Exception e){minutes.setError(UiLex.s("请检查强度、HH:mm 和过渡分钟"));}}));dialog.show();
 }
 Solar solar=new Solar(null);AlertDialog solarPanel;TextView solarInfo;Button solarToggle,solarLocate,solarSync;
 LocationManager solarLocationManager;LocationListener solarListener;int locationEpoch;Runnable locationTimeout;
 void solarDialog(){
  if(!warmth.allowed(online,lightStatus.calibrating,warmBusy)){say(warmth.unavailable(online,lightStatus.calibrating));return;}
  LinearLayout c=new LinearLayout(this);c.setOrientation(1);c.setPadding(dp(24),dp(16),dp(24),dp(12));ScrollView scroll=new ScrollView(this);scroll.addView(c);
  solarInfo=txt("",14,MUTED,false);add(c,solarInfo);gap(c,12);
  solarToggle=button(UiLex.s("联网日出日落"),GLASS,()->{if(solar.enabled)solarWrite(0,false,null,null);else if(solar.configured)solarWrite(0,true,null,null);else say(UiLex.s("请使用当前地区，或在电脑设置地区"));});add(c,solarToggle);
  solarLocate=button(UiLex.s("使用当前地区"),GLASS,this::confirmLocationAccess);add(c,solarLocate);solarSync=button(UiLex.s("立即同步"),GLASS,()->solarWrite(1,true,null,null));add(c,solarSync);
  add(c,txt(UiLex.s("只在您确认后将约0.1°网格位置发送给已配对电脑。电脑使用 Open-Meteo；失败时保留手动日出日落。也可直接在电脑选择地区。"),13,MUTED,false));gap(c,12);
  solarPanel=GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("联网日出日落")).setView(scroll).setNegativeButton(UiLex.s("关闭"),null).create();
  solarPanel.setOnDismissListener(d->{cancelSolarLocation();solarPanel=null;solarInfo=null;});solarPanel.show();refreshSolarDialog();
 }
 void refreshSolarDialog(){if(solarInfo==null)return;boolean allowed=warmth.allowed(online,lightStatus.calibrating,warmBusy);
  solarInfo.setText(solar.summary());solarToggle.setText(solar.enabled?UiLex.s("联网已开启 · 点击关闭"):UiLex.s("开启联网日出日落"));solarToggle.setEnabled(allowed&&solar.available&&!solar.busy);
  solarLocate.setEnabled(allowed&&solar.available&&!solar.busy);solarSync.setEnabled(allowed&&solar.available&&solar.enabled&&solar.configured&&!solar.busy);
}
 void solarWrite(int op,boolean enable,Double lat,Double lon){
  if(!warmth.allowed(online,lightStatus.calibrating,warmBusy)||(op<0||op>1||!solar.available)){say(UiLex.s("电脑端未授权或需更新"));return;}
  final LanApi.Config cfg;try{cfg=Pair.read(this);}catch(Exception e){say(Pair.hint(e));return;}int gen=epoch;long gate=commandGeneration;warmBusy=true;refreshSolarDialog();refreshWarmth();
  net.execute(()->{JSONObject fresh=null;String msg=UiLex.s("电脑已接收设置");try{if(!commandCurrent(gen,gate))throw new LanApi.Cancelled();LanApi api=Pair.api(this,cfg).guarded(()->commandCurrent(gen,gate)&&warmth.allowed(online,lightStatus.calibrating||lightStatus.recovering,false));if(op==0)api.solar(enable,lat,lon);else api.solarRefresh();try{fresh=api.status();}catch(Exception ignored){msg=UiLex.s("已提交，等待电脑状态");}}catch(Exception e){msg=Pair.hint(e);}final JSONObject j=fresh;final String m=msg;ui.post(()->{warmBusy=false;if(!alive||gen!=epoch)return;if(j!=null)update(j);refreshSolarDialog();refreshLampAppearance();say(m);lastPoll=0;});});
 }
 void confirmLocationAccess(){if(solarPanel==null||!solarPanel.isShowing())return;
  GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("地区定位授权")).setMessage(UiLex.s("仅在当前页面获取粗略位置；下一步将显示约0.1°网格供您确认，不会直接发送。拒绝时可在电脑手动设置地区。")).setNegativeButton(UiLex.s("取消"),null).setPositiveButton(UiLex.s("继续"),(d,w)->{
   if(checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION},44);return;}startSolarLocation();
  }).show();
 }
 void cancelSolarLocation(){locationEpoch++;if(locationTimeout!=null)ui.removeCallbacks(locationTimeout);locationTimeout=null;if(solarLocationManager!=null&&solarListener!=null)try{solarLocationManager.removeUpdates(solarListener);}catch(Exception ignored){}solarListener=null;solarLocationManager=null;}
 void startSolarLocation(){
  cancelSolarLocation();if(!lampForeground||solarPanel==null||!solarPanel.isShowing()||checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)!=PackageManager.PERMISSION_GRANTED)return;
  final int generation=locationEpoch,connection=epoch;solarLocationManager=(LocationManager)getSystemService(LOCATION_SERVICE);
  if(solarLocationManager==null){say(UiLex.s("定位不可用，请在电脑设置地区"));return;}
  String provider=null;try{for(String p:new String[]{LocationManager.NETWORK_PROVIDER,"fused"})if(solarLocationManager.isProviderEnabled(p)){provider=p;break;}}catch(Exception ignored){}
  if(provider==null){cancelSolarLocation();say(UiLex.s("粗略定位未开启，请在电脑设置地区"));return;}
  solarListener=new LocationListener(){public void onLocationChanged(Location loc){if(generation!=locationEpoch||connection!=epoch||!lampForeground||solarPanel==null||!solarPanel.isShowing()){cancelSolarLocation();return;}double lat,lon;try{lat=Solar.quantize(loc.getLatitude(),90);lon=Solar.quantize(loc.getLongitude(),180);}catch(Exception e){cancelSolarLocation();say(UiLex.s("位置无效，请在电脑选择地区"));return;}cancelSolarLocation();
   final int confirmEpoch=epoch;GlassPopup.builder(MainActivity.this,darkTheme).setTitle(UiLex.s("确认地区同步")).setMessage(String.format(Locale.US,UiLex.s("粗略网格：%.1f°, %.1f°。发送到已配对电脑，由电脑联系 Open-Meteo 获取当地日出日落。不保存手机定位历史。"),lat,lon)).setNegativeButton(UiLex.s("取消"),null).setPositiveButton(UiLex.s("确认同步"),(d,w)->{if(lampForeground&&confirmEpoch==epoch&&solarPanel!=null&&solarPanel.isShowing())solarWrite(0,true,lat,lon);}).show();
  }public void onProviderEnabled(String p){}public void onProviderDisabled(String p){if(generation==locationEpoch){cancelSolarLocation();say(UiLex.s("定位关闭，请在电脑选择地区"));}}public void onStatusChanged(String p,int s,Bundle b){}};
  try{solarLocationManager.requestLocationUpdates(provider,0,0,solarListener,Looper.getMainLooper());locationTimeout=()->{if(generation==locationEpoch){cancelSolarLocation();say(UiLex.s("定位超时，请在电脑选择地区"));}};ui.postDelayed(locationTimeout,15000);say(UiLex.s("正在获取粗略位置…"));}catch(Exception e){cancelSolarLocation();say(UiLex.s("定位不可用，请在电脑选择地区"));}
 }
 SeekBar glassSlider(int max){return new GlassSlider(this,max,false,darkTheme);}
 void addManualControls(LinearLayout c){
  LinearLayout head=row();head.setGravity(Gravity.CENTER_VERTICAL);add(c,head);manualLabel=txt(UiLex.s("显示器亮度"),15,INK,true);head.addView(manualLabel,new LinearLayout.LayoutParams(0,-2,1));resumeAuto=button(UiLex.s("自动"),GLASS,this::openBrightnessModeMenu);ModeMenu.styleTrigger(resumeAuto,darkTheme,INK);resumeAuto.setMaxWidth(dp(Math.max(90,Math.min(screenWidth()-outerSpace()*2,screenWidth()/2+12))));head.addView(resumeAuto,new LinearLayout.LayoutParams(-2,-2));sliderMin=lightStatus.rangeMin;sliderMax=lightStatus.rangeMax;
  LinearLayout rail=row();rail.setGravity(Gravity.CENTER_VERTICAL);add(c,rail);
  ImageView small=new ImageView(this);small.setImageDrawable(iconDrawable("light",16,INK));small.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);rail.addView(small,new LinearLayout.LayoutParams(dp(16),dp(24)));
  manualSlider=glassSlider(sliderMax-sliderMin);manualSlider.setContentDescription(UiLex.s("手动屏幕亮度 ")+sliderMin+UiLex.s("%至")+sliderMax+"%");LinearLayout.LayoutParams sw=new LinearLayout.LayoutParams(0,dp(48),1);sw.setMargins(dp(8),0,dp(8),0);rail.addView(manualSlider,sw);
  ImageView big=new ImageView(this);big.setImageDrawable(iconDrawable("light",20,INK));big.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);rail.addView(big,new LinearLayout.LayoutParams(dp(20),dp(24)));manualValue=numberMetric("—",16,MetricNumberView.PERCENT);manualValue.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);manualValue.setSingleLine(true);LinearLayout.LayoutParams mv=new LinearLayout.LayoutParams(dp(48),dp(36));mv.setMargins(dp(4),0,0,0);rail.addView(manualValue,mv);manualNotice=txt("",12,MUTED,false);manualNotice.setPadding(0,0,0,0);manualNotice.setGravity(Gravity.CENTER_VERTICAL);manualNotice.setMaxLines(2);manualNotice.setVisibility(View.INVISIBLE);manualNotice.setMinHeight(dp(8));c.addView(manualNotice,new LinearLayout.LayoutParams(-1,dp(8)));
  manualSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onStartTrackingTouch(SeekBar b){ui.removeCallbacks(commitManual);manualDebounced=false;isDragging=true;liveGestureFailed=false;manualDraft=b.getProgress()+sliderMin;brightnessGesture.start(manualDraft);dialSound.begin(manualDraft,SystemClock.elapsedRealtime());}
   public void onProgressChanged(SeekBar b,int progress,boolean user){if(!user)return;noteLampUserActivity();manualDraft=progress+sliderMin;immediateMetric(manualValue,manualDraft+"%");if(isDragging){brightnessGesture.update(manualDraft);if(dialSound.update(manualDraft,true,SystemClock.elapsedRealtime()))playDial();streamManual(manualDraft);}else{streamManual(manualDraft);}refreshLampAppearance();}
   public void onStopTrackingTouch(SeekBar b){dialSound.end();isDragging=false;manualDebounced=false;ui.removeCallbacks(commitManual);boolean canceled=b instanceof GlassSlider&&((GlassSlider)b).wasCancelled();brightnessGesture.finish(canceled);liveGestureFailed=false;if(canceled)cancelLiveBrightness();else closeLiveGesture();refreshBrightness();refreshLampAppearance();}
  });
  gap(c,LayoutPolicy.compactLight(screenHeight())?4:8);LinearLayout lockRow=row();lockRow.setGravity(Gravity.CENTER_VERTICAL);holdButton=button(UiLex.s("亮度锁定"),GLASS,this::openBrightnessHold);holdButton.setTextSize(14);holdButton.setMinHeight(dp(48));holdButton.setMinimumHeight(dp(48));lockRow.addView(holdButton,new LinearLayout.LayoutParams(0,dp(48),1));add(c,lockRow);
  holdDetail=txt("",12,MUTED,false);holdDetail.setVisibility(View.GONE);add(c,holdDetail);
 }
 boolean manualAllowed(){return online&&!brightnessMissing&&Boolean.TRUE.equals(lightStatus.manualEnabled)&&Boolean.TRUE.equals(lightStatus.manualSupported)&&lightStatus.actual!=null&&!lightStatus.calibrating&&!lightStatus.recovering;}
 String disabledReason(){
  if(!online)return UiLex.s("电脑未连接");
  if(lightStatus.calibrating)return UiLex.s("电脑正在校准");
  if(lightStatus.recovering)return UiLex.s("亮度等待恢复");
  if(brightnessMissing||lightStatus.manualEnabled==null)return UiLex.s("电脑端需更新");
  if(!Boolean.TRUE.equals(lightStatus.manualEnabled))return UiLex.s("请在电脑端启用亮度遥控");
  if(!Boolean.TRUE.equals(lightStatus.manualSupported)||lightStatus.actual==null)return UiLex.s("仅支持单台可读写背光的屏幕");
  return "";
 }
 void refreshBrightness(){
  if(holdButton!=null){BrightnessHold h=lightStatus.hold;boolean ok=manualAllowed()&&h.supported&&!brightnessBusy&&!isDragging;holdButton.setEnabled(ok);holdButton.setAlpha(ok?1f:.5f);holdButton.setText(holdModernBusy?UiLex.s("等待电脑确认…"):!online?UiLex.s("锁定亮度"):!h.supported?UiLex.s("亮度锁定 · 电脑需更新"):h.active?h.summary():h.modern.supported?UiLex.s("锁定亮度"):h.summary());if(holdDetail!=null){String detail=h.active&&online?h.deadlineText()+("forever".equals(h.until)?"":h.returnAuto?UiLex.s(" · 到期恢复自动"):UiLex.s(" · 到期保持手动"))+(h.awaitingAuto?UiLex.s(" · 等待有效光照或电脑权限"):""):"";holdDetail.setText(detail);holdDetail.setVisibility(detail.isEmpty()?View.GONE:View.VISIBLE);}}
  refreshNightly();
  if(manualSlider!=null){boolean available=manualAllowed()&&(!brightnessBusy||liveActive);manualSlider.setEnabled(available);manualSlider.setAlpha(available?1f:.48f);
   if(!isDragging&&!manualDebounced&&!brightnessBusy){
    int lo=lightStatus.rangeMin,hi=lightStatus.rangeMax;if(lo!=sliderMin||hi!=sliderMax){sliderMin=lo;sliderMax=hi;manualSlider.setMax(hi-lo);manualSlider.setContentDescription(UiLex.s("手动屏幕亮度 ")+lo+UiLex.s("%至")+hi+"%");}
    if(lightStatus.actual!=null)manualSlider.setProgress(Math.max(0,Math.min(sliderMax-sliderMin,(int)Math.round(lightStatus.actual)-sliderMin)));
   }
   if(!isDragging&&!manualDebounced){String msg=!manualAllowed()?disabledReason():brightnessBusy?UiLex.s("正在应用目标亮度…"):lightStatus.mode()+(!localLightMessage.isEmpty()?" · "+localLightMessage:"");if(manualValue!=null)animateMetric(manualValue,brightnessBusy&&manualPreviewBusy?manualDraft+"%":online?percent(lightStatus.actual):"—");if(manualNotice!=null){String notice=!localLightMessage.isEmpty()?localLightMessage:online&&(!manualAllowed()||brightnessBusy)?msg:"";manualNotice.setText(notice);manualNotice.setVisibility(notice.isEmpty()?View.INVISIBLE:View.VISIBLE);ViewGroup.LayoutParams noticeParams=manualNotice.getLayoutParams();int noticeHeight=notice.isEmpty()?dp(8):ViewGroup.LayoutParams.WRAP_CONTENT;if(noticeParams.height!=noticeHeight){noticeParams.height=noticeHeight;manualNotice.setLayoutParams(noticeParams);}}}
   boolean canChoose=available&&!brightnessBusy&&!isDragging;String mode=brightnessModeLabel();resumeAuto.setText(mode);resumeAuto.setEnabled(canChoose);resumeAuto.setAlpha(canChoose?1f:.58f);resumeAuto.setContentDescription(BackgroundSupport.tr("亮度模式：","Brightness mode: ")+mode);if(!canChoose&&modeAnchor==resumeAuto)dismissModeMenu();
  }
  LightProtocol.Profile p=lightStatus.profile;
  if(profileRange!=null){
   if(!profileDirty&&p!=null){profileDraft[0]=p.trim;profileDraft[1]=p.minOffset;profileDraft[2]=p.maxOffset;}
   boolean ok=manualAllowed()&&p!=null&&!brightnessBusy;
   for(int i=0;i<3;i++)if(offsets[i]!=null){offsets[i].setEnabled(ok);offsets[i].setAlpha(ok?1f:.5f);offsets[i].setProgress(profileDraft[i]+30);offsetValues[i].setText(String.format(Locale.US,"%+d pp",profileDraft[i]));}
   boolean valid=p!=null&&LightProtocol.Profile.valid(profileDraft[0],profileDraft[1],profileDraft[2],p.baseMin,p.baseMax);
   if(p==null)profileRange.setText(UiLex.s("电脑端未提供亮度区间"));
   else {int low=LightProtocol.Profile.clamp(p.baseMin+profileDraft[1]+profileDraft[0]),high=LightProtocol.Profile.clamp(p.baseMax+profileDraft[2]+profileDraft[0]);profileRange.setText(UiLex.s("基础 ")+p.baseMin+"–"+p.baseMax+UiLex.s("%  ·  生效 ")+low+"–"+high+"%"+(!valid?UiLex.s(" · 最低必须低于最高"):!ok?" · "+disabledReason():!localLightMessage.isEmpty()?" · "+localLightMessage:""));}
   profileSave.setEnabled(ok&&profileDirty&&valid);profileSave.setAlpha(profileSave.isEnabled()?1f:.48f);profileReset.setEnabled(ok);profileReset.setAlpha(ok?1f:.48f);
  }
 }
 void openBrightnessHold(){
  if(!manualAllowed()||!lightStatus.hold.supported||brightnessBusy||isDragging){say(!lightStatus.hold.supported?UiLex.s("请将电脑更新到V35"):disabledReason());return;}
  BrightnessHold h=lightStatus.hold;
  if(h.modern.supported){if(!h.active){try{runV45Hold(h.modern.withRevision(BrightnessHold.request("start","current","forever",0,true)));}catch(Exception e){say(Pair.hint(e));}return;}
    GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("已锁定 ")+(h.target==null?"—":Math.round(h.target)+"%")).setItems(new String[]{UiLex.s("结束时间 · ")+h.deadlineText(),UiLex.s("解除锁定 · 恢复自动"),UiLex.s("解除锁定 · 保持手动")},(d,which)->{if(which==0)chooseV45Deadline();else try{runV45Hold(h.modern.withRevision(BrightnessHold.request("cancel","","",0,which==1)));}catch(Exception e){say(Pair.hint(e));}}).setNegativeButton(UiLex.s("关闭"),null).show();return;}
  if(!h.active){chooseHold();return;}
  GlassPopup.builder(this,darkTheme).setTitle(h.summary()).setMessage(h.deadlineText()+("forever".equals(h.until)?"":h.returnAuto?UiLex.s("；到期恢复自动亮度"):UiLex.s("；到期保持手动"))+UiLex.s("。手动调节解除锁定。"))
   .setItems(new String[]{UiLex.s("修改锁定设置"),UiLex.s("结束锁定并恢复自动"),UiLex.s("结束锁定并保持手动")},(d,which)->{if(which==0)chooseHold();else try{runHold(BrightnessHold.request("cancel","","",0,which==1),false,++holdGeneration);}catch(Exception e){say(Pair.hint(e));}}).setNegativeButton(UiLex.s("关闭"),null).show();
 }
 void chooseV45Deadline(){BrightnessHold h=lightStatus.hold;if(!h.active||!h.modern.supported||brightnessBusy)return;
  String[] labels={UiLex.s("30 分钟"),UiLex.s("1 小时"),UiLex.s("2 小时"),UiLex.s("自定义结束时间"),UiLex.s("锁定至日出"),UiLex.s("锁定至日落"),UiLex.s("不限时")};
  GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("结束时间")).setItems(labels,(d,n)->{if(n==3){java.time.LocalDateTime now=java.time.LocalDateTime.now();new GlassPopup.Time(this,darkTheme,(v,hh,mm)->sendV45Deadline("duration",HoldV45.customMinutes(hh,mm,java.time.LocalDateTime.now())),now.plusHours(1).getHour(),now.getMinute(),true).show();return;}sendV45Deadline(n<=2?"duration":n==4?"sunrise":n==5?"sunset":"forever",n==0?30:n==1?60:n==2?120:0);}).setNegativeButton(UiLex.s("取消"),null).show();
 }
 void sendV45Deadline(String until,int minutes){BrightnessHold h=lightStatus.hold;if(!h.active)return;try{runV45Hold(h.modern.update(until,minutes));}catch(Exception e){say(Pair.hint(e));}}
 void addNightlySettings(LinearLayout c){gap(c,20);add(c,txt(UiLex.s("亮度锁定"),17,INK,true));nightlyToggle=new GlassToggle(this,darkTheme);nightlyToggle.setText(UiLex.s("每晚锁定"));nightlyToggle.setTextColor(INK);add(c,nightlyToggle);nightlyDetail=txt("",13,MUTED,false);add(c,nightlyDetail);
  nightlySettings=button(UiLex.s("开始与结束时间"),GLASS,this::chooseNightly);add(c,nightlySettings);nightlyCapture=button(UiLex.s("更新为当前亮度"),GLASS,()->{HoldV45 h=lightStatus.hold.modern;try{runV45Hold(h.nightly("nightlyCapture",h.mode,h.start,h.end));}catch(Exception e){say(Pair.hint(e));}});add(c,nightlyCapture);
  nightlyToggle.setOnCheckedChangeListener((v,on)->{if(updatingNightly)return;HoldV45 h=lightStatus.hold.modern;refreshNightly();if(!h.supported||on==h.enabled)return;try{runV45Hold(h.nightly(on?"nightlyEnable":"nightlyDisable",h.mode,h.start,h.end));}catch(Exception e){say(Pair.hint(e));}});
  refreshNightly();
 }
 boolean modernHoldAccessible(){return online&&!brightnessMissing&&Boolean.TRUE.equals(lightStatus.manualEnabled)&&lightStatus.hold.modern.supported&&!lightStatus.calibrating&&!lightStatus.recovering;}
 void refreshNightly(){if(nightlyToggle==null)return;HoldV45 h=lightStatus.hold.modern;updatingNightly=true;nightlyToggle.setChecked(online&&h.enabled);updatingNightly=false;boolean accessible=modernHoldAccessible()&&!brightnessBusy&&!isDragging;nightlyToggle.setEnabled(accessible&&(h.enabled||manualAllowed()));nightlyDetail.setText(!online?UiLex.s("电脑未连接"):!h.supported?UiLex.s("电脑端需要更新"):holdModernBusy?UiLex.s("等待电脑确认…"):h.label());nightlySettings.setEnabled(accessible&&h.enabled&&manualAllowed());nightlyCapture.setEnabled(accessible&&h.enabled&&manualAllowed());nightlySettings.setVisibility(h.enabled?View.VISIBLE:View.GONE);nightlyCapture.setVisibility(h.enabled?View.VISIBLE:View.GONE);}
 void chooseNightly(){HoldV45 h=lightStatus.hold.modern;if(!h.enabled||!modernHoldAccessible()||brightnessBusy)return;
  GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("每晚锁定时间")).setSingleChoiceItems(new String[]{UiLex.s("日落至日出"),UiLex.s("自定义时间")},h.mode.equals("solar")?0:1,(d,i)->{d.dismiss();if(i==0){sendNightlyTimes("solar",h.start,h.end);return;}String[] times={h.start,h.end};LinearLayout panel=new LinearLayout(this);panel.setOrientation(1);panel.setPadding(dp(20),dp(8),dp(20),dp(8));Button start=button(UiLex.s("开始 ")+times[0],GLASS,()->{}),end=button(UiLex.s("结束 ")+times[1],GLASS,()->{});start.setOnClickListener(v->pickNightTime(times,0,start));end.setOnClickListener(v->pickNightTime(times,1,end));add(panel,start);add(panel,end);AlertDialog dialog=GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("自定义每晚时间")).setView(panel).setMessage(UiLex.s("起止时间需跨越午夜。")).setNegativeButton(UiLex.s("取消"),null).setPositiveButton(UiLex.s("保存"),null).create();dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(x->{if(!HoldV45.fixedValid(times[0],times[1])){say(UiLex.s("结束时间必须早于开始时间"));return;}dialog.dismiss();sendNightlyTimes("fixed",times[0],times[1]);}));dialog.show();}).setNegativeButton(UiLex.s("取消"),null).show();
 }
 void pickNightTime(String[] times,int i,Button b){String[] parts=times[i].split(":");new GlassPopup.Time(this,darkTheme,(v,hh,mm)->{times[i]=String.format(Locale.US,"%02d:%02d",hh,mm);b.setText((i==0?UiLex.s("开始 "):UiLex.s("结束 "))+times[i]);},Integer.parseInt(parts[0]),Integer.parseInt(parts[1]),true).show();}
 void sendNightlyTimes(String mode,String start,String end){try{runV45Hold(lightStatus.hold.modern.nightly("nightlyUpdate",mode,start,end));}catch(Exception e){say(Pair.hint(e));}}
 void runV45Hold(JSONObject req){String action=req.optString("action");boolean disable="nightlyDisable".equals(action)||"cancel".equals(action);
  if(!modernHoldAccessible()||!disable&&!manualAllowed()||brightnessBusy||isDragging||!alive||!visible||idle||(page!=0&&page!=1)||!Objects.equals(lightStatus.hold.modern.revision,req.optLong("revision",-1))){say(UiLex.s("亮度状态已改变，请刷新后重试"));return;}
  final LanApi.Config cfg;try{cfg=readBrightnessConfig();}catch(Exception e){say(Pair.hint(e));return;}
  final int device=epoch,generation=++holdGeneration;final long gate=commandGeneration;brightnessBusy=holdModernBusy=true;brightnessRevision++;localLightMessage=UiLex.s("正在确认亮度锁定…");refreshBrightness();
  brightnessNet.execute(()->{JSONObject statusResult=null,ack=null;String failure="";try{if(!commandCurrent(device,gate)||generation!=holdGeneration||!modernHoldAccessible()||!disable&&!manualAllowed())throw new LanApi.Cancelled();LanApi api=brightnessApi(cfg).guarded(()->commandCurrent(device,gate)&&generation==holdGeneration&&modernHoldAccessible()&&(disable||manualAllowed()));ack=api.brightnessHold(req);if(!new BrightnessHold(ack.optJSONObject("hold")).modern.supported)throw new java.io.IOException(UiLex.s("电脑状态未确认"));try{statusResult=api.status();}catch(Exception ignored){}}catch(Exception e){failure=Pair.hint(e);}
   final JSONObject server=statusResult,response=ack;final String err=failure;
   ui.post(()->{brightnessBusy=holdModernBusy=false;if(!alive||device!=epoch)return;if(server!=null)update(server);else if(err.isEmpty()&&response!=null){try{JSONObject h=response.getJSONObject("hold");JSONObject partial=new JSONObject().put("hold",h);if(h.optBoolean("active"))partial.put("manualOverride",true);lightStatus=lightStatus.acknowledge(partial);}catch(Exception ignored){}}
    lastPoll=0;localLightMessage=err.isEmpty()?(server==null?UiLex.s("已提交 · 等待电脑状态确认"):""):UiLex.s("锁定未确认 · ")+err;refreshBrightness();refreshLampAppearance();if(!err.isEmpty()&&visible&&generation==holdGeneration)say(localLightMessage);if(visible)poll();});});
 }
 void chooseHold(){
  final int generation=++holdGeneration;
  LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(22),dp(4),dp(22),0);
  TextView intro=txt(UiLex.s("测光锁定使用当前主传感器与电脑校准曲线；当前亮度锁定使用显示器读回值。"),14,MUTED,false);add(content,intro);gap(content,8);
  Spinner source=GlassPopup.spinner(this,darkTheme);ArrayAdapter<String> sa=GlassPopup.adapter(this,darkTheme,new String[]{UiLex.s("测光锁定"),UiLex.s("当前亮度锁定")});sa.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);source.setAdapter(sa);source.setMinimumHeight(dp(48));add(content,source);
  if(LightSensors.list(this).isEmpty())source.setSelection(1);
  gap(content,8);add(content,txt(UiLex.s("锁定期限"),15,INK,true));Spinner deadline=GlassPopup.spinner(this,darkTheme);String[] labels={UiLex.s("定时锁定"),UiLex.s("锁定至日出"),UiLex.s("锁定至日落"),UiLex.s("持续锁定")};ArrayAdapter<String> da=GlassPopup.adapter(this,darkTheme,labels);da.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);deadline.setAdapter(da);deadline.setMinimumHeight(dp(48));add(content,deadline);
  LinearLayout duration=row();duration.setGravity(Gravity.CENTER_VERTICAL);EditText minutes=new EditText(this);minutes.setSingleLine(true);minutes.setInputType(InputType.TYPE_CLASS_NUMBER);minutes.setText("60");minutes.setContentDescription(UiLex.s("锁定时长，分钟"));minutes.setTextColor(INK);duration.addView(minutes,new LinearLayout.LayoutParams(0,dp(48),1));duration.addView(txt(UiLex.s("分钟（1–1440）"),14,MUTED,false));add(content,duration);
  LinearLayout shortcuts=row();for(int m:new int[]{30,60,120,480}){Button b=button(m>=60?(m/60)+"h":m+"m",GLASS,()->minutes.setText(Integer.toString(m)));shortcuts.addView(b,new LinearLayout.LayoutParams(0,dp(48),1));}add(content,shortcuts);
  Switch auto=new GlassToggle(this,darkTheme);auto.setText(UiLex.s("到期恢复自动亮度"));auto.setChecked(true);add(content,auto);
  deadline.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> a){}public void onItemSelected(android.widget.AdapterView<?> a,View v,int i,long id){duration.setVisibility(i==0?View.VISIBLE:View.GONE);shortcuts.setVisibility(i==0?View.VISIBLE:View.GONE);auto.setEnabled(i!=3);auto.setAlpha(i==3?.45f:1f);}});
  ScrollView scroll=new ScrollView(this);scroll.addView(content);
  AlertDialog dialog=GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("亮度锁定")).setView(scroll).setNegativeButton(UiLex.s("取消"),null).setPositiveButton(UiLex.s("预览"),null).create();dialog.setOnShowListener(x->{dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{int selection=deadline.getSelectedItemPosition(),m=selection==0?Integer.parseInt(minutes.getText().toString().trim()):0;String method=BrightnessHold.SOURCES[source.getSelectedItemPosition()];JSONObject req=BrightnessHold.request("preview",method,BrightnessHold.UNTIL[selection],m,selection!=3&&auto.isChecked());if(!manualAllowed()||brightnessBusy||isDragging||generation!=holdGeneration){say(UiLex.s("请检查电脑连接或亮度状态"));return;}dialog.dismiss();runHold(req,true,generation);}catch(Exception e){minutes.setError(UiLex.s("请输入1–1440分钟"));}});});dialog.show();
 }
 void runHold(JSONObject request,boolean preview,int generation){
  if(!manualAllowed()||!lightStatus.hold.supported||brightnessBusy||!visible||!alive||page!=0||generation!=holdGeneration){say(UiLex.s("亮度锁定暂不可用，请检查电脑连接"));return;}
  final LanApi.Config cfg;try{cfg=readBrightnessConfig();}catch(Exception e){say(Pair.hint(e));return;}
  final int deviceEpoch=epoch;final long gate=commandGeneration;brightnessBusy=true;localLightMessage=preview?UiLex.s("正在获取锁定预览…"):UiLex.s("正在确认亮度锁定…");brightnessRevision++;refreshBrightness();
  final boolean measure="measure".equals(request.optString("source"));final boolean cancel="cancel".equals(request.optString("action"));
  brightnessNet.execute(()->{JSONObject statusResult=null;BrightnessHold result=null;String error="";boolean submitted=false;
   java.util.function.BooleanSupplier cancelled=()->!commandCurrent(deviceEpoch,gate)||generation!=holdGeneration||!manualAllowed();
   try{if(cancelled.getAsBoolean())throw new java.io.IOException(UiLex.s("锁定操作已取消"));LanApi api=brightnessApi(cfg).guarded(()->!cancelled.getAsBoolean());if(measure){if(!lightStatus.supportsFusion()&&"max".equals(LightSensors.fusionMode(this))&&LightSensors.rearEnabled(this))throw new java.io.IOException(UiLex.s("电脑端需更新以支持双路取高测光锁定"));OneShotLight.submit(this,api,cancelled);}if(cancelled.getAsBoolean())throw new java.io.IOException(UiLex.s("锁定操作已取消"));JSONObject ack=api.brightnessHold(request);submitted=true;result=new BrightnessHold(ack.optJSONObject("hold"));if(!preview)try{statusResult=api.status();}catch(Exception ignored){}}
   catch(Exception e){error=Pair.hint(e);}final JSONObject st=statusResult;final BrightnessHold h=result;final String failure=error;final boolean sent=submitted;
   ui.post(()->{brightnessBusy=false;if(!alive||deviceEpoch!=epoch)return;boolean current=generation==holdGeneration&&visible&&page==0;if(st!=null)update(st);lastPoll=0;
    if(!failure.isEmpty()){localLightMessage=failure;lastPoll=0;refreshBrightness();if(current)say(failure);return;}
    if(preview){localLightMessage="";refreshBrightness();if(!current)return;if(h==null||!h.previewValid()){say(UiLex.s("电脑未提供有效锁定预览"));return;}String msg=UiLex.s("预览亮度 ")+Math.round(h.target)+"%  ·  "+h.deadlineText()+("forever".equals(h.until)?"":h.returnAuto?UiLex.s("；到期恢复自动"):UiLex.s("；到期保持手动"))+UiLex.s("。应用时重新验证照度及显示器状态。");
     GlassPopup.builder(MainActivity.this,darkTheme).setTitle(UiLex.s("确认亮度锁定")).setMessage(msg).setNegativeButton(UiLex.s("取消"),null).setPositiveButton(UiLex.s("应用锁定"),(d,w)->{try{JSONObject start=new JSONObject(request.toString()).put("action","start");runHold(start,false,generation);}catch(Exception e){say(Pair.hint(e));}}).show();return;}
    localLightMessage=st==null&&sent?UiLex.s("已提交 · 等待电脑状态确认"):cancel?UiLex.s("已结束锁定"):UiLex.s("电脑已确认锁定");refreshBrightness();refreshLampAppearance();if(visible)poll();
   });
  });
 }
 interface BrightnessOperation{void run(LanApi api)throws Exception;}
 void runBrightness(BrightnessOperation op,String success,boolean config){runBrightness(op,success,config,false);}
 void runBrightness(BrightnessOperation op,String success,boolean config,boolean react){
  if(!lampForeground||!manualAllowed()||brightnessBusy){localLightMessage=disabledReason();refreshBrightness();return;}
  final LanApi.Config cfg;try{cfg=readBrightnessConfig();}catch(Exception e){say(Pair.hint(e));return;}brightnessBusy=true;manualPreviewBusy=react;localLightMessage="";refreshBrightness();refreshLampAppearance();int gen=epoch;long gate=commandGeneration;
  net.execute(()->{String msg=success;boolean ok=false,missing=false;JSONObject result=null;
   try{if(!commandCurrent(gen,gate)||!manualAllowed())throw new LanApi.Cancelled();LanApi api=brightnessApi(cfg).guarded(()->commandCurrent(gen,gate)&&manualAllowed());op.run(api);ok=true;try{result=api.status();}catch(Exception e){msg=UiLex.s("已提交 · 等待电脑状态");}}
   catch(Exception e){missing=e instanceof LanApi.Fault&&((LanApi.Fault)e).code==404;msg=missing?UiLex.s("电脑端需更新"):Pair.hint(e);}
   final String text=msg;final boolean saved=ok,old=missing;final JSONObject j=result;
   ui.post(()->{brightnessBusy=false;manualPreviewBusy=false;if(!alive||gen!=epoch)return;if(old)brightnessMissing=true;if(saved&&config&&j!=null)profileDirty=false;if(j!=null)update(j);localLightMessage=text;refreshBrightness();refreshLampAppearance();if(saved&&react&&lamp!=null&&page==0&&!idle)lamp.reactBrightness();lastPoll=0;});
  });
 }
 // Separate queue: no sensor, key, workbench or voice request is forced behind slow display writes.
 final LiveBrightness liveBrightness=new LiveBrightness();boolean liveActive=false,liveReleased=false,liveSucceeded=false,liveGestureFailed=false;volatile long brightnessRevision=0;volatile long liveRevision=0;LanApi.Config liveCfg;int liveEpoch;
 final Runnable pumpLive=()->pumpLiveBrightness();
 LanApi.Config readBrightnessConfig()throws Exception{return Pair.read(this);}
 LanApi brightnessApi(LanApi.Config c){return Pair.api(this,c);}
 void streamManual(int value){
  if(isDragging&&liveGestureFailed)return;
  if(value<lightStatus.rangeMin||value>lightStatus.rangeMax||!manualAllowed()||!visible||!alive||brightnessBusy&&!liveActive){localLightMessage=disabledReason();return;}
  if(!liveActive){try{liveCfg=readBrightnessConfig();}catch(Exception e){say(Pair.hint(e));return;}liveEpoch=epoch;liveRevision++;liveBrightness.start();liveActive=true;liveReleased=false;liveSucceeded=false;brightnessBusy=true;manualPreviewBusy=true;localLightMessage="";brightnessRevision++;}
  if(liveBrightness.blocked())return;manualDraft=value;liveReleased=!isDragging;liveBrightness.offer(value);pumpLiveBrightness();
 }
 void closeLiveGesture(){if(!liveActive)return;liveReleased=true;pumpLiveBrightness();}
 void cancelLiveBrightness(){ui.removeCallbacks(pumpLive);if(!liveActive)return;liveRevision++;liveBrightness.cancel();liveReleased=true;if(!liveBrightness.inFlight())finishLiveBrightness();}
 void pumpLiveBrightness(){
  ui.removeCallbacks(pumpLive);if(!liveActive)return;
  if(!visible||!alive||liveEpoch!=epoch||!manualAllowed()){liveBrightness.cancel();liveReleased=true;if(!liveBrightness.inFlight())finishLiveBrightness();return;}
  long now=SystemClock.elapsedRealtime();Integer next=liveBrightness.take(now);if(next==null){long wait=liveBrightness.waitMs(now);if(wait>=0)ui.postDelayed(pumpLive,Math.max(1,wait));else if(!liveBrightness.busy()&&(liveReleased||liveBrightness.blocked()))finishLiveBrightness();return;}
  final int value=next,deviceEpoch=liveEpoch;final long generation=liveBrightness.generation(),requestRevision=liveRevision,gate=commandGeneration;final LanApi.Config cfg=liveCfg;
  brightnessNet.execute(()->{JSONObject response=null;Exception failure=null;try{if(!commandCurrent(deviceEpoch,gate)||requestRevision!=liveRevision||!manualAllowed())throw new LanApi.Cancelled();response=brightnessApi(cfg).guarded(()->commandCurrent(deviceEpoch,gate)&&requestRevision==liveRevision&&manualAllowed()).brightness(value);}catch(Exception e){failure=e;}final JSONObject ack=response;final Exception fail=failure;ui.post(()->{
   if(!liveActive)return;boolean valid=alive&&visible&&deviceEpoch==epoch&&requestRevision==liveRevision;
   if(!valid){liveBrightness.cancel();liveBrightness.reject(generation,value,false,SystemClock.elapsedRealtime());finishLiveBrightness();return;}
   if(fail==null){if(!liveBrightness.ack(generation,value))return;liveSucceeded=true;lightStatus=lightStatus.acknowledge(ack);localLightMessage="";}
   else{boolean rate=fail instanceof LanApi.Fault&&((LanApi.Fault)fail).code==429;if(!liveBrightness.reject(generation,value,rate,SystemClock.elapsedRealtime()))return;localLightMessage=Pair.hint(fail);if(fail instanceof LanApi.Fault&&((LanApi.Fault)fail).code==404)brightnessMissing=true;if(!rate||liveBrightness.blocked()){liveGestureFailed=isDragging;liveReleased=true;liveBrightness.cancel();}}
   refresh();refreshBrightness();refreshLampAppearance();pumpLiveBrightness();
  });});
  refreshBrightness();refreshLampAppearance();
 }
 void finishLiveBrightness(){if(!liveActive||liveBrightness.inFlight())return;ui.removeCallbacks(pumpLive);boolean reaction=liveSucceeded&&liveReleased&&!liveBrightness.blocked();liveActive=false;liveCfg=null;brightnessBusy=false;manualPreviewBusy=false;refreshBrightness();refreshLampAppearance();if(reaction&&lamp!=null&&page==0&&!idle)lamp.reactBrightness();lastPoll=0;if(visible&&alive)poll();}
 void sendManualBrightness(int value){streamManual(value);closeLiveGesture();}
 void resumeBrightness(){if(lightStatus.canEnableAuto())runBrightness(LanApi::resumeBrightness,"",false);}
 void sendProfile(boolean reset){
  LightProtocol.Profile p=lightStatus.profile;if(p==null)return;int t=reset?0:profileDraft[0],lo=reset?0:profileDraft[1],hi=reset?0:profileDraft[2];
  if(!LightProtocol.Profile.valid(t,lo,hi,p.baseMin,p.baseMax)){localLightMessage=UiLex.s("最低亮度必须低于最高亮度");refreshBrightness();return;}
  LightProtocol.Profile edits=new LightProtocol.Profile(t,lo,hi,p.baseMin,p.baseMax);runBrightness(a->a.brightnessProfile(edits),reset?UiLex.s("已恢复默认"):UiLex.s("已保存偏移"),true);
 }
 String percent(Double v){return v==null?"—":Math.round(v)+"%";}
 boolean statusConfirming(){return !online&&!Pair.authRequired(this)&&statusHealth.confirming(SystemClock.elapsedRealtime(),lastStatusAck,LuxService.ackFor(failingStatusPeer));}
 void refresh(){refreshBackground();if(idle){refreshAmbient();return;}if(connectionGrantView!=null){String grants=checkingConnection?UiLex.s("正在读取电脑授权"):!online?UiLex.s("电脑授权待连接确认"):UiLex.s("电脑授权：调光 ")+(Boolean.TRUE.equals(lightStatus.manualEnabled)?UiLex.s("已授权"):UiLex.s("未授权"))+UiLex.s(" · 工作台 ")+(remote||catalogue.sysEnabled||catalogue.launchEnabled?UiLex.s("已授权"):UiLex.s("未授权"))+UiLex.s(" · 统计 ")+(statsCapability.remote?UiLex.s("已授权"):UiLex.s("未授权"));setIfChanged(connectionGrantView,grants);}if(statusView!=null){boolean narrow=getResources().getConfiguration().screenWidthDp<300;String state=pairBusy||checkingConnection?UiLex.s("连接中"):statusConfirming()?BackgroundSupport.tr("状态确认中","Checking status"):online?(narrow?UiLex.s("● 在线"):UiLex.s("● 已连接")):paired?UiLex.s("○ 离线"):narrow?UiLex.s("未配对"):UiLex.s("○ 未配对");if(online&&state.startsWith("●")){android.text.SpannableString label=new android.text.SpannableString(state);label.setSpan(new android.text.style.ForegroundColorSpan(darkTheme?0xff83d99e:0xff509567),0,1,0);statusView.setText(label);}else statusView.setText(state);statusView.setTextColor(online?INK:MUTED);statusView.setContentDescription(state);}
  if(status==null)status=UiLex.s("操作失败，请重试");if(target==null)target="";if(foregroundApp==null)foregroundApp="";if(voiceState==null)voiceState="";if(result==null)result="";
  if(feedbackView!=null){boolean generic=status.isEmpty()||status.equals(UiLex.s("未配对"))||status.equals(UiLex.s("正在连接"))||status.startsWith(UiLex.s("已连接"))||status.equals(UiLex.s("未连接"));String feedback=generic?"":status;feedbackView.setText(feedback);feedbackView.setVisibility(feedback.isEmpty()?View.GONE:View.VISIBLE);}
  if(foregroundView!=null){String app=followForeground?(foregroundApp.isEmpty()?UiLex.s("尚未识别"):foregroundApp):(target.isEmpty()?UiLex.s("尚未绑定"):target);foregroundView.setVisibility(online?View.VISIBLE:View.GONE);foregroundView.setText(!online?"":UiLex.s("前台 · ")+app+(!remote?UiLex.s(" · 未授权"):"")+(!ready?UiLex.s(" · 语音未就绪"):""));}refreshSettingsSummary();

  if(luxView!=null){
    float lx=LuxService.lastLux;String val=Float.isNaN(lx)?"—":String.format(Locale.US,"%.1f",lx);
    ReferenceLight reference=displayReference();
    if(comfortGauge!=null){
      luxMetric(Comfort.valid(reference.lux)?(reference.estimated?"≈":"")+String.format(Locale.US,"%.0f lx",reference.lux):"— lx");
      if(lightSourceView!=null){setIfChanged(lightSourceView,secondary91&&online?(UiLex.english?"Ambient light · secondary phone":"环境光 · 副手机"):UiLex.s("环境光"));lightSourceView.setContentDescription(reference.title()+(reference.local?UiLex.s("，手机参考照度"):UiLex.s("，电脑参考照度")));}
      displayLocalComfort=reference.local;displayComfort=reference.comfort;comfortGauge.set(displayComfort);
    }else luxView.setText(val+" lx");
    animateMetric(recommendView,online&&!reference.local?percent(lightStatus.recommended):"—");animateMetric(actualView,online?percent(lightStatus.actual):"—");
    if(lamp!=null){lamp.viewport(lampForeground&&visible&&!idle&&page==0);refreshLampAppearance();}
    if(luxState!=null){if(comfortGauge!=null)refreshQuietLightState(reference,SystemClock.elapsedRealtime());else{String note=lightStatus.calibrating?UiLex.s("校准中 · 按电脑向导固定手机"):LuxService.note;setIfChanged(luxState,note);}}
    if(luxButton!=null){if(comfortGauge!=null){luxButton.setText(LuxService.running?(online&&LuxService.note.equals(UiLex.s("电脑已接收"))?UiLex.s("同步中"):UiLex.s("同步运行中")):SyncIntent.lux(this)?UiLex.s("等待恢复"):UiLex.s("开启同步"));luxButton.setContentDescription(LuxService.running?UiLex.s("停止光照同步，当前")+LuxService.note:SyncIntent.lux(this)?UiLex.s("停止等待恢复的光照同步"):UiLex.s("开启光照同步"));}else{luxButton.setText(LuxService.running||SyncIntent.lux(this)?UiLex.s("停止同步"):UiLex.s("开启同步"));luxButton.setContentDescription(luxButton.getText()+": "+LuxService.note);}}
    if(coverButton!=null)coverButton.setText(LuxService.covering()?UiLex.s("结束遮挡测试"):UiLex.s("遮挡测试（20秒）"));
    for(Map.Entry<String,TextView> e:sensorValues.entrySet()){String id=e.getKey();boolean rear=LightSensors.rearId(id);Float cur=LuxService.readings.get(id),base=LuxService.baseline.get(id);String unit=rear?UiLex.s("（原值≈估算lx）"):" lx";String text=cur==null?"—":String.format(Locale.US,"%.1f",cur)+unit;if(LuxService.covering()&&cur!=null&&base!=null)text+=String.format(Locale.US,UiLex.s(" · 变化%+.1f"),cur-base);text+=" · "+(LuxService.running?LuxService.channelStates.getOrDefault(id,UiLex.s("等待注册")):UiLex.s("尚未启动"))+" · "+LuxService.sampleCounts.getOrDefault(id,0)+UiLex.s("次");e.getValue().setText(text);}
  }
  refreshBrightness();refreshWarmth();refreshWorkbench();refreshPresence();
  if(voiceView!=null){voiceView.setText(voiceState);voiceView.setVisibility(voiceState.isEmpty()||voiceState.equals(UiLex.s("准备就绪"))?View.GONE:View.VISIBLE);voiceView.setTextColor(capture!=null?dangerText():MUTED);resultView.setText(result);resultView.setVisibility(result.isEmpty()?View.GONE:View.VISIBLE);copyButton.setVisibility(result.isEmpty()?View.GONE:View.VISIBLE);
   long n=capture==null?0:(SystemClock.elapsedRealtime()-recStart)/1000;clockView.setText(String.format(Locale.US,"%02d:%02d",n/60,n%60));clockView.setVisibility(capture!=null?View.VISIBLE:View.GONE);

  }
 }
 boolean motionAllowed(){return android.animation.ValueAnimator.areAnimatorsEnabled();}
 boolean audioAllowed(){return effects!=null&&SoundProfile.allows(soundProfile,visible,capture!=null||voicePreparing||transcribing,effects.audible());}
 void playEffect(int type){if(type!=1&&audioAllowed())effects.key(soundProfile,soundLevel);}
 void playDial(){if(dialEnabled&&audioAllowed())effects.dial(soundLevel);if(manualSlider!=null)touchHaptic(manualSlider,HapticFeedbackConstants.CLOCK_TICK);}
 static String shapeCue(Workbench.Tile t){return t==null?"key_round":t.spanW==2?(t.spanH==2?"key_large":"key_wide"):(t.spanH==2?"key_tall":"key_square");}
 void materialFeedback(View view,String cue){if(!alive||!visible||!lampForeground||capture!=null||voicePreparing||transcribing||!UiEffects.known(cue))return;try{android.os.PowerManager pm=getSystemService(android.os.PowerManager.class);android.app.NotificationManager nm=getSystemService(android.app.NotificationManager.class);int dnd=nm==null?0:nm.getCurrentInterruptionFilter();if(pm!=null&&pm.isPowerSaveMode()||dnd!=0&&dnd!=android.app.NotificationManager.INTERRUPTION_FILTER_ALL)return;}catch(RuntimeException e){return;}if(audioAllowed())effects.foley(cue,soundProfile,soundLevel);touchHaptic(view,HapticFeedbackConstants.KEYBOARD_TAP,cue);}
 void touchHaptic(View view,int kind){touchHaptic(view,kind,"");}
 void touchHaptic(View view,int kind,String cue){
  try{
   boolean setting=android.provider.Settings.System.getInt(getContentResolver(),android.provider.Settings.System.HAPTIC_FEEDBACK_ENABLED,1)!=0;
   android.media.AudioManager audio=getSystemService(android.media.AudioManager.class);
   android.app.NotificationManager nm=getSystemService(android.app.NotificationManager.class);int filter=nm==null?android.app.NotificationManager.INTERRUPTION_FILTER_UNKNOWN:nm.getCurrentInterruptionFilter();boolean silent=(audio!=null&&audio.getRingerMode()==android.media.AudioManager.RINGER_MODE_SILENT)||filter==android.app.NotificationManager.INTERRUPTION_FILTER_NONE||filter==android.app.NotificationManager.INTERRUPTION_FILTER_ALARMS;
   if(!FeedbackLevel.haptic(hapticEnabled,hapticLevel,visible,capture!=null||voicePreparing||transcribing,setting,silent))return;
   android.os.Vibrator vib=getSystemService(android.os.Vibrator.class);
   if(vib!=null&&vib.hasVibrator()){
    int amp=vib.hasAmplitudeControl()?FeedbackLevel.amplitude(hapticLevel):android.os.VibrationEffect.DEFAULT_AMPLITUDE;
    int duration=FeedbackLevel.milliseconds(hapticLevel);if(kind==HapticFeedbackConstants.CLOCK_TICK)duration=Math.min(24,duration);int[] pulse=UiEffects.pattern(cue);android.os.VibrationEffect effect;
    if(pulse==null)effect=android.os.VibrationEffect.createOneShot(duration,amp);else{long[] t=new long[pulse.length+1];int[] amps=new int[t.length];for(int i=0;i<pulse.length;i++){t[i+1]=Math.max(3,Math.round(Math.abs(pulse[i])*duration/36f));amps[i+1]=pulse[i]<0?0:amp;}effect=android.os.VibrationEffect.createWaveform(t,amps,-1);}if(Build.VERSION.SDK_INT>=33)vib.vibrate(effect,new android.os.VibrationAttributes.Builder().setUsage(android.os.VibrationAttributes.USAGE_TOUCH).build());else vib.vibrate(effect,new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build());
   }else if(view!=null&&view.isHapticFeedbackEnabled())view.performHapticFeedback(kind);
  }catch(RuntimeException unsupported){/* A device or system preference cannot be verified; stay silent. */}
 }

 boolean protectedAod(){return modePopup!=null||dragActive||capture!=null||voicePreparing||transcribing||editing||isDragging||warmDragging||warmPending||warmBusy||manualDebounced||brightnessBusy||workbenchBusy||keyBusy||actionBusy||pairBusy||lightStatus.calibrating||getCurrentFocus() instanceof EditText||!hasWindowFocus();}
 void showAmbient(){if(!aod||!visible||protectedAod())return;ambientReturnPage=page;idle=true;page=2;ambientMotionPending=true;renderAmbient();fetchWorkbench(false);}
 void switchAmbient(int p){if(!idle||page==p||capture!=null||voicePreparing||transcribing)return;page=p;ambientMotionPending=true;renderAmbient();if(p==2)fetchWorkbench(false);}
 void renderAmbient(){if(!idle)return;if(ambientViewer!=null&&ambientViewer.getParent() instanceof ViewGroup)((ViewGroup)ambientViewer.getParent()).removeView(ambientViewer);boolean transition=ambientMotionPending;ambientMotionPending=false;cancelVisualMotion();ambientConfigWidth=getResources().getConfiguration().screenWidthDp;ambientConfigHeight=getResources().getConfiguration().screenHeightDp;blankTap.reset();aodTouching=false;ambientTiles.clear();ambientMinus=ambientPlus=ambientAuto=ambientSync=null;disposeEntrance();parkMainLamp();configureBars(true);
  ambient=new FrameLayout(this);ambient.setBackgroundColor(Color.BLACK);ambient.setContentDescription(UiLex.s("低亮常亮屏，双击空白返回"));
  ambientGroup=new LinearLayout(this);ambientGroup.setOrientation(1);ambientGroup.setGravity(Gravity.CENTER);ambientGroup.setPadding(dp(4),dp(4),dp(4),dp(4));
  int highDp=getResources().getConfiguration().screenHeightDp,headerWidth=getResources().getConfiguration().screenWidthDp;boolean compact=highDp<500||getResources().getConfiguration().fontScale>1.35f;
  // Use the existing top lamp band for all status metrics, leaving the center for controls.
  ambientMetrics=new LinearLayout(this);ambientMetrics.setOrientation(1);ambientMetrics.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);ambientMetrics.setPadding(0,0,0,0);
  ambientClock=txt("",compact?19:26,0xffdddddd,true);ambientClock.setSingleLine(true);ambientClock.setPadding(0,0,0,0);ambientClock.setGravity(Gravity.END);ambientClock.setFontFeatureSettings("tnum");add(ambientMetrics,ambientClock);
  ambientLux=txt("",compact?11:13,0xffc9c9c9,true);ambientLux.setSingleLine(true);ambientLux.setPadding(0,0,0,0);ambientLux.setGravity(Gravity.END);add(ambientMetrics,ambientLux);
  ambientPC=txt("",compact?11:13,0xffc9c9c9,true);ambientPC.setSingleLine(true);ambientPC.setPadding(0,0,0,0);ambientPC.setGravity(Gravity.END);add(ambientMetrics,ambientPC);
  ambientConnection=txt("×",20,0xffef6269,true);ambientConnection.setGravity(Gravity.CENTER);ambientConnection.setPadding(0,0,0,0);ambientConnection.setContentDescription(UiLex.s("电脑连接状态：未连接"));
  ambientRecording=txt("",14,0xffc6c6c6,true);ambientRecording.setGravity(Gravity.CENTER);ambientRecording.setVisibility(View.GONE);add(ambientGroup,ambientRecording);
  ambientMessage=txt("",13,0xffc9c9c9,true);ambientMessage.setGravity(Gravity.CENTER);ambientMessage.setMaxLines(2);ambientMessage.setEllipsize(android.text.TextUtils.TruncateAt.END);ambientMessage.setVisibility(View.GONE);add(ambientGroup,ambientMessage);
  int screen=getResources().getConfiguration().screenWidthDp,high=getResources().getConfiguration().screenHeightDp;
  int maxW=AodPolicy.boardWidth(screen),boardW=maxW-8;int cols=workbenchSize==1&&Workbench.isTemplate91(tiles)?3:AodPolicy.boardCols(maxW,workbenchSize);
  if(page==2){
   ScrollView board=new ScrollView(this);ambientBoard=board;board.setVerticalScrollBarEnabled(true);board.setFillViewport(false);board.setClipToPadding(false);board.setContentDescription(UiLex.s("全部工作台按键，上下滑动查看"));board.setFocusable(false);
   int actualCols=Math.max(2,cols),uw=AodPolicy.tileSize(boardW,actualCols,workbenchSize),uh=AodPolicy.tileHeight(workbenchSize),gap=8;int cap=workbenchSize==0?82:workbenchSize==2?140:104;
   TileBoardFrame grid=new TileBoardFrame(this,tiles,actualCols,cap,gap,uh);TileGrid positions=grid.packing;
   ScrollView.LayoutParams gridParams=new ScrollView.LayoutParams(-1,-2,Gravity.CENTER_HORIZONTAL);board.addView(grid,gridParams);
   for(int i=0;i<tiles.size();i++){Workbench.Tile tile=tiles.get(i);TileGrid.Slot place=positions.slots.get(i);Button button=ambientButton(Workbench.tileName(tile,catalogue),tileGlyph(tile),()->activate(tile));ambientTiles.put(button,tile);ambientIcon(button,Workbench.tileName(tile,catalogue),tileGlyph(tile));button.setContentDescription(Workbench.tileName(tile,catalogue)+"，"+tile.spanLabel());GradientDrawable blackTile=bg(Color.BLACK,16);blackTile.setStroke(dp(1),0xff343434);button.setBackground(blackTile);FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(dp(place.pixelsW(uw,gap)),dp(place.pixelsH(uh,gap)));lp.leftMargin=dp(place.left(uw,gap));lp.topMargin=dp(place.top(uh,gap));grid.addView(button,lp);}
   ambientGroup.addView(board,new LinearLayout.LayoutParams(-1,0,1));
  }else{ambientBoard=null;
   ScrollView controls=new ScrollView(this);controls.setFillViewport(true);controls.setVerticalScrollBarEnabled(false);LinearLayout controlsBody=new LinearLayout(this);controlsBody.setOrientation(1);controlsBody.setGravity(Gravity.CENTER);controls.addView(controlsBody,new ScrollView.LayoutParams(-1,-2));
   LinearLayout adjust=row();ambientMinus=ambientButton(UiLex.s("降低亮度5%"), "minus",()->ambientAdjust(-5));ambientPlus=ambientButton(UiLex.s("提高亮度5%"),"plus",()->ambientAdjust(5));ambientAuto=ambientButton(UiLex.s("自动亮度"),"auto",this::resumeBrightness);
   for(Button v:new Button[]{ambientMinus,ambientAuto,ambientPlus}){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(54),1);lp.setMargins(dp(4),dp(4),dp(4),dp(4));adjust.addView(v,lp);}add(controlsBody,adjust);
   ambientSync=ambientButton(UiLex.s("开启同步"),"sync",this::toggleLux);add(controlsBody,ambientSync);ambientGroup.addView(controls,new LinearLayout.LayoutParams(-1,0,1));
  }
  LinearLayout nav=row();ambientNav=nav;nav.setGravity(Gravity.CENTER);Button lightTab=ambientButton(UiLex.s("光照"),"light",()->switchAmbient(0)),workTab=ambientButton(UiLex.s("工作台"),"remote",()->switchAmbient(2));
  for(Button b:new Button[]{lightTab,workTab}){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(56),1);lp.setMargins(dp(6),dp(4),dp(6),dp(4));nav.addView(b,lp);}lightTab.setAlpha(page==0?1f:.65f);workTab.setAlpha(page==2?1f:.65f);
  FrameLayout.LayoutParams group=new FrameLayout.LayoutParams(dp(maxW),dp(AodPolicy.groupHeight(high)),Gravity.TOP|Gravity.LEFT);ambient.addView(ambientGroup,group);
  FrameLayout.LayoutParams navParams=new FrameLayout.LayoutParams(dp(AodPolicy.navWidth(screen)),dp(AodPolicy.navHeight()),Gravity.TOP|Gravity.LEFT);ambient.addView(nav,navParams);
  int topLampSize=AodPolicy.lampSize(screen,high);
  FrameLayout.LayoutParams metricsParams=new FrameLayout.LayoutParams(dp(Math.max(86,Math.min(168,screen-topLampSize-94))),dp(topLampSize),Gravity.TOP|Gravity.RIGHT);metricsParams.topMargin=dp(16);metricsParams.rightMargin=dp(topLampSize+28);ambient.addView(ambientMetrics,metricsParams);
  FrameLayout.LayoutParams connectionParams=new FrameLayout.LayoutParams(dp(34),dp(34),Gravity.TOP|Gravity.LEFT);connectionParams.leftMargin=dp(16);connectionParams.topMargin=dp(16);ambient.addView(ambientConnection,connectionParams);
  ambientLampHost=new FrameLayout(this);ambientLampHost.setClipChildren(true);ambientLampHost.setBackgroundColor(Color.BLACK);ambientLampHost.setContentDescription(UiLex.s("低亮互动三维台灯，点按回应"));
  ambientLamp=new ImageButton(this);int smallLamp=getResources().getIdentifier("lamp_tab","drawable",getPackageName());ambientLamp.setImageDrawable(smallLamp!=0?getDrawable(smallLamp):iconDrawable("light",40,0xffd8ba7c));ambientLamp.setImageTintList(null);ambientLamp.setAlpha(1f);ambientLamp.setScaleType(ImageView.ScaleType.FIT_CENTER);ambientLamp.setPadding(dp(3),dp(3),dp(3),dp(3));ambientLamp.setBackgroundColor(Color.TRANSPARENT);ambientLamp.setContentDescription(UiLex.s("低亮台灯"));ambientLamp.setSoundEffectsEnabled(false);ambientLamp.setOnTouchListener((v,e)->{blankTap.reset();return false;});ambientLamp.setOnClickListener(v->{blankTap.reset();if(ambientViewer!=null)ambientViewer.noteActivity();});
  ambientLampHost.addView(ambientLamp,new FrameLayout.LayoutParams(-1,-1));
  if(ambientViewer==null){if(parkedLamp!=null){ambientViewer=parkedLamp;parkedLamp=null;}else {ambientViewer=new LampViewer(this);attachLampUserActivity(ambientViewer);}}
  ambientViewer.setAmbient(true);ambientViewer.setAmbientTouch(()->blankTap.reset());ambientViewer.setInteraction(lampEmotion,lampIdle);ambientViewer.setAlpha(1f);ambientLampHost.addView(ambientViewer,new FrameLayout.LayoutParams(-1,-1));
  FrameLayout.LayoutParams lampParams=new FrameLayout.LayoutParams(dp(AodPolicy.lampSize(screen,high)),dp(AodPolicy.lampSize(screen,high)),Gravity.TOP|Gravity.RIGHT);lampParams.topMargin=dp(8);lampParams.rightMargin=dp(8);ambient.addView(ambientLampHost,lampParams);setContentView(ambient);
  // Only empty background can collect taps. Clickable controls consume their own gestures.
  ambient.setClickable(true);ambient.setOnTouchListener((v,e)->{switch(e.getActionMasked()){
    case MotionEvent.ACTION_DOWN:blankX=e.getX();blankY=e.getY();return true;
    case MotionEvent.ACTION_UP:if(Math.abs(e.getX()-blankX)<=dp(12)&&Math.abs(e.getY()-blankY)<=dp(12)){if(blankTap.tap(SystemClock.elapsedRealtime(),e.getX(),e.getY(),dp(48))){if(capture==null&&!voicePreparing&&!transcribing)showPanel();else say(UiLex.s("请先结束语音操作"));}}else blankTap.reset();return true;
    case MotionEvent.ACTION_CANCEL:blankTap.reset();return true;default:return true;}
  });refreshAmbient();lastShift=SystemClock.elapsedRealtime();ambient.post(()->positionAmbient(shiftStep));if(transition){animateContent(ambientGroup,false);animateContent(ambientNav,false);}watchShake();
 }
 Button ambientButton(String label,String icon,Runnable action){Button b=new Button(this);b.setAllCaps(false);b.setSoundEffectsEnabled(false);b.setText("");ambientIcon(b,label,icon);b.setTextColor(0xffb4b4b4);b.setTextSize(14);b.setMinHeight(dp(48));b.setMinWidth(0);b.setPadding(dp(3),dp(2),dp(3),dp(2));GradientDrawable shape=bg(Color.BLACK,14);shape.setStroke(dp(2),0xff474747);b.setBackground(shape);b.setStateListAnimator(null);
  b.setOnTouchListener((v,e)->{blankTap.reset();return false;});final long[] last={-10000};b.setOnClickListener(v->{blankTap.reset();long now=SystemClock.elapsedRealtime();if(b.isEnabled()&&now-last[0]>=LayoutPolicy.blackClickDelay(icon)){last[0]=now;if(!icon.equals("plus")&&!icon.equals("minus"))materialFeedback(b,shapeCue(ambientTiles.get(b)));action.run();}else if(b.isEnabled()&&(icon.equals("up")||icon.equals("down")))say(UiLex.s("按键太快，请稍后"));});return b;
 }
 void ambientIcon(Button b,String description,String icon){b.setContentDescription(description);Workbench.Tile tile=ambientTiles.get(b);int size=41;if(tile!=null){int w=AodPolicy.boardWidth(getResources().getConfiguration().screenWidthDp),cols=workbenchSize==1&&Workbench.isTemplate91(tiles)?3:Math.max(2,AodPolicy.boardCols(w,workbenchSize)),unit=AodPolicy.tileSize(w-8,cols,workbenchSize),height=AodPolicy.tileHeight(workbenchSize);size=AodPolicy.iconSize(tileIconSize(tile),tile.spanW*unit+(tile.spanW-1)*8,tile.spanH*height+(tile.spanH-1)*8);}Workbench.Action app=tile==null?null:Workbench.launch(tile,catalogue);String last=icon+":"+description+":"+size+(app!=null&&catalogue.launchEnabled&&online?app.icon:"");if(!last.equals(b.getTag())){b.setForeground(tile!=null&&app!=null?workbenchIcon(tile,size,true):iconDrawable(icon,size,0xfffafafa));b.setForegroundGravity(Gravity.CENTER);b.setTag(last);}}
 void ambientAdjust(int amount){if(!idle||!manualAllowed()||brightnessBusy||lightStatus.actual==null)return;int n=Math.max(lightStatus.rangeMin,Math.min(lightStatus.rangeMax,(int)Math.round(lightStatus.actual)+amount));if(n!=(int)Math.round(lightStatus.actual)){playDial();sendManualBrightness(n);}}
 void refreshQuietLightState(ReferenceLight reference,long now){if(lightSyncDot==null||luxState==null)return;boolean valid=Comfort.valid(reference.lux);String note=LuxService.note==null?"":LuxService.note;boolean wanted=LuxService.running||SyncIntent.lux(this);boolean waiting=lightSyncIndicator.waiting(online&&wanted&&valid&&(reference.pending||!LightRecovery.ackFresh(LuxService.lastAck,now)),now);int dot=darkTheme?0xff6b7772:0xffa8b3ae;String message="";
  if(Pair.authRequired(this)){dot=0xffb96868;message=UiLex.s("配对令牌失效，请重新配对");}
  else if(!online){dot=0xffb96868;message=valid?UiLex.s("电脑未连接 · 手机照度"):UiLex.s("电脑未连接");}
  else if(secondary91){message=UiLex.english?"PC follows the primary phone":"电脑使用主手机照度";}
  else if(lightStatus.calibrating){dot=0xffbf9459;message=UiLex.s("校准中 · 按电脑向导固定手机");}
  else if(reference.legacyMismatch){dot=0xffbf9459;message=UiLex.s("电脑端需更新 · 本地双路取高");}
  else if(lightStatus.fusionLimited&&!reference.local){dot=0xffbf9459;message=UiLex.s("检测到显示器光照反馈 · 自动调节暂停");}
  else if(!valid&&wanted){dot=0xffbf9459;message=note.isEmpty()?UiLex.s("暂时没有有效照度。"):note;}
  else if(waiting){dot=0xffbf9459;message=UiLex.s("照度尚未同步");}
  else if(reference.lowLight()&&(reference.local||lightStatus.suggestLamp(online)))message=UiLex.s("环境照度偏低 · 建议开启照明");
  if(lightSyncDot.getTag()==null||!lightSyncDot.getTag().equals(dot)){lightSyncDot.setTag(dot);lightSyncDot.setBackground(bg(dot,6));}setIfChanged(luxState,message);luxState.setTextColor(MUTED);
 }
 void animateMetric(TextView t,CharSequence s){if(t instanceof MetricNumberView){((MetricNumberView)t).submit(s,!idle&&visualMotionAllowed());return;}if(t==null||s.toString().contentEquals(t.getText()))return;t.animate().cancel();boolean animate=motionAllowed()&&lampForeground&&visible&&!idle&&!isDragging&&!warmDragging&&!voiceInProgress()&&!lightStatus.calibrating&&!s.toString().contains("—")&&!t.getText().toString().contains("—")&&t.getText().length()>0;t.setText(s);if(animate){t.setAlpha(.72f);t.animate().alpha(1f).setDuration(190).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();}else t.setAlpha(1f);}
 void setIfChanged(TextView t,String s){if(t!=null&&!s.contentEquals(t.getText()))t.setText(s);}
 void refreshAmbient(){if(!idle||ambientClock==null)return;setIfChanged(ambientClock,new SimpleDateFormat("HH:mm",Locale.getDefault()).format(new Date()));
  ReferenceLight reference=displayReference();setIfChanged(ambientLux,UiLex.s("环境光")+(reference.estimated?"≈":" ")+(Comfort.valid(reference.lux)?String.format(Locale.US,"%.0f lx",reference.lux):"—"));
  ambientLux.setContentDescription(reference.title()+(reference.local?UiLex.s("，手机参考照度"):UiLex.s("，电脑参考照度"))+" "+ambientLux.getText());setIfChanged(ambientPC,UiLex.s("亮度 ")+(online?percent(lightStatus.actual):"—"));boolean confirming=statusConfirming();setIfChanged(ambientConnection,online?"✓":confirming?"…":"×");ambientConnection.setContentDescription(online?UiLex.s("电脑连接状态：已连接"):confirming?BackgroundSupport.tr("电脑状态确认中，遥控暂停","Checking PC status; controls paused"):UiLex.s("电脑连接状态：未连接"));int connectionColor=online?0xff58c993:confirming?0xffd4a34b:0xffef6269;if(ambientConnection.getCurrentTextColor()!=connectionColor||ambientConnection.getBackground()==null){ambientConnection.setTextColor(connectionColor);GradientDrawable connectionBadge=bg(Color.BLACK,17);connectionBadge.setStroke(dp(1),connectionColor);ambientConnection.setBackground(connectionBadge);}
  if(ambientLamp!=null){ambientLamp.setAlpha(1f);if(ambientViewer!=null){PowerManager power=getSystemService(PowerManager.class);boolean motion=visible&&lampForeground&&hasWindowFocus()&&motionAllowed()&&(power==null||!power.isPowerSaveMode())&&!voiceInProgress()&&!lightStatus.calibrating;boolean ready=ambientViewer.renderReady();ambientLamp.setVisibility(ready?View.GONE:View.VISIBLE);ambientViewer.setAlpha(ready?1f:0f);ambientViewer.setAppearance(LampAppearance.ofReference(online,lightStatus,warmth,reference.lux,null,null));ambientViewer.setPaused(!motion);}}
  if(ambientRecording!=null){long sec=capture==null?0:(SystemClock.elapsedRealtime()-recStart)/1000;String rec=capture!=null?String.format(Locale.US,UiLex.s("● 录音 %02d:%02d"),sec/60,sec%60):voicePreparing?UiLex.s("确认目标…"):transcribing?UiLex.s("正在转写…"):"";if(capture!=null&&recordingTarget!=null)rec+=" · "+recordingTarget.app;setIfChanged(ambientRecording,rec);ambientRecording.setVisibility(rec.isEmpty()?View.GONE:View.VISIBLE);}
  for(Map.Entry<Button,Workbench.Tile> e:ambientTiles.entrySet()){Button b=e.getKey();Workbench.Tile tile=e.getValue();boolean allowed=tile.type.equals("voice")&&(capture!=null||online&&remote&&ready&&!voicePreparing&&!transcribing&&!otherActionBusy())||!voiceInProgress()&&(tile.type.equals("key")&&online&&remote&&!keyBusy||tile.type.equals("action")&&online&&!workbenchBusy&&tilePermitted(tile));b.setEnabled(allowed);b.setAlpha(allowed?1f:.52f);if(!tile.type.equals("voice"))ambientIcon(b,Workbench.tileName(tile,catalogue),tileGlyph(tile));if(tile.type.equals("voice"))ambientIcon(b,capture!=null?UiLex.s("停止录音"):voicePreparing?UiLex.s("确认目标"):transcribing?UiLex.s("转写中"):Workbench.tileName(tile,catalogue),capture!=null?"stop":"mic");}
  if(ambientMinus!=null){boolean manual=manualAllowed()&&!brightnessBusy;ambientMinus.setEnabled(manual&&lightStatus.actual>lightStatus.rangeMin);ambientPlus.setEnabled(manual&&lightStatus.actual<lightStatus.rangeMax);ambientAuto.setEnabled(manual&&lightStatus.canEnableAuto());ambientIcon(ambientAuto,online&&lightStatus.isAuto()?UiLex.s("自动亮度已开启"):UiLex.s("恢复自动亮度"),online&&lightStatus.isAuto()?"auto_on":"auto");for(Button b:new Button[]{ambientMinus,ambientPlus,ambientAuto})b.setAlpha(b.isEnabled()?1f:.55f);ambientIcon(ambientSync,LuxService.running?UiLex.s("停止光照同步"):UiLex.s("开启光照同步"),LuxService.running?"stop":"sync");}
  if(ambient!=null&&!aodTouching&&capture==null&&!voicePreparing&&!transcribing)ambient.post(()->positionAmbient(shiftStep));
 }
 void shift(){if(!idle||ambient==null||ambientGroup==null||aodTouching||touchHeld||dragActive||capture!=null||voicePreparing||transcribing)return;lastShift=SystemClock.elapsedRealtime();shiftStep=(shiftStep+1)%9;positionAmbient(shiftStep);}
 void positionAmbient(int step){
  if(!idle||ambient==null||ambientGroup==null||ambientNav==null||aodTouching||touchHeld||dragActive||capture!=null||voicePreparing||transcribing)return;
  if(ambient.getWidth()<=0||ambient.getHeight()<=0)return;
  if(ambientConfigWidth!=getResources().getConfiguration().screenWidthDp||ambientConfigHeight!=getResources().getConfiguration().screenHeightDp){
   int scroll=ambientBoard==null?0:ambientBoard.getScrollY();renderAmbient();if(ambientBoard!=null)ambientBoard.post(()->{if(ambientBoard!=null)ambientBoard.scrollTo(0,scroll);});return;
  }
  int l=dp(8),r=l,lampSize=AodPolicy.lampSize(getResources().getConfiguration().screenWidthDp,getResources().getConfiguration().screenHeightDp),t=dp(AodPolicy.lampTopBand(lampSize)),cutTop=0,cutRight=0,cutBottom=0,cutLeft=0;
  if(Build.VERSION.SDK_INT>=28&&ambient.getRootWindowInsets()!=null){DisplayCutout cut=ambient.getRootWindowInsets().getDisplayCutout();if(cut!=null){cutLeft=cut.getSafeInsetLeft();cutRight=cut.getSafeInsetRight();cutTop=cut.getSafeInsetTop();cutBottom=cut.getSafeInsetBottom();l+=cutLeft;r+=cutRight;t+=cutTop;}}
  int b=dp(AodPolicy.navReserve())+cutBottom;int safeH=Math.max(dp(64),ambient.getHeight()-t-b-dp(12));
  int safeW=Math.max(1,Math.min(dp(AodPolicy.boardWidth(getResources().getConfiguration().screenWidthDp)),ambient.getWidth()-l-r));if(ambientGroup.getLayoutParams().height!=safeH||ambientGroup.getLayoutParams().width!=safeW){android.view.ViewGroup.LayoutParams lp=ambientGroup.getLayoutParams();lp.height=safeH;lp.width=safeW;ambientGroup.setLayoutParams(lp);}
  int navWidth=Math.min(dp(AodPolicy.navWidth(getResources().getConfiguration().screenWidthDp)),Math.max(dp(96),ambient.getWidth()-cutLeft-cutRight-dp(32)));
  if(ambientNav.getLayoutParams().width!=navWidth){android.view.ViewGroup.LayoutParams lp=ambientNav.getLayoutParams();lp.width=navWidth;ambientNav.setLayoutParams(lp);}
  int navX=AodPolicy.location(ambient.getWidth(),navWidth,cutLeft+dp(4),cutRight+dp(4),(step+1)%3,dp(12));
  int navY=Math.max(0,ambient.getHeight()-cutBottom-dp(AodPolicy.navHeight()+AodPolicy.navBottomMargin())+dp(AodPolicy.navOffset((step/3+1)%3)));
  ambientNav.setTranslationX(navX);ambientNav.setTranslationY(navY);
  if(ambientLampHost!=null){FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)ambientLampHost.getLayoutParams();int rt=dp(16)+cutRight,tp=dp(16)+cutTop;if(p.rightMargin!=rt||p.topMargin!=tp){p.rightMargin=rt;p.topMargin=tp;ambientLampHost.setLayoutParams(p);}ambientLampHost.setTranslationX(dp(AodPolicy.lampOffset(step%3)));ambientLampHost.setTranslationY(dp(AodPolicy.lampOffset(step/3)));}
  if(ambientMetrics!=null){FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)ambientMetrics.getLayoutParams();int mr=cutRight+dp(lampSize+28),mt=cutTop+dp(16),mw=Math.max(dp(70),Math.min(dp(168),ambient.getWidth()-cutLeft-cutRight-dp(lampSize+94)));if(p.rightMargin!=mr||p.topMargin!=mt||p.width!=mw){p.rightMargin=mr;p.topMargin=mt;p.width=mw;ambientMetrics.setLayoutParams(p);}ambientMetrics.setTranslationX(dp(AodPolicy.lampOffset(step%3)));ambientMetrics.setTranslationY(dp(AodPolicy.lampOffset(step/3)));}
  if(ambientConnection!=null){FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)ambientConnection.getLayoutParams();int ml=cutLeft+dp(16),mt=cutTop+dp(16);if(p.leftMargin!=ml||p.topMargin!=mt){p.leftMargin=ml;p.topMargin=mt;ambientConnection.setLayoutParams(p);}ambientConnection.setTranslationX(dp(AodPolicy.lampOffset((step+1)%3)));ambientConnection.setTranslationY(dp(AodPolicy.lampOffset((step/3+1)%3)));}
  ambientGroup.setTranslationX(AodPolicy.location(ambient.getWidth(),safeW,l,r,step%3,dp(24)));
  ambientGroup.setTranslationY(AodPolicy.location(ambient.getHeight(),safeH,t,b,step/3,dp(24)));
 }
 long lastGenuineLampInput=-1;
 void noteLampUserActivity(){long now=SystemClock.elapsedRealtime();if(!lampActivityGate.foregroundEvent(lampForeground&&visible&&hasWindowFocus(),now,true))return;lastGenuineLampInput=now;LampViewer v=idle?ambientViewer:(lamp!=null?lamp:parkedLamp);if(v!=null)v.noteHostActivity(now);}
 void attachLampUserActivity(LampViewer viewer){if(viewer!=null)viewer.setSkin(skinId);if(viewer!=null&&lastGenuineLampInput>=0)viewer.noteHostActivity(lastGenuineLampInput);}
 @Override public boolean dispatchTouchEvent(android.view.MotionEvent e){lastTap=SystemClock.elapsedRealtime();int ta=e.getActionMasked();if(ta==MotionEvent.ACTION_DOWN||ta==MotionEvent.ACTION_UP||ta==MotionEvent.ACTION_MOVE)noteLampUserActivity();if(ta==MotionEvent.ACTION_DOWN){touchHeld=true;motionEpoch++;gestures.reset();}else if(ta==MotionEvent.ACTION_UP||ta==MotionEvent.ACTION_CANCEL)touchHeld=false;if(idle){int a=e.getActionMasked();if(a==MotionEvent.ACTION_DOWN)aodTouching=true;else if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL){aodTouching=false;lastShift=SystemClock.elapsedRealtime();}}return super.dispatchTouchEvent(e);}
 @Override public boolean dispatchKeyEvent(android.view.KeyEvent event){lastTap=SystemClock.elapsedRealtime();if(event.getAction()==KeyEvent.ACTION_DOWN)noteLampUserActivity();return super.dispatchKeyEvent(event);}
 void connectionConnected(){Toast.makeText(this,UiLex.s("已连接电脑"),Toast.LENGTH_SHORT).show();playEffect(1);if(root!=null)touchHaptic(root,HapticFeedbackConstants.KEYBOARD_TAP);}
 void prepareNfcTag(){
  if(!visible||page!=1||voiceInProgress()||otherActionBusy()){say(UiLex.s("请先完成当前操作"));return;}
  if(!getPackageManager().hasSystemFeature(PackageManager.FEATURE_NFC)){say(UiLex.s("本机没有 NFC 硬件"));return;}
  android.nfc.NfcAdapter adapter=android.nfc.NfcAdapter.getDefaultAdapter(this);
  if(adapter==null){say(UiLex.s("本机没有 NFC 硬件"));return;}
  if(!adapter.isEnabled()){GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("开启 NFC")).setMessage(UiLex.s("请在系统设置中先开启 NFC。")).setNegativeButton(UiLex.s("取消"),null).setPositiveButton(UiLex.s("前往设置"),(d,w)->{try{startActivity(new Intent(android.provider.Settings.ACTION_NFC_SETTINGS));}catch(Exception e){say(UiLex.s("请在系统设置中启用 NFC"));}}).show();return;}
  if(Build.VERSION.SDK_INT>=36){try{Object allowed=android.nfc.NfcAdapter.class.getMethod("isTagIntentAllowed").invoke(adapter);if(Boolean.FALSE.equals(allowed)){GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("允许 NFC 启动")).setMessage(UiLex.s("请在系统‘通过 NFC 启动’设置中允许 duolinks，再准备标签。")).setNegativeButton(UiLex.s("取消"),null).setPositiveButton(UiLex.s("前往设置"),(d,w)->{try{startActivity(new Intent("android.nfc.action.CHANGE_TAG_INTENT_PREFERENCE"));}catch(Exception e){say(UiLex.s("请手动开启通过 NFC 启动权限"));}}).show();return;}}catch(ReflectiveOperationException|RuntimeException ignored){}}
  GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("准备启动标签")).setMessage(UiLex.s("仅写入 duolinks 启动标记，不含配对信息或电脑指令。请使用你自己的空白、已格式化NDEF标签，避免接触银行卡或门禁卡。")).setNegativeButton(UiLex.s("取消"),null).setPositiveButton(UiLex.s("开始写入"),(d,w)->startNfcWriter(adapter)).show();
 }
 void startNfcWriter(android.nfc.NfcAdapter adapter){
  cancelNfcWrite();if(!visible||page!=1||!adapter.isEnabled())return;
  nfcWriteDialog=GlassPopup.builder(this,darkTheme).setTitle(UiLex.s("等待写入 NFC 标签")).setMessage(UiLex.s("将空白 NDEF 标签置于手机 NFC 感应区域，等待写入完成。")).setNegativeButton(UiLex.s("取消"),(d,w)->cancelNfcWrite()).create();
  nfcWriteDialog.setOnDismissListener(d->cancelNfcWrite());nfcWriteDialog.show();
  nfcWriter=new NfcLaunchTag.Writer(this,adapter,message->{cancelNfcWrite();if(alive&&visible)say(message);});
  try{nfcWriter.start();}catch(RuntimeException e){cancelNfcWrite();say(UiLex.s("无法启用 NFC 读写模式"));}
 }
 void cancelNfcWrite(){NfcLaunchTag.Writer w=nfcWriter;nfcWriter=null;if(w!=null)w.stop();AlertDialog d=nfcWriteDialog;nfcWriteDialog=null;if(d!=null&&d.isShowing()){d.setOnDismissListener(null);d.dismiss();}}
 @Override public void onConfigurationChanged(android.content.res.Configuration config){super.onConfigurationChanged(config);UiLanguage.sync(this,config);boolean languageChanged=shownEnglish!=UiLex.english;shownEnglish=UiLex.english;if(languageChanged&&!voiceInProgress()&&!dragActive){if(idle){renderAmbient();}else showPanel();return;}boolean was=systemNight;systemNight=night(config);if(was!=systemNight&&themeMode.equals("system")&&darkTheme!=resolveTheme()){themePending=true;if(applyThemeIfReady())return;}if(idle&&ambient!=null){ambient.post(()->positionAmbient(shiftStep));return;}if(!themePending&&visible&&!idle&&page!=1&&!voiceInProgress()&&!dragActive&&!isDragging&&!warmDragging&&!warmBusy&&!brightnessBusy)showPanel();}
 void say(String s){if(s==null||s.isEmpty())s=UiLex.s("操作失败，请重试");status=s;if(idle&&ambientMessage!=null){ambientMessage.setText(s);ambientMessage.setVisibility(View.VISIBLE);refreshAmbient();}else{refresh();Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}}
 void confirm(String t,String m,Runnable r){lastTap=SystemClock.elapsedRealtime();GlassPopup.builder(this,darkTheme).setTitle(t).setMessage(m).setNegativeButton(UiLex.s("取消"),null).setPositiveButton(UiLex.s("确认"),(d,w)->r.run()).show();}
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED){if(r==44){say(UiLex.s("粗略定位已授权，请选择当前地区定位"));return;}if(r==41)startLux();if(r==42)say(UiLex.s("麦克风已授权，重新启动录音"));if(r==43)setPresence(true);if(r==45)setStatsConsent(true);}else{if(r==42)DeviceCompatibility.event("MIC_PERMISSION_DENIED");else if(r==41||r==43||r==45)DeviceCompatibility.event("NOTIFICATION_BLOCKED");if(r==45)refreshStats();if(r==43){presencePendingUntil=0;PresenceLoop.note=UiLex.s("通知未授权，离席同步未开启");refresh();}say(UiLex.s("未授权，仍可使用其它功能"));}}
 android.net.ConnectivityManager wifiManager;android.net.ConnectivityManager.NetworkCallback wifiObserver;
 final Runnable wifiRecovery=()->{if(!visible||!alive||!paired||Pair.authRequired(this))return;lastPoll=0;LuxService.retryNetwork();poll();};
 void observeWifi(){if(wifiObserver!=null)return;wifiManager=getSystemService(android.net.ConnectivityManager.class);if(wifiManager==null)return;wifiObserver=new android.net.ConnectivityManager.NetworkCallback(){private void changed(){ui.removeCallbacks(wifiRecovery);ui.postDelayed(wifiRecovery,250);}@Override public void onAvailable(android.net.Network n){changed();}@Override public void onLost(android.net.Network n){PeerNetwork.linkLost(n);changed();}@Override public void onLinkPropertiesChanged(android.net.Network n,android.net.LinkProperties l){PeerNetwork.linkUpdated(n,l);changed();}};try{wifiManager.registerNetworkCallback(new android.net.NetworkRequest.Builder().addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(),wifiObserver);}catch(RuntimeException e){wifiObserver=null;}}
 void unobserveWifi(){ui.removeCallbacks(wifiRecovery);if(wifiManager!=null&&wifiObserver!=null)try{wifiManager.unregisterNetworkCallback(wifiObserver);}catch(RuntimeException ignored){}wifiObserver=null;}
 @Override protected void onStart(){super.onStart();AppVisibility.start(this);PresenceLoop.appForeground=true;observeWifi();}

 @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(!focused){motionEpoch++;gestures.reset();touchHeld=false;aodTouching=false;silkLast=0;}else scheduleSilk();if(lamp!=null)lamp.viewport(lampForeground&&visible&&page==0&&!idle);if(ambientViewer!=null){if(!focused)ambientViewer.setPaused(true);else if(idle)refreshAmbient();}}
 void awaitingCurrentPermission(){statusHealth.recovered();failingStatusPeer=null;lastStatusAck=0;commandInvalidate();checkingConnection=paired&&!Pair.authRequired(this);online=remote=ready=false;actionsEnabled=false;catalogue=new Workbench.Catalogue(null);appIconCache.clear();statsCapability=new DailyStats.Capability(null);statsDay=null;statsGeneration++;motionEpoch++;gestures.reset();installedSupported=installedEnabled=false;followForeground=false;lightStatus=new LightProtocol.Status(new JSONObject());}
 @Override protected void onResume(){super.onResume();UiLanguage.sync(this);refreshCompatibility();if(shownEnglish!=UiLex.english&&!voiceInProgress()&&!dragActive){shownEnglish=UiLex.english;if(idle)renderAmbient();else showPanel();}restoredLux=false;restoredPresence=false;restoredStats=false;boolean reverify=wasStopped||!online;if(reverify)awaitingCurrentPermission();systemNight=night(getResources().getConfiguration());if(darkTheme!=resolveTheme())themePending=true;lampForeground=true;visible=true;if(wasStopped)lastTap=SystemClock.elapsedRealtime();LuxService.resumeSensor();if(idle&&wasStopped)showPanel();else {configureBars(idle);if(lamp!=null)lamp.viewport(lampForeground&&visible&&!idle&&page==0);}wasStopped=false;mountLamp();watchShake();lastPoll=0;if(reverify){refresh();poll();}else{if(shake||page==2)fetchActions();if(page==2)fetchWorkbench(false);}ui.removeCallbacks(tick);ui.post(tick);scheduleSilk();}
 @Override protected void onPause(){dismissModeMenu();commandInvalidate();lampForeground=false;stopAodLight();applyAodWindow(originalBrightness);if(effects!=null)effects.silence();savePageState();closeInstalledApps();cancelVisualMotion();touchHeld=false;ui.removeCallbacks(silkTick);silkLast=0;cancelLiveBrightness();cancelSolarLocation();cancelNfcWrite();lampForeground=false;if(lamp!=null)lamp.viewport(false);if(ambientViewer!=null)ambientViewer.setPaused(true);motionEpoch++;gestures.reset();if(voicePreparing){voiceGeneration++;voicePreparing=false;voiceState=UiLex.s("已取消未开始的录音");}if(capture!=null)finishVoice(false);super.onPause();}
 @Override protected void onStop(){commandInvalidate();AppVisibility.stop(this);unobserveWifi();holdGeneration++;ui.removeCallbacks(silkTick);silkLast=0;cancelLiveBrightness();lampForeground=false;motionEpoch++;if(dragActive)finishTileDrag();visible=false;PresenceLoop.appForeground=false;wasStopped=true;if(voicePreparing){voiceGeneration++;voicePreparing=false;voiceState=UiLex.s("已取消未开始的录音");}ui.removeCallbacks(commitManual);ui.removeCallbacks(commitWarm);warmPending=false;warmDragging=false;manualDebounced=false;isDragging=false;brightnessGesture.cancel();disposeEntrance();watchShake();disposeMainLamp();if(capture!=null)finishVoice(false);configureBars(false);ui.removeCallbacks(tick);super.onStop();}
 @Override protected void onDestroy(){dismissModeMenu();commandInvalidate();lampForeground=false;stopAodLight();applyAodWindow(originalBrightness);AppVisibility.stop(this);unobserveWifi();statsNet.shutdownNow();closeInstalledApps();appsNet.shutdownNow();cancelVisualMotion();ui.removeCallbacks(silkTick);cancelLiveBrightness();cancelSolarLocation();cancelNfcWrite();alive=false;ui.removeCallbacks(tick);disposeEntrance();disposeMainLamp();if(capture!=null)finishVoice(false);if(effects!=null)effects.close();net.shutdownNow();statusNet.shutdownNow();brightnessNet.shutdownNow();wallpaperIo.shutdownNow();voice.shutdown();super.onDestroy();}
}
