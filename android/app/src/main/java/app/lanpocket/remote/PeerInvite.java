package app.lanpocket.remote;
import java.net.*;import java.io.*;import java.nio.charset.StandardCharsets;import javax.net.ssl.HttpsURLConnection;import org.json.JSONObject;
/** Exchanges a single user-provided invitation only over a verified TLS connection. */
final class PeerInvite {
 interface Opener{HttpsURLConnection open(LanApi.Config c,URL url)throws Exception;}
 static LanApi.Config exchange(String text,String id,String alias,Opener opener)throws Exception{
   if(text==null||text.length()>4096)throw new IOException("Invalid pairing information");JSONObject v=new JSONObject(text);if(v.getInt("v")!=91)throw new IOException("Invalid pairing information");
   String pin=v.getString("pin"),sid=v.getString("serverId"),code=v.getString("code"),name=alias.trim();
   if(sid.isEmpty()||sid.length()>128||name.isEmpty()||name.length()>48||name.matches("(?s).*\\p{Cntrl}.*")||code.isEmpty()||code.length()>256)throw new IOException("Invalid pairing information");
   LanApi.Config hint=new LanApi.Config(v.getString("host"),v.getInt("port"),"pair-request-only",pin,sid,id);if(!hint.secure())throw new IOException("Missing PC fingerprint");
   JSONObject body=new JSONObject().put("code",code).put("name",name).put("id",id);byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);
   HttpsURLConnection h=opener.open(hint,new URL("https",hint.host,hint.port,"/v91/pair"));h.setInstanceFollowRedirects(false);h.setConnectTimeout(3500);h.setReadTimeout(4500);h.setRequestMethod("POST");h.setDoOutput(true);h.setRequestProperty("Content-Type","application/json");h.setFixedLengthStreamingMode(bytes.length);
   try{try(OutputStream out=h.getOutputStream()){out.write(bytes);}if(h.getResponseCode()!=200)throw new IOException(UiLex.english?"Pairing rejected. Check the code and available slots.":"配对未通过，请检查配对码和设备名额。");JSONObject j=read(h.getInputStream());
   if(!j.optBoolean("ok")||!sid.equals(j.getString("serverId"))||!id.equals(j.getString("id")))throw new IOException("Unexpected PC response");
   LanApi.Config c=new LanApi.Config(hint.host,hint.port,j.getString("token"),pin,sid,id);return c;}finally{h.disconnect();}
 }
 static JSONObject read(InputStream raw)throws Exception{try(InputStream in=raw;ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[512];int n;while((n=in.read(b))!=-1){if(out.size()+n>8192)throw new IOException("Invalid response size");out.write(b,0,n);}return new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));}}
 private PeerInvite(){}
}
