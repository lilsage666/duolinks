package app.lanpocket.remote;
import java.nio.file.*;
import java.util.Base64;
import org.json.JSONObject;

public final class V0915PairScanTest{
 static int assertions;
 static void check(boolean b,String m){assertions++;if(!b)throw new AssertionError(m);}
 static void reject(String s){boolean failed=false;try{InviteScanData.parse(s);}catch(Exception expected){failed=true;}check(failed,"invalid invite accepted");}
 public static void main(String[] args)throws Exception{
  JSONObject fixture=new JSONObject(new String(Files.readAllBytes(Paths.get(args[0],"pair-v91.json")),java.nio.charset.StandardCharsets.UTF_8));int n=fixture.getInt("width");byte[] original=Files.readAllBytes(Paths.get(args[0],"pair-v91.y"));String text=fixture.getString("text");
  byte[] pixels=original;
  for(int turn=0;turn<4;turn++){
   String decoded=InviteScanData.decode(pixels,n,n);
   check(text.equals(decoded),"exact PC QR decoded angle "+turn);
   InviteScanData parsed=InviteScanData.parse(decoded);
   check(parsed.host.equals("192.168.31.42")&&parsed.port==8766&&parsed.serverId.equals("00112233445566778899aabbccddeeff"),"PC identity");
   byte[] rotated=new byte[n*n];for(int y=0;y<n;y++)for(int x=0;x<n;x++)rotated[x*n+(n-1-y)]=pixels[y*n+x];pixels=rotated;
  }
  reject("https://example.com");reject("{}");reject(text.replace("192.168.31.42","8.8.8.8"));reject(text.replace("192.168.31.42","127.0.0.1"));reject(text.replace("\"v\":91","\"v\":90"));reject(text.replace("\"v\":91","\"v\":\"91\""));reject(text.replace("\"v\":91","\"v\":91,\"v\":91"));reject(text.replace("\"v\":91","\"v\":91,\"x\":1"));reject(text.replace("8766","65536"));reject(text.replace("sha256/","md5/"));reject(text.replace("00112233445566778899aabbccddeeff","123"));reject(text.replace("\"code\":\"","\"code\":\"invalid"));reject(text+"{}");
  check(InviteScanData.parse(text.replace("192.168.31.42","100.64.0.1")).host.equals("100.64.0.1"),"explicit overlay");
  check(InviteScanData.decode(new byte[4],4000,4000)==null,"bound image size");
  check(InviteScanData.decode(new byte[4],10,10)==null,"bound short frame");
  boolean blank=false;try{byte[] b=new byte[n*n];InviteScanData.decode(b,n,n);}catch(com.google.zxing.ReaderException ignored){blank=true;}check(blank,"blank must not decode");
  System.out.println("PC QR decode and strict invitation parsing: "+assertions+" assertions PASS");
 }
}
