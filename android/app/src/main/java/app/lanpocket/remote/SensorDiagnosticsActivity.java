package app.lanpocket.remote;
import android.app.*;import android.content.*;import android.graphics.*;import android.graphics.drawable.*;import android.hardware.*;import android.os.*;import android.view.*;import android.widget.*;import java.util.*;

/** User-selected, foreground-only local diagnostics. No APIs beyond public SensorManager. */
public class SensorDiagnosticsActivity extends Activity implements SensorEventListener {
 SensorManager manager; final ArrayList<Row> rows=new ArrayList<>();final IdentityHashMap<Sensor,Row> bySensor=new IdentityHashMap<>();final Object pauseOwner=new Object();
 final Handler ui=new Handler(Looper.getMainLooper()); boolean dark,foreground,running,expanded;String themeMode="system";int ink,muted;int windowLabel=-1;long windowStart=0;int staticCount,dynamicCount;String inventoryWarning="";
 LinearLayout list,allList;Button start,copy,all,back;Switch wake;final Button[] captures=new Button[3];TextView headline,session;final Runnable endWindow=()->finishCapture();
 static final class Row{final Sensor sensor;final SensorDiagnostic.Probe probe; TextView live;Row(Sensor s,SensorDiagnostic.Meta m){sensor=s;probe=new SensorDiagnostic.Probe(m);}}
 int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
 TextView text(String s,int size,boolean strong){TextView t=new TextView(this);t.setText(s);t.setTextColor(strong?ink:muted);t.setTextSize(size);t.setTypeface(strong?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);t.setPadding(dp(2),dp(4),dp(2),dp(4));return t;}
 void add(LinearLayout p,View v){p.addView(v,new LinearLayout.LayoutParams(-1,-2));}
 Button button(String s,Runnable r){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextColor(ink);b.setTextSize(14);b.setMinHeight(dp(48));b.setMinimumWidth(0);b.setBackground(GlassMaterial.control(dp(22),false,dark));b.setPadding(dp(6),dp(4),dp(6),dp(4));b.setOnClickListener(v->r.run());return b;}
 void gap(LinearLayout p,int n){p.addView(new View(this),new LinearLayout.LayoutParams(1,dp(n)));}
 @Override public void onCreate(Bundle b){themeMode=MainActivity.normalizeTheme(getIntent().getStringExtra("theme"));dark=getIntent().hasExtra("theme")?(themeMode.equals("dark")||themeMode.equals("system")&&MainActivity.night(getResources().getConfiguration())):getIntent().getBooleanExtra("dark",false);int res=getResources().getIdentifier(dark?"DuolinksDarkTheme":"DuolinksTheme","style",getPackageName());if(res!=0)setTheme(res);super.onCreate(b);UiLanguage.sync(this);ink=dark?0xfff1f2f5:0xff191919;muted=dark?0xffb8bac2:0xff606065;manager=(SensorManager)getSystemService(SENSOR_SERVICE);enumerate();build();}
 List<Sensor> sensors(boolean dynamic){if(manager==null)return Collections.emptyList();return dynamic?manager.getDynamicSensorList(Sensor.TYPE_ALL):manager.getSensorList(Sensor.TYPE_ALL);}
 SensorDiagnostic.Meta metadata(Sensor s,boolean dynamic){int id=-1;try{id=s.getId();}catch(RuntimeException ignored){}return new SensorDiagnostic.Meta(s.getName(),s.getVendor(),s.getStringType(),s.getType(),id,s.getVersion(),s.getReportingMode(),s.isWakeUpSensor(),dynamic);}
 void enumerate(){rows.clear();bySensor.clear();staticCount=dynamicCount=0;inventoryWarning="";
  for(boolean dyn:new boolean[]{false,true})try{List<Sensor> ss=sensors(dyn);if(ss==null)continue;for(Sensor s:ss){if(s==null||bySensor.containsKey(s))continue;try{SensorDiagnostic.Meta m=metadata(s,dyn);Row r=new Row(s,m);rows.add(r);bySensor.put(s,r);if(dyn)dynamicCount++;else staticCount++;}catch(RuntimeException e){inventoryWarning=UiLex.s("部分传感器元数据不可访问");}}}catch(RuntimeException e){inventoryWarning=dyn?UiLex.s("动态列表不可访问；已保留静态清单"):UiLex.s("公开传感器列表无法读取");}
  rows.sort((a,b)->{int p=Integer.compare(a.probe.meta.optical()?a.probe.meta.priority():10,b.probe.meta.optical()?b.probe.meta.priority():10);return p!=0?p:a.probe.meta.name.compareToIgnoreCase(b.probe.meta.name);});
 }
 ArrayList<SensorDiagnostic.Meta> allMeta(){ArrayList<SensorDiagnostic.Meta> a=new ArrayList<>();for(Row r:rows)a.add(r.probe.meta);return a;}
 int candidates(){int n=0;for(Row r:rows)if(r.probe.meta.optical())n++;return n;}
 void build(){LinearLayout root=new LinearLayout(this);root.setOrientation(1);SilkMotion phase=new SilkMotion();phase.select("static",null);phase.setDark(dark);root.setBackground(OpticalGlass.background(phase));if(Build.VERSION.SDK_INT>=29)root.setForceDarkAllowed(false);setContentView(root);
  getWindow().setStatusBarColor(dark?0xff1b1d22:0xfff5f5f7);getWindow().setNavigationBarColor(dark?0xff1b1d22:0xfff5f5f7);getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
  root.setOnApplyWindowInsetsListener((v,i)->{if(Build.VERSION.SDK_INT>=30){Insets in=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(in.left,in.top,in.right,in.bottom);}return i;});root.requestApplyInsets();
  LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(12),dp(6),dp(18),dp(6));add(root,header);back=button("",this::finish);back.setContentDescription(UiLex.s("返回"));int id=getResources().getIdentifier("duo_back","drawable",getPackageName());if(id!=0){Drawable arrow=getDrawable(id).mutate();arrow.setTint(ink);arrow.setBounds(0,0,dp(24),dp(24));back.setCompoundDrawables(null,null,null,null);back.setForeground(arrow);back.setForegroundGravity(Gravity.CENTER);}else back.setText("‹");header.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));TextView title=text(UiLex.s("传感器诊断"),24,true);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));copy=button(UiLex.s("复制报告"),this::copyReport);header.addView(copy,new LinearLayout.LayoutParams(dp(94),dp(48)));
  ScrollView sc=new ScrollView(this);sc.setFillViewport(false);root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));list=new LinearLayout(this);list.setOrientation(1);list.setPadding(dp(20),dp(8),dp(20),dp(24));sc.addView(list);
  headline=text(Build.MANUFACTURER+" "+Build.MODEL+" · Android "+Build.VERSION.RELEASE+" (API "+Build.VERSION.SDK_INT+")",15,true);add(list,headline);
  add(list,text(UiLex.s("系统公开 ")+rows.size()+UiLex.s(" 路（静态 ")+staticCount+UiLex.s(" / 动态 ")+dynamicCount+UiLex.s("），光学候选 ")+candidates()+UiLex.s(" 路。厂商候选不代表已验证独立背光感。"),13,false));
  if(!inventoryWarning.isEmpty())add(list,text(inventoryWarning,13,false));
  add(list,text(UiLex.s("测试仅监听公开光学候选，暂停电脑照度同步；结束测试前应移除遮挡。"),14,false));
  wake=new Switch(this);wake.setText(UiLex.s("包含唤醒型副本"));wake.setTextColor(ink);wake.setChecked(false);wake.setMinHeight(dp(48));add(list,wake);
  start=button(UiLex.s("开始测试"),()->{if(running)stopCapture();else startCapture();});add(list,start);session=text(UiLex.s("未启动 · 仅显示传感器信息"),13,false);add(list,session);
  LinearLayout quick=new LinearLayout(this);quick.setOrientation(0);add(list,quick);for(int j=0;j<3;j++){final int i=j;captures[i]=button(UiLex.s(SensorDiagnostic.LABELS[i]),()->capture(i));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(48),1);p.setMargins(dp(2),dp(4),dp(2),dp(4));quick.addView(captures[i],p);}
  add(list,text(UiLex.s("保持手机姿势与房间光源不变，分别遮挡正面/相机附近背面约3秒。变化时上报的稳定读数可能无新事件。色温、闪烁、RAW与lux不混合。"),13,false));gap(list,10);
  ArrayList<SensorDiagnostic.Meta> metas=allMeta();for(Row row:rows){SensorDiagnostic.Meta m=row.probe.meta;if(!m.optical())continue;LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(12),dp(10),dp(12),dp(10));card.setBackground(GlassMaterial.surface(dp(20),false,dark));add(list,card);add(card,text(m.name,17,true));add(card,text(m.candidate+(SensorDiagnostic.possibleDuplicate(m,metas)?UiLex.s(" · 同源/唤醒/流可能重复"):"")+"\n"+m.detail(),12,false));row.live=text("",13,false);add(card,row.live);gap(list,8);}
  if(candidates()==0)add(list,text(UiLex.s("本系统未公开可识别的光学候选；不能据此断定没有背部硬件。"),14,true));
  all=button(UiLex.s("展开全部公开传感器（")+rows.size()+"）",()->{expanded=!expanded;allList.setVisibility(expanded?View.VISIBLE:View.GONE);all.setText((expanded?UiLex.s("收起"):UiLex.s("展开"))+UiLex.s("全部公开传感器（")+rows.size()+"）");});add(list,all);allList=new LinearLayout(this);allList.setOrientation(1);allList.setVisibility(View.GONE);add(list,allList);for(Row row:rows){add(allList,text(row.probe.meta.detail(),12,false));gap(allList,4);}
  refreshRows();
 }
 boolean listen(Sensor s){return manager!=null&&manager.registerListener(this,s,SensorManager.SENSOR_DELAY_NORMAL,ui);}
 void unlisten(){if(manager!=null)try{manager.unregisterListener(this);}catch(RuntimeException ignored){}}
 void startCapture(){
  if(!foreground||running||candidates()==0)return;if(!LuxService.beginDiagnostic(pauseOwner)){session.setText(UiLex.s("已在校准或遮挡测试中，请先结束。"));return;}
  running=true;boolean includeWake=wake.isChecked();int attempted=0,registered=0;ArrayList<SensorDiagnostic.Meta> metas=allMeta();
  for(Row row:rows){SensorDiagnostic.Probe p=row.probe;if(!p.meta.optical())continue;p.last=null;p.count=0;p.snapshots.clear();p.startWindow();p.listening=false;
   if(p.meta.mode==SensorDiagnostic.ONE_SHOT||p.meta.mode==SensorDiagnostic.SPECIAL){p.started(false,UiLex.s("触发型/特殊上报 · 不监听"));continue;}
   if(!includeWake&&SensorDiagnostic.preferNonWake(p.meta,metas)){p.started(false,UiLex.s("已有非唤醒候选，默认不重复监听"));continue;}
   if(attempted++>=32){p.started(false,UiLex.s("候选超出32路上限"));continue;}try{boolean ok=listen(row.sensor);p.started(ok,ok?"":UiLex.s("系统拒绝监听"));if(ok)registered++;}catch(SecurityException e){p.started(false,UiLex.s("系统权限拒绝（未申请新权限）"));}catch(RuntimeException e){p.started(false,UiLex.s("系统监听失败"));}}
  if(registered==0){running=false;LuxService.endDiagnostic(pauseOwner);session.setText(UiLex.s("没有可监听候选。请查看各路拒绝/未知状态。"));}else{getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);session.setText(UiLex.s("监听中 · ")+registered+UiLex.s(" 路 · 电脑照度同步暂停"));}
  refreshRows();
 }
 void capture(int label){if(!running||!foreground||windowLabel>=0)return;windowLabel=label;windowStart=SystemClock.elapsedRealtime();for(Row r:rows)r.probe.startWindow();session.setText(UiLex.s("正在记录 ")+UiLex.s(SensorDiagnostic.LABELS[label])+UiLex.s(" · 保持姿态3秒"));ui.removeCallbacks(endWindow);ui.postDelayed(endWindow,2800);refreshRows();}
 void finishCapture(){if(!running||windowLabel<0)return;int label=windowLabel;windowLabel=-1;for(Row r:rows)if(r.probe.meta.optical())r.probe.finishWindow(label,windowStart);session.setText(UiLex.s("已记录 ")+UiLex.s(SensorDiagnostic.LABELS[label])+UiLex.s(" · 可记录下一组"));refreshRows();}
 void stopCapture(){ui.removeCallbacks(endWindow);windowLabel=-1;boolean was=running;running=false;unlisten();for(Row r:rows)r.probe.stopped();LuxService.endDiagnostic(pauseOwner);getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);if(was&&session!=null)session.setText(UiLex.s("已停止 · 电脑照度同步恢复，移除遮挡"));refreshRows();}
 @Override public void onSensorChanged(SensorEvent e){if(!running||!foreground||e==null)return;Row r=bySensor.get(e.sensor);if(r!=null&&r.probe.meta.optical()){long now=SystemClock.elapsedRealtime();r.probe.event(e.values,now,e.timestamp,windowLabel>=0&&now-windowStart>=400);}}
 @Override public void onAccuracyChanged(Sensor s,int accuracy){}
 void refreshRows(){if(start==null)return;start.setText(running?UiLex.s("结束测试"):UiLex.s("开始测试"));start.setEnabled(running||candidates()>0);wake.setEnabled(!running);for(Button b:captures)b.setEnabled(running&&windowLabel<0);
  long now=SystemClock.elapsedRealtime();for(Row row:rows)if(row.live!=null){String s=row.probe.status(now)+row.probe.comparisons();if(!s.contentEquals(row.live.getText()))row.live.setText(s);}}
 final Runnable refresh=new Runnable(){public void run(){if(!foreground)return;PresenceLoop.appForeground=true;refreshRows();ui.postDelayed(this,running?250:1000);}};
 String report(){StringBuilder b=new StringBuilder(UiLex.s("duolinks 光学传感器诊断（本机）\n"));b.append(SensorDiagnostic.clean(Build.MANUFACTURER)).append(" ").append(SensorDiagnostic.clean(Build.MODEL)).append(" · Android ").append(SensorDiagnostic.clean(Build.VERSION.RELEASE)).append(" API ").append(Build.VERSION.SDK_INT).append(UiLex.s("\n公开 ")).append(rows.size()).append(UiLex.s(" 路 / 光学候选 ")).append(candidates()).append(UiLex.s(" 路\n"));b.append(UiLex.s("TYPE_LIGHT 首项标准lx；厂商候选RAW/CCT/闪烁单位未知。唤醒/流式副本不代表独立物理传感器。此报告仅本机公开元数据与主动测试事件。\n"));if(!inventoryWarning.isEmpty())b.append(inventoryWarning).append("\n");
  ArrayList<SensorDiagnostic.Meta> metas=allMeta();long now=SystemClock.elapsedRealtime();for(Row row:rows){SensorDiagnostic.Meta m=row.probe.meta;b.append("\n").append(m.detail());if(m.optical())b.append("\n").append(m.candidate).append(SensorDiagnostic.possibleDuplicate(m,metas)?UiLex.s(" · 可能同源"):"").append("\n").append(row.probe.status(now)).append(row.probe.comparisons());}
  return b.toString();}
 void copyReport(){android.content.ClipboardManager cb=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(cb!=null)cb.setPrimaryClip(ClipData.newPlainText(UiLex.s("duolinks 传感器诊断"),report()));Toast.makeText(this,UiLex.s("诊断报告已复制（未上传）"),Toast.LENGTH_SHORT).show();}
 @Override public void onBackPressed(){finish();}
 @Override protected void onStart(){super.onStart();AppVisibility.start(this);}
 @Override protected void onStop(){AppVisibility.stop(this);super.onStop();}
 @Override protected void onResume(){super.onResume();foreground=true;PresenceLoop.appForeground=true;ui.removeCallbacks(refresh);ui.post(refresh);}
 @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus&&foreground)PresenceLoop.appForeground=true;else if(!focus&&running)stopCapture();}
 @Override public void onConfigurationChanged(android.content.res.Configuration config){super.onConfigurationChanged(config);boolean changed=UiLanguage.sync(this,config);if(changed){stopCapture();build();return;}boolean desired=themeMode.equals("dark")||themeMode.equals("system")&&MainActivity.night(config);if(desired!=dark){stopCapture();dark=desired;ink=dark?0xfff1f2f5:0xff191919;muted=dark?0xffb8bac2:0xff606065;int res=getResources().getIdentifier(dark?"DuolinksDarkTheme":"DuolinksTheme","style",getPackageName());if(res!=0)setTheme(res);build();}}
 @Override protected void onPause(){foreground=false;ui.removeCallbacks(refresh);stopCapture();PresenceLoop.appForeground=false;super.onPause();}
 @Override protected void onDestroy(){foreground=false;ui.removeCallbacks(refresh);stopCapture();super.onDestroy();}
}
