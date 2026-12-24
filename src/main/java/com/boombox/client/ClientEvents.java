package com.boombox.client;

import com.boombox.Boombox;
import com.boombox.client.audio.AudioEngine;
import com.boombox.client.gui.HudOverlay;
import com.boombox.common.BlockBoombox;
import com.boombox.common.BoomboxConfig;
import com.boombox.common.Registration;
import com.boombox.state.BoomboxData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.block.statemap.StateMap;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.relauncher.Side;

import java.util.Random;

public class ClientEvents {
    private final Random random = new Random();
    private int tick;

    @Mod.EventBusSubscriber(modid = Boombox.MODID, value = Side.CLIENT)
    public static final class Models {
        private Models() {}

        @SubscribeEvent
        public static void models(ModelRegistryEvent e) {
            ModelLoader.setCustomStateMapper(Registration.BLOCK, new StateMap.Builder().ignore(BlockBoombox.PLAYING).build());
            ModelLoader.setCustomModelResourceLocation(Registration.ITEM, 0,
                    new ModelResourceLocation(Registration.ITEM.getRegistryName(), "inventory"));
        }
    }

    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent e) {
        if (e.phase == TickEvent.Phase.START) AudioEngine.update();
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null) return;
        OpenKey.tick();
        Downloads.tick();
        tick++;
        if (BoomboxConfig.client.effects && !mc.isGamePaused()) spawnNotes(mc);
    }

    private void spawnNotes(Minecraft mc) {
        for (BoomboxData d : ClientState.boxes.values()) {
            if (!d.playing) continue;
            float level = AudioEngine.level(d.id);
            if (level <= 0.01f) continue;
            Vec3d p = AudioEngine.where(d);
            if (p == null || mc.player.getDistanceSq(p.x, p.y, p.z) > 32 * 32) continue;
            // louder music, more notes: from one per 1.5 s to about three per second
            float chance = 0.03f + level * 0.15f;
            if (random.nextFloat() > chance) continue;
            boolean held = d.locType == BoomboxData.LOC_PLAYER;
            double x = p.x + (random.nextDouble() - 0.5) * (held ? 0.8 : 0.6);
            double y = p.y + (held ? 0.6 : 0.5) + random.nextDouble() * 0.3;
            double z = p.z + (random.nextDouble() - 0.5) * (held ? 0.8 : 0.6);
            double color = ((tick / 4) % 24) / 24.0;
            mc.world.spawnParticle(EnumParticleTypes.NOTE, x, y, z, color, 0, 0);
        }
    }

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post e) {
        if (e.getType() == RenderGameOverlayEvent.ElementType.ALL) HudOverlay.render(e.getResolution(), e.getPartialTicks());
    }

    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent e) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            AudioEngine.dropAll(true);
            OpenKey.lastOpened = null;
            ClientState.clear();
            Downloads.reset();
            Covers.clear();
        });
    }
}
