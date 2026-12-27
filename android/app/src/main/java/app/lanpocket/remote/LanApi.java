package app.lanpocket.remote;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;
import org.json.JSONObject;

/** No discovery, redirects, proxies, arbitrary actions or remote hosts. */
public final class LanApi {
  public interface Opener { HttpURLConnection open(URL url) throws IOException; }
  public static final class Config {
    public final String host, token, pin, serverId, deviceId; public boolean secure(){return !pin.isEmpty();} public final int port;
    public Config(String host,int port,String token){
      this(host,port,token,"","","");}
    public Config(String host,int port,String token,String pin,String serverId,String deviceId){
      this.pin=pin;this.serverId=serverId;this.deviceId=deviceId;host=host.trim(); token=token.trim();
      String[] a=host.split("\\.",-1); if(a.length!=4) throw new IllegalArgumentException(UiLex.s("请输入电脑的局域网 IPv4 地址"));
      int[] v=new int[4]; for(int i=0;i<4;i++){
        if(!a[i].matches("0|[1-9][0-9]{0,2}") || (v[i]=Integer.parseInt(a[i]))>255) throw new IllegalArgumentException(UiLex.s("无效 IPv4 地址"));
      }
      if(!(secure() && v[0]==100 && v[1]>=64 && v[1]<=127 || v[0]==10 || v[0]==192 && v[1]==168 || v[0]==172 && v[1]>=16 && v[1]<=31)) throw new IllegalArgumentException(UiLex.s("仅允许 10.x、172.16–31.x、192.168.x 私网地址"));
      if(port<1 || port>65535) throw new IllegalArgumentException(UiLex.s("端口应为 1–65535"));
      if(!token.matches("[!-~]{16,256}")) throw new IllegalArgumentException(UiLex.s("请粘贴电脑显示的配对令牌（至少 16 位）"));
      this.host=host; this.port=port; this.token=token;
    }
  }
  public static final class Fault extends IOException {
    public final int code; public Fault(int c,String m){super(m);code=c;}
  }
  private final Config c; private final Opener opener; private Runnable transportFailure,authorizationFailure,transportSuccess;
  LanApi onUnauthorized(Runnable callback){authorizationFailure=callback;return this;}
  private java.util.function.BooleanSupplier requestGuard=()->true;
  static final class Cancelled extends IOException{Cancelled(){super(UiLex.english?"Request cancelled: connection or permission changed":"操作已取消：连接或授权已改变");}}
  LanApi guarded(java.util.function.BooleanSupplier guard){java.util.function.BooleanSupplier before=requestGuard;requestGuard=()->before.getAsBoolean()&&guard.getAsBoolean();return this;}
  private void ensureRequestCurrent()throws Cancelled{if(!requestGuard.getAsBoolean())throw new Cancelled();}
   LanApi recoverWith(Runnable f){transportFailure=f;return this;}
  LanApi onTransportSuccess(Runnable f){transportSuccess=f;return this;}
  public LanApi(Config c, Opener o){this.c=c;this.opener=o;}
  public JSONObject status() throws Exception {return request("/v1/status",null,null,null);}
  public void lux(float lux) throws Exception {
    if(Float.isNaN(lux)||Float.isInfinite(lux)||lux<0||lux>1000000) throw new IllegalArgumentException(UiLex.s("无效照度"));
    request("/v1/lux",("{\"lux\":"+Float.toString(lux)+"}").getBytes(StandardCharsets.UTF_8),null,null);
  }
  public void light(JSONObject readings)throws Exception {request("/v3/light",readings.toString().getBytes(StandardCharsets.UTF_8),null,null);}
  public void warmth(Warmth.Profile p)throws Exception{if(p==null)throw new IllegalArgumentException(UiLex.s("无暖光配置"));request("/v7/warmth",p.json().toString().getBytes(StandardCharsets.UTF_8),null,null);}
  public void solar(boolean enabled,Double latitude,Double longitude)throws Exception{request("/v8/solar",Solar.configure(enabled,latitude,longitude).toString().getBytes(StandardCharsets.UTF_8),null,null);}
  public void solarRefresh()throws Exception{request("/v8/solar/refresh","{}".getBytes(StandardCharsets.UTF_8),null,null);}
  public void warmthEnhanced(boolean enabled)throws Exception{request("/v8/warmth-enhanced",new JSONObject().put("enabled",enabled).toString().getBytes(StandardCharsets.UTF_8),null,null);}
  public JSONObject brightness(int value)throws Exception{if(value<20||value>100)throw new IllegalArgumentException(UiLex.s("亮度须为20–100"));return request("/v4/brightness",new JSONObject().put("percent",value).toString().getBytes(StandardCharsets.UTF_8),null,null);}
  public JSONObject brightnessHold(JSONObject edits)throws Exception{return request("/v9/brightness/hold",edits==null?null:edits.toString().getBytes(StandardCharsets.UTF_8),null,null);}
  public void resumeBrightness()throws Exception{request("/v4/brightness/resume","{}".getBytes(StandardCharsets.UTF_8),null,null);}
  public void brightnessProfile(LightProtocol.Profile p)throws Exception{if(p==null)throw new IllegalArgumentException(UiLex.s("未知亮度区间"));request("/v4/brightness/profile",p.edits().toString().getBytes(StandardCharsets.UTF_8),null,null);}
  public void key(String key) throws Exception {
    if (!key.matches("enter|up|down|tab|escape|ctrl_c")) throw new IllegalArgumentException(UiLex.s("未知按键"));
    request("/v1/key",("{\"key\":\""+key+"\"}").getBytes(StandardCharsets.UTF_8),null,null);
  }
  public void audio(File f) throws Exception {
    if(!f.isFile()||f.length()<1||f.length()>30000000L) throw new IOException(UiLex.s("录音不存在或超过 30 MB"));
    request("/v1/audio",null,f,"clip_"+Long.toString(f.lastModified())+".m4a");
  }
  public VoiceTarget voiceTarget()throws Exception{return new VoiceTarget(request("/v5/voice-target","{}".getBytes(StandardCharsets.UTF_8),null,null));}
  public JSONObject voice(byte[] wav) throws Exception {return voice(wav,null);}
  public JSONObject voice(byte[] wav,VoiceTarget target) throws Exception {
    if(wav==null||wav.length<44||wav.length>30000000)throw new IOException(UiLex.s("无效 WAV 或超过 30MB"));
    return request("/v2/voice",wav,null,null,target==null?null:target.ticket);
  }
  public JSONObject actions() throws Exception {return request("/v2/actions",null,null,null);}
  public void action(String id) throws Exception {
    if(id==null||id.isEmpty()||id.length()>128||Workbench.appVoice(id))throw new IllegalArgumentException(UiLex.s("无效动作"));
    request("/v2/action",new JSONObject().put("id",id).toString().getBytes(StandardCharsets.UTF_8),null,null);
  }
  public void presence(PresenceProtocol.State s)throws Exception{if(s==null)throw new IllegalArgumentException(UiLex.s("无效离席状态"));request("/v6/presence",s.json().toString().getBytes(StandardCharsets.UTF_8),null,null);}
  public DailyStats stats(String date)throws Exception{if(date!=null&&!DailyStats.date(date))throw new IllegalArgumentException(UiLex.s("日期无效"));return new DailyStats(request("/v11/stats"+(date==null?"":"?date="+date),null,null,null));}
  public void statsPresence(boolean interactive,boolean other)throws Exception{request("/v11/stats/presence",DailyStats.heartbeat(interactive,other).toString().getBytes(StandardCharsets.UTF_8),null,null);}
  public InstalledApps.Page installedApps(String q,int offset)throws Exception{
   if(q==null||q.length()>80||offset<0||offset>100000)throw new IllegalArgumentException(UiLex.s("搜索参数无效"));
   return new InstalledApps.Page(request("/v10/apps/catalog?q="+java.net.URLEncoder.encode(q,"UTF-8")+"&offset="+offset+"&limit="+InstalledApps.LIMIT,null,null,null),offset);
  }
  public Workbench.Action addInstalledApp(String id,String revision)throws Exception{return InstalledApps.action(request("/v10/apps/add",InstalledApps.selection(id,revision).toString().getBytes(StandardCharsets.UTF_8),null,null));}
  public JSONObject workbench()throws Exception{return request("/v5/workbench",null,null,null);}
  public void workbenchRun(java.util.List<String> ids)throws Exception{workbenchRun(ids,null);}
  public JSONObject workbenchRun(java.util.List<String> ids,String trigger)throws Exception{
   Workbench.validateIds(ids);if(trigger!=null&&!trigger.equals("tap")&&!trigger.equals("gesture"))throw new IllegalArgumentException(UiLex.s("未知触发来源"));
   for(String id:ids){if(Workbench.appVoice(id)&&(ids.size()!=1||!"tap".equals(trigger)))throw new IllegalArgumentException(UiLex.s("应用语音仅允许明确点击"));if(Workbench.quickCapture(id)&&(ids.size()!=1||!"tap".equals(trigger)))throw new IllegalArgumentException(UiLex.s("快速截图仅允许直接点击"));if(Workbench.capture(id)&&"gesture".equals(trigger))throw new IllegalArgumentException(UiLex.s("截图不允许手势触发"));}
   JSONObject json=new JSONObject().put("ids",new org.json.JSONArray(ids));if(trigger!=null)json.put("trigger",trigger);
   return request("/v5/workbench/run",json.toString().getBytes(StandardCharsets.UTF_8),null,null);
  }
  private static Fault brightnessFault(HttpURLConnection h,int code){
    String reason="";try(InputStream in=h.getErrorStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){if(in!=null){byte[] b=new byte[512];int n;while((n=in.read(b))!=-1){if(out.size()+n>4096)break;out.write(b,0,n);}reason=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8)).optString("errorCode","");}}catch(Exception ignored){}
    String message=code==401?UiLex.s("配对令牌不正确，请重新配对"):code==403?UiLex.s("电脑未授权亮度遥控"):code==400?UiLex.s("亮度或偏移值不合法"):code==404?UiLex.s("电脑端需更新"):code==429?UiLex.s("电脑忙，等待最新亮度"):code==409?UiLex.s("电脑暂无法调节亮度，请检查显示器状态"):code==503?UiLex.s("电脑亮度服务暂不可用"):UiLex.s("电脑返回 HTTP ")+code;
    if(code==409)switch(reason){case "calibrating":message=UiLex.s("电脑正在校准");break;case "recovering":message=UiLex.s("亮度等待恢复");break;case "unsupported":message=UiLex.s("仅支持单台可读写背光的显示器");break;case "display_changed":message=UiLex.s("显示器已改变，请重新检测");break;case "hardware":message=UiLex.s("显示器驱动或亮度读回失败");break;case "persistence":message=UiLex.s("电脑未能保存亮度模式");break;case "no_fresh_light":message=UiLex.s("没有新鲜有效光照，请重新测量或锁定当前亮度");break;}
    return new Fault(code,message);
  }
  private JSONObject request(String path,byte[] body,File file,String fn) throws Exception {return request(path,body,file,fn,null);}
  private JSONObject request(String path,byte[] body,File file,String fn,String voiceTicket) throws Exception {
    if(voiceTicket!=null&&(!path.equals("/v2/voice")||!VoiceTarget.validTicket(voiceTicket)))throw new IllegalArgumentException(UiLex.s("无效语音目标"));
    HttpURLConnection h=null;
    try {ensureRequestCurrent();h=opener.open(new URL(c.secure()?"https":"http", c.host,c.port,path));
      ensureRequestCurrent();h.setInstanceFollowRedirects(false);h.setUseCaches(false);h.setConnectTimeout(4000);h.setReadTimeout(path.equals("/v2/voice")?180000:file==null?5000:30000);
      if(c.secure())h.setRequestProperty("X-Duolinks-Device",c.deviceId);h.setRequestProperty("Authorization","Bearer "+c.token);h.setRequestProperty("Accept","application/json");if(voiceTicket!=null)h.setRequestProperty("X-Voice-Target",voiceTicket);
      if(body!=null || file!=null){
        h.setRequestMethod("POST");h.setDoOutput(true);
        h.setRequestProperty("Content-Type",path.equals("/v2/voice")?"audio/wav":file==null?"application/json":"audio/mp4");
        h.setFixedLengthStreamingMode(file==null?(long)body.length:file.length());
        if(fn!=null)h.setRequestProperty("X-Filename",fn);
        ensureRequestCurrent();try(OutputStream out=h.getOutputStream()){ensureRequestCurrent();
          if(file==null){for(int start=0;start<body.length;start+=65536){ensureRequestCurrent();out.write(body,start,Math.min(65536,body.length-start));}} else try(InputStream in=new FileInputStream(file)){
            byte[] buf=new byte[65536];for(int n;(n=in.read(buf))!=-1;){ensureRequestCurrent();out.write(buf,0,n);}
          }
        }
      }
      if(body==null&&file==null)ensureRequestCurrent();int code=h.getResponseCode();if(code==401&&authorizationFailure!=null)authorizationFailure.run();
      if(code!=200&&(path.startsWith("/v4/brightness")||path.equals("/v9/brightness/hold")))throw brightnessFault(h,code);
      if(code!=200&&path.startsWith("/v11/stats"))throw new Fault(code,code==401?UiLex.s("配对令牌不正确，请重新配对"):code==403?UiLex.s("电脑统计未开启或未授权手机查看"):code==404?UiLex.s("电脑端需要更新"):UiLex.s("统计请求失败（HTTP ")+code+"）");
      if(code!=200&&path.startsWith("/v10/apps/"))throw new Fault(code,code==401?UiLex.s("配对令牌不正确，请重新配对"):code==403?UiLex.s("电脑未授权应用目录或软件启动"):code==404?UiLex.s("找不到应用或电脑端需要更新"):code==409?UiLex.s("应用目录已更新，请重新搜索"):code==429?UiLex.s("请求过快，请稍后"):UiLex.s("应用目录请求失败（HTTP ")+code+"）");
      if(code!=200)throw new Fault(code,code==401?UiLex.s("配对令牌不正确，请重新配对"):(path.equals("/v7/warmth")||path.startsWith("/v8/"))&&code==400?UiLex.s("暖光配置不合法"):(path.equals("/v7/warmth")||path.startsWith("/v8/"))&&code==403?UiLex.s("电脑未授权暖光遥控"):(path.equals("/v7/warmth")||path.startsWith("/v8/"))&&code==409?UiLex.s("电脑暖光暂不可用（校准或显示驱动限制），请在电脑查看原因"):path.startsWith("/v4/brightness")&&code==403?UiLex.s("电脑未授权亮度遥控"):path.startsWith("/v4/brightness")&&code==409?UiLex.s("电脑正在校准或显示器不支持"):path.startsWith("/v4/brightness")&&code==400?UiLex.s("亮度或偏移值不合法"):path.startsWith("/v5/workbench")&&code==403?UiLex.s("电脑未授权此工作台操作"):path.startsWith("/v5/workbench")&&code==409?UiLex.s("当前电脑会话或目标不支持该动作"):path.startsWith("/v5/workbench")&&code==404?UiLex.s("电脑未配置此动作或需要更新"):code==403?UiLex.s("电脑未允许此操作，请检查遥控开关和目标窗口"):path.equals("/v5/voice-target")&&code==409?UiLex.s("电脑前台目标暂不可用"):path.equals("/v2/voice")&&voiceTicket!=null&&code==409?UiLex.s("语音目标已失效，请重新录音"):code==409?UiLex.s("请在电脑确认当前目标窗口，再手动按键"):code==503?UiLex.s("电脑语音识别服务未就绪"):code==413?UiLex.s("文件过大"):code==429?UiLex.s("操作太快，请稍后"):(UiLex.s("电脑返回 HTTP ")+code));
      try(InputStream in=h.getInputStream(); ByteArrayOutputStream out=new ByteArrayOutputStream()){
        byte[] b=new byte[512];int n;while((n=in.read(b))!=-1){if(out.size()+n>262144)throw new IOException(UiLex.s("响应过大"));out.write(b,0,n);}
        JSONObject j=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
        if(!j.optBoolean("ok",false))throw new IOException(UiLex.s("电脑未确认接收"));if(transportSuccess!=null)transportSuccess.run();return j;
      }
    }catch(IOException e){if(!(e instanceof Fault)&&!(e instanceof Cancelled)&&transportFailure!=null)transportFailure.run();throw e;}finally{if(h!=null)h.disconnect();}
  }
}
