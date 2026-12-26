package app.lanpocket.remote;
/** Adaptive 8-point layout, native controls remain the same. */
final class LayoutPolicy {
 static final int OUTER=24,GAP=12,TILE_RADIUS=24;
 static final int XS=4,SM=8,MD=12,LG=16,XL=24,XXL=32;
 static int outer(int width){return width<300?16:width<350?20:OUTER;}
 static int tileGap(int width){return width<350?MD:LG;}
 static int sectionGap(int height){return height<640?MD:XL;}
 static int headerGap(int height){return height<640?SM:LG;}
 static int settingGap(int height){return height<640?LG:XL;}
 static int tileLabelGap(int choice,int height){return height<76?SM:choice==2?MD:10;}
 static int fittingTile(int screen,int cols,int choice){choice=size(choice);int cap=choice==0?96:choice==2?180:136;return Math.max(48,Math.min(cap,(screen-outer(screen)*2-tileGap(screen)*(cols-1))/cols));}
 static int columns(int screen,float font){return screen<340||font>1.25f?2:3;}
 static int tile(int screen,int cols){return Math.max(48,Math.min(136,(screen-OUTER*2-GAP*cols)/cols));}
 static final String[] SIZES={"小","中","大"};
 static int size(int choice){return choice<0||choice>2?1:choice;}
 static int columns(int screen,float font,int choice){int c=columns(screen,font);choice=size(choice);if(choice==0&&font<=1.25f&&screen>=300)c=Math.min(5,c+1);if(choice==2)c=Math.max(1,c-1);return c;}
 static int tile(int screen,int cols,int choice){choice=size(choice);int cap=choice==0?96:choice==2?180:136;return Math.max(48,Math.min(cap,(screen-OUTER*2-GAP*cols)/cols));}
 static int icon(int choice){return size(choice)==0?24:size(choice)==2?36:29;}
 static int label(int choice){return size(choice)==0?11:size(choice)==2?15:13;}
 static int lampHeight(int screenHeight){return screenHeight<500?168:screenHeight<700?204:232;}
 static boolean compactLight(int height){return height<740;}
 static int lightLampHeight(int height){return Math.max(152,Math.min(310,Math.round(height*.31f)));}
 static int fitLampHeight(int current,int body,int viewport){return viewport<=0||body<=viewport?current:Math.max(92,current-(body-viewport));}
 static boolean availableKey(boolean connected,boolean authorized,boolean busy){return connected&&authorized&&!busy;}
 static int blackClickDelay(String glyph){return "up".equals(glyph)||"down".equals(glyph)?200:350;}
}
