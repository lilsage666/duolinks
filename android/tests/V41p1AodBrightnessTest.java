package app.lanpocket.remote;
public class V41p1AodBrightnessTest {
 static int n;static void check(boolean p){n++;if(!p)throw new AssertionError("case "+n);}
 public static void main(String[] a){
 float previous=-1;for(int lux=0;lux<=100000;lux+=100){float v=AodBrightness.target(lux);check(v>=previous&&v>=.02f&&v<=.70f);previous=v;}
 check(Float.isNaN(AodBrightness.target(Float.NaN)));check(Float.isNaN(AodBrightness.target(-1)));check(AodBrightness.target(0)==.02f);
 AodBrightness c=new AodBrightness();c.reset(.05f,0);float up=c.update(50000,.05f,false,1000);check(up>.05f&&up<=.34f);
 float high=c.update(50000,.05f,false,3000);high=c.update(50000,.05f,false,4000);check(high>=.69f);
 float lower=c.update(0,.05f,false,5000);check(lower>=.62f&&lower<high);
 c.reset(.08f,0);float stable=c.update(100,.08f,false,1000);stable=c.update(100,.08f,false,2000);check(Math.abs(c.update(Float.NaN,.08f,false,3000)-stable)<.01f);
 check(c.update(Float.NaN,.08f,false,18000)<stable);
 c.reset(.70f,0);check(c.update(50000,.05f,true,1000)<=.35f);
 System.out.println("TOTAL "+n);
 }
}
