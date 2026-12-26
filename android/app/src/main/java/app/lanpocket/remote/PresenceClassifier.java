package app.lanpocket.remote;
/** Conservative posture evidence from accelerometer only; never infers other app usage. */
final class PresenceClassifier {
 static final double G=9.80665; static final long HOLD_FRESH=18000,PLACED_MS=4000,STALE_MS=1500;
 private double gx,gy,gz,ax,ay,az;private long anchorAt,lastAt,motionAt=-100000,turnAt=-100000,heldAt=-100000,flatSince=-1;
 private boolean started=false,held=false;private String current="unknown";
 synchronized void sample(float x,float y,float z,long now){
  if(!Float.isFinite(x)||!Float.isFinite(y)||!Float.isFinite(z))return;
  double raw=Math.sqrt(x*x+y*y+z*z);if(raw<G*.25||raw>G*4)return;
  if(!started||now-lastAt>STALE_MS||now<lastAt){started=true;gx=ax=x;gy=ay=y;gz=az=z;anchorAt=lastAt=now;motionAt=turnAt=heldAt=-100000;flatSince=-1;held=false;current="unknown";return;}
  lastAt=now;gx=.76*gx+.24*x;gy=.76*gy+.24*y;gz=.76*gz+.24*z;
  double g=Math.sqrt(gx*gx+gy*gy+gz*gz);if(g<G*.4)return;
  double residual=Math.sqrt((x-gx)*(x-gx)+(y-gy)*(y-gy)+(z-gz)*(z-gz))/G;
  double flat=Math.abs(gz)/g;
  double anchor=Math.sqrt(ax*ax+ay*ay+az*az);
  if(anchor>0&&now-anchorAt>=300){
   double dot=(gx*ax+gy*ay+gz*az)/(g*anchor);
   if(dot<.93){turnAt=now;ax=gx;ay=gy;az=gz;anchorAt=now;}
   else if(now-anchorAt>=1800){ax=gx;ay=gy;az=gz;anchorAt=now;}
  }
  if(residual>.085)motionAt=now;
  if(flat<.80&&now-turnAt<=1500&&now-motionAt<=1500){held=true;heldAt=now;}
  if(held&&flat<.86&&residual>.022)heldAt=now;
  if(now-heldAt>HOLD_FRESH)held=false;
  if(flat>.88&&residual<.045){if(flatSince<0)flatSince=now;}else flatSince=-1;
  if(flatSince>=0&&now-flatSince>=PLACED_MS){held=false;current="placed";}
  else if(held&&flat<.86){current="held";}
  else current="unknown";
 }
 synchronized String state(long now){return started&&now>=lastAt&&now-lastAt<=STALE_MS?current:"unknown";}
 static boolean candidate(boolean enabled,boolean foreground,boolean interactive,String motion){return enabled&&!foreground&&interactive&&"held".equals(motion);}
}
