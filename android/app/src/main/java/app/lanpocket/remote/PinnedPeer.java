package app.lanpocket.remote;

import java.net.*;
import java.security.*;
import java.security.cert.*;
import javax.net.ssl.*;
import java.io.*;

/** Trust only the SPKI fingerprint supplied on the paired computer. The identity is
 * independent of IP or DNS, so a DHCP move never relaxes trust for any TLS connection. */
final class PinnedPeer {
 static byte[] decodePin(String value) throws GeneralSecurityException {
   if(value==null)throw new GeneralSecurityException("Missing PC fingerprint");
   String s=value.replace(":","").trim();
   if(s.matches("(?i)[0-9a-f]{64}")){byte[] out=new byte[32];for(int i=0;i<32;i++)out[i]=(byte)Integer.parseInt(s.substring(2*i,2*i+2),16);return out;}
   if(s.startsWith("sha256/"))s=s.substring(7);
   try{byte[] b=java.util.Base64.getDecoder().decode(s);if(b.length==32)return b;}catch(IllegalArgumentException ignored){}
   throw new GeneralSecurityException("Invalid PC fingerprint");
 }
 static boolean matches(java.security.cert.Certificate cert,byte[] pin) throws GeneralSecurityException {
   if(!(cert instanceof X509Certificate))return false;
   ((X509Certificate)cert).checkValidity();
   return MessageDigest.isEqual(pin,MessageDigest.getInstance("SHA-256").digest(cert.getPublicKey().getEncoded()));
 }
 private static final java.util.LinkedHashMap<String,PinSession> SESSIONS=new java.util.LinkedHashMap<>(8,.75f,true);
 private static final class PinSession {
  final SSLSocketFactory socketFactory;final HostnameVerifier verifier;
  PinSession(byte[] pin)throws GeneralSecurityException {
   X509TrustManager trust=new X509TrustManager(){
    public void checkClientTrusted(X509Certificate[] c,String a)throws CertificateException{throw new CertificateException("not a client trust manager");}
    public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
    public void checkServerTrusted(X509Certificate[] c,String a)throws CertificateException{try{if(c!=null&&c.length>0&&matches(c[0],pin))return;}catch(GeneralSecurityException e){throw new CertificateException(e);}throw new CertificateException("Unexpected PC identity");}
   };
   SSLContext ssl=SSLContext.getInstance("TLS");ssl.init(null,new TrustManager[]{trust},null);socketFactory=ssl.getSocketFactory();
   verifier=(hostname,session)->{try{return matches(session.getPeerCertificates()[0],pin);}catch(Exception e){return false;}};
  }
 }
 private static synchronized PinSession pinnedSession(String fingerprint)throws GeneralSecurityException{
  byte[] pin=decodePin(fingerprint);String key=java.util.Base64.getEncoder().encodeToString(pin);PinSession session=SESSIONS.get(key);
  if(session==null){session=new PinSession(pin);SESSIONS.put(key,session);if(SESSIONS.size()>4)SESSIONS.remove(SESSIONS.keySet().iterator().next());}
  return session;
 }
 static void configure(HttpsURLConnection h,String fingerprint)throws GeneralSecurityException{
  PinSession pinned=pinnedSession(fingerprint);h.setSSLSocketFactory(pinned.socketFactory);h.setHostnameVerifier(pinned.verifier);h.setInstanceFollowRedirects(false);h.setUseCaches(false);
 }
 private PinnedPeer(){}
}
