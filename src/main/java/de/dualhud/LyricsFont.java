package de.dualhud;

import java.lang.Character.UnicodeScript;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.FontDescription.Resource;
import net.minecraft.resources.Identifier;

final class LyricsFont {
   private static final Style INTERNATIONAL_STYLE = Style.EMPTY.withFont(new Resource(Identifier.fromNamespaceAndPath("dualmusichud", "world_lyrics")));

   private static final Style SHARP_STYLE=Style.EMPTY.withFont(new Resource(Identifier.fromNamespaceAndPath("dualmusichud","ui_lyrics")));
   private static boolean sharp(String text){return text.codePoints().anyMatch(cp->UnicodeScript.of(cp)==UnicodeScript.CYRILLIC) && text.codePoints().noneMatch(cp->{var sc=UnicodeScript.of(cp);return sc!=UnicodeScript.LATIN&&sc!=UnicodeScript.CYRILLIC&&sc!=UnicodeScript.COMMON&&sc!=UnicodeScript.INHERITED;});}

   private static main.walksy.lib.core.render.font.msdf.MsdfFont latinSmooth,cyrillicSmooth;
   private static String charset() {
      var set=new StringBuilder(main.walksy.lib.core.render.font.msdf.MsdfFont.ASCII_PRINTABLE);
      for(int cp=0x400;cp<=0x4FF;cp++)set.appendCodePoint(cp);
      return set.append("\u2018\u2019\u201c\u201d\u2026\u2013\u2014").toString();
   }
   private static void smoothFonts() {
      if(cyrillicSmooth!=null)return;
      latinSmooth=main.walksy.lib.core.render.font.msdf.MsdfFont.builder().ttf(Identifier.fromNamespaceAndPath("dualmusichud","font/poppins-semibold.ttf")).charset(charset()).build();
      cyrillicSmooth=main.walksy.lib.core.render.font.msdf.MsdfFont.builder().ttf(Identifier.fromNamespaceAndPath("dualmusichud","font/noto-sans-regular.ttf")).charset(charset()).build();
   }
   static boolean smoothReady(){return cyrillicSmooth!=null;}
   private static float smooth(String value,GuiGraphicsExtractor graphics,float x,float y,int color) {
      smoothFonts();float advance=0;int from=0;
      while(from<value.length()) {
         boolean cyrillic=UnicodeScript.of(value.codePointAt(from))==UnicodeScript.CYRILLIC;
         int to=value.offsetByCodePoints(from,1);
         while(to<value.length() && (UnicodeScript.of(value.codePointAt(to))==UnicodeScript.CYRILLIC)==cyrillic)to=value.offsetByCodePoints(to,1);
         String run=value.substring(from,to);var face=cyrillic?cyrillicSmooth:latinSmooth;
         if(graphics!=null)face.extract(main.walksy.lib.core.render.GuiContext.graphics(graphics),run,x+advance,face.topForBaseline(y+9.5f,9.5f),9.5f,color);
         advance+=face.width(run,9.5f);from=to;
      }
      return advance;
   }

   private LyricsFont() {
   }

   static boolean needsMinecraft(String text) {
      return text != null
         && text.codePoints()
            .anyMatch(
               cp -> {
                  UnicodeScript s = UnicodeScript.of(cp);
                  return s == UnicodeScript.CYRILLIC
                     || s == UnicodeScript.HAN
                     || s == UnicodeScript.HIRAGANA
                     || s == UnicodeScript.KATAKANA
                     || s == UnicodeScript.HANGUL
                     || s == UnicodeScript.ARABIC
                     || s == UnicodeScript.HEBREW
                     || s == UnicodeScript.THAI;
               }
            );
   }

   static Component styled(String value) {
      return Component.literal(value).withStyle(sharp(value)?SHARP_STYLE:INTERNATIONAL_STYLE);
   }

   static int width(Font font, String value) {
      if(sharp(value))return Math.round(smooth(value,null,0,0,0));
      return font.width(styled(value));
   }

   static void draw(GuiGraphicsExtractor graphics, Font font, String value, float x, float y, int color) {
      if(sharp(value)){smooth(value,graphics,x,y,color);return;}
      graphics.pose().pushMatrix();
      try {graphics.pose().translate(x,y);graphics.text(font,styled(value),0,0,color,false);}
      finally {graphics.pose().popMatrix();}
   }
}
