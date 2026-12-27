package app.lanpocket.remote;
import java.util.*;import org.json.*;

/** Local workspace stores identifiers/labels only, never executable paths or commands. */
final class Workbench {
 static final int MAX_TILES=60;
 static final String[] KEY_IDS={"up","down","tab","escape","enter","ctrl_c"};
 static final String[] KEY_LABELS={"上一项","下一项","Tab","Esc","Enter","停止"};
 static final String[] SYS_IDS={"sys.screenshot","sys.mute","sys.volume_down","sys.volume_up","sys.win"};
 static final String[] SYS_LABELS={"选区截图","静音","音量−","音量＋","Win"};
 static final String[] EXTRA_SYS={"sys.screenshot_window","sys.screenshot_full","sys.play_pause","sys.prev_track","sys.next_track","sys.alt_tab","sys.task_view","sys.show_desktop","sys.win_e","sys.win_left","sys.win_right","sys.win_up","sys.task_manager"};
 static final String[] EXTRA_EDIT={"edit.save","edit.undo","edit.redo","edit.find","edit.command_palette","edit.quick_open","edit.app_voice"};
 static final String[] CATEGORIES={"基础遥控","媒体与声音","窗口与系统","编辑器工具","软件与自定义"};
 static boolean quickCapture(String s){return "sys.screenshot_window".equals(s)||"sys.screenshot_full".equals(s);}
 static boolean capture(String s){return quickCapture(s)||"sys.screenshot".equals(s);}
 static boolean appVoice(String id){return "edit.app_voice".equals(id);}
 static boolean directOnly(String id){return capture(id)||appVoice(id);}
 static boolean motionAllowed(Tile t){if(t==null||t.type.equals("voice"))return false;for(String id:t.ids)if(directOnly(id))return false;return true;}
 static boolean originalSystem(String s){return Arrays.asList(SYS_IDS).contains(s);}
 static boolean fixedEditor(String s){return Arrays.asList(EXTRA_EDIT).contains(s);}
 static boolean media(String s){return Arrays.asList("sys.mute","sys.volume_down","sys.volume_up","sys.play_pause","sys.prev_track","sys.next_track").contains(s);}
 static boolean id(String s){return s!=null&&s.matches("[A-Za-z0-9_.-]{1,80}");}
 static boolean fixedSystem(String s){return originalSystem(s)||Arrays.asList(EXTRA_SYS).contains(s);}
 static final class Action {
  final String id,label,kind,displayName,icon;
  Action(String id,String label,String kind){this(id,label,kind,"","");}
  Action(String id,String label,String kind,String displayName,String icon){if(!Workbench.id(id)||label==null||label.trim().isEmpty()||label.length()>80||kind==null||!kind.matches("launch|key|mouse|system")||(kind.equals("system")&&!fixedSystem(id))||(id.startsWith("sys.")&&!kind.equals("system"))||(id.startsWith("edit.")&&(!fixedEditor(id)||!kind.equals("key"))))throw new IllegalArgumentException(UiLex.s("无效动作"));this.id=id;this.label=label;this.kind=kind;String name=displayName==null?"":displayName.replaceAll("[\\p{Cntrl}]","").trim();this.displayName=kind.equals("launch")&&!name.isEmpty()&&name.length()<=80?name:"";this.icon=kind.equals("launch")&&icon!=null&&icon.length()<=3000&&icon.matches("[A-Za-z0-9+/=]+")?icon:"";}
 }
 static final class Catalogue {
  final boolean available,sysEnabled,launchEnabled,editorEnabled;final Map<String,Action> actions=new LinkedHashMap<>();
  Catalogue(JSONObject j){available=j!=null&&Boolean.TRUE.equals(j.opt("ok"));sysEnabled=available&&Boolean.TRUE.equals(j.opt("sysEnabled"));launchEnabled=available&&Boolean.TRUE.equals(j.opt("launchEnabled"));editorEnabled=available&&Boolean.TRUE.equals(j.opt("editorEnabled"));JSONArray a=available?j.optJSONArray("actions"):null;if(a!=null)for(int i=0;i<a.length()&&i<120;i++){JSONObject x=a.optJSONObject(i);if(x==null)continue;try{Action o=new Action(x.optString("id",""),x.optString("label",""),x.optString("kind",""),x.optString("displayName",""),x.optString("icon",""));actions.putIfAbsent(o.id,o);}catch(IllegalArgumentException ignored){}}}
  boolean permitted(Tile t,boolean remote){if(!available||!t.type.equals("action"))return false;for(String id:t.ids){if(fixedSystem(id)){Action a=actions.get(id);if(t.ids.size()!=1||!sysEnabled||!originalSystem(id)&&(a==null||!a.kind.equals("system")))return false;continue;}Action a=actions.get(id);if(a==null||t.ids.size()>1&&!a.kind.equals("launch")||a.kind.equals("launch")&&!launchEnabled||!a.kind.equals("launch")&&(!remote||!editorEnabled))return false;}return true;}
 }
 static final class Tile {
  final String type,label;final List<String> ids;final int spanW,spanH;
  Tile(String type,String label,List<String> ids){this(type,label,ids,1,1);}
  Tile(String type,String label,List<String> ids,int w,int h){
   if(label==null||label.trim().isEmpty()||label.length()>40||ids==null)throw new IllegalArgumentException(UiLex.s("无效组件"));
   if(type.equals("voice")){if(!ids.isEmpty())throw new IllegalArgumentException(UiLex.s("无效语音组件"));}
   else if(type.equals("key")){if(ids.size()!=1||!Arrays.asList(KEY_IDS).contains(ids.get(0)))throw new IllegalArgumentException(UiLex.s("无效按键"));}
   else if(type.equals("action"))validateIds(ids);else throw new IllegalArgumentException(UiLex.s("未知组件"));
   this.type=type;this.label=label.trim();this.ids=Collections.unmodifiableList(new ArrayList<>(ids));spanW=w==2?2:1;spanH=h==2?2:1;
  }
  Tile withSpan(int w,int h){return new Tile(type,label,ids,w,h);}
  String spanLabel(){return spanW+"×"+spanH;}
  String identity(){return type+":"+String.join(",",ids);}
  JSONObject json()throws JSONException{return new JSONObject().put("type",type).put("label",label).put("ids",new JSONArray(ids)).put("spanW",spanW).put("spanH",spanH);}
 }
 static void validateIds(List<String> ids){if(ids==null||ids.isEmpty()||ids.size()>8)throw new IllegalArgumentException(UiLex.s("请选择1–8个动作"));Set<String> used=new HashSet<>();for(String id:ids)if(!id(id)||!used.add(id))throw new IllegalArgumentException(UiLex.s("动作标识无效或重复"));if(ids.size()>1)for(String id:ids)if(id.startsWith("sys.")||id.startsWith("edit."))throw new IllegalArgumentException(UiLex.s("固定快捷动作不可组合"));}
 static String name(Action a){String n=a.displayName.isEmpty()?a.label:a.displayName;if(a.displayName.isEmpty()&&a.kind.equals("launch")&&n.startsWith("打开 "))n=n.substring(3).trim();return n.isEmpty()?a.label:n;}
 static Action launch(Tile t,Catalogue c){if(!t.type.equals("action")||t.ids.size()!=1||c==null)return null;Action a=c.actions.get(t.ids.get(0));return a!=null&&a.kind.equals("launch")?a:null;}
 static String tileName(Tile t,Catalogue c){Action a=launch(t,c);if(a==null){if(UiLex.english&&t.ids.size()==1){String id=t.ids.get(0);if(id.equals("sys.win")&&t.label.equals("Win 键"))return "Win";if(id.equals("sys.screenshot")&&t.label.equals("截图选区"))return "Region capture";if(id.equals("sys.mute")&&t.label.equals("静音 / 取消"))return "Mute";if(id.equals("sys.volume_up")&&t.label.equals("音量 +"))return "Volume +";if(id.equals("sys.volume_down")&&t.label.equals("音量 −"))return "Volume −";if(id.equals("sys.play_pause")&&t.label.equals("播放 / 暂停"))return "Play / pause";if(id.equals("sys.prev_track")&&t.label.equals("上一首"))return "Previous track";if(id.equals("sys.next_track")&&t.label.equals("下一首"))return "Next track";if(id.equals("sys.alt_tab")&&t.label.equals("切换应用"))return "Switch app";if(id.equals("sys.win_left")&&t.label.equals("向左贴靠"))return "Snap left";if(id.equals("sys.win_right")&&t.label.equals("向右贴靠"))return "Snap right";if(id.equals("edit.save")&&t.label.equals("保存 Ctrl+S"))return "Save";if(id.equals("edit.undo")&&t.label.equals("撤销 Ctrl+Z"))return "Undo";if(id.equals("edit.redo")&&t.label.equals("重做 Ctrl+Y"))return "Redo";if(id.equals("edit.find")&&t.label.equals("查找 Ctrl+F"))return "Find";if(id.equals("edit.command_palette")&&t.label.equals("命令面板 Ctrl+Shift+P"))return "Command palette";if(id.equals("edit.quick_open")&&t.label.equals("快速打开 Ctrl+P"))return "Quick open";}
  if(t.type.equals("voice")||t.type.equals("key")||t.ids.size()==1&&(fixedSystem(t.ids.get(0))||fixedEditor(t.ids.get(0))))return UiLex.s(t.label);
  return t.label;}String canonical=a.label.length()>40?a.label.substring(0,40):a.label;if(t.label.equals(canonical)||t.label.equals(a.label)||t.label.equals("打开 "+name(a))||t.label.equals(name(a))){String n=name(a);return n.substring(0,Math.min(40,n.length()));}return t.label;}
 static int category(Tile t){if(t.type.equals("voice")||t.type.equals("key"))return 0;String key=t.ids.get(0);if(fixedSystem(key))return media(key)?1:2;if(fixedEditor(key))return 3;return 4;}
 static List<Tile> availableTiles(List<Tile> current,Catalogue catalogue,int category){
  List<Tile> out=new ArrayList<>();for(Tile t:defaults())if(category(t)==category&&!contains(current,t))out.add(t);
  for(Action a:catalogue.actions.values()){if(originalSystem(a.id))continue;String text=name(a);String label=text.length()>40?text.substring(0,40):text;Tile t=new Tile("action",label,Collections.singletonList(a.id));if(category(t)==category&&!contains(current,t)&&!contains(out,t))out.add(t);}
  return out;
 }
 static List<Tile> defaults(){List<Tile> l=new ArrayList<>();l.add(new Tile("voice","语音输入",Collections.emptyList()));for(int i=0;i<KEY_IDS.length;i++)l.add(new Tile("key",KEY_LABELS[i],Collections.singletonList(KEY_IDS[i])));for(int i=0;i<SYS_IDS.length;i++)l.add(new Tile("action",SYS_LABELS[i],Collections.singletonList(SYS_IDS[i])));return l;}
 static List<Tile> template91(){String[] ids={"up","","tab","down","escape","ctrl_c","enter","edit.app_voice","sys.screenshot_full","sys.win","sys.prev_track","sys.play_pause","sys.next_track","sys.mute","sys.volume_down","sys.volume_up"};
 String[] labels={"上一项","语音输入","Tab","下一项","Esc","停止","Enter","应用语音","全屏截图","Win","上一首","播放 / 暂停","下一首","静音","音量−","音量＋"};List<Tile> l=new ArrayList<>();for(int i=0;i<ids.length;i++){String id=ids[i];l.add(new Tile(id.isEmpty()?"voice":Arrays.asList(KEY_IDS).contains(id)?"key":"action",labels[i],id.isEmpty()?Collections.emptyList():Collections.singletonList(id),i==6?2:1,i==1?2:1));}return l;}
 static boolean isTemplate91(List<Tile> current){if(current==null||current.size()!=16)return false;List<Tile> defaults=template91();for(int i=0;i<current.size();i++){Tile a=current.get(i),b=defaults.get(i);if(!a.identity().equals(b.identity())||a.spanW!=b.spanW||a.spanH!=b.spanH)return false;}return true;}
 // PC-specific IDs and groups cannot be trusted on another PC; retain all ordinary
 // keys, system/editor tiles and their exact relative order, labels and dimensions.
 static List<Tile> genericLayout(List<Tile> source){List<Tile> out=new ArrayList<>();for(Tile t:source)if(!t.type.equals("action")||t.ids.size()==1&&(fixedSystem(t.ids.get(0))||fixedEditor(t.ids.get(0))))out.add(t);return out;}
 static List<Tile> savedOrTemplate(String json){return json==null?template91():load(json);}
 static boolean addAppVoice(List<Tile> tiles,Catalogue catalogue){if(!catalogue.available||!catalogue.actions.containsKey("edit.app_voice"))return false;return add(tiles,new Tile("action","应用语音",Collections.singletonList("edit.app_voice")));}
 static boolean supportsQuickCapture(Catalogue catalogue){return catalogue.available&&catalogue.actions.containsKey("sys.screenshot_window")&&catalogue.actions.containsKey("sys.screenshot_full");}
 static boolean migrateCapture(List<Tile> tiles,Catalogue catalogue){
  if(!supportsQuickCapture(catalogue))return false;
  int old=-1;boolean haveNew=false;for(int i=0;i<tiles.size();i++){Tile t=tiles.get(i);if(t.ids.size()!=1)continue;String id=t.ids.get(0);if("sys.screenshot".equals(id))old=i;if(quickCapture(id))haveNew=true;}
  if(old<0||haveNew)return false;
  Tile prev=tiles.get(old);tiles.set(old,new Tile("action","软件截图",Collections.singletonList("sys.screenshot_window"),prev.spanW,prev.spanH));
  if(tiles.size()<MAX_TILES)tiles.add(old+1,new Tile("action","全屏截图",Collections.singletonList("sys.screenshot_full")));
  return true;
 }
 static List<Tile> load(String json){if(json==null)return defaults();try{JSONArray a=new JSONArray(json);List<Tile> out=new ArrayList<>();for(int i=0;i<a.length()&&i<MAX_TILES;i++){JSONObject x=a.optJSONObject(i);if(x==null)continue;try{JSONArray q=x.getJSONArray("ids");List<String> ids=new ArrayList<>();for(int k=0;k<q.length()&&k<=8;k++){Object v=q.get(k);if(!(v instanceof String))throw new IllegalArgumentException();ids.add((String)v);}String label=x.getString("label");if(ids.size()==1&&"sys.screenshot".equals(ids.get(0))&&"截图".equals(label))label="选区截图";Tile t=new Tile(x.getString("type"),label,ids,x.optInt("spanW",1),x.optInt("spanH",1));if(!contains(out,t))out.add(t);}catch(Exception ignored){}}return out;}catch(Exception e){return defaults();}}
 static String save(List<Tile> l){JSONArray a=new JSONArray();for(Tile t:l)try{a.put(t.json());}catch(JSONException e){throw new IllegalArgumentException(e);}return a.toString();}
 static boolean contains(List<Tile> l,Tile t){for(Tile x:l)if(x.identity().equals(t.identity()))return true;return false;}
 static boolean add(List<Tile> l,Tile t){if(l.size()>=MAX_TILES||contains(l,t))return false;l.add(t);return true;}
 static boolean move(List<Tile> l,int from,int to){if(from==to||from<0||to<0||from>=l.size()||to>=l.size())return false;Tile t=l.remove(from);l.add(to,t);return true;}
 static Tile combination(String name,List<String> ids,Catalogue c){validateIds(ids);for(String id:ids){Action a=c.actions.get(id);if(a==null||!a.kind.equals("launch"))throw new IllegalArgumentException(UiLex.s("仅能组合电脑已配置的软件"));}return new Tile("action",name,ids);}
}
