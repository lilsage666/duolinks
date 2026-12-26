package app.lanpocket.remote;
import java.util.*;
public class V35p3ShakeTest{
 static int n;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 static final Set<String> SHAKE=Collections.singleton("shake"),OLD=new HashSet<>(Arrays.asList("left","right","forward","back","face_down","face_up"));
 static String p(GestureEngine e,double x,long t,Set<String> ids,boolean allowed){return e.acceleration(x,0,0,t,ids,allowed);}
 public static void main(String[] args){
  ok(GestureEngine.IDS.length==1&&GestureEngine.IDS[0].equals("shake")&&GestureEngine.LABELS[0].equals("摇一摇"),"only shake exposed");
  GestureEngine e=new GestureEngine();ok(p(e,28,100,SHAKE,true)==null,"one impulse insufficient");ok(p(e,28,220,SHAKE,true)==null,"held peak never rearm");p(e,9,240,SHAKE,true);ok("shake".equals(p(e,28,320,SHAKE,true)),"two peaks dispatch once");
  p(e,9,350,SHAKE,true);p(e,28,450,SHAKE,true);p(e,9,500,SHAKE,true);ok(p(e,28,570,SHAKE,true)==null,"cooldown prevents repeat");
  e.reset();p(e,28,3400,SHAKE,true);p(e,9,3450,SHAKE,true);ok("shake".equals(p(e,28,3550,SHAKE,true)),"valid after 3 seconds and fresh rearm");
  GestureEngine bad=new GestureEngine();p(bad,28,100,OLD,true);p(bad,9,150,OLD,true);ok(p(bad,28,220,OLD,true)==null,"retired actions in old preference cannot trigger");
  GestureEngine protectedState=new GestureEngine();p(protectedState,28,100,SHAKE,true);p(protectedState,9,150,SHAKE,false);ok(p(protectedState,28,220,SHAKE,true)==null,"protected state clears old impulse");
  p(protectedState,9,250,SHAKE,true);ok("shake".equals(p(protectedState,28,340,SHAKE,true)),"fresh sequence after gate");
  GestureEngine stale=new GestureEngine();p(stale,28,100,SHAKE,true);p(stale,9,150,SHAKE,true);ok(p(stale,28,1200,SHAKE,true)==null,"stale partial sample no dispatch");
  GestureEngine invalid=new GestureEngine();p(invalid,28,100,SHAKE,true);p(invalid,Double.NaN,150,SHAKE,true);ok(p(invalid,28,220,SHAKE,true)==null,"invalid sensor resets impulse");
  GestureEngine tooFast=new GestureEngine();p(tooFast,28,100,SHAKE,true);p(tooFast,9,130,SHAKE,true);ok(p(tooFast,28,160,SHAKE,true)==null,"peak interval under90ms rejected");
  ok(p(new GestureEngine(),28,100,Collections.emptySet(),true)==null,"disabled shake no dispatch");
  System.out.println("TOTAL "+n+" PASS");
 }
}
