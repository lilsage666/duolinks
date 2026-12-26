package app.lanpocket.remote;
import org.json.*;
public class V39p1PresenceTest{
 static int n;static void ok(boolean yes,String m){if(!yes)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 public static void main(String[] args)throws Exception{
  PresenceProtocol.State bg=PresenceProtocol.State.background(true,false,true,false);ok(bg.awayCandidate&&bg.motion.equals("unknown"),"stationary no motion, immediate eligible");
  ok(bg.json().length()==5&&bg.json().getBoolean("awayCandidate"),"same protocol shape without fake held or other app info");
  for(boolean[] x:new boolean[][]{{false,false,true,false},{true,true,true,false},{true,false,false,false},{true,false,true,true}}){PresenceProtocol.State s=PresenceProtocol.State.background(x[0],x[1],x[2],x[3]);ok(!s.awayCandidate,"permission foreground screen or lock veto");}
  PresenceProtocol.Cadence c=new PresenceProtocol.Cadence();int count=0;for(int sec=0;sec<=65;sec++){if(c.send(bg,sec*1000L)){count++;c.ack(bg,sec*1000L);}}ok(count==22,"22 3s heartbeats across 65 seconds without movement");
  ok(c.send(PresenceProtocol.State.background(true,true,true,false),65001),"foreground clears immediately");
  ok(c.send(PresenceProtocol.State.background(true,false,true,true),65001),"lock clears immediately");
  ok(c.send(PresenceProtocol.State.background(true,false,false,false),65001),"screen off clears immediately");
  ok(c.send(PresenceProtocol.State.background(false,false,true,false),65001),"user stop clears immediately");
  ok(!new PresenceProtocol.Status(new JSONObject()).backgroundOnly&&new PresenceProtocol.Status(new JSONObject().put("presenceBackgroundOnly",true)).backgroundOnly,"old PC capability distinct");
  ok(!DailyStats.candidate(true,false,true,false,false,"unknown"),"statistics retains independent conservative held policy");
  System.out.println("TOTAL "+n+" PASS");
 }
}
