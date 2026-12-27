package app.lanpocket.remote;
final class SoundProfile {
 static final String[] IDS={"thock","clack","tactile","clicky","off"};
 static final String[] LABELS={"Topre · 闷润","机械轴 · 清脆","段落键音","点击键音","关闭"};
 static int index(String id){for(int i=0;i<IDS.length;i++)if(IDS[i].equals(id))return i;return 2;}
 static String normalize(String id){return IDS[index(id)];}
 static boolean allows(String id,boolean visible,boolean microphone,boolean systemAudible){return !"off".equals(normalize(id))&&visible&&!microphone&&systemAudible;}
 static final class Dial {
  private boolean dragging;private int bucket;private long last;
  void begin(int v,long now){dragging=true;bucket=Math.max(0,v)/5;last=now-90;}
  boolean update(int v,boolean fromUser,long now){if(!dragging||!fromUser)return false;int next=Math.max(0,v)/5;if(next==bucket)return false;bucket=next;if(now-last<90)return false;last=now;return true;}
  void end(){dragging=false;}
 }
}
