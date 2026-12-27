package app.lanpocket.remote;
/** Presentation-only debounce; never affects the sensor transport or brightness controller. */
final class LightSyncIndicator {
 static final long PENDING_MS=4000;
 private long pendingSince=-1;
 boolean waiting(boolean pending,long now){if(!pending){pendingSince=-1;return false;}if(pendingSince<0||now<pendingSince)pendingSince=now;return now-pendingSince>=PENDING_MS;}
 void reset(){pendingSince=-1;}
}
