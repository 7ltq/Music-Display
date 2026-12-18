package de.dualhud;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LyricsService {
   private static final Pattern WORD = Pattern.compile("<(\\d{2,3}):(\\d{2})(?:\\.(\\d{1,3}))?>");
   private static final Pattern LRC = Pattern.compile("\\[(\\d{2,3}):(\\d{2})(?:\\.(\\d{1,3}))?\\](.*)");
   private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
      Thread t = new Thread(r, "DualMusicHUD-Lyrics");
      t.setDaemon(true);
      return t;
   });
   private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6L)).build();
   private static volatile List<LyricsService.Line> lines = List.of();
   private static volatile List<String> plainLines = List.of();
   private static volatile String current = "";
   private static volatile String requested = "";
   private static volatile long retryAfterMs = 0L;

   private LyricsService() {
   }

   public static void update(MediaBridge.Track track) {
      if (track != null && track.title() != null && !track.title().isBlank()) {
         String id = track.title() + track.artist() + track.durationMs();
         long now = System.currentTimeMillis();
         if (!id.equals(current) || lines.isEmpty() && plainLines.isEmpty() && now >= retryAfterMs) {
            current = id;
            if (!id.equals(requested)) {
               lines = List.of();
               plainLines = List.of();
            }

            requested = id;
            retryAfterMs = now + 60000L;
            EXEC.submit(() -> fetch(track, id));
         }
      } else {
         lines = List.of();
         plainLines = List.of();
         current = "";
      }
   }

   public static boolean hasSyncedLyrics() {
      return !lines.isEmpty();
   }

   public static boolean hasPlainLyrics() {
      return lines.isEmpty() && !plainLines.isEmpty();
   }

   public static List<String> plainLines() {
      return hasPlainLyrics() ? plainLines : List.of();
   }

   public static String currentLine(long ms) {
      List<LyricsService.Line> all = lines;
      int lo = 0;
      int hi = all.size() - 1;
      int found = -1;

      while (lo <= hi) {
         int mid = lo + hi >>> 1;
         if (all.get(mid).ms() <= ms) {
            found = mid;
            lo = mid + 1;
         } else {
            hi = mid - 1;
         }
      }

      return found < 0 ? "" : all.get(found).text();
   }

   public static String nextLine(long ms) {
      List<LyricsService.Line> all = lines;
      int lo = 0;
      int hi = all.size() - 1;
      int next = all.size();

      while (lo <= hi) {
         int mid = lo + hi >>> 1;
         if (all.get(mid).ms() > ms) {
            next = mid;
            hi = mid - 1;
         } else {
            lo = mid + 1;
         }
      }

      return next < all.size() ? all.get(next).text() : "";
   }

   public static List<LyricsService.TimedLine> upcoming(long ms, long durationMs, int limit) {
      List<LyricsService.Line> all = lines;
      if (!all.isEmpty() && limit > 0) {
         int found = -1;
         int lo = 0;
         int hi = all.size() - 1;

         while (lo <= hi) {
            int mid = lo + hi >>> 1;
            if (all.get(mid).ms() <= ms) {
               found = mid;
               lo = mid + 1;
            } else {
               hi = mid - 1;
            }
         }

         int start = Math.max(0, found);
         List<LyricsService.TimedLine> result = new ArrayList<>();

         for (int i = start; i < all.size() && result.size() < limit; i++) {
            LyricsService.Line line = all.get(i);
            long end = i + 1 < all.size() ? all.get(i + 1).ms() : durationMs;
            if (end <= line.ms()) {
               end = line.ms() + 3500L;
            }

            if (end > ms) {
               result.add(new LyricsService.TimedLine(line.text(), line.ms(), end, line.wordTimes(), line.words().isEmpty() ? WordLyrics.fromStarts(line.text(),line.wordTimes(),end) : line.words()));
            }
         }

         return result;
      } else {
         return List.of();
      }
   }

   public static LyricsService.TimedLine timedLine(long ms, long durationMs) {
      List<LyricsService.Line> all = lines;
      int lo = 0;
      int hi = all.size() - 1;
      int found = -1;

      while (lo <= hi) {
         int mid = lo + hi >>> 1;
         if (all.get(mid).ms() <= ms) {
            found = mid;
            lo = mid + 1;
         } else {
            hi = mid - 1;
         }
      }

      if (found < 0) {
         return null;
      }

      LyricsService.Line line = all.get(found);
      long end = found + 1 < all.size() ? all.get(found + 1).ms() : durationMs;
      if (end <= line.ms()) {
         end = line.ms() + 3500L;
      }

      return new LyricsService.TimedLine(line.text(), line.ms(), end, line.wordTimes(), line.words().isEmpty() ? WordLyrics.fromStarts(line.text(),line.wordTimes(),end) : line.words());
   }

   private static void fetch(MediaBridge.Track track, String id) {
      try {
         JsonObject data;
         try {data=lookupLyrics(track.title(),track.artist(),track.durationMs(),track.album());}
         catch(Exception failure) {data=null;DiagnosticLog.record("LYRICS_LRCLIB_UNAVAILABLE "+failure.getClass().getSimpleName());}
         if (!id.equals(current)) {
            return;
         }

         List<LyricsService.Line> parsed = new ArrayList<>();
         if (hasTimed(data)) parsed.addAll(WordLyrics.parseLrc(data.get("syncedLyrics").getAsString()));
         parsed.sort(Comparator.comparingLong(LyricsService.Line::ms));
         List<String> plain = List.of();
         if (parsed.isEmpty() && data != null && data.has("plainLyrics") && !data.get("plainLyrics").isJsonNull()) {
            String raw = data.get("plainLyrics").getAsString();
            List<String> collected = new ArrayList<>();

            for (String entry : raw.split("\\R")) {
               String lyric = entry.strip();
               if (!lyric.isBlank() && collected.size() < 250) {
                  collected.add(lyric);
               }
            }

            plain = List.copyOf(collected);
         }

         if (id.equals(current)) {
            lines = List.copyOf(parsed);
            plainLines = plain;
            DiagnosticLog.record("LYRICS_SYNCED=" + parsed.size() + " PLAIN=" + plain.size());
            // Publish the quick line-level result before looking for word-level TTML.
            if (parsed.stream().noneMatch(line -> !line.words().isEmpty())) {
               try {
                  var precise = WordLyrics.lookup(track);
                  if (id.equals(current) && !precise.isEmpty()) {
                     lines = parsed.isEmpty() ? precise : WordLyrics.enrich(parsed,precise);
                     plainLines = List.of();
                     DiagnosticLog.record("LYRICS_WORD_SOURCE=AMLL LINES=" + precise.size());
                  } else if(id.equals(current)) {
                     DiagnosticLog.record("LYRICS_WORD_SOURCE=NONE ESTIMATED_WAVE");
                  }
               } catch (Exception unavailable) {
                  DiagnosticLog.record("LYRICS_WORD_SOURCE_UNAVAILABLE " + unavailable.getClass().getSimpleName());
               }
            }
         }
      } catch (Exception ex) {
         DiagnosticLog.record("LYRICS_ERROR " + ex.getClass().getSimpleName() + " " + ex.getMessage());
      }
   }

   private static JsonObject lookupLyrics(String title, String artist, long durationMs, String album) throws Exception {
      String base = "https://lrclib.net/api/get?track_name=" + enc(title) + "&artist_name=" + enc(artist);
      String exact = base;
      if (album != null && !album.isBlank()) {
         exact = exact + "&album_name=" + enc(album);
      }

      if (durationMs > 0L) {
         exact = exact + "&duration=" + durationMs / 1000L;
      }

      JsonObject result = fetchOne(exact);
      if (hasTimed(result)) {
         return result;
      }

      JsonObject fallback = hasLyrics(result) ? result : null;
      result = fetchOne(base);
      if (hasTimed(result)) {
         return result;
      }

      if (fallback == null && hasLyrics(result)) {
         fallback = result;
      }

      String search = "https://lrclib.net/api/search?track_name=" + enc(title) + "&artist_name=" + enc(artist);
      HttpRequest request = HttpRequest.newBuilder(URI.create(search))
         .header("User-Agent", "MusicDisplay/1.0 (Minecraft Fabric)")
         .timeout(Duration.ofSeconds(12L))
         .GET()
         .build();

      HttpResponse<String> response;
      try {
         response = HTTP.send(request, BodyHandlers.ofString());
      } catch (Exception ex) {
         if (fallback != null) {
            return fallback;
         }

         throw ex;
      }

      if (response.statusCode() != 200) {
         return fallback;
      }

      JsonArray results = JsonParser.parseString(response.body()).getAsJsonArray();
      String normalizedTitle = normalize(title);
      String normalizedArtist = normalize(artist);
      JsonObject best = null;
      long bestDiff = Long.MAX_VALUE;
      boolean bestTimed = false;

      for (JsonElement element : results) {
         if (element.isJsonObject()) {
            JsonObject entry = element.getAsJsonObject();
            if (hasLyrics(entry)) {
               String candidateTitle = entry.has("trackName") ? entry.get("trackName").getAsString() : "";
               String candidateArtist = entry.has("artistName") ? entry.get("artistName").getAsString() : "";
               if (normalize(candidateTitle).equals(normalizedTitle)) {
                  String candidateArtists = normalize(candidateArtist);
                  if (normalizedArtist.isBlank() || candidateArtists.contains(normalizedArtist) || normalizedArtist.contains(candidateArtists)) {
                     long difference = 0L;
                     if (durationMs > 0L && entry.has("duration") && !entry.get("duration").isJsonNull()) {
                        difference = Math.abs(durationMs / 1000L - entry.get("duration").getAsLong());
                        if (difference > 18L) {
                           continue;
                        }
                     }

                     boolean synced = hasTimed(entry);
                     if (best == null || synced && !bestTimed || synced == bestTimed && difference < bestDiff) {
                        best = entry;
                        bestDiff = difference;
                        bestTimed = synced;
                     }
                  }
               }
            }
         }
      }

      return best != null ? best : fallback;
   }

   private static JsonObject fetchOne(String url) throws Exception {
      HttpRequest request = HttpRequest.newBuilder(URI.create(url))
         .header("User-Agent", "MusicDisplay/1.0 (Minecraft Fabric)")
         .timeout(Duration.ofSeconds(12L))
         .GET()
         .build();
      HttpResponse<String> response = HTTP.send(request, BodyHandlers.ofString());
      if (response.statusCode() != 200) {
         return null;
      }

      JsonElement json = JsonParser.parseString(response.body());
      return json.isJsonObject() ? json.getAsJsonObject() : null;
   }

   private static boolean hasLyrics(JsonObject obj) {
      return hasTimed(obj) || obj != null && obj.has("plainLyrics") && !obj.get("plainLyrics").isJsonNull() && !obj.get("plainLyrics").getAsString().isBlank();
   }

   private static boolean hasTimed(JsonObject obj) {
      return obj != null && obj.has("syncedLyrics") && !obj.get("syncedLyrics").isJsonNull() && !obj.get("syncedLyrics").getAsString().isBlank();
   }

   private static String normalize(String text) {
      return text.toLowerCase(Locale.ROOT).replaceAll("\\([^)]*\\)", "").replaceAll("\\[[^]]*\\]", "").replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
   }

   private static List<Long> parseWordTimes(String raw, String clean) {
      Matcher m = WORD.matcher(raw);
      List<Long> starts = new ArrayList<>();

      while (m.find()) {
         String fraction = m.group(3);
         long part = fraction == null ? 0L : Long.parseLong(fraction) * (fraction.length() == 1 ? 100 : (fraction.length() == 2 ? 10 : 1));
         starts.add((Long.parseLong(m.group(1)) * 60L + Long.parseLong(m.group(2))) * 1000L + part);
      }

      int words = clean.split(" ").length;
      return starts.size() == words ? List.copyOf(starts) : List.of();
   }

   public static long vocalEndMs(LyricsService.TimedLine line) {
      if (line == null) {
         return 0L;
      }

      long start = line.startMs();
      long end = Math.max(start + 200L, line.endMs());
      if (!line.words().isEmpty()) {
         return line.words().stream().mapToLong(Word::end).max().orElse(end);
      } else {
         long gap = end - start;
         if (gap <= 9000L) {
            return end;
         }

         int chars = line.text() == null ? 0 : line.text().length();
         long maxVocal = Math.max(4800L, Math.min(10000L, 1400L + chars * 185L));
         return Math.min(end - 250L, start + maxVocal);
      }
   }

   public static boolean vocalActive(LyricsService.TimedLine line, long playbackMs) {
      return line != null && playbackMs >= line.startMs() && playbackMs < vocalEndMs(line);
   }

   public static float highlightFraction(LyricsService.TimedLine line, long playbackMs) {
      if (line == null || line.text() == null || line.text().isBlank()) {
         return 0.0F;
      }

      if (playbackMs <= line.startMs()) {
         return 0.0F;
      }

      if (playbackMs >= vocalEndMs(line)) {
         return 1.0F;
      }

      if (line.wordTimes() != null && !line.wordTimes().isEmpty()) {
         return Math.max(0.0F, Math.min(1.0F, frontierForWords(line, playbackMs, line.text()) / Math.max(1.0F, line.text().length())));
      }

      long length = Math.max(200L, vocalEndMs(line) - line.startMs());
      return Math.max(0.0F, Math.min(1.0F, (float)(playbackMs - line.startMs()) / (float)length));
   }

   /** Legacy aggregate for line scrolling and highlighting only. Word rendering uses Word.progress. */
   public static float frontierForWords(TimedLine line, long ms, String text) {
      float frontier=0;
      for (Word word:line.words()) {
         if(ms<word.begin()) break;
         frontier=Math.max(frontier,word.from()+(word.to()-word.from())*word.progress(ms));
      }
      return Math.min(text.length(),frontier);
   }

   private static String enc(String s) {
      return URLEncoder.encode(s, StandardCharsets.UTF_8);
   }

   /** Estimated timings retain the legacy animation when the source has line timings only. */
   public static List<Word> animationWords(TimedLine line) {
      if(!line.words().isEmpty())return line.words();
      var matcher=Pattern.compile("\\S+").matcher(line.text());var spans=new ArrayList<int[]>();
      float total=0;
      while(matcher.find()) {spans.add(new int[]{matcher.start(),matcher.end()});int length=matcher.end()-matcher.start();total+=.7f*length+.8f*(float)Math.sqrt(length);}
      if(total<=0)return List.of();
      long span=Math.max(1,vocalEndMs(line)-line.startMs());float passed=0;
      var estimated=new ArrayList<Word>();
      for(int[] part:spans) {
         int length=part[1]-part[0];long begin=line.startMs()+Math.round(span*passed/total);
         passed+=.7f*length+.8f*(float)Math.sqrt(length);
         long end=line.startMs()+Math.round(span*passed/total);
         estimated.add(new Word(line.text().substring(part[0],part[1]),begin,Math.max(begin+1,end),part[0],part[1]));
      }
      return List.copyOf(estimated);
   }

   public record Word(String text, long begin, long end, int from, int to) {
      public Word {
         if (text == null || end <= begin || from < 0 || to < from) throw new IllegalArgumentException("Invalid word timing");
      }
      public float progress(long now) { return Math.clamp((now-begin)/(float)(end-begin),0f,1f); }
      public float glowStrength() { return Math.clamp(((end-begin)/1000f-.5f)/1.5f,0f,1f); }
      public float glow(long now) {
         if (now < begin) return 0;
         float progress=progress(now);
         float rise=progress*progress;
         float decay=now<=end ? 1f : (float)Math.exp(-(now-end)/240f);
         return glowStrength()*rise*decay;
      }
   }
   public record Line(long ms, String text, List<Long> wordTimes, List<Word> words) {
      public Line(long ms,String text,List<Long> times) { this(ms,text,List.copyOf(times),List.of()); }
      public Line { wordTimes=List.copyOf(wordTimes); words=List.copyOf(words); }
   }
   public record TimedLine(String text, long startMs, long endMs, List<Long> wordTimes, List<Word> words) {
      public TimedLine(String text,long start,long end,List<Long> times) { this(text,start,end,List.copyOf(times),WordLyrics.fromStarts(text,times,end)); }
      public TimedLine { wordTimes=List.copyOf(wordTimes); words=List.copyOf(words); }
   }
}
