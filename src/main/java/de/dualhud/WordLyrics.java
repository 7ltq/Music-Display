package de.dualhud;

import com.google.gson.*;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.regex.*;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.XMLConstants;
import org.w3c.dom.*;
import org.xml.sax.InputSource;
import java.io.StringReader;

/** Parses source timings without distributing a line duration across words. */
final class WordLyrics {
    private static final Pattern TAG=Pattern.compile("<([0-9]{1,3}:[0-9]{2}(?:\\.[0-9]{1,3})?)>");
    private static final Pattern ROW=Pattern.compile("\\[([0-9]{1,3}:[0-9]{2}(?:\\.[0-9]{1,3})?)\\](.*)");
    private static final HttpClient HTTP=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private static final String API="https://api.amll.dev/v1/lyrics/";
    private WordLyrics() {}

    static long time(String value) {
        String s=value.strip();
        if(s.endsWith("ms")) return Math.round(Double.parseDouble(s.substring(0,s.length()-2)));
        if(s.endsWith("s")) return Math.round(Double.parseDouble(s.substring(0,s.length()-1))*1000);
        String[] parts=s.split(":");
        double seconds=0;
        for(String part:parts) seconds=seconds*60+Double.parseDouble(part);
        if(!Double.isFinite(seconds)||seconds<0) throw new IllegalArgumentException("Invalid timestamp");
        return Math.round(seconds*1000);
    }
    static List<LyricsService.Word> fromStarts(String text,List<Long> times,long end) {
        var spans=new ArrayList<int[]>();var m=Pattern.compile("\\S+").matcher(text);
        while(m.find()) spans.add(new int[]{m.start(),m.end()});
        if(times.size()!=spans.size()) return List.of();
        var out=new ArrayList<LyricsService.Word>();
        for(int i=0;i<spans.size();i++) {
            long begin=times.get(i), finish=i+1<times.size()?times.get(i+1):end;
            if(finish<=begin) return List.of();
            int[] span=spans.get(i);
            out.add(new LyricsService.Word(text.substring(span[0],span[1]),begin,finish,span[0],span[1]));
        }
        return List.copyOf(out);
    }
    static List<LyricsService.Line> parseLrc(String source) {
        record Pending(long start,String raw) {}
        var rows=new ArrayList<Pending>();
        for(String raw:source.split("\\R")) { var m=ROW.matcher(raw.strip()); if(m.matches()) rows.add(new Pending(time(m.group(1)),m.group(2))); }
        rows.sort(Comparator.comparingLong(Pending::start));
        var out=new ArrayList<LyricsService.Line>();
        for(int r=0;r<rows.size();r++) {
            var row=rows.get(r);var matcher=TAG.matcher(row.raw());
            var marks=new ArrayList<Long>();var ends=new ArrayList<Integer>();var starts=new ArrayList<Integer>();
            while(matcher.find()){ marks.add(time(matcher.group(1)));starts.add(matcher.start());ends.add(matcher.end()); }
            String clean=TAG.matcher(row.raw()).replaceAll("").strip().replaceAll("\\s+"," ");
            if(clean.isEmpty()) continue;
            var words=new ArrayList<LyricsService.Word>();int cursor=0;
            for(int i=0;i<marks.size();i++) {
                String chunk=row.raw().substring(ends.get(i),i+1<marks.size()?starts.get(i+1):row.raw().length()).strip().replaceAll("\\s+"," ");
                if(chunk.isEmpty()) continue; // An explicit closing timestamp is a boundary, not a word.
                int from=clean.indexOf(chunk,cursor);
                long end=i+1<marks.size()?marks.get(i+1):(r+1<rows.size()?rows.get(r+1).start():-1);
                if(from<0||end<=marks.get(i)) { words.clear();break; }
                words.add(new LyricsService.Word(chunk,marks.get(i),end,from,from+chunk.length()));cursor=from+chunk.length();
            }
            // Partial timing must not create fabricated timings for the missing text.
            String joined=words.stream().map(LyricsService.Word::text).reduce("",(a,b)->a+b).replaceAll("\\s+","");
            if(!joined.equals(clean.replaceAll("\\s+",""))) words.clear();
            out.add(new LyricsService.Line(row.start(),clean,words.stream().map(LyricsService.Word::begin).toList(),words));
        }
        return List.copyOf(out);
    }
    private record Piece(String text,long begin,long end,int from,int to) {}
    static List<LyricsService.Line> parseTtml(String xml) throws Exception {
        var factory=DocumentBuilderFactory.newInstance();factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities",false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities",false);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD,"");factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");
        var document=factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
        var paragraphs=document.getElementsByTagNameNS("*","p");var out=new ArrayList<LyricsService.Line>();
        for(int i=0;i<paragraphs.getLength();i++) {
            Element paragraph=(Element)paragraphs.item(i);
            if(!paragraph.hasAttribute("begin")||!paragraph.hasAttribute("end")) continue;
            long begin=time(paragraph.getAttribute("begin")),end=time(paragraph.getAttribute("end"));
            var text=new StringBuilder();var pieces=new ArrayList<Piece>();collect(paragraph,text,pieces,begin,end,false);
            String raw=text.toString();var words=new ArrayList<LyricsService.Word>();
            var tokens=Pattern.compile("\\S+").matcher(raw);
            while(tokens.find()) {
                long wb=Long.MAX_VALUE,we=-1;boolean covered=true;
                for(int c=tokens.start();c<tokens.end();c++) {
                    boolean found=false;
                    for(var piece:pieces) if(c>=piece.from()&&c<piece.to()) {wb=Math.min(wb,piece.begin());we=Math.max(we,piece.end());found=true;}
                    if(!found){covered=false;break;}
                }
                if(covered && we>wb) words.add(new LyricsService.Word(tokens.group(),wb,we,tokens.start(),tokens.end()));
            }
            // CJK lyric sources commonly place each timed unit in adjacent spans without spaces.
            if(raw.codePoints().anyMatch(cp -> Character.UnicodeScript.of(cp)==Character.UnicodeScript.HAN || Character.UnicodeScript.of(cp)==Character.UnicodeScript.HIRAGANA || Character.UnicodeScript.of(cp)==Character.UnicodeScript.KATAKANA) && pieces.size()>1) {
                words.clear();
                for(var piece:pieces) {
                    String unit=piece.text().strip();if(unit.isBlank())continue;
                    int left=piece.from()+piece.text().indexOf(unit);
                    words.add(new LyricsService.Word(unit,piece.begin(),piece.end(),left,left+unit.length()));
                }
            }
            if(raw.isBlank())continue;
            String clean=raw.strip();int trim=raw.indexOf(clean);
            var adjusted=new ArrayList<LyricsService.Word>();
            for(var word:words) adjusted.add(new LyricsService.Word(word.text(),word.begin(),word.end(),word.from()-trim,word.to()-trim));
            out.add(new LyricsService.Line(begin,clean,adjusted.stream().map(LyricsService.Word::begin).toList(),adjusted));
        }
        out.sort(Comparator.comparingLong(LyricsService.Line::ms));return List.copyOf(out);
    }
    private static void collect(Element element,StringBuilder text,List<Piece> pieces,long begin,long end,boolean timed) {
        String role=element.getAttributeNS("http://www.w3.org/ns/ttml#metadata","role");
        if(role.contains("translation")||role.contains("roman")||role.contains("x-bg"))return;
        if(element.hasAttribute("begin")&&element.hasAttribute("end")) {
            begin=time(element.getAttribute("begin"));end=time(element.getAttribute("end"));
            if("span".equals(element.getLocalName()))timed=true;
        }
        for(Node child=element.getFirstChild();child!=null;child=child.getNextSibling()) {
            if(child instanceof Element e) {collect(e,text,pieces,begin,end,timed);continue;}
            if(child.getNodeType()!=Node.TEXT_NODE)continue;
            String value=child.getTextContent().replaceAll("\\s+"," ");int from=text.length();text.append(value);
            if(timed && end>begin && !value.isBlank()) pieces.add(new Piece(value,begin,end,from,text.length()));
        }
    }
    /** Add matched word timings without changing the existing line text or line anchors. */
    static List<LyricsService.Line> enrich(List<LyricsService.Line> baseline,List<LyricsService.Line> precise) {
        var result=new ArrayList<LyricsService.Line>();
        for(var line:baseline) {
            var spans=new ArrayList<int[]>();var matches=Pattern.compile("\\S+").matcher(line.text());
            while(matches.find())spans.add(new int[]{matches.start(),matches.end()});
            LyricsService.Line best=null;long distance=1501;
            for(var candidate:precise) {
                if(candidate.words().size()!=spans.size() || candidate.words().isEmpty())continue;
                long delta=Math.abs(candidate.words().getFirst().begin()-line.ms());
                if(delta>=distance)continue;
                boolean same=true;
                for(int w=0;w<spans.size();w++) {
                    var span=spans.get(w);
                    if(!normalize(line.text().substring(span[0],span[1])).equals(normalize(candidate.words().get(w).text()))){same=false;break;}
                }
                if(same){best=candidate;distance=delta;}
            }
            if(best==null || !line.words().isEmpty()){result.add(line);continue;}
            long shift=line.ms()-best.words().getFirst().begin();var words=new ArrayList<LyricsService.Word>();
            for(int w=0;w<spans.size();w++) {
                var span=spans.get(w);var source=best.words().get(w);
                words.add(new LyricsService.Word(line.text().substring(span[0],span[1]),source.begin()+shift,source.end()+shift,span[0],span[1]));
            }
            result.add(new LyricsService.Line(line.ms(),line.text(),words.stream().map(LyricsService.Word::begin).toList(),words));
        }
        return List.copyOf(result);
    }

    static List<LyricsService.Line> lookup(MediaBridge.Track track) throws Exception {
        var search=get(API+"search?musicName="+encode(track.title())+"&artistName="+encode(track.artist())+"&pageSize=8");
        var items=search.getAsJsonObject("data").getAsJsonArray("items");
        for(var element:items) {
            var item=element.getAsJsonObject();
            if(!matches(item,"musicNames",track.title())||!matches(item,"artistNames",track.artist()))continue;
            var data=get(API+"get?id="+item.get("id").getAsString()).getAsJsonObject("data");
            if(!data.has("lyrics"))continue;
            var lines=parseTtml(data.get("lyrics").getAsString());
            long last=lines.stream().flatMap(line->line.words().stream()).mapToLong(LyricsService.Word::end).max().orElse(0);
            if(last>0 && (track.durationMs()<=0||last<=track.durationMs()+2000)) return lines;
        }
        return List.of();
    }
    private static boolean matches(JsonObject item,String key,String expected) {
        for(var value:item.getAsJsonArray(key)) if(normalize(value.getAsString()).equals(normalize(expected)))return true;
        return false;
    }
    private static String normalize(String s){return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]","");}
    private static String encode(String s){return URLEncoder.encode(s,StandardCharsets.UTF_8);}
    private static JsonObject get(String url) throws Exception {
        var request=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(6)).header("User-Agent","MusicDisplay/1.0.6 (github.com/7ltq/Music-Display)").GET().build();
        var response=HTTP.send(request,HttpResponse.BodyHandlers.ofString());
        if(response.statusCode()!=200||response.body().length()>2_000_000)throw new java.io.IOException("Lyrics HTTP "+response.statusCode());
        return JsonParser.parseString(response.body()).getAsJsonObject();
    }
}
