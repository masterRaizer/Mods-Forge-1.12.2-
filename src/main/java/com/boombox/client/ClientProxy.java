package com.boombox.client;

import com.boombox.client.gui.GuiPlayer;
import com.boombox.client.render.TileBoomboxRenderer;
import com.boombox.common.CommonProxy;
import com.boombox.common.TileBoombox;
import com.boombox.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;

import java.util.UUID;

public class ClientProxy extends CommonProxy {
    @Override
    public void preInit(FMLPreInitializationEvent e) {
        super.preInit(e);
        MinecraftForge.EVENT_BUS.register(new ClientEvents());
        if (System.getProperty("boombox.autotest") != null) {
            // development-only scripted check; the class is not shipped in the release jar
            try {
                MinecraftForge.EVENT_BUS.register(Class.forName("com.boombox.client.gui.DevAutotest").newInstance());
            } catch (ReflectiveOperationException ex) {
                com.boombox.Boombox.LOG.error("Boombox autotest not available", ex);
            }
        }
    }

    @Override
    public void init(FMLInitializationEvent e) {
        super.init(e);
        ClientRegistry.bindTileEntitySpecialRenderer(TileBoombox.class, new TileBoomboxRenderer());
        OpenKey.register();
    }

    @Override
    public void openPlayer(UUID box) {
        NBTTagCompound t = new NBTTagCompound();
        t.setUniqueId("box", box);
        Net.toServer("sub", t);
        Minecraft mc = Minecraft.getMinecraft();
        mc.addScheduledTask(() -> mc.displayGuiScreen(new GuiPlayer(box)));
    }

    @Override
    public void onClientMessage(String type, NBTTagCompound tag) {
        Minecraft.getMinecraft().addScheduledTask(() -> ClientState.onMessage(type, tag));
    }

    @Override
    public void onClientData(byte kind, String id, String rev, int offset, int total, byte[] data) {
        Minecraft.getMinecraft().addScheduledTask(() -> Downloads.onData(kind, id, rev, offset, total, data));
    }
}
