package app.lanpocket.remote;
import java.util.*;
public class V14GestureTest{
 static final Set<String> ALL=new HashSet<>(Arrays.asList(GestureEngine.IDS));
 static int n;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 static String pose(GestureEngine e,double dx,double dy,long t,boolean allow,Set<String> ids){double x=Math.sin(Math.toRadians(dx)),y=Math.sin(Math.toRadians(dy)),z=Math.sqrt(Math.max(0,1-x*x-y*y));return e.gravity(x,y,z,t,ids,allow);}
 public static void main(String[] args){
  GestureEngine e=new GestureEngine();ok(!e.hasNeutral(),"no fabricated neutral");ok(!e.calibrate(0,0,0),"missing/zero sensor cannot calibrate");ok(!e.calibrate(1,0,0),"sideways neutral degeneracy rejected");ok(e.calibrate(0,0,1),"explicit valid neutral");
  pose(e,0,0,0,true,ALL);ok(pose(e,35,0,100,true,ALL)==null&&pose(e,35,0,499,true,ALL)==null,"tilt must remain continuously 400ms");ok("right".equals(pose(e,35,0,500,true,ALL)),"right tilt after dwell");
  ok(pose(e,35,0,900,true,ALL)==null&&pose(e,35,0,1600,true,ALL)==null,"holding never repeats");
  pose(e,20,0,1800,true,ALL);pose(e,-35,0,1900,true,ALL);ok(pose(e,-35,0,2300,true,ALL)==null,"without neutral return alternate tilt does not rearm");
  pose(e,0,0,2400,true,ALL);pose(e,-35,0,2500,true,ALL);ok(pose(e,-35,0,2900,true,ALL)==null,"global 3s cooldown blocks other tilt");
  pose(e,0,0,3300,true,ALL);pose(e,-35,0,3500,true,ALL);ok("left".equals(pose(e,-35,0,3900,true,ALL)),"left tilt after neutral and cooldown");
  GestureEngine d=new GestureEngine();d.calibrate(0,0,1);pose(d,0,0,0,true,ALL);pose(d,32,18,100,true,ALL);ok("right".equals(pose(d,32,18,550,true,ALL)),"combined axis chooses stronger direction only");
  GestureEngine f=new GestureEngine();f.calibrate(0,0,1);pose(f,0,0,0,true,ALL);pose(f,0,35,100,true,ALL);ok("forward".equals(pose(f,0,35,500,true,ALL)),"forward tilt");
  pose(f,0,0,600,true,ALL);pose(f,0,0,1200,true,ALL);pose(f,0,0,1800,true,ALL);pose(f,0,0,2400,true,ALL);pose(f,0,0,3000,true,ALL);pose(f,0,-35,3600,true,ALL);ok("back".equals(pose(f,0,-35,4000,true,ALL)),"back tilt after cooldown");
  GestureEngine flip=new GestureEngine();ok(flip.gravity(0,0,1,0,ALL,true)==null&&flip.gravity(0,0,1,450,ALL,true)==null,"first stable screen face not a flip");flip.gravity(0,0,-1,600,ALL,true);ok(flip.gravity(0,0,-1,999,ALL,true)==null,"flip must settle");ok("face_down".equals(flip.gravity(0,0,-1,1000,ALL,true)),"stable opposite face triggers down");ok(flip.gravity(0,0,-1,1500,ALL,true)==null,"unchanged face no repeat");
  flip.gravity(0,0,-1,2100,ALL,true);flip.gravity(0,0,-1,2700,ALL,true);flip.gravity(0,0,-1,3300,ALL,true);flip.gravity(0,0,-1,3800,ALL,true);flip.gravity(0,0,1,4100,ALL,true);ok("face_up".equals(flip.gravity(0,0,1,4500,ALL,true)),"stable flip back up triggers after cooldown");
  GestureEngine disabled=new GestureEngine();disabled.calibrate(0,0,1);pose(disabled,0,0,0,true,Collections.emptySet());pose(disabled,35,0,100,true,Collections.emptySet());ok(pose(disabled,35,0,600,true,Collections.emptySet())==null,"disabled gesture no dispatch");pose(disabled,0,0,700,true,ALL);pose(disabled,35,0,900,true,ALL);ok(pose(disabled,35,0,1400,false,ALL)==null,"background/protected gate blocks");
  ok(pose(disabled,35,0,1500,true,ALL)==null&&pose(disabled,35,0,1900,true,ALL)==null,"return from protected state still needs neutral");
  pose(disabled,0,0,2000,true,ALL);pose(disabled,35,0,2100,true,ALL);ok(pose(disabled,35,0,3200,true,ALL)==null,"stale sample gap cannot trigger");
  GestureEngine sh=new GestureEngine();ok(sh.acceleration(28,0,0,100,ALL,true)==null,"one shake impulse insufficient");sh.acceleration(9,0,0,150,ALL,true);ok("shake".equals(sh.acceleration(28,0,0,220,ALL,true)),"two shake peaks lead single action");
  sh.acceleration(9,0,0,240,ALL,true);sh.acceleration(28,0,0,300,ALL,true);sh.acceleration(9,0,0,350,ALL,true);ok(sh.acceleration(28,0,0,420,ALL,true)==null,"shakes share global cooldown");
  ok(sh.acceleration(28,0,0,500,ALL,false)==null,"locked/background gesture does not execute");
  System.out.println("TOTAL "+n+" PASS");
 }
}
