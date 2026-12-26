package app.lanpocket.remote;
/** UI-thread owned latest-wins queue. Each accepted target is single-flight; rejects never become assumed hardware state. */
final class LiveBrightness {
 static final long MIN_INTERVAL=125, RATE_BACKOFF=325;
 private Integer pending,inflight,confirmed;private long nextAt;private boolean blocked;private int retries;private long generation;
 long start(){if(inflight!=null)throw new IllegalStateException("still busy");pending=confirmed=null;nextAt=0;blocked=false;retries=0;return ++generation;}
 long generation(){return generation;}
 void offer(int v){if(blocked||v<20||v>100)return;if(inflight!=null&&inflight==v||inflight==null&&confirmed!=null&&confirmed==v){pending=null;return;}if(pending==null||pending!=v)retries=0;pending=v;}
 Integer take(long now){if(blocked||inflight!=null||pending==null||now<nextAt)return null;inflight=pending;pending=null;nextAt=now+MIN_INTERVAL;return inflight;}
 long waitMs(long now){return blocked||inflight!=null||pending==null?-1:Math.max(0,nextAt-now);}
 boolean ack(long g,int target){if(g!=generation||inflight==null||inflight!=target)return false;inflight=null;confirmed=target;retries=0;if(pending!=null&&pending==target)pending=null;return true;}
 boolean reject(long g,int target,boolean rate,long now){if(g!=generation||inflight==null||inflight!=target)return false;inflight=null;if(rate&&!blocked&&retries==0){if(pending==null)pending=target;retries++;nextAt=Math.max(nextAt,now+RATE_BACKOFF);}else{pending=null;blocked=true;}return true;}
 void cancel(){pending=null;blocked=true;}
 boolean busy(){return inflight!=null||pending!=null;}
 boolean inFlight(){return inflight!=null;}
 boolean blocked(){return blocked;}
}
