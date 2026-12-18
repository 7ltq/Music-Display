package de.dualhud;
import java.nio.file.*;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.*;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.input.*;
final class PlayerFeaturesTest {
 static void field(String name,Object value) throws Exception {var f=LyricsService.class.getDeclaredField(name);f.setAccessible(true);f.set(null,value);}
 static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
 static void run(ClientGameTestContext c) throws Exception {
  var dir=Path.of(System.getenv("APPDATA"),"DualMusicHUD");
  check(dir.toString().contains("isolated-media"),"Isolated seek queue required");
  int offset=c.computeOnClient(mc->DualMusicHud.config().lyricOffsetMs);
  c.runOnClient(mc->{
   field("current","OrbitStudio120000");field("requested","OrbitStudio120000");field("retryAfterMs",Long.MAX_VALUE);
   field("lines",List.of(new LyricsService.Line(0,"First test line",List.of()),new LyricsService.Line(10000,"Second test line",List.of()),new LyricsService.Line(20000,"Third test line",List.of())));
   field("plainLines",List.of());
   Files.writeString(dir.resolve("media.json"),"{\"provider\":\"Spotify\",\"title\":\"Orbit\",\"artist\":\"Studio\",\"durationMs\":120000,\"positionMs\":500,\"playing\":true}");
   Files.writeString(dir.resolve("bridge-queue-heartbeat.txt"),"test");
   DualMusicHud.config().lyricOffsetMs=300;
   DualMusicHud.config().miniGlass=true;
  });
  c.setScreen(()->new MediaControlScreen(null));c.waitTicks(6);
  c.runOnClient(mc->{
   var player=(MediaControlScreen)mc.gui.screen();
   var f=MediaControlScreen.class.getDeclaredField("lyricTargets");f.setAccessible(true);
   var targets=(List<?>)f.get(player);check(targets.size()>=3,"Expected three clickable lyric rows");
   Object row=targets.get(2);var type=row.getClass();
   var xm=type.getDeclaredMethod("x");var ym=type.getDeclaredMethod("y");xm.setAccessible(true);ym.setAccessible(true);
   double x=((Integer)xm.invoke(row))+8,y=((Integer)ym.invoke(row))+5;
   check(player.mouseClicked(new MouseButtonEvent(x,y,new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT,0)),false),"Seek by third lyric row");
   boolean found=false;
   try(var paths=Files.list(dir.resolve("commands"))) {for(var path:paths.toList()){if(Files.readString(path).equals("seek:19700"))found=true;Files.delete(path);}}
   check(found,"Lyric seek must compensate the configured offset");
  });
  c.takeScreenshot("player-glass-clickable-lyrics");
  c.runOnClient(mc->{
   field("lines",List.of(new LyricsService.Line(0,"Привет мир плавная строка",List.of()),new LyricsService.Line(10000,"Следующая строка",List.of())));

  });
  c.waitTicks(6);c.runOnClient(mc->check(LyricsFont.smoothReady(),"Native same-face Cyrillic renderer initialized"));c.takeScreenshot("player-cyrillic-same-font");
  c.runOnClient(mc->Files.writeString(dir.resolve("app-volume.json"),"{\"source\":\"Spotify.exe\",\"volume\":50}"));
  c.waitTicks(10);
  c.runOnClient(mc->{
   var player=(MediaControlScreen)mc.gui.screen();
   var am=MediaControlScreen.class.getDeclaredMethod("volumeLength");am.setAccessible(true);
   var xm=MediaControlScreen.class.getDeclaredMethod("volumeX");xm.setAccessible(true);
   var ym=MediaControlScreen.class.getDeclaredMethod("volumeY");ym.setAccessible(true);
   int art=(Integer)am.invoke(player),y=(Integer)ym.invoke(player),x=(Integer)xm.invoke(player);
   check(y>=4 && y+art+4<=player.height,"Vertical volume handle stays inside the player");
   var event=new MouseButtonEvent(x+2,y+art*.25,new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT,0));
   check(player.mouseClicked(event,false),"App volume press");
   try(var paths=Files.list(dir.resolve("commands"))){check(paths.findAny().isEmpty(),"Volume waits for release");}
   check(player.mouseReleased(event),"App volume release");
   boolean found=false;
   try(var paths=Files.list(dir.resolve("commands"))){for(var path:paths.toList()){if(Files.readString(path).equals("app-volume:75"))found=true;Files.delete(path);}}
   check(found,"App-only volume command");
  });
  c.takeScreenshot("player-volume-slider");
  c.runOnClient(mc->{
   var player=(MediaControlScreen)mc.gui.screen();
   var close=new MouseButtonEvent(player.width-21,20,new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT,0));
   check(player.mouseClicked(close,false),"Close press consumed");
   check(mc.gui.screen()==player,"Close waits for release");
   check(player.mouseReleased(new MouseButtonEvent(20,20,new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT,0))),"Cancel close release");
   check(mc.gui.screen()==player,"Release outside cancels close");
   player.mouseClicked(close,false);player.mouseReleased(close);
   check(mc.gui.screen()!=player,"Close on matching left release");
  });
  c.setScreen(()->new HudDragScreen(null));c.waitTicks(5);c.takeScreenshot("mini-native-glass");
  c.runOnClient(mc->{mc.gui.setScreen(null);DualMusicHud.config().lyricOffsetMs=offset;DualMusicHud.config().miniGlass=false;});
  System.out.println("MUSIC_QA native player glass, same-font Cyrillic and lyric row seek with offset OK");
 }
}
