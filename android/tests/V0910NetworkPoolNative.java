package app.lanpocket.remote;
import android.net.*;import java.util.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.shadows.ShadowNetwork;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=android.app.Application.class)
public class V0910NetworkPoolNative {
 @Test public void equalNetworkHandlesRetainOneObjectUntilRouteLoss() {
  Network a=ShadowNetwork.newInstance(420),b=ShadowNetwork.newInstance(420),c=ShadowNetwork.newInstance(421);
  Assert.assertNotSame(a,b);Assert.assertEquals(a,b);
  LinkProperties p=new LinkProperties();p.setInterfaceName("test0");LinkProperties q=new LinkProperties();q.setInterfaceName("test1");
  PeerNetwork.linkLost(a);PeerNetwork.linkLost(c);
  Assert.assertSame(a,PeerNetwork.stable(a,new Network[]{a,c},p));
  for(int i=0;i<100;i++){Network fresh=ShadowNetwork.newInstance(420);Assert.assertSame(a,PeerNetwork.stable(fresh,new Network[]{fresh,c},p));}
  Assert.assertSame(c,PeerNetwork.stable(c,new Network[]{b,c},p));
  PeerNetwork.linkUpdated(b,p);Assert.assertSame(a,PeerNetwork.stable(b,new Network[]{b,c},p));
  PeerNetwork.linkUpdated(b,q);Assert.assertSame(b,PeerNetwork.stable(b,new Network[]{b,c},q));
  PeerNetwork.linkLost(b);Assert.assertSame(a,PeerNetwork.stable(a,new Network[]{a,c},q));
  PeerNetwork.stable(c,new Network[]{c},p);Assert.assertSame(b,PeerNetwork.stable(b,new Network[]{b,c},q));
 }
 @Test public void healthNeverMistakesAuthOrHardFailureForConfirmed() {
  LinkHealth h=new LinkHealth();long t=100000L;
  h.failed(LinkHealth.Code.TIMEOUT);Assert.assertTrue(h.confirming(t,t-1000,0));
  h.failed(LinkHealth.Code.TIMEOUT);Assert.assertFalse(h.confirming(t,t-1000,0));Assert.assertTrue(h.confirming(t,0,t-1000));
  h.failed(LinkHealth.Code.AUTH);Assert.assertFalse(h.confirming(t,t-1000,t-1000));
  h.failed(LinkHealth.Code.TLS);Assert.assertFalse(h.confirming(t,t-1000,t-1000));
  Assert.assertTrue(h.recovered());Assert.assertEquals(0,h.failures());Assert.assertFalse(h.confirming(t,t-1000,t-1000));
  DeviceCompatibility.event("STATUS_TIMEOUT");DeviceCompatibility.event("STATUS_TIMEOUT");DeviceCompatibility.event("fake secret address 192.168.1.100");
  String events=DeviceCompatibility.recentEvents();Assert.assertTrue(events.contains("STATUS_TIMEOUT (2,"));Assert.assertFalse(events.contains("192.168"));
 }
}
