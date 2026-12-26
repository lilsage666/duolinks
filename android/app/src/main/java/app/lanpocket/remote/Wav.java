package app.lanpocket.remote;
import java.nio.*;
final class Wav {
 static byte[] wrap(byte[] data,int n){
  ByteBuffer b=ByteBuffer.allocate(n+44).order(ByteOrder.LITTLE_ENDIAN);
  b.put(new byte[]{82,73,70,70}).putInt(n+36).put(new byte[]{87,65,86,69,102,109,116,32}).putInt(16).putShort((short)1).putShort((short)1).putInt(16000).putInt(32000).putShort((short)2).putShort((short)16).put(new byte[]{100,97,116,97}).putInt(n).put(data,0,n);
  return b.array();
 }
}
