package app.lanpocket.remote;
/** Only one changed value may be submitted after genuine release; canceled or duplicate releases do nothing. */
final class BrightnessGesture {
 private boolean active=false;private int start,last;
 void start(int p){active=true;start=last=p;}
 void update(int p){if(active)last=p;}
 Integer finish(boolean canceled){if(!active)return null;active=false;return canceled||last==start?null:last;}
 void cancel(){active=false;}
}
