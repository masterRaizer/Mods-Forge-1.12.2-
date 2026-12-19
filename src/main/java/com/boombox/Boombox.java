package com.boombox;

import com.boombox.common.CommandBoombox;
import com.boombox.common.CommonProxy;
import com.boombox.library.MusicLibrary;
import com.boombox.net.Net;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppingEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(modid = Boombox.MODID, name = Boombox.NAME, version = Boombox.VERSION, acceptedMinecraftVersions = "[1.12.2]",
        acceptableRemoteVersions = "[0.1.0,0.2)")
public class Boombox {
    public static final String MODID = "boombox";
    public static final String NAME = "Boombox";
    /** Network version: stays 0.1.0 while the protocol is unchanged, so 0.1.0 clients can join (they require an exact match). */
    public static final String VERSION = "0.1.0";
    public static final Logger LOG = LogManager.getLogger(NAME);

    @SidedProxy(clientSide = "com.boombox.client.ClientProxy", serverSide = "com.boombox.common.CommonProxy")
    public static CommonProxy proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent e) {
        Net.init();
        proxy.preInit(e);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent e) {
        proxy.init(e);
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent e) {
        e.registerServerCommand(new CommandBoombox());
        MusicLibrary.start(e.getServer());
    }

    @Mod.EventHandler
    public void serverStopping(FMLServerStoppingEvent e) {
        MusicLibrary.stop();
    }
}
