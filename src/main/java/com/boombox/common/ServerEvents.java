package com.boombox.common;

import com.boombox.net.Net;
import com.boombox.net.Uploads;
import com.boombox.state.BoomboxData;
import com.boombox.state.BoomboxManager;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

public class ServerEvents {
    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        MinecraftServer s = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (s == null || s.getWorld(0) == null) return;
        BoomboxManager.get(s).tick(s);
        Uploads.tick(s);
        Net.tickProgress(s);
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.player instanceof EntityPlayerMP) Net.sendInitial((EntityPlayerMP) e.player);
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        Uploads.forget(e.player.getUniqueID());
    }

    @SubscribeEvent
    public void onBreak(BlockEvent.BreakEvent e) {
        if (!(e.getState().getBlock() instanceof BlockBoombox) || !(e.getPlayer() instanceof EntityPlayerMP)) return;
        TileEntity te = e.getWorld().getTileEntity(e.getPos());
        if (!(te instanceof TileBoombox) || ((TileBoombox) te).getId() == null) return;
        EntityPlayerMP p = (EntityPlayerMP) e.getPlayer();
        BoomboxData d = BoomboxManager.get(p.getServer()).box(((TileBoombox) te).getId());
        if (d != null && !d.isOwner(p.getUniqueID(), Net.isOp(p))) {
            e.setCanceled(true);
            p.sendStatusMessage(new TextComponentTranslation("boombox.msg.notOwner", d.ownerName), true);
        }
    }
}
