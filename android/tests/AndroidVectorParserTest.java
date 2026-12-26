package app.lanpocket.remote;
import androidx.core.graphics.PathParser;import java.nio.file.*;import java.lang.reflect.*;import javax.xml.parsers.*;import org.w3c.dom.*;import java.util.*;
public class AndroidVectorParserTest{
 static int paths=0,commands=0,vectors=0;
 static boolean check(String s)throws Exception{
  Object[] nodes=PathParser.createNodesFromPathData(s);for(Object n:nodes){Field type=n.getClass().getDeclaredField("mType"),args=n.getClass().getDeclaredField("mParams");type.setAccessible(true);args.setAccessible(true);char ch=(char)type.get(n);float[] a=(float[])args.get(n);int stride=switch(Character.toUpperCase(ch)){case 'Z'->0;case 'H','V'->1;case 'M','L','T'->2;case 'S','Q'->4;case 'C'->6;case 'A'->7;default->-1;};if(stride<0||stride==0&&a.length!=0||stride>0&&(a.length==0||a.length%stride!=0))return false;if(Character.toUpperCase(ch)=='A')for(int i=0;i<a.length;i+=7)if((a[i+3]!=0&&a[i+3]!=1)||(a[i+4]!=0&&a[i+4]!=1))return false;commands++;}return true;
 }
 public static void main(String[] args)throws Exception{
  if(check("M5.5 10.5v2a6.5 6.5 0 0013 0v-2M12 19v3"))throw new AssertionError("bad source passed");System.out.println("PASS original V17 broken arc rejected by real AndroidX PathParser tokenization");
  if(!check("M5.5 10.5v2a6.5 6.5 0 0 0 13 0v-2M12 19v3"))throw new AssertionError("new arc");System.out.println("PASS fixed V18 arc parsed with 7 arguments");
  commands=0;try(var files=Files.list(Path.of(args[0]))){for(Path p:files.filter(x->x.toString().endsWith(".xml")).toList()){Document d=DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(p.toFile());if(!d.getDocumentElement().getTagName().equals("vector"))continue;vectors++;NodeList n=d.getElementsByTagName("path");for(int i=0;i<n.getLength();i++){String path=((Element)n.item(i)).getAttribute("android:pathData");if(!check(path))throw new AssertionError(p+" path "+i);paths++;}}}
  System.out.println("PASS "+vectors+" vectors / "+paths+" paths / "+commands+" native-parser-compatible commands");
 }
}
