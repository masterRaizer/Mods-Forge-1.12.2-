package com.boombox.common;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;

import java.util.UUID;

public class CommonProxy {
    public void preInit(FMLPreInitializationEvent e) {
        MinecraftForge.EVENT_BUS.register(new ServerEvents());
    }

    public void init(FMLInitializationEvent e) {
    }

    /** Opens the player menu for a boombox (client only). */
    public void openPlayer(UUID box) {
    }

    /** A message from the server arrived (client only). */
    public void onClientMessage(String type, NBTTagCompound tag) {
    }

    /** A file chunk from the server arrived (client only). */
    public void onClientData(byte kind, String id, String rev, int offset, int total, byte[] data) {
    }
}
