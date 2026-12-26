package app.lanpocket.remote;
public class V23LightRecoveryTest{
 static int n;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 public static void main(String[] args){
  LightRecovery r=new LightRecovery();int a=r.register(100,true);ok(r.accepts(a)&&r.waiting(),"start accepts current generation only and waits first real event");
  ok(!r.noFirst(6599)&&r.noFirst(6600),"initial missing sample watchdog waits 6.5s");
  r.missingRetry();int b=r.register(6600,false);ok(!r.accepts(a)&&r.accepts(b),"old registration callback rejected");
  ok(!r.noFirst(13099)&&r.noFirst(13100),"one retry still permits second missing initial check");
  r.missingRetry();int c=r.register(13100,false);ok(!r.noFirst(90000),"missing initial retries bounded");
  r.primary(13101L,13101);ok(!r.waiting()&&!r.noFirst(900000),"stable on-change sample never invalidated just by age");
  ok(r.resume(900000),"real app resume allows explicit re-register after cooldown");
  ok(!r.resume(14000)&&!r.manually(14000),"resume and manual requests rate limited");
  ok(r.manually(15600),"manual recovery after 2.5 seconds");
  r.primary(13101L,20000);ok(r.lastEvent()==13101,"UI/heartbeat reuse does not create fake sensor timestamp");
  r.primary(null,21000);ok(r.waiting()&&!r.noFirst(27499)&&r.noFirst(27500),"new primary without sample waits and may recover");
  r.invalidate();ok(!r.accepts(c),"stop invalidates all pending callbacks");
  ok(LightRecovery.valid(0)&&LightRecovery.valid(1000000),"physical zero and bounded high accepted");
  ok(!LightRecovery.valid(Float.NaN)&&!LightRecovery.valid(-1)&&!LightRecovery.valid(Float.POSITIVE_INFINITY),"invalid raw readings rejected");
  ok(LightRecovery.ackFresh(500,8500)&&!LightRecovery.ackFresh(500,8501)&&!LightRecovery.ackFresh(0,1000),"transport freshness distinct from sensor sample");
  ok(LightRecovery.retryDelay(1)==2&&LightRecovery.retryDelay(5)==30&&LightRecovery.retryDelay(50)==30,"network retry remains bounded");
  ok(AodPolicy.lampSize(390,844)==92&&AodPolicy.lampSize(320,620)==92,"larger 92dp lamp on normal and narrow phone");
  ok(AodPolicy.lampSize(240,310)==62,"short/narrow fallback");
  ok(AodPolicy.lampTopBand(92)==132,"top band reserves clearance below enlarged lamp");
  ok(AodPolicy.lampAlpha(0d)>.6f&&AodPolicy.lampAlpha(1000d)<=.9f&&AodPolicy.lampAlpha(1000d)>AodPolicy.lampAlpha(0d),"brighter static icon with bounded alpha");
  ok(AodPolicy.lampAlpha(null)==.66f&&AodPolicy.lampAlpha(Double.NaN)==.66f,"no fabricated light value for missing data");
  ok(AodPolicy.groupHeight(844)<844-AodPolicy.lampTopBand(92),"black group leaves safe lamp band");
  System.out.println("TOTAL "+n+" PASS");
 }
}
