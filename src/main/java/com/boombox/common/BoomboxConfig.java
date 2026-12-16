package com.boombox.common;

import com.boombox.Boombox;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.config.ConfigManager;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

@Config(modid = Boombox.MODID)
@Mod.EventBusSubscriber(modid = Boombox.MODID)
public class BoomboxConfig {
    @Config.Comment("Server settings")
    public static final Server server = new Server();
    @Config.Comment("Client settings")
    public static final Client client = new Client();

    public static class Server {
        @Config.Comment("Music folder, relative to the server folder (or absolute). Subfolders become playlists.")
        public String musicFolder = "boombox/music";
        @Config.Comment("Converted-file cache folder, relative to the server folder (or absolute).")
        public String cacheFolder = "boombox/cache";
        @Config.Comment("Path to ffmpeg. Empty = boombox/ffmpeg/ffmpeg(.exe), then ffmpeg on PATH. Without ffmpeg only .ogg files are used.")
        public String ffmpegPath = "";
        @Config.Comment("Radius a new boombox is heard at, in blocks.")
        @Config.RangeInt(min = 1, max = 512)
        public int defaultRadius = 32;
        @Config.Comment("Smallest radius the owner can type in the menu.")
        @Config.RangeInt(min = 1, max = 512)
        public int minRadius = 8;
        @Config.Comment("Largest radius the owner can type in the menu.")
        @Config.RangeInt(min = 1, max = 512)
        public int maxRadius = 64;
        @Config.Comment("Upload speed per player, in KB per tick (20 ticks per second).")
        @Config.RangeInt(min = 16, max = 8192)
        public int uploadKbPerTick = 384;
        @Config.Comment("Vorbis quality for converted files (0-10).")
        @Config.RangeInt(min = 0, max = 10)
        public int oggQuality = 5;
        @Config.Comment("Threads used to convert files.")
        @Config.RangeInt(min = 1, max = 16)
        public int convertThreads = 2;
    }

    public static class Client {
        @Config.Comment("Show the 'Now playing' card at the right side of the screen.")
        public boolean showHud = true;
        @Config.Comment("Vertical position of the card, 0 = top, 50 = middle, 100 = bottom.")
        @Config.RangeInt(min = 0, max = 100)
        public int hudY = 50;
        @Config.Comment("Note particles and pulsing speakers.")
        public boolean effects = true;
        @Config.Comment("Size of the downloaded-music cache, in MB.")
        @Config.RangeInt(min = 64, max = 1048576)
        public int cacheSizeMb = 2048;
    }

    @SubscribeEvent
    public static void onChanged(ConfigChangedEvent.OnConfigChangedEvent e) {
        if (Boombox.MODID.equals(e.getModID())) ConfigManager.sync(Boombox.MODID, Config.Type.INSTANCE);
    }

    public static void save() {
        ConfigManager.sync(Boombox.MODID, Config.Type.INSTANCE);
    }

    public static int clampRadius(int r) {
        int lo = Math.min(server.minRadius, server.maxRadius);
        return Math.max(lo, Math.min(server.maxRadius, r));
    }
}
