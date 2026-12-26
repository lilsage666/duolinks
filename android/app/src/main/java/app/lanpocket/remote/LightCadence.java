package app.lanpocket.remote;
import java.util.*;

/** Single-worker coalescing policy. Decisions compare to last ACK, never alter samples. */
final class LightCadence {
 static final long FAST_MS=250,HEARTBEAT_MS=5000,CALIBRATION_MS=1000;
 private List<LightProtocol.Reading> ack=Collections.emptyList();
 private String room="";
 private long ackAt=0;
 private boolean ackCalibration=false,confirmPending=false;
 void reset(){ack=Collections.emptyList();confirmPending=false;}
 void acknowledge(List<LightProtocol.Reading> sample,String roomId,boolean calibrating,long now){
  confirmPending=!calibrating&&(ack.isEmpty()||ackCalibration||changed(sample,roomId));
  ack=new ArrayList<>(sample);room=roomId;ackAt=now;ackCalibration=calibrating;
 }
 boolean shouldSend(List<LightProtocol.Reading> sample,String roomId,boolean calibrating,long now){
  if(sample.isEmpty())return false;
  if(ack.isEmpty())return true;
  long age=now-ackAt;
  if(age<FAST_MS)return false;
  if(calibrating!=ackCalibration)return true;
  if(calibrating)return age>=CALIBRATION_MS;
  return confirmPending||age>=HEARTBEAT_MS||changed(sample,roomId);
 }
 private boolean changed(List<LightProtocol.Reading> sample,String roomId){
  if(!room.equals(roomId)||sample.size()!=ack.size())return true;
  for(int i=0;i<sample.size();i++){
   LightProtocol.Reading a=ack.get(i),b=sample.get(i);
   if(!a.id.equals(b.id)||!a.role.equals(b.role)||!a.name.equals(b.name))return true;
   // One-lux absolute floor in dim rooms, 5% relative at higher light.
   if(Math.abs(b.lux-a.lux)>=Math.max(1f,a.lux*.05f))return true;
  }
  return false;
 }
}
