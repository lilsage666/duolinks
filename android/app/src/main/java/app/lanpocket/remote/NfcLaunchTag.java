package app.lanpocket.remote;
import android.app.Activity;
import android.content.Intent;
import android.nfc.*;
import android.nfc.tech.Ndef;
import android.os.Parcelable;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

/** Only a fixed, public local-app launch marker is written. Never stores credentials or actions. */
final class NfcLaunchTag {
 static final String PACKAGE="app.lanpocket.remote.v3",TYPE="launch",URI="vnd.android.nfc://ext/"+PACKAGE+":"+TYPE;
 static NdefMessage message(){return new NdefMessage(new NdefRecord[]{NdefRecord.createExternal(PACKAGE,TYPE,new byte[0]),NdefRecord.createApplicationRecord(PACKAGE)});}
 static boolean ours(NdefMessage msg){return msg!=null&&Arrays.equals(message().toByteArray(),msg.toByteArray());}
 static boolean blank(NdefMessage msg){if(msg==null)return true;for(NdefRecord r:msg.getRecords())if(r.getTnf()!=NdefRecord.TNF_EMPTY||r.getPayload().length!=0||r.getType().length!=0||r.getId().length!=0)return false;return true;}
 static String refusal(NdefMessage current,boolean writable,int max){
  if(ours(current))return UiLex.s("此标签已是 duolinks 启动标签");
  if(!blank(current))return UiLex.s("标签已有其他数据，未覆盖；请使用空白标签");
  if(!writable)return UiLex.s("标签只读，未写入");
  if(max<message().toByteArray().length)return UiLex.s("标签容量不足，未写入");
  return "";
 }
 static boolean validLaunch(Intent i){
  if(i==null||!NfcAdapter.ACTION_NDEF_DISCOVERED.equals(i.getAction())||!URI.equals(i.getDataString()))return false;
  try{Parcelable[] values=i.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES);return values!=null&&values.length==1&&values[0] instanceof NdefMessage&&ours((NdefMessage)values[0]);}catch(RuntimeException malformed){return false;}
 }
 interface Result{void finish(String message);}
 static final class Writer {
  final Activity activity;final NfcAdapter adapter;final Result result;final AtomicBoolean active=new AtomicBoolean(),claimed=new AtomicBoolean();
  Writer(Activity a,NfcAdapter adapter,Result result){activity=a;this.adapter=adapter;this.result=result;}
  void start(){active.set(true);try{adapter.enableReaderMode(activity,this::tag,NfcAdapter.FLAG_READER_NFC_A|NfcAdapter.FLAG_READER_NFC_B|NfcAdapter.FLAG_READER_NFC_F|NfcAdapter.FLAG_READER_NFC_V|NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS,null);}catch(RuntimeException e){active.set(false);throw e;}}
  void stop(){active.set(false);try{adapter.disableReaderMode(activity);}catch(RuntimeException ignored){}}
  void tag(Tag t){
   if(!active.get()||!claimed.compareAndSet(false,true))return;
   String outcome=UiLex.s("标签未写入");Ndef n=null;
   try{n=Ndef.get(t);if(n==null)outcome=UiLex.s("仅支持已格式化的空白 NDEF 标签，未写入");
    else{n.connect();NdefMessage existing=n.getNdefMessage();String reason=refusal(existing,n.isWritable(),n.getMaxSize());
     if(!reason.isEmpty())outcome=reason;
     else if(active.get()){n.writeNdefMessage(message());outcome=ours(n.getNdefMessage())?UiLex.s("已写入并验证，可用碰一碰打开 duolinks"):UiLex.s("已提交写入，但未确认读回，请重新碰触检查");}
    }
   }catch(Exception ignored){outcome=UiLex.s("NFC 标签读写未完成；请移开再检查标签");}
   finally{if(n!=null)try{n.close();}catch(Exception ignored){}}
   final String report=outcome;activity.runOnUiThread(()->{if(active.getAndSet(false)){stop();result.finish(report);}});
  }
 }
}
