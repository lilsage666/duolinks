package app.lanpocket.remote;
public class V10AodTest{
 static int n; static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 public static void main(String[] args){
 ok(!AodPolicy.enter(true,true,false,false,59999,0),"no ambient before 60 seconds");
 ok(AodPolicy.enter(true,true,false,false,60000,0),"ambient at sixty seconds");
 ok(!AodPolicy.enter(true,true,false,false,60001,59000),"real interaction resets timer");
 ok(!AodPolicy.enter(true,true,false,true,120000,0),"protected microphone/drag/dialog/ calibration prevents ambient");
 ok(!AodPolicy.enter(true,false,false,false,120000,0),"never ambient in background");
 ok(!AodPolicy.enter(false,true,false,false,120000,0),"off switch prevents ambient");
 ok(!AodPolicy.enter(true,true,true,false,120000,0),"already ambient not recreated");
 ok(AodPolicy.SHIFT==40000,"pixel offset moves every 40 seconds");
 int a=AodPolicy.location(400,140,32,32,0,24),b=AodPolicy.location(400,140,32,32,1,24),c=AodPolicy.location(400,140,32,32,2,24);
 ok(a==b-24&&c==b+24,"three small horizontal/vertical shifts");
 for(int step=0;step<9;step++){int p=AodPolicy.location(400,140,55,32,step,24);if(p<55||p+140>368)throw new AssertionError();}ok(true,"all pixel offsets respect safe display insets");
 ok(AodPolicy.location(100,90,9,9,0,24)>=9,"oversized content never negative");
 AodPolicy.BlankTap blank=new AodPolicy.BlankTap();
 ok(!blank.tap(1000,20,20,48),"single empty-background tap stays black");
 ok(blank.tap(1200,22,21,48),"two nearby blank taps return normal");
 ok(!blank.tap(2000,20,20,48)&&!blank.tap(2400,20,20,48),"late second blank tap stays black");
 blank.reset();ok(!blank.tap(3000,20,20,48),"first blank after reset stays");
 blank.reset();ok(!blank.tap(3150,20,20,48),"button interaction clears blank-tap history");
 blank.reset();ok(!blank.tap(4000,20,20,48)&&!blank.tap(4200,200,20,48),"distant blank taps stay black");
 System.out.println("TOTAL "+n+" PASS");
 }
}
