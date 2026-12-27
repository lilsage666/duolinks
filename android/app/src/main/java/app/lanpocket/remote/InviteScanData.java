package app.lanpocket.remote;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.ReaderException;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import java.io.IOException;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** QR content is untrusted. Never launch an URI or perform networking here. */
final class InviteScanData {
 static final int MAX_TEXT=1024, MAX_PIXELS=2073600;
 private static final Pattern FIELD=Pattern.compile("\\s*\\\"(v|host|port|serverId|pin|code)\\\"\\s*:\\s*(?:\\\"([A-Za-z0-9./_+=-]{1,256})\\\"|([0-9]{1,5}))\\s*");
 final String text,host,serverId,pin;
 final int port;
 private InviteScanData(String text,String host,int port,String sid,String pin){this.text=text;this.host=host;this.port=port;serverId=sid;this.pin=pin;}
 static InviteScanData parse(String raw)throws Exception{
  if(raw==null||raw.length()>MAX_TEXT)throw new IOException("Invalid PC QR");
  String text=raw.trim();
  if(text.length()<2||text.charAt(0)!='{'||text.charAt(text.length()-1)!='}')throw new IOException("Invalid PC QR");
  Map<String,String> values=new HashMap<>();int i=1,end=text.length()-1;
  while(i<end){
   Matcher m=FIELD.matcher(text).region(i,end);
   if(!m.lookingAt())throw new IOException("Invalid PC QR");
   String k=m.group(1),v=m.group(2),n=m.group(3);
   if((k.equals("v")||k.equals("port"))?n==null:v==null)throw new IOException("Invalid PC QR");
   if(values.put(k,v!=null?v:n)!=null)throw new IOException("Invalid PC QR");
   i=m.end();
   if(i==end)break;
   if(text.charAt(i++)!=','||i==end)throw new IOException("Invalid PC QR");
  }
  if(values.size()!=6||!"91".equals(values.get("v")))throw new IOException("Invalid PC QR");
  String host=values.get("host"),sid=values.get("serverId"),pin=values.get("pin"),code=values.get("code");
  if(sid==null||!sid.matches("[0-9a-f]{32}")||pin==null||!pin.matches("sha256/[A-Za-z0-9+/]{43}=")||code==null||!code.matches("[A-Za-z0-9_-]{43}"))throw new IOException("Invalid PC QR");
  byte[] pk=Base64.getDecoder().decode(pin.substring(7)),nonce=Base64.getUrlDecoder().decode(code);
  if(pk.length!=32||nonce.length!=32||!Base64.getEncoder().encodeToString(pk).equals(pin.substring(7))||!Base64.getUrlEncoder().withoutPadding().encodeToString(nonce).equals(code))throw new IOException("Invalid PC QR");
  int port=Integer.parseInt(values.get("port"));if(!Integer.toString(port).equals(values.get("port")))throw new IOException("Invalid PC QR");
  // Share the actual paired endpoint's validation (RFC1918 and supported CGNAT).
  LanApi.Config cfg=new LanApi.Config(host,port,"pair-request-only",pin,sid,"");
  if(!cfg.host.equals(host)||!cfg.secure())throw new IOException("Invalid PC QR");
  return new InviteScanData(text,host,port,sid,pin);
 }
 /** Prefer centered framing, then the entire visible preview to retain forgiving scanning. */
 static String decodeGuided(byte[] frame,int w,int h)throws ReaderException {
  if(frame==null||w<=0||h<=0||(long)w*h>MAX_PIXELS||frame.length<(long)w*h)return null;
  int[] roi=ScanPreviewGeometry.crop(w,h);
  try{PlanarYUVLuminanceSource lum=new PlanarYUVLuminanceSource(frame,w,h,roi[0],roi[1],roi[2],roi[3],false);return new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(lum))).getText();}catch(ReaderException missed){return decode(frame,w,h);}
 }
 static String decode(byte[] frame,int w,int h)throws ReaderException {
  if(frame==null||w<=0||h<=0||(long)w*h>MAX_PIXELS||frame.length<(long)w*h)return null;
  PlanarYUVLuminanceSource lum=new PlanarYUVLuminanceSource(frame,w,h,0,0,w,h,false);
  QRCodeReader reader=new QRCodeReader();
  return reader.decode(new BinaryBitmap(new HybridBinarizer(lum))).getText();
 }
}
