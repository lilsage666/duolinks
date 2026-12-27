package app.lanpocket.remote;
import android.app.*;
import android.content.*;
import android.hardware.*;
import android.os.*;
import android.net.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.*;
import java.util.concurrent.*;

/** User started, visible foreground service; lux and presence can run independently. */
public class LuxService extends Service implements SensorEventListener {
 static volatile boolean running=false,calibrating=false,restoring=false;static volatile float lastLux=Float.NaN;
 static final LinkHealth lightHealth=new LinkHealth();
 static long ackFor(LanApi.Config peer){LuxService service=current;return service!=null&&running&&Pair.same(service.config,peer)?lastAck:0;}
 static volatile String note=UiLex.s("尚未启动");static volatile long lastAck=0,lastSensorEvent=0,lastWorker=0,coverUntil=0;static volatile int rearmCount=0;static volatile LuxService current;
 static final ConcurrentHashMap<String,Float> readings=new ConcurrentHashMap<>(),baseline=new ConcurrentHashMap<>();
 static volatile int activeChannels=0;
 static volatile boolean rearFallback=false,primaryEstimated=false,modernFusion=false;static volatile String localReferenceId="",localReferenceMode="max";
 static final ConcurrentHashMap<String,Integer> sampleCounts=new ConcurrentHashMap<>();
 static final ConcurrentHashMap<String,String> channelStates=new ConcurrentHashMap<>();
 private volatile boolean rearRetryPending=false;private boolean preferRearStream=false;private volatile boolean rearIsContinuous=false;
 static void selectionChanged(){LuxService x=current;if(x!=null&&running)x.forceRetry.set(true);}

 private static final java.util.concurrent.atomic.AtomicReference<Object> diagnosticOwner=new java.util.concurrent.atomic.AtomicReference<>();
 static boolean diagnosticPaused(){return diagnosticOwner.get()!=null;}
 static boolean beginDiagnostic(Object owner){return owner!=null&&!calibrating&&!covering()&&diagnosticOwner.compareAndSet(null,owner);}
 static void endDiagnostic(Object owner){if(owner!=null&&diagnosticOwner.compareAndSet(owner,null)){LuxService x=current;if(x!=null&&running)x.forceRetry.set(true);}}

 static void startCover(){baseline.clear();baseline.putAll(readings);coverUntil=SystemClock.elapsedRealtime()+20000;}
 static void stopCover(){coverUntil=0;baseline.clear();}
 static boolean covering(){return SystemClock.elapsedRealtime()<coverUntil;}
 private boolean serviceActive=false;private volatile int lightGeneration=0;private SensorManager sm;private ScheduledExecutorService worker;
 private final Object samplesLock=new Object();private final Map<String,Long> sampleTimes=new HashMap<>();private HandlerThread lightThread;private SensorEventListener lightListener;private final LightRecovery recovery=new LightRecovery();private volatile boolean rearmPending=false;
 private final AtomicBoolean forceRetry=new AtomicBoolean(false);private ConnectivityManager connectivity;private ConnectivityManager.NetworkCallback networkObserver,defaultObserver;private BroadcastReceiver screenObserver;private boolean screenWasOff=false;
 private final Handler main=new Handler(Looper.getMainLooper());
 static void resumeSensor(){LuxService x=current;if(x!=null)x.main.post(()->{if(x==current&&running)x.recoverRegistration(false,false);});}
 static void retryNetwork(){LuxService x=current;if(x!=null&&running)x.forceRetry.set(true);}
 static boolean recheckSensor(){LuxService x=current;if(x==null||!running||calibrating||covering()||diagnosticPaused()||!x.recovery.manually(SystemClock.elapsedRealtime()))return false;x.main.post(()->{if(x==current&&running)x.recoverRegistration(true,false);});return true;}
 static String diagnosis(long now){String sensor=!running?UiLex.s("未启动"):lastSensorEvent<=0?UiLex.s("等待首次真实读数"):UiLex.s("最后真实变化 ")+Math.max(0,(now-lastSensorEvent)/1000)+UiLex.s("秒前（稳定时正常）");String link=lastAck<=0?UiLex.s("尚未收到电脑确认"):UiLex.s("电脑确认 ")+Math.max(0,(now-lastAck)/1000)+UiLex.s("秒前");String worker=lastWorker<=0?UiLex.s("传输线程等待启动"):UiLex.s("传输线程 ")+Math.max(0,(now-lastWorker)/1000)+UiLex.s("秒前运行");return sensor+"；"+link+"；"+worker+UiLex.s("；重新监听 ")+rearmCount+UiLex.s("次");}
 LanApi.Config readConfiguration()throws Exception{return Pair.read(this);}
 LanApi apiFor(LanApi.Config c)throws Exception{return Pair.api(getApplicationContext(),c);}
 boolean peerStillCurrent(LanApi.Config c){return PeerNetwork.current(this,c);}
 org.json.JSONObject verifyPeerStatus(LanApi.Config c)throws Exception{return apiFor(c).status();}

 private volatile List<LightSensors.Channel> channels=Collections.emptyList();private PresenceLoop presence;private UsageStatsLoop stats;private Sensor accelerometer;private LanApi.Config config;
 private LightCadence cadence=new LightCadence();private boolean wasCovering=false;private long nextTry=0;private int failures=0;
 private static final String CH="ambient_v1";
 private ScheduledExecutorService restoreWorker;private volatile int restoreEpoch;private int restoreFailures;private boolean networkWakeQueued;private long lastNetworkWake=-1000;
 private final Runnable networkWake=()->{networkWakeQueued=false;lastNetworkWake=SystemClock.elapsedRealtime();if(running)forceRetry.set(true);if(stats!=null)stats.networkChanged();if(presence!=null)presence.networkChanged();};
 private void networkChanged(){main.post(()->{if(!serviceActive||networkWakeQueued)return;networkWakeQueued=true;main.postDelayed(networkWake,Math.max(250,1000-(SystemClock.elapsedRealtime()-lastNetworkWake)));});}
 private final Runnable permissionCheck=new Runnable(){public void run(){
  if(!serviceActive)return;if(!BackgroundSupport.notificationsAllowed(LuxService.this)||Pair.authRequired(LuxService.this)||!BackgroundSupport.desired(LuxService.this)){DeviceCompatibility.event(!BackgroundSupport.notificationsAllowed(LuxService.this)?"NOTIFICATION_BLOCKED":Pair.authRequired(LuxService.this)?"PAIR_REAUTH":"SERVICE_STOPPED");
    SyncIntent.stop(LuxService.this);cancelRestore();stopLux();stopPresence();stopStats();stopSelf();return;
  }
  main.postDelayed(this,5000);
 }};
 private ConnectivityManager.NetworkCallback networkEvents(){return new ConnectivityManager.NetworkCallback(){
   @Override public void onAvailable(Network n){networkChanged();}
   @Override public void onLost(Network n){PeerNetwork.linkLost(n);networkChanged();}
   @Override public void onLinkPropertiesChanged(Network n,LinkProperties lp){PeerNetwork.linkUpdated(n,lp);networkChanged();}
 };}
 private void activate()throws Exception{
  if(serviceActive)return;
  config=readConfiguration();
  if(Pair.authRequired(this)||!BackgroundSupport.notificationsAllowed(this))throw new SecurityException("Sync permission missing");
  NotificationManager nm=getSystemService(NotificationManager.class);
  nm.createNotificationChannel(new NotificationChannel(CH,BackgroundSupport.tr("环境光检测","Ambient light sensing"),NotificationManager.IMPORTANCE_LOW));
  startForeground(1731,notification());serviceActive=true;current=this;DeviceCompatibility.event("SERVICE_STARTED");sm=getSystemService(SensorManager.class);registerObservers();main.postDelayed(permissionCheck,5000);
 }
 private int sticky(){return serviceActive&&config!=null&&config.secure()&&!Pair.authRequired(this)&&BackgroundSupport.desired(this)&&(restoring||running||presence!=null||stats!=null)?START_STICKY:START_NOT_STICKY;}
 private void cancelRestore(){++restoreEpoch;restoring=false;if(restoreWorker!=null)restoreWorker.shutdownNow();restoreWorker=null;}
 private void failRestore(){cancelRestore();note=BackgroundSupport.tr("同步待恢复","Sync paused");stopSelf();}
 private int restoreAfterSystemRestart(){
  if(serviceActive&&(restoring||running||presence!=null||stats!=null))return sticky();
  if(!BackgroundSupport.desired(this)||Pair.authRequired(this)||!BackgroundSupport.notificationsAllowed(this)){stopSelf();return START_NOT_STICKY;}
  try{LanApi.Config previous=readConfiguration();if(!previous.secure()){stopSelf();return START_NOT_STICKY;}
   activate();if(!Pair.same(previous,config))throw new SecurityException("Pairing changed");
   restoring=true;restoreFailures=0;note=BackgroundSupport.tr("等待验证电脑","Verifying PC");final int epoch=++restoreEpoch;
   restoreWorker=Executors.newSingleThreadScheduledExecutor();queueRestore(epoch,0);return START_STICKY;
  }catch(Exception rejected){failRestore();return START_NOT_STICKY;}
 }
 private void queueRestore(int epoch,long delay){
  ScheduledExecutorService exec=restoreWorker;if(exec==null||epoch!=restoreEpoch)return;
  try{exec.schedule(()->verifyRestore(epoch),delay,TimeUnit.MILLISECONDS);}catch(java.util.concurrent.RejectedExecutionException ignored){}
 }
 private void verifyRestore(int epoch){
  if(epoch!=restoreEpoch)return;
  final LanApi.Config peer=config;
  try{if(!peerStillCurrent(peer)||!BackgroundSupport.desired(this)||!BackgroundSupport.notificationsAllowed(this))throw new SecurityException("Pairing or consent changed");
   org.json.JSONObject result=verifyPeerStatus(peer);
   if(!BackgroundSupport.verified(peer,result))throw new SecurityException("Unverified PC identity");
   main.post(()->applyRestore(epoch,peer,result));
  }catch(LanApi.Fault denied){main.post(()->{if(epoch!=restoreEpoch)return;if(denied.code==401){invalidAuth();return;}retryRestore(epoch);});}
  catch(SecurityException denied){main.post(()->{if(epoch==restoreEpoch)failRestore();});}
  catch(Exception offline){main.post(()->retryRestore(epoch));}
 }
 private void retryRestore(int epoch){
  if(epoch!=restoreEpoch)return;
  if(!BackgroundSupport.desired(this)||!peerStillCurrent(config)||!BackgroundSupport.notificationsAllowed(this)){failRestore();return;}
  queueRestore(epoch,BackgroundSupport.retryMillis(restoreFailures=Math.min(5,restoreFailures+1)));
 }
 private void applyRestore(int epoch,LanApi.Config peer,org.json.JSONObject result){
  if(epoch!=restoreEpoch)return;
  if(!peerStillCurrent(peer)||!BackgroundSupport.notificationsAllowed(this)||!BackgroundSupport.desired(this)||!BackgroundSupport.verified(peer,result)){failRestore();return;}
  cancelRestore();LightProtocol.Status light=new LightProtocol.Status(result);modernFusion=light.supportsFusion();calibrating=light.calibrating;
  // A paired identity authorizes sensor/presence streams; manual brightness rights and stats-view rights are distinct.
  if(SyncIntent.lux(this))try{startLux();}catch(Exception unavailable){stopLux();note=Pair.hint(unavailable);}
  if(SyncIntent.presence(this))try{startPresence();}catch(Exception unavailable){stopPresence();PresenceLoop.note=Pair.hint(unavailable);}
  if(SyncIntent.stats(this)&&new DailyStats.Capability(result).enabled)try{startStats();}catch(Exception unavailable){stopStats();UsageStatsLoop.note=Pair.hint(unavailable);}
  finishIfIdle();
 }

 @Override public IBinder onBind(Intent i){return null;}
 @Override public int onStartCommand(Intent i,int flags,int id){
  if(i==null)return restoreAfterSystemRestart();String action=i.getAction();if(action==null)return sticky();
  if(action.equals("stop")){SyncIntent.stop(this);cancelRestore();note=UiLex.s("已停止");stopLux();stopPresence();stopStats();stopSelf();return START_NOT_STICKY;}
  if(action.equals("stop_lux")){SyncIntent.lux(this,false);note=UiLex.s("已停止");stopLux();finishIfIdle();return sticky();}
  if(action.equals("stop_presence")){SyncIntent.presence(this,false);stopPresence();finishIfIdle();return sticky();}
  if(action.equals("pause_auth")){SyncIntent.stop(this);cancelRestore();stopLux();stopPresence();stopStats();finishIfIdle();return START_NOT_STICKY;}
  if(action.equals("pause_stats")){stopStats();finishIfIdle();return sticky();}
  if(action.equals("stop_stats")){SyncIntent.stats(this,false);stopStats();finishIfIdle();return sticky();}
  if(!action.equals("start_lux")&&!action.equals("start_presence")&&!action.equals("start_stats"))return sticky();
  if(action.equals("start_lux")&&!SyncIntent.lux(this)||action.equals("start_presence")&&!SyncIntent.presence(this)||action.equals("start_stats")&&!SyncIntent.stats(this)){finishIfIdle();return sticky();}
  if(restoring)return sticky();
  try{activate();
   if(action.equals("start_lux")){startLux();SyncIntent.lux(this,true);}else if(action.equals("start_presence")){startPresence();SyncIntent.presence(this,true);}else startStats();
  }catch(Exception e){if(action.equals("start_lux")){note=Pair.hint(e);stopLux();}else if(action.equals("start_presence")){stopPresence();PresenceLoop.note=Pair.hint(e);}else{stopStats();UsageStatsLoop.note=Pair.hint(e);}}
  finishIfIdle();return sticky();
 }
 private Notification notification(){
  PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,LuxService.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  return new Notification.Builder(this,CH).setSmallIcon(android.R.drawable.ic_menu_compass).setContentTitle(UiLex.english?"Ambient light sensing":"环境光检测").setContentIntent(open).setOngoing(true).addAction(new Notification.Action.Builder(null,UiLex.s("停止全部同步"),stop).build()).build();
 }
 private void finishIfIdle(){if(!running&&presence==null&&stats==null&&(!restoring||!BackgroundSupport.desired(this))){cancelRestore();stopSelf();return;}getSystemService(NotificationManager.class).notify(1731,notification());}
 private void registerObservers(){
  screenObserver=new BroadcastReceiver(){@Override public void onReceive(Context context,Intent intent){String action=intent.getAction();if(Intent.ACTION_SCREEN_OFF.equals(action)){screenWasOff=true;if(presence!=null)presence.networkChanged();if(stats!=null)stats.networkChanged();}else if(Intent.ACTION_SCREEN_ON.equals(action)||Intent.ACTION_USER_PRESENT.equals(action)){if(screenWasOff){screenWasOff=false;if(running)recoverRegistration(false,true);}if(running)forceRetry.set(true);if(stats!=null)stats.networkChanged();if(presence!=null)presence.networkChanged();}}};
  IntentFilter f=new IntentFilter();f.addAction(Intent.ACTION_SCREEN_OFF);f.addAction(Intent.ACTION_SCREEN_ON);f.addAction(Intent.ACTION_USER_PRESENT);
  try{if(Build.VERSION.SDK_INT>=33)registerReceiver(screenObserver,f,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(screenObserver,f);}catch(RuntimeException e){screenObserver=null;}
  connectivity=getSystemService(ConnectivityManager.class);
  if(connectivity!=null){
   try{networkObserver=networkEvents();connectivity.registerNetworkCallback(new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET).addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(),networkObserver);}catch(RuntimeException e){networkObserver=null;}
   try{defaultObserver=networkEvents();connectivity.registerDefaultNetworkCallback(defaultObserver);}catch(RuntimeException e){defaultObserver=null;}
  }
 }
 private void startLux()throws Exception{
  if(running)return;if(sm==null)throw new IllegalStateException(UiLex.s("系统没有光照传感器"));
  preferRearStream=false;rearRetryPending=false;lightHealth.recovered();running=true;lastAck=lastSensorEvent=lastWorker=0;rearmCount=0;note=UiLex.s("等待光照传感器");cadence=new LightCadence();nextTry=0;failures=0;wasCovering=false;forceRetry.set(false);
  lightThread=new HandlerThread("duolinks-light-events");lightThread.start();
  if(!registerLight(true))throw new IllegalStateException(UiLex.s("系统没有可读取的光照传感器"));
  int gen=++lightGeneration;LightProtocol.Sender sender=new LightProtocol.Sender(apiFor(config));
  worker=Executors.newSingleThreadScheduledExecutor();worker.scheduleWithFixedDelay(()->safeTick(sender,gen),0,LightCadence.FAST_MS,TimeUnit.MILLISECONDS);
 }
 private boolean registerLight(boolean first){
  final List<LightSensors.Channel> candidates=LightSensors.list(this);final Map<Sensor,LightSensors.Channel> bySensor=new ConcurrentHashMap<>();
  SensorEventListener old=lightListener;if(old!=null)sm.unregisterListener(old);final int reg;
  synchronized(samplesLock){reg=recovery.register(SystemClock.elapsedRealtime(),first);readings.clear();sampleTimes.clear();sampleCounts.clear();channelStates.clear();primaryEstimated=false;rearFallback=false;localReferenceId="";rearIsContinuous=false;lastLux=Float.NaN;lastSensorEvent=0;lastAck=0;channels=Collections.emptyList();activeChannels=0;stopCover();}
  final SensorEventListener listener=new SensorEventListener(){
   @Override public void onSensorChanged(SensorEvent e){LightSensors.Channel c=bySensor.get(e.sensor);if(c!=null&&e.values.length>0)acceptLight(reg,c.id,e.values[0]);}
   @Override public void onAccuracyChanged(Sensor sensor,int accuracy){}
  };
  lightListener=listener;List<LightSensors.Channel> enabled=new ArrayList<>();Handler handler=new Handler(lightThread.getLooper());
  for(LightSensors.Channel c:candidates){
   List<Sensor> choices=new ArrayList<>(c.alternatives);
   if(c.rear&&preferRearStream)choices.sort(Comparator.comparingInt(x->LightSensors.rearRank(x)==2?-1:LightSensors.rearRank(x)));
   boolean registered=false;
   for(Sensor sensor:choices){bySensor.put(sensor,c);try{if(sm.registerListener(listener,sensor,SensorManager.SENSOR_DELAY_NORMAL,handler)){enabled.add(c);registered=true;if(c.rear)rearIsContinuous=sensor.getReportingMode()==Sensor.REPORTING_MODE_CONTINUOUS;channelStates.put(c.id,UiLex.s("等待真实读数"));break;}}catch(RuntimeException ignored){}bySensor.remove(sensor);}
   if(!registered)channelStates.put(c.id,UiLex.s("系统未允许读取"));
  }
  synchronized(samplesLock){channels=Collections.unmodifiableList(enabled);activeChannels=enabled.size();publishPrimaryLocked();}
  forceRetry.set(true);if(!first)rearmCount++;
  if(enabled.isEmpty()){note=UiLex.s("无法重新启用光照传感器；可点重新采光");return false;}
  note=lastSensorEvent>0?UiLex.s("已恢复采光 · 等待电脑确认"):UiLex.s("等待光照传感器");return true;
 }
 private void acceptLight(int reg,String id,float x){
  if(!LightRecovery.valid(x))return;
  synchronized(samplesLock){long now=SystemClock.elapsedRealtime();if(!running||!recovery.accepts(reg))return;readings.put(id,x);sampleTimes.put(id,now);sampleCounts.merge(id,1,(a,b)->a==Integer.MAX_VALUE?a:a+1);channelStates.put(id,UiLex.s("已读取"));publishPrimaryLocked();}
 }
 private void publishPrimaryLocked(){
  if(rearIsContinuous){for(LightSensors.Channel ch:channels)if(ch.rear){Long at=sampleTimes.get(ch.id);if(at!=null&&SystemClock.elapsedRealtime()-at>15000&&readings.remove(ch.id)!=null)channelStates.put(ch.id,UiLex.s("连续通道暂停 · 等待新读数"));}}
  String primary=LightSensors.reference(this,channels,readings,calibrating);
  if(calibrating&&LightSensors.rearEnabled(this)&&LightSensors.rearId(LightSensors.prefs(this).getString("primary",""))&&!readings.containsKey(LightSensors.prefs(this).getString("primary","")))primary="";
  Float x=readings.get(primary);Long at=sampleTimes.get(primary);lastLux=x==null?Float.NaN:x;lastSensorEvent=at==null?0:at;
  rearFallback=LightSensors.rearEnabled(this)&&LightSensors.rearId(LightSensors.prefs(this).getString("primary",""))&&!readings.containsKey(LightSensors.prefs(this).getString("primary",""))&&(calibrating||"primary".equals(LightSensors.fusionMode(this)));
  primaryEstimated=LightSensors.rearId(primary);localReferenceId=primary;localReferenceMode=LightSensors.effectiveMode(this,channels,readings,calibrating);
  activeChannels=0;for(LightSensors.Channel ch:channels)if(LightSensors.allowed(this,ch)&&readings.containsKey(ch.id))activeChannels++;
  recovery.primary(at,SystemClock.elapsedRealtime());
 }
 private void scheduleRearFallback(long now){
  if(preferRearStream||rearRetryPending||calibrating||covering()||diagnosticPaused()||now-recovery.registeredAt()<LightRecovery.FIRST_WAIT)return;
  for(LightSensors.Channel ch:channels)if(ch.rear&&!readings.containsKey(ch.id)&&ch.alternatives.stream().anyMatch(x->LightSensors.rearRank(x)==2)){
   rearRetryPending=true;int generation=lightGeneration;main.post(()->{try{if(activeLight(generation)&&!calibrating&&!covering()&&!diagnosticPaused()&&!readings.containsKey(ch.id)){preferRearStream=true;registerLight(false);}}finally{rearRetryPending=false;}});return;
  }
 }
 private void recoverRegistration(boolean manual,boolean screen){
  if(!running||lightThread==null||sm==null||covering()||diagnosticPaused()||calibrating)return;
  long now=SystemClock.elapsedRealtime();if(manual?recovery.manually(now):screen?recovery.manually(now):recovery.resume(now)){try{registerLight(false);}catch(RuntimeException e){note=UiLex.s("重新采光失败 · ")+Pair.hint(e);}}
 }
 private void scheduleMissingRecovery(long now){if(calibrating||covering()||diagnosticPaused()||rearmPending||!recovery.noFirst(now))return;rearmPending=true;int gen=lightGeneration;main.post(()->{try{if(activeLight(gen)&&!calibrating&&!covering()&&!diagnosticPaused()&&recovery.noFirst(SystemClock.elapsedRealtime())){recovery.missingRetry();registerLight(false);}}catch(RuntimeException e){note=UiLex.s("重新采光失败 · ")+Pair.hint(e);}finally{rearmPending=false;}});}
 private void registerMotion()throws Exception{if(accelerometer!=null)return;if(sm==null||(accelerometer=sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER))==null)throw new IllegalStateException(UiLex.s("本机没有可读取的加速度计"));if(!sm.registerListener(this,accelerometer,100000)){accelerometer=null;throw new IllegalStateException(UiLex.s("无法启用加速度计"));}}
 private void startPresence()throws Exception{if(presence!=null)return;PresenceLoop next=new PresenceLoop(apiFor(config),getSystemService(PowerManager.class),getSystemService(KeyguardManager.class),()->main.post(this::invalidAuth));presence=next;next.start();}
 private void startStats()throws Exception{if(stats!=null)return;registerMotion();UsageStatsLoop next=new UsageStatsLoop(apiFor(config),getSystemService(PowerManager.class),getSystemService(KeyguardManager.class),()->main.post(this::invalidAuth));stats=next;next.start();}
 private void invalidAuth(){if(config!=null&&!peerStillCurrent(config)){cancelRestore();stopLux();stopPresence();stopStats();finishIfIdle();return;}Pair.markInvalid(this,config);SyncIntent.stop(this);cancelRestore();note=UiLex.s("令牌失效，请重新配对");stopLux();stopPresence();stopStats();finishIfIdle();}
 private boolean activeLight(int gen){return running&&lightGeneration==gen;}
 private void safeTick(LightProtocol.Sender sender,int gen){
  if(!activeLight(gen))return;try{tick(sender,gen);}catch(Exception e){onSendFailure(e,gen);}
 }
 private void tick(LightProtocol.Sender sender,int gen)throws Exception{
  if(!activeLight(gen))return;long now=SystemClock.elapsedRealtime();lastWorker=now;if(diagnosticPaused()){wasCovering=true;note=UiLex.s("传感器诊断中 · 电脑同步暂停");return;}
  // Capture latest real sensor values independently of Wi-Fi backoff.
  final List<LightSensors.Channel> selected;final Map<String,Float> values;final int reg;
  synchronized(samplesLock){selected=channels;publishPrimaryLocked();values=new HashMap<>(readings);reg=recovery.version();}
  scheduleMissingRecovery(now);scheduleRearFallback(now);
  boolean cal=calibrating;String mode=LightSensors.effectiveMode(this,selected,values,cal);String primary=LightSensors.reference(this,selected,values,cal);if(calibrating&&rearFallback)return;List<LightProtocol.Reading> group=new ArrayList<>();
  for(LightSensors.Channel c:selected){Float x=values.get(c.id);if(x==null||!LightSensors.allowed(this,c))continue;LightProtocol.Reading r=new LightProtocol.Reading(c.id,c.name,x,LightSensors.readingRole(this,c),c.rear);if(c.id.equals(primary))group.add(0,r);else group.add(r);}
  if(group.isEmpty()||!group.get(0).id.equals(primary)){if(activeChannels>0)note=UiLex.s("等待主光照传感器真实读数");return;}
  if(covering()){wasCovering=true;note=UiLex.s("遮挡识别中 · 电脑同步暂停");return;}
  if(coverUntil!=0)stopCover();
  if(wasCovering){wasCovering=false;cadence.reset();}
  if(forceRetry.getAndSet(false)){nextTry=0;cadence.reset();}
  if(now<nextTry)return;
  String room=LightSensors.roomId(this,selected);
  if(cal&&!LightSensors.prefs(this).getString("primary","").isEmpty()&&!room.equals(primary))return;
  if("primary".equals(mode))room=primary;
  else if(!room.isEmpty()&&!values.containsKey(room))room="";
  boolean useModern=modernFusion;
  // Old PC remains on existing protocol; selecting max locally does not misrepresent room role.
  if(!useModern){room=LightSensors.roomId(this,selected);if(!room.isEmpty()&&!values.containsKey(room))room="";if(cal&&room.isEmpty())room=primary;}
  if(!activeLight(gen)||diagnosticPaused()||reg!=recovery.version()||!cadence.shouldSend(group,room+(useModern?"|"+mode:""),cal,now))return;
  if(!LightSensors.rearEnabled(this)&&group.stream().anyMatch(r->LightSensors.rearId(r.id)))return;sender.send(group,room,useModern?mode:null);if(!activeLight(gen)||reg!=recovery.version())return;
  lastAck=SystemClock.elapsedRealtime();if(lightHealth.recovered())DeviceCompatibility.event("LIGHT_RECOVERED");cadence.acknowledge(group,room+(useModern?"|"+mode:""),cal,lastAck);failures=0;nextTry=0;
  note=rearFallback?UiLex.s("后置光感不可用 · 已使用前置光感"):sender.isLegacy()?UiLex.s("单路兼容同步"):UiLex.s("电脑已接收");
 }
 private void onSendFailure(Exception e,int gen){
  if(!activeLight(gen))return;LinkHealth.Code cause=LinkHealth.classify(e);if(lightHealth.failed(cause))DeviceCompatibility.event("LIGHT_"+cause.name());
  if(e instanceof LanApi.Fault&&((LanApi.Fault)e).code==401){note=UiLex.s("令牌失效，请重新配对");main.post(()->{if(activeLight(gen)){invalidAuth();}});return;}
  failures=Math.min(5,failures+1);int delay=LightRecovery.retryDelay(failures);nextTry=SystemClock.elapsedRealtime()+delay*1000L;note=Pair.hint(e)+" · "+delay+UiLex.s(" 秒后重连");
 }
 private void stopLux(){
  running=false;lightGeneration++;activeChannels=0;rearRetryPending=false;calibrating=false;stopCover();rearmPending=false;forceRetry.set(false);
  SensorEventListener listener=lightListener;lightListener=null;if(sm!=null&&listener!=null)sm.unregisterListener(listener);
  HandlerThread thread=lightThread;lightThread=null;if(thread!=null)thread.quitSafely();
  synchronized(samplesLock){recovery.invalidate();channels=Collections.emptyList();readings.clear();sampleTimes.clear();sampleCounts.clear();channelStates.clear();primaryEstimated=false;rearFallback=false;localReferenceId="";rearIsContinuous=false;lastLux=Float.NaN;lastSensorEvent=0;}
  if(worker!=null)worker.shutdownNow();worker=null;lastWorker=lastAck=0;
 }
 private void stopPresence(){if(presence!=null){PresenceLoop old=presence;presence=null;old.stop();}}
 private void releaseMotion(){if(sm!=null&&accelerometer!=null)sm.unregisterListener(this,accelerometer);accelerometer=null;}
 private void stopStats(){if(stats!=null){UsageStatsLoop old=stats;stats=null;old.stop();}releaseMotion();}
 @Override public void onSensorChanged(SensorEvent e){if(e.sensor==accelerometer&&e.values.length>=3){long now=SystemClock.elapsedRealtime();if(stats!=null)stats.sample(e.values[0],e.values[1],e.values[2],now);}}
 @Override public void onAccuracyChanged(Sensor s,int a){}
 @Override public void onDestroy(){if(serviceActive)DeviceCompatibility.event("SERVICE_STOPPED");cancelRestore();main.removeCallbacks(networkWake);main.removeCallbacks(permissionCheck);networkWakeQueued=false;stopLux();stopPresence();stopStats();if(sm!=null)sm.unregisterListener(this);if(screenObserver!=null)try{unregisterReceiver(screenObserver);}catch(RuntimeException ignored){}if(networkObserver!=null&&connectivity!=null)try{connectivity.unregisterNetworkCallback(networkObserver);}catch(RuntimeException ignored){}if(defaultObserver!=null&&connectivity!=null)try{connectivity.unregisterNetworkCallback(defaultObserver);}catch(RuntimeException ignored){}if(current==this)current=null;serviceActive=false;stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
}
