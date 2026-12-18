package de.dualhud;
import java.util.*;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
final class WordTimingTest {
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    static void run(ClientGameTestContext c) throws Exception {
        var lines=WordLyrics.parseTtml("<tt xmlns='http://www.w3.org/ns/ttml'><body><div><p begin='00:01.000' end='00:06.000'><span begin='1s' end='1.3s'>Say</span> <span begin='1.4s' end='3.9s'>stay</span> <span begin='4.1s' end='4.4s'>now</span></p></div></body></tt>");
        var words=lines.getFirst().words();check(words.size()==3,"TTML words");
        check(words.get(1).end()==3900 && words.get(2).begin()==4100,"Explicit ends and gaps");
        check(Math.abs(words.get(1).progress(2650)-.5f)<.001,"Linear held word progress");
        check(words.get(0).progress(2650)==1 && words.get(2).progress(2650)==0,"Independent words");
        check(words.get(0).glowStrength()==0 && words.get(1).glowStrength()==1,"Duration-based glow");
        check(words.get(1).glow(1400)==0 && words.get(1).glow(3900)==1 && words.get(1).glow(4140)<.4f,"Glow envelope");
        check(words.get(1).progress(1300)==0 && words.get(1).progress(4500)==1,"Seek clamp");
        var lrc=WordLyrics.parseLrc("[00:01.00]<00:01.00>Say <00:01.40>stay <00:04.10>now<00:04.40>\n[00:06.00]Next line");
        check(lrc.getFirst().words().size()==3 && lrc.getFirst().words().get(2).end()==4400,"Enhanced LRC closing tag");
        check(lrc.get(1).words().isEmpty(),"Line-only data must have no fabricated words");
        var syllables=WordLyrics.parseTtml("<tt><body><p begin='1s' end='4s'><span begin='1s' end='2s'>hel</span><span begin='2s' end='3s'>lo</span> <span begin='3s' end='4s'>world</span></p></body></tt>");
        check(syllables.getFirst().words().getFirst().text().equals("hello") && syllables.getFirst().words().getFirst().end()==3000,"Merge syllables into words");
        var cjk=WordLyrics.parseTtml("<tt><body><p begin='1s' end='4s'><span begin='1s' end='2s'>\u3042</span><span begin='2s' end='4s'>\u3044</span></p></body></tt>");
        check(cjk.getFirst().words().size()==2,"Adjacent CJK units retain their own times");
        check(WordLyrics.fromStarts("go go",List.of(1000L,2000L),2500).get(1).from()==3,"Repeated words keep source offsets");
        var original=List.of(new LyricsService.Line(1200,"Say stay now",List.of()));
        var enriched=WordLyrics.enrich(original,lines);
        check(enriched.getFirst().ms()==1200 && enriched.getFirst().text().equals("Say stay now"),"Word source must preserve 1.0.5 line anchors and text");
        check(enriched.getFirst().words().getFirst().begin()==1200 && enriched.getFirst().words().get(1).end()-enriched.getFirst().words().get(1).begin()==2500,"Enrichment keeps word duration inside multiword lines");
        var line=new LyricsService.TimedLine(lines.getFirst().text(),1000,6000,words.stream().map(LyricsService.Word::begin).toList(),words);
        class Paint implements WordKaraoke.Painter {
            List<Float> edges=new ArrayList<>();
            float minY=Float.POSITIVE_INFINITY;
            public float width(String s,float size){return s.length()*10;}
            public void text(String s,float x,float y,float size,int color){minY=Math.min(minY,y);}
            public void clip(float l,float t,float r,float b){edges.add(r);}
            public void unclip(){}
        }
        var paint=new Paint();WordKaraoke.draw(paint,line,"Say stay now",0,4250,0,0,10,0xFFFFFFFF);
        check(paint.edges.size()==3,"Render each word separately");
        float nowRight=paint.edges.getLast();check(Math.abs(nowRight-105)<.01,"Following short word runs at its own speed");
        var estimated=new LyricsService.TimedLine("A long line without word timestamps still animates",1000,6000,List.of());
        var fallbackPaint=new Paint();WordKaraoke.draw(fallbackPaint,estimated,estimated.text(),0,3500,0,0,10,0xFFFFFFFF);
        check(!fallbackPaint.edges.isEmpty(),"Line-only fallback must keep karaoke animation");
        check(fallbackPaint.minY<-.01f,"Line-only fallback must retain the moving letter wave");
        var rows=WordKaraoke.wrap(fallbackPaint,estimated.text(),145,10,2);
        check(rows.size()==2 && rows.stream().allMatch(row->fallbackPaint.width(row.text(),10)<=145),"Wrapped lyrics fit their actual font width");
        if(Boolean.getBoolean("dualmusichud.wordLive")) {
            var remote=WordLyrics.lookup(new MediaBridge.Track("Spotify","Blinding Lights","The Weeknd","Blinding Lights",0,200000,true));
            check(remote.stream().anyMatch(row->row.words().size()>1),"Live TTML word source");
            System.out.println("MUSIC_QA live AMLL word timings OK");
        }
        c.runOnClient(mc -> {
            var field=LyricsService.class.getDeclaredField("lines");field.setAccessible(true);field.set(null,lines);
            var actual=LyricsService.timedLine(2650,10000);
            check(actual.words().get(1).end()==3900,"Service must preserve TTML ends");
        });
        c.setScreen(() -> new net.minecraft.client.gui.screens.Screen(net.minecraft.network.chat.Component.literal("Word timing verification")) {
            @Override public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g,int mx,int my,float delta) {
                g.fill(0,0,width,height,0xFF15151B);
                for(float zoom:new float[]{.8f,1.84f}) {
                    g.pose().pushMatrix();g.pose().translate(140,32).scale(zoom,zoom);
                    var clipping=WordKaraoke.painter(g,true);clipping.clip(0,0,100,30);
                    check(g.containsPointInScissor(Math.round(140+30*zoom),Math.round(32+10*zoom)),"Translated/scaled word clipping was transformed twice");
                    check(!g.containsPointInScissor(Math.round(140+110*zoom),Math.round(32+10*zoom)),"Word clipping must stay within its bounds");
                    clipping.unclip();g.pose().popMatrix();
                }
                long[] samples={1100,2650,3900,4250,4800};
                for(int i=0;i<samples.length;i++) {
                    g.text(font,"Playback "+samples[i]+" ms",22,24+i*40,0xFFBBBBBB,false);
                    WordKaraoke.draw(g,line,line.text(),0,samples[i],150,22+i*40,22,0xFF7BE8CE,true);
                }
                g.pose().pushMatrix();g.pose().translate(28,220).scale(.75f,.75f);
                WordKaraoke.draw(g,estimated,WordKaraoke.fit(WordKaraoke.painter(g,true),estimated.text(),480,14),0,3500,0,0,14,0xFF7BE8CE,true);
                g.pose().popMatrix();
            }
        });
        c.waitTicks(3);c.takeScreenshot("word-timing-independent");
        c.runOnClient(mc -> mc.gui.setScreen(null));
        System.out.println("MUSIC_QA word timing parsers, independent progress, renderer and duration glow OK");
    }
    static void layoutRegression(ClientGameTestContext c) throws Exception {
        int width=c.computeOnClient(mc->DualMusicHud.config().width);
        float scale=c.computeOnClient(mc->DualMusicHud.config().scale);
        c.runOnClient(mc -> {
            DualMusicHud.config().width=250;DualMusicHud.config().scale=.8f;
            var field=LyricsService.class.getDeclaredField("lines");field.setAccessible(true);
            field.set(null,List.of(new LyricsService.Line(0,"A deliberately long lyric line must stay inside the small music HUD and keep its karaoke wave",List.of()),new LyricsService.Line(8000,"Following line",List.of())));
            var file=java.nio.file.Path.of(System.getenv("APPDATA"),"DualMusicHUD","media.json");
            java.nio.file.Files.writeString(file,"{\"provider\":\"Spotify\",\"title\":\"Orbit\",\"artist\":\"Studio\",\"durationMs\":120000,\"positionMs\":2500,\"playing\":true}");
        });
        c.setScreen(() -> new HudDragScreen(null));c.waitTicks(8);c.takeScreenshot("regression-mini-250-scale08");
        c.setScreen(() -> new MediaControlScreen(null));c.waitTicks(8);c.takeScreenshot("regression-big-line-only");
        c.runOnClient(mc -> {mc.gui.setScreen(null);DualMusicHud.config().width=width;DualMusicHud.config().scale=scale;});
        System.out.println("MUSIC_QA real HUD line-only wave and narrow layout regression OK");
    }

}
