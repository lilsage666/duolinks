package app.lanpocket.remote;
import android.app.Application;import android.content.Context;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;
import java.util.*;import java.util.concurrent.atomic.*;import java.io.*;import java.net.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V0915IdentityNative {
 @Test public void legacyMissingOrRevokedCannotOpenNetwork()throws Exception{
  Context c=RuntimeEnvironment.getApplication();Pair.prefs(c).edit().clear().commit();LanApi.Config cfg=new LanApi.Config("192.168.1.50",8765,"old-auth-key-1234");
  try{Pair.api(c,cfg).key("enter");Assert.fail("Unbound legacy credentials accepted");}catch(LanApi.Cancelled expected){}
  Pair.prefs(c).edit().putBoolean("auth_invalid",true).commit();try{Pair.api(c,cfg).key("enter");Assert.fail("Revoked legacy credentials accepted");}catch(LanApi.Cancelled expected){}
 }
 @Test public void midflightCancellationPreventsBodyAndNoRetry()throws Exception{
  LanApi.Config cfg=new LanApi.Config("192.168.1.50",8765,"test-token-123456");
  AtomicBoolean allowed=new AtomicBoolean(true);AtomicInteger opened=new AtomicInteger(),writes=new AtomicInteger(),recover=new AtomicInteger();
  LanApi api=new LanApi(cfg,u->{opened.incrementAndGet();return new HttpURLConnection(u){public void connect(){} public void disconnect(){} public boolean usingProxy(){return false;} public OutputStream getOutputStream(){allowed.set(false);return new OutputStream(){public void write(int v){writes.incrementAndGet();}};} public int getResponseCode(){return 200;}};}).guarded(allowed::get).recoverWith(recover::incrementAndGet);
  try{api.key("enter");Assert.fail();}catch(LanApi.Cancelled expected){}
  Assert.assertEquals(1,opened.get());Assert.assertEquals(0,writes.get());Assert.assertEquals(0,recover.get());
 }
 @Test public void differentPcStripsOnlyPcSpecificTilesAndSamePcTokenRollPreserves()throws Exception{
  List<Workbench.Tile> t=new ArrayList<>();t.add(new Workbench.Tile("key","Enter",Collections.singletonList("enter"),2,1));t.add(new Workbench.Tile("action","App",Collections.singletonList("app-ab"),1,2));t.add(new Workbench.Tile("action","Group",Arrays.asList("app-ab","app-cd"),2,2));t.add(new Workbench.Tile("action","Volume",Collections.singletonList("sys.volume_up"),1,2));t.add(new Workbench.Tile("voice","Voice",Collections.emptyList(),2,2));
  List<Workbench.Tile> generic=Workbench.genericLayout(t);Assert.assertEquals(Arrays.asList(t.get(0),t.get(3),t.get(4)),generic);Assert.assertEquals(2,generic.get(0).spanW);Assert.assertEquals(2,generic.get(2).spanH);
  String pin="AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=";LanApi.Config a=new LanApi.Config("192.168.1.50",8766,"test-token-123456",pin,"server1","device1"),b=new LanApi.Config("100.64.1.2",8766,"new-token-1234567",pin,"server1","device1"),c=new LanApi.Config("100.64.1.2",8766,"new-token-1234567",pin,"server2","device1");
  Assert.assertTrue(Pair.samePeer(a,b));Assert.assertFalse(Pair.same(a,b));Assert.assertFalse(Pair.samePeer(a,c));Assert.assertFalse(Pair.samePeer(new LanApi.Config("192.168.1.50",8765,"legacy-token-1234"),a));
 }
}
