package app.lanpocket.remote;
/** Independent local strength; never writes system settings. */
final class FeedbackLevel{
 static int clamp(int v){return Math.max(0,Math.min(100,v));}
 static float sound(int strength){return .92f*clamp(strength)/100f;}
 static int amplitude(int strength){return strength<=0?0:Math.max(1,Math.round((float)Math.sqrt(clamp(strength)/100f)*255f));}
 static int milliseconds(int strength){return strength<=0?0:14+Math.round(clamp(strength)*26f/100f);}
 static boolean haptic(boolean preferred,int level,boolean foreground,boolean recording,boolean systemEnabled,boolean silent){return preferred&&level>0&&foreground&&!recording&&systemEnabled&&!silent;}
}
