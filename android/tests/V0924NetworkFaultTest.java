package app.lanpocket.remote;
import java.io.*;import java.net.*;import java.nio.charset.StandardCharsets;import java.security.*;import javax.net.ssl.*;import com.sun.net.httpserver.*;import java.util.concurrent.*;import java.util.concurrent.atomic.*;
/** Real Java TLS server with test key, no user endpoint or credentials. */
public final class V0924NetworkFaultTest{
 static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
 static HttpsServer server(SSLContext tls,AtomicInteger statuses,AtomicInteger keys,boolean dropKey)throws Exception{
  HttpsServer s=HttpsServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(),0),0);s.setHttpsConfigurator(new HttpsConfigurator(tls));
  s.createContext("/v1/status",x->{try{statuses.incrementAndGet();byte[] b="{\"ok\":true,\"deviceV91\":{\"id\":\"one\"}}".getBytes(StandardCharsets.UTF_8);x.sendResponseHeaders(200,b.length);x.getResponseBody().write(b);}finally{x.close();}});
  s.createContext("/v1/key",x->{try{keys.incrementAndGet();x.getRequestBody().readAllBytes();if(!dropKey){byte[] b="{\"ok\":true}".getBytes(StandardCharsets.UTF_8);x.sendResponseHeaders(200,b.length);x.getResponseBody().write(b);}}finally{x.close();}});
  s.start();return s;
 }
 public static void main(String[] args)throws Exception {
  KeyStore ks=KeyStore.getInstance("PKCS12");try(InputStream in=new FileInputStream(args[0])){ks.load(in,"test-fixture".toCharArray());}
  String pin=java.util.Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(ks.getCertificate("fixture").getPublicKey().getEncoded()));
  KeyManagerFactory km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());km.init(ks,"test-fixture".toCharArray());SSLContext ssl=SSLContext.getInstance("TLS");ssl.init(km.getKeyManagers(),null,null);
  AtomicInteger statuses=new AtomicInteger(),keys=new AtomicInteger(),port=new AtomicInteger();AtomicReference<SSLSocketFactory> factory=new AtomicReference<>();AtomicReference<HostnameVerifier> verifier=new AtomicReference<>();
  HttpsServer first=server(ssl,statuses,keys,true),second=server(ssl,statuses,keys,false);port.set(first.getAddress().getPort());
  ExecutorService worker=Executors.newSingleThreadExecutor();ReconnectCoordinator<String> coord=new ReconnectCoordinator<>(worker,System::currentTimeMillis,String::equals);CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1),done=new CountDownLatch(1);AtomicInteger attempts=new AtomicInteger();AtomicBoolean consent=new AtomicBoolean(true);
  LanApi.Config cfg=new LanApi.Config("100.64.1.1",8766,"dddddddddddddddddddd",pin,"server","one");
  LanApi.Opener opener=u->{HttpsURLConnection h=(HttpsURLConnection)new URL("https","127.0.0.1",port.get(),u.getFile()).openConnection(Proxy.NO_PROXY);try{PinnedPeer.configure(h,pin);}catch(Exception e){throw new IOException(e);}SSLSocketFactory previous=factory.getAndSet(h.getSSLSocketFactory());HostnameVerifier v=verifier.getAndSet(h.getHostnameVerifier());if(previous!=null)check(previous==h.getSSLSocketFactory(),"same-pin TLS factory not reused");if(v!=null)check(v==h.getHostnameVerifier(),"same-pin verifier not reused");return h;};
  try{
   LanApi api=new LanApi(cfg,opener).guarded(consent::get).recoverWith(()->coord.request("peer",consent::get,lease->{attempts.incrementAndGet();entered.countDown();try{release.await(3,TimeUnit.SECONDS);if(!lease.getAsBoolean())return false;port.set(second.getAddress().getPort());new LanApi(cfg,opener).guarded(lease).status();return true;}catch(Exception e){throw new IllegalStateException(e);}finally{done.countDown();}}));
   api.status();api.status();check(statuses.get()==2,"status");
   System.out.println("PASS same-pin TLS factory + verifier reused in real requests");
   long start=System.nanoTime();try{api.key("enter");throw new AssertionError("expected lost response");}catch(IOException expected){}
   long elapsed=(System.nanoTime()-start)/1000000;check(elapsed<1000,"request blocked by discovery: "+elapsed);
   check(entered.await(1,TimeUnit.SECONDS),"no recovery");check(keys.get()==1,"ambiguous key sent once only");check(!coord.request("peer",consent::get,lease->{attempts.incrementAndGet();return false;}),"parallel recovery failed single-flight");
   release.countDown();check(done.await(6,TimeUnit.SECONDS),"recovery did not finish");check(attempts.get()==1,"one worker");api.status();check(keys.get()==1,"recovery replayed old key");api.key("enter");check(keys.get()==2,"new explicit key not sent");System.out.println("PASS dropped response: original key once; asynchronous route recovery; fresh status/open; next explicit key once; caller "+elapsed+"ms");
   // Wrong fingerprint must not send credentials to server.
   int before=statuses.get();String wrong=java.util.Base64.getEncoder().encodeToString(new byte[32]);LanApi.Config bad=new LanApi.Config("100.64.1.1",8766,"dddddddddddddddddddd",wrong,"server","one");
   LanApi forged=new LanApi(bad,u->{HttpsURLConnection h=(HttpsURLConnection)new URL("https","127.0.0.1",port.get(),u.getFile()).openConnection(Proxy.NO_PROXY);try{PinnedPeer.configure(h,wrong);}catch(Exception e){throw new IOException(e);}check(h.getSSLSocketFactory()!=factory.get(),"different pin cache isolation");return h;});
   try{forged.status();throw new AssertionError("wrong pin allowed");}catch(SSLHandshakeException expected){}check(statuses.get()==before,"wrong pin received HTTP");System.out.println("PASS wrong-pin no HTTP, distinct cached TLS factory");
   // A later health ACK or revoked consent invalidates an ongoing route attempt, even before backoff.
   CountDownLatch started=new CountDownLatch(1),go=new CountDownLatch(1);AtomicBoolean committed=new AtomicBoolean();coord.healthy("peer");check(coord.request("peer",consent::get,lease->{started.countDown();try{go.await();}catch(Exception e){}committed.set(lease.getAsBoolean());return false;}),"new attempt");
   check(started.await(2,TimeUnit.SECONDS),"start");coord.healthy("peer");go.countDown();worker.submit(()->{}).get(3,TimeUnit.SECONDS);check(!committed.get(),"health ACK must cancel stale discovery");
   CountDownLatch active=new CountDownLatch(1),cancel=new CountDownLatch(1);check(coord.request("peer",consent::get,lease->{active.countDown();try{cancel.await();}catch(Exception e){}committed.set(lease.getAsBoolean());return false;}),"revocation case starts");check(active.await(2,TimeUnit.SECONDS),"active");consent.set(false);cancel.countDown();worker.submit(()->{}).get(3,TimeUnit.SECONDS);check(!committed.get(),"revocation must cancel old route");check(coord.request("new-peer",()->true,lease->true),"new identity independent backoff");worker.submit(()->{}).get(3,TimeUnit.SECONDS);System.out.println("PASS healthy/current identity and consent cancel stale route; new peer not blocked by old backoff");
  }finally{release.countDown();worker.shutdownNow();first.stop(0);second.stop(0);}
 }
}
