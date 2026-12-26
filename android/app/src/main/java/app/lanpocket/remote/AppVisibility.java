package app.lanpocket.remote;
import android.app.Activity;import java.util.*;
/** Activity lifecycle only; no other application's identity/content/usage access. */
final class AppVisibility {
 private static final Set<Activity> started=Collections.newSetFromMap(new WeakHashMap<>());
 static synchronized void start(Activity a){started.add(a);}
 static synchronized void stop(Activity a){started.remove(a);}
 static synchronized boolean foreground(){return !started.isEmpty();}
}
