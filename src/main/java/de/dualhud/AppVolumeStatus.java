package de.dualhud;
import java.nio.file.*;
import com.google.gson.JsonParser;
final class AppVolumeStatus {
    private static final Path FILE=Path.of(System.getenv().getOrDefault("APPDATA",System.getProperty("user.home")),"DualMusicHUD","app-volume.json");
    private static long checked;
    private static int value=-1;
    private static String source="";
    static int read(String provider) {
        long now=System.currentTimeMillis();
        if(now-checked>400) {
            checked=now;value=-1;source="";
            try {
                if(now-Files.getLastModifiedTime(FILE).toMillis()<4000) {
                    var data=JsonParser.parseString(Files.readString(FILE)).getAsJsonObject();
                    value=data.get("volume").getAsInt();source=data.get("source").getAsString().toLowerCase(java.util.Locale.ROOT);
                }
            } catch(Exception ignored) {}
        }
        boolean matches=provider.equals("Spotify")?source.contains("spotify"):provider.equals("Apple Music")&&(source.contains("applemusic")||source.contains("itunes"));
        return matches&&value>=0?Math.clamp(value,0,100):-1;
    }
}
