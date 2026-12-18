package de.dualhud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Word-local fill and duration-based effects shared by every 2D lyric view. */
final class WordKaraoke {
    interface Painter {
        default Object metricsKey(){return this;}
        float width(String text,float size);
        void text(String text,float x,float y,float size,int color);
        void clip(float left,float top,float right,float bottom);
        void unclip();
    }
    private static final java.util.Map<String,int[]> BOUNDARIES=java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<String,int[]>(256,.75f,true) {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<String,int[]> eldest){return size()>256;}
    });
    private static int[] boundaries(String text) {
        return BOUNDARIES.computeIfAbsent(text,key->{
            var iterator=BreakIterator.getCharacterInstance(Locale.ROOT);iterator.setText(key);var values=new ArrayList<Integer>();
            for(int point=iterator.first();point!=BreakIterator.DONE;point=iterator.next())values.add(point);
            return values.stream().mapToInt(Integer::intValue).toArray();
        });
    }
    private record GlyphRun(String[] text,float[] left,float[] center,float size) {}
    private record MetricsKey(Object font,String text,int size) {}
    private static final java.util.Map<MetricsKey,GlyphRun> METRICS=java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<MetricsKey,GlyphRun>(256,.75f,true) {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<MetricsKey,GlyphRun> e){return size()>256;}
    });
    private static GlyphRun glyphRun(Painter painter,String text,float size) {
        var key=new MetricsKey(painter.metricsKey(),text,Float.floatToIntBits(size));
        var cached=METRICS.get(key);if(cached!=null)return cached;
        int[] points=boundaries(text);String[] glyphs=new String[points.length-1];float[] left=new float[glyphs.length],center=new float[glyphs.length];
        float advance=0;
        for(int i=0;i<glyphs.length;i++) {
            float end=painter.width(text.substring(0,points[i+1]),size);
            glyphs[i]=text.substring(points[i],points[i+1]);left[i]=advance;center[i]=(advance+end)*.5f;advance=end;
        }
        var result=new GlyphRun(glyphs,left,center,size);METRICS.put(key,result);return result;
    }
    private WordKaraoke() {}
    static Painter painter(GuiGraphicsExtractor graphics,boolean bold) {return painter(graphics,bold,false);}
    static Painter painter(GuiGraphicsExtractor graphics,boolean bold,boolean international) {
        return new Painter() {
            public Object metricsKey(){return (bold?"bold":"regular")+(international?"international":"latin");}
            public float width(String text,float size) {
                if(!international && !LyricsFont.needsMinecraft(text)) {
                    float w=WalksyUiBridge.width(text,size,bold);if(w>=0)return w;
                }
                return LyricsFont.width(Minecraft.getInstance().font,text)*size/10;
            }
            public void text(String text,float x,float y,float size,int color) {
                if(!international && !LyricsFont.needsMinecraft(text)&&WalksyUiBridge.text(graphics,text,x,y,size,color,bold))return;
                graphics.pose().pushMatrix();
                try { graphics.pose().translate(x,y).scale(size/10);LyricsFont.draw(graphics,Minecraft.getInstance().font,text,0,0,color); }
                finally { graphics.pose().popMatrix(); }
            }
            public void clip(float l,float t,float r,float b) {
                graphics.enableScissor((int)Math.floor(l),(int)Math.floor(t),(int)Math.ceil(r),(int)Math.ceil(b));

            }
            public void unclip() {graphics.disableScissor();}
        };
    }
    static void draw(GuiGraphicsExtractor g,LyricsService.TimedLine line,String shown,int offset,long now,float x,float y,float size,int accent,boolean bold) {
        draw(painter(g,bold,LyricsFont.needsMinecraft(shown)),line,shown,offset,now,x,y,size,accent);
    }
    static void draw(Painter painter,LyricsService.TimedLine line,String shown,int offset,long now,float x,float y,float size,int accent) {
        if(shown.isBlank()) return;
        int active=AlbumPalette.mix(0xFFFFFFFF,accent,.15f);
        var words=LyricsService.animationWords(line);
        boolean precise=!line.words().isEmpty();
        if(words.isEmpty()){painter.text(shown,x,y,size,active);return;}
        int contentLength=shown.endsWith("\u2026")?shown.length()-1:shown.length();
        int gap=0;
        for(var word:words) {
            int from=Math.clamp(word.from()-offset,0,contentLength);
            int to=Math.clamp(word.to()-offset,0,contentLength);
            if(from>gap) painter.text(shown.substring(gap,from),x+painter.width(shown.substring(0,gap),size),y,size,0xFFAAAAAA);
            gap=Math.max(gap,to);
        }
        if(gap<shown.length()) painter.text(shown.substring(gap),x+painter.width(shown.substring(0,gap),size),y,size,0xFFAAAAAA);
        for(var word:words) {
            int from=Math.max(0,word.from()-offset),to=Math.min(contentLength,word.to()-offset);
            if(to<=from||word.from()>=offset+shown.length()||word.to()<=offset)continue;
            String text=shown.substring(from,to);
            // Prefix measurement keeps kerning and positions stable across timing changes.
            float left=x+painter.width(shown.substring(0,from),size);
            float width=painter.width(text,size);
            float progress=precise?word.progress(now):Math.clamp((legacyFrontier(line.text(),LyricsService.highlightFraction(line,now))-word.from())/Math.max(1,word.to()-word.from()),0f,1f);
            float glow=precise?word.glow(now)*.45f:0;
            float zoom=1+.025f*glow,lift=size*.09f*glow;
            float wx=left-width*(zoom-1)/2,wy=y-lift,ws=size*zoom;
            int hidden=Math.max(0,offset-word.from());
            float fill=Math.clamp(painter.width(word.text(),size)*progress-painter.width(word.text().substring(0,hidden),size),0,width);
            if(glow>.003f) {
                float radius=size*.12f*glow;
                int color=(Math.round(30*glow)<<24)|(active&0xFFFFFF);
                painter.text(text,wx-radius,wy,ws,color);
                painter.text(text,wx+radius,wy,ws,color);
            }
            var glyphs=glyphRun(painter,text,size);
            waveText(painter,glyphs,wx,wy,ws,0xFFAAAAAA,fill*zoom,progress>0&&progress<1);
            if(progress<=0)continue;
            painter.clip(wx-size,wy-size,wx+fill*zoom,wy+size*2);
            try {waveText(painter,glyphs,wx,wy,ws,active,fill*zoom,progress>0&&progress<1);} finally {painter.unclip();}
        }
    }
    private static void waveText(Painter p,GlyphRun glyphs,float x,float y,float size,int color,float fill,boolean singing) {
        float ratio=size/glyphs.size;
        for(int i=0;i<glyphs.text.length;i++) {
            float distance=(glyphs.center[i]*ratio-fill)/Math.max(1,size*.38f);
            float lift=singing ? size*.032f*(float)Math.exp(-distance*distance) : 0;
            p.text(glyphs.text[i],x+glyphs.left[i]*ratio,y-lift,size,color);
        }
    }
    static String fit(Painter p,String text,float width,float size) {
        if(width<=0)return "";
        if(p.width(text,size)<=width)return text;
        String ellipsis="\u2026";
        if(p.width(ellipsis,size)>width)return "";
        int end=text.length();
        while(end>0 && p.width(text.substring(0,end)+ellipsis,size)>width)end=text.offsetByCodePoints(end,-1);
        return text.substring(0,end).stripTrailing()+ellipsis;
    }
    record Row(String text,int offset) {}
    static List<Row> wrap(Painter p,String text,float width,float size,int count) {
        var rows=new ArrayList<Row>();int cursor=0;
        while(cursor<text.length() && rows.size()<count) {
            while(cursor<text.length()&&Character.isWhitespace(text.charAt(cursor)))cursor++;
            if(cursor==text.length())break;
            if(rows.size()==count-1) {rows.add(new Row(fit(p,text.substring(cursor),width,size),cursor));break;}
            int end=cursor,boundary=-1;
            while(end<text.length()) {
                int next=text.offsetByCodePoints(end,1);
                if(p.width(text.substring(cursor,next),size)>width)break;
                if(Character.isWhitespace(text.charAt(end)))boundary=end;
                end=next;
            }
            if(end==text.length()){rows.add(new Row(text.substring(cursor),cursor));break;}
            if(boundary>cursor)end=boundary;
            if(end==cursor) {rows.add(new Row(fit(p,text.substring(cursor),width,size),cursor));break;}
            rows.add(new Row(text.substring(cursor,end).stripTrailing(),cursor));cursor=end;
        }
        return List.copyOf(rows);
    }

   static float legacyFrontier(String text, float progress) {
      if (text.isEmpty()) {
         return 0.0F;
      }

      float[] weight = new float[text.length()];
      float total = 0.0F;
      int n = text.length();
      int i = 0;

      while (i < n) {
         int start = i;
         boolean space = Character.isWhitespace(text.charAt(i));

         while (i < n && Character.isWhitespace(text.charAt(i)) == space) {
            i++;
         }

         int len = i - start;
         float perChar = space ? 0.3F : (float)(0.7 + 0.8 / Math.sqrt(Math.max(1, len)));

         for (int j = start; j < i; j++) {
            weight[j] = perChar;
            total += perChar;
         }
      }

      float target = Math.max(0.0F, Math.min(1.0F, progress)) * total;

      for (int j = 0; j < n; j++) {
         if (target <= weight[j]) {
            return j + target / Math.max(0.001F, weight[j]);
         }

         target -= weight[j];
      }

      return n;
   }

}
