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
      return Component.literal(value).withStyle(INTERNATIONAL_STYLE);
   }

   static int width(Font font, String value) {
      return font.width(styled(value));
   }

   static void draw(GuiGraphicsExtractor graphics, Font font, String value, float x, float y, int color) {
      graphics.text(font, styled(value), Math.round(x), Math.round(y), color, false);
   }
}
