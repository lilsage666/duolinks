package app.lanpocket.remote;

import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.BiPredicate;
import java.util.function.LongSupplier;

/** Discovery runs on one dedicated worker, never inside the caller's status/sensor/command thread.
 * Backoff and identity state are local to a pairing. A stale operation must also check its lease. */
final class ReconnectCoordinator<K> {
 interface Attempt {boolean run(BooleanSupplier lease);}
 private final Executor worker;private final LongSupplier time;private final BiPredicate<K,K> same;
 private K key;private long epoch,next;private int failures;private boolean busy;
 ReconnectCoordinator(Executor worker,LongSupplier time,BiPredicate<K,K> same){this.worker=worker;this.time=time;this.same=same;}
 synchronized boolean request(K identity,BooleanSupplier current,Attempt attempt){
   if(key==null||!same.test(key,identity)){key=identity;epoch++;next=0;failures=0;}
   long now=time.getAsLong();if(busy||now<next)return false;
   long ticket=epoch;busy=true;
   BooleanSupplier lease=()->valid(ticket,identity)&&current.getAsBoolean();
   try{worker.execute(()->{boolean ok=false;try{if(lease.getAsBoolean())ok=attempt.run(lease);}catch(RuntimeException ignored){}finally{finish(ticket,ok);}});return true;}
   catch(java.util.concurrent.RejectedExecutionException stopped){busy=false;return false;}
 }
 private synchronized boolean valid(long ticket,K identity){return ticket==epoch&&key!=null&&same.test(key,identity);}
 private synchronized void finish(long ticket,boolean success){busy=false;if(ticket!=epoch)return;failures=success?0:Math.min(5,failures+1);next=time.getAsLong()+(success?1500:Math.min(60000,3000L<<Math.max(0,failures-1)));}
 /** A healthy authenticated request makes outstanding rediscovery unnecessary, but cannot
  * unbind a different identity. Worker checks lease before it sends and commits a route. */
 synchronized void healthy(K identity){if(key==null||!same.test(key,identity))return;epoch++;failures=0;next=0;}
}
