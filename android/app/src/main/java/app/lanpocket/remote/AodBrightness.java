package app.lanpocket.remote;
/** Local window brightness only, no PC or global brightness writes. */
final class AodBrightness {
 static final int MIN=2,MAX=70;
 static float clamp(float x){return Math.max(.02f,Math.min(.70f,x));}
 static float target(float lux){
  if(!LightRecovery.valid(lux))return Float.NaN;
  double[] xs={0,2,10,50,200,500,2000,10000,50000};
  double[] ys={.02,.035,.065,.12,.23,.32,.46,.59,.70};
  for(int i=1;i<xs.length;i++)if(lux<=xs[i]){
   double f=(Math.log1p(lux)-Math.log1p(xs[i-1]))/(Math.log1p(xs[i])-Math.log1p(xs[i-1]));
   return (float)(ys[i-1]+f*(ys[i]-ys[i-1]));
  }
  return .70f;
 }
 private float current=.05f,wanted=.05f;
 private long lastSample=-1,lastStep=-1;
 void reset(float fallback,long now){current=wanted=clamp(fallback);lastSample=-1;lastStep=now;}
 float update(float lux,float fallback,boolean save,long now){
  float candidate=target(lux);
  if(Float.isFinite(candidate)){
   lastSample=now;
   if(Math.abs(candidate-wanted)>=.008f||candidate<=.02f||candidate>=.70f)wanted=candidate;
  }else if(lastSample<0||now-lastSample>15000)wanted=clamp(fallback);
  float destination=save?Math.min(.35f,wanted):wanted;
  float seconds=lastStep<0?0:Math.max(0,Math.min(2f,(now-lastStep)/1000f));lastStep=now;
  float delta=destination-current,limit=(delta>0?.28f:.075f)*seconds;
  current=clamp(Math.abs(delta)<=limit?destination:current+Math.copySign(limit,delta));
  if(save&&current>.35f)current=.35f;
  return current;
 }
 boolean moving(boolean save){return Math.abs(current-(save?Math.min(.35f,wanted):wanted))>.001f;}
 float current(){return current;}
}
