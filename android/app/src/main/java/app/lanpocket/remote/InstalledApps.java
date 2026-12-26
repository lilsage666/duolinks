package app.lanpocket.remote;
import java.util.*;
import org.json.*;
/** Read-only catalogue with opaque server candidates, never executable paths or arguments. */
final class InstalledApps {
 static final int LIMIT=30;
 static boolean opaque(String s){return s!=null&&s.matches("[A-Za-z0-9_.-]{1,128}");}
 static String label(String s){if(s==null)return "";return s.replaceAll("[\\p{Cntrl}]","").trim();}
 static boolean support(JSONObject j){return j!=null&&Boolean.TRUE.equals(j.opt("appCatalogSupported"));}
 static boolean allowed(JSONObject j){return support(j)&&Boolean.TRUE.equals(j.opt("appCatalogEnabled"));}
 static final class Item {
  final String id,label,icon,actionId;final boolean added,available;
  Item(JSONObject j){id=j.optString("id","");label=InstalledApps.label(j.optString("label",""));if(!opaque(id)||label.isEmpty()||label.length()>160)throw new IllegalArgumentException(UiLex.s("无效应用"));added=Boolean.TRUE.equals(j.opt("added"));available=Boolean.TRUE.equals(j.opt("available"));String a=j.optString("actionId","");actionId=Workbench.id(a)&&!a.startsWith("sys.")&&!a.startsWith("edit.")?a:"";String im=j.optString("icon","");icon=im.length()<=16384&&im.matches("[A-Za-z0-9+/=]*")?im:"";}
 }
 static final class Page {
  final String revision;final List<Item> items;final int next,total;final boolean loading;
  Page(JSONObject j,int offset)throws JSONException{if(!Boolean.TRUE.equals(j.opt("ok"))||!Boolean.TRUE.equals(j.opt("enabled")))throw new IllegalArgumentException(UiLex.s("电脑未授权应用目录"));revision=j.optString("revision","");loading=Boolean.TRUE.equals(j.opt("loading"));if(!opaque(revision)&&!(loading&&revision.isEmpty()))throw new IllegalArgumentException(UiLex.s("应用目录版本无效"));JSONArray list=j.getJSONArray("items");if(list.length()>LIMIT)throw new IllegalArgumentException(UiLex.s("应用目录响应过大"));LinkedHashMap<String,Item> out=new LinkedHashMap<>();for(int n=0;n<list.length();n++){Item i=new Item(list.getJSONObject(n));out.putIfAbsent(i.id,i);}items=Collections.unmodifiableList(new ArrayList<>(out.values()));total=j.getInt("total");next=j.isNull("nextOffset")?-1:j.getInt("nextOffset");if(total<0||total>100000||offset<0||next!=-1&&(next<=offset||next>total||next>100000))throw new IllegalArgumentException(UiLex.s("应用目录分页无效"));}
 }
 static Workbench.Action action(JSONObject reply)throws JSONException{if(!Boolean.TRUE.equals(reply.opt("ok")))throw new IllegalArgumentException(UiLex.s("电脑未确认登记"));JSONObject a=reply.getJSONObject("action");String id=a.getString("id");if(id.startsWith("sys.")||id.startsWith("edit.")||!"launch".equals(a.getString("kind")))throw new IllegalArgumentException(UiLex.s("登记结果无效"));return new Workbench.Action(id,label(a.getString("label")),"launch",a.optString("displayName",""),a.optString("icon",""));}
 static Workbench.Tile tile(Workbench.Action a){if(!"launch".equals(a.kind))throw new IllegalArgumentException(UiLex.s("非应用动作"));return new Workbench.Tile("action",Workbench.name(a).substring(0,Math.min(40,Workbench.name(a).length())),Collections.singletonList(a.id));}
 static JSONObject selection(String id,String rev)throws JSONException{if(!opaque(id)||!opaque(rev))throw new IllegalArgumentException(UiLex.s("应用目录标识无效"));return new JSONObject().put("id",id).put("revision",rev);}
}
