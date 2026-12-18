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
        float width(String text,float size);
        void text(String text,float x,float y,float size,int color);
        void clip(float left,float top,float right,float bottom);
        void unclip();
    }
    private WordKaraoke() {}
    static Painter painter(GuiGraphicsExtractor graphics,boolean bold) {
        return new Painter() {
            public float width(String text,float size) {
                if(!LyricsFont.needsMinecraft(text)) {
                    float w=WalksyUiBridge.width(text,size,bold);if(w>=0)return w;
                }
                return LyricsFont.width(Minecraft.getInstance().font,text)*size/10;
            }
            public void text(String text,float x,float y,float size,int color) {
                if(!LyricsFont.needsMinecraft(text)&&WalksyUiBridge.text(graphics,text,x,y,size,color,bold))return;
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
        draw(painter(g,bold),line,shown,offset,now,x,y,size,accent);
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
            float progress=word.progress(now),glow=precise?word.glow(now):0;
            float zoom=1+.025f*glow,lift=size*.09f*glow;
            float wx=left-width*(zoom-1)/2,wy=y-lift,ws=size*zoom;
            int hidden=Math.max(0,offset-word.from());
            float fill=Math.clamp(painter.width(word.text(),size)*progress-painter.width(word.text().substring(0,hidden),size),0,width);
            if(glow>.003f) {
                float radius=size*.12f*glow;
                for(int ring=1;ring<=3;ring++) {
                    int color=(Math.round((ring==1?16:ring==2?8:3)*glow)<<24)|(active&0xFFFFFF);
                    for(int i=0;i<8;i++) {
                        double angle=i*Math.PI/4;
                        painter.text(text,wx+(float)Math.cos(angle)*radius*ring/3,wy+(float)Math.sin(angle)*radius*ring/3,ws,color);
                    }
                }
            }
            waveText(painter,text,wx,wy,ws,0xFFAAAAAA,fill*zoom,now>=word.begin()&&now<word.end());
            if(progress<=0)continue;
            painter.clip(wx-size,wy-size,wx+fill*zoom,wy+size*2);
            try {waveText(painter,text,wx,wy,ws,active,fill*zoom,now>=word.begin()&&now<word.end());} finally {painter.unclip();}
        }
    }
    private static void waveText(Painter p,String text,float x,float y,float size,int color,float fill,boolean singing) {
        var characters=BreakIterator.getCharacterInstance(Locale.ROOT);characters.setText(text);
        int from=characters.first();
        for(int to=characters.next();to!=BreakIterator.DONE;from=to,to=characters.next()) {
            float left=p.width(text.substring(0,from),size);
            float right=p.width(text.substring(0,to),size);
            float distance=((left+right)*.5f-fill)/Math.max(1,size*.38f);
            float lift=singing ? size*.07f*(float)Math.exp(-distance*distance) : 0;
            p.text(text.substring(from,to),x+left,y-lift,size,color);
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

}
