package de.dualhud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import main.walksy.lib.core.render.GuiContext;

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
                GuiContext.graphics(graphics).enableScissorWithin(l,t,r,b);
            }
            public void unclip() {GuiContext.graphics(graphics).disableScissor();graphics.disableScissor();}
        };
    }
    static void draw(GuiGraphicsExtractor g,LyricsService.TimedLine line,String shown,int offset,long now,float x,float y,float size,int accent,boolean bold) {
        draw(painter(g,bold),line,shown,offset,now,x,y,size,accent);
    }
    static void draw(Painter painter,LyricsService.TimedLine line,String shown,int offset,long now,float x,float y,float size,int accent) {
        if(shown.isBlank()) return;
        int active=AlbumPalette.mix(0xFFFFFFFF,accent,.15f);
        if(line.words().isEmpty()) { painter.text(shown,x,y,size,active);return; }
        int contentLength=shown.endsWith("\u2026")?shown.length()-1:shown.length();
        int gap=0;
        for(var word:line.words()) {
            int from=Math.clamp(word.from()-offset,0,contentLength);
            int to=Math.clamp(word.to()-offset,0,contentLength);
            if(from>gap) painter.text(shown.substring(gap,from),x+painter.width(shown.substring(0,gap),size),y,size,0xFFAAAAAA);
            gap=Math.max(gap,to);
        }
        if(gap<shown.length()) painter.text(shown.substring(gap),x+painter.width(shown.substring(0,gap),size),y,size,0xFFAAAAAA);
        for(var word:line.words()) {
            int from=Math.max(0,word.from()-offset),to=Math.min(contentLength,word.to()-offset);
            if(to<=from||word.from()>=offset+shown.length()||word.to()<=offset)continue;
            String text=shown.substring(from,to);
            // Prefix measurement keeps kerning and positions stable across timing changes.
            float left=x+painter.width(shown.substring(0,from),size);
            float width=painter.width(text,size);
            float progress=word.progress(now),glow=word.glow(now);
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
            painter.text(text,wx,wy,ws,0xFFAAAAAA);
            if(progress<=0)continue;
            painter.clip(wx-size,wy-size,wx+fill*zoom,wy+size*2);
            try {painter.text(text,wx,wy,ws,active);} finally {painter.unclip();}
        }
    }
}
