package app.lanpocket.remote;
import java.util.*;
/** Retain the same Android Network instance (and its instance-local HTTP pool) for an
 * equal, still-live network with unchanged link addressing/routing. Never cache an endpoint. */
final class StableNetworkPool<T>{
 private static final int MAX=6;
 private static final class Entry<T>{final T value;final String routes;Entry(T v,String r){value=v;routes=r;}}
 private final LinkedHashMap<T,Entry<T>> entries=new LinkedHashMap<>(8,.75f,true);
 synchronized T reuse(T selected,Collection<T> live,String routes){
  entries.keySet().retainAll(live);if(selected==null||!live.contains(selected))return selected;
  Entry<T> old=entries.get(selected);if(old!=null&&Objects.equals(old.routes,routes))return old.value;
  entries.put(selected,new Entry<>(selected,routes));if(entries.size()>MAX)entries.remove(entries.keySet().iterator().next());return selected;
 }
 synchronized boolean linkChanged(T net,String routes){Entry<T> old=entries.get(net);if(old!=null&&!Objects.equals(old.routes,routes)){entries.remove(net);return true;}return false;}
 synchronized void lost(T net){entries.remove(net);}
}
