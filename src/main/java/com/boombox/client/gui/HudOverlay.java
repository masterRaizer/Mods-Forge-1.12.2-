package com.boombox.client.gui;

import com.boombox.client.ClientState;
import com.boombox.client.Covers;
import com.boombox.client.audio.AudioEngine;
import com.boombox.common.BoomboxConfig;
import com.boombox.library.Track;
import com.boombox.state.BoomboxData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;

/** The small "Now playing" card at the right edge of the screen. */
public final class HudOverlay {
    private static float alpha;
    private static BoomboxData shown;
    private static long lastFrame;

    private HudOverlay() {}

    public static void render(ScaledResolution sr, float partial) {
        Minecraft mc = Minecraft.getMinecraft();
        long now = System.currentTimeMillis();
        float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        if (!BoomboxConfig.client.showHud || mc.gameSettings.hideGUI || mc.currentScreen instanceof GuiPlayer
                || mc.gameSettings.showDebugInfo) {
            alpha = 0;
            return;
        }
        BoomboxData best = null;
        double bestD = Double.MAX_VALUE;
        for (BoomboxData d : ClientState.boxes.values()) {
            if (!d.playing || AudioEngine.playedMs(d.id) < 0) continue;
            double dist = AudioEngine.distance(d);
            boolean far = dist < 0 || dist > d.radius;
            if (far && !AudioEngine.hearsEverywhere(d)) continue;
            if (far) dist = 1e6; // own boombox far away: still shown, but a nearby one wins
            if (dist < bestD) {
                bestD = dist;
                best = d;
            }
        }
        if (best != null) shown = best;
        alpha += (best != null ? 1 : -1) * dt * 3f;
        alpha = Math.max(0, Math.min(1, alpha));
        if (alpha <= 0.01f || shown == null) return;
        Track tr = ClientState.track(shown.currentTrack());
        if (tr == null) return;

        int w = 150, h = 44;
        int x = sr.getScaledWidth() - w - 6 + (int) ((1 - alpha) * 40);
        int y = (int) ((sr.getScaledHeight() - h) * BoomboxConfig.client.hudY / 100f);
        int a = (int) (alpha * 255) << 24;
        GlStateManager.enableBlend();
        Ui.rect(x, y, w, h, (int) (alpha * 0xCC) << 24 | 0x121212);
        Ui.rect(x, y, 2, h, a | 0x1DB954);
        ResourceLocation cover = Covers.get(tr);
        if (cover != null) {
            GlStateManager.color(1, 1, 1, alpha);
            mc.getTextureManager().bindTexture(cover);
            net.minecraft.client.gui.Gui.drawModalRectWithCustomSizedTexture(x + 6, y + 6, 0, 0, 32, 32, 32, 32);
            GlStateManager.color(1, 1, 1, 1);
        } else {
            Ui.rect(x + 6, y + 6, 32, 32, a | (Ui.colorFor(tr.album + tr.folder) & 0xFFFFFF));
            Ui.icon(Icons.NOTE, x + 13, y + 13, 2, a | 0xFFFFFF);
        }
        if (alpha > 0.15f) {
            int tc = Math.max(0x10, (int) (alpha * 255)) << 24;
            Ui.textFit(tr.title, x + 44, y + 8, w - 50, tc | 0xFFFFFF);
            Ui.textFit(tr.artist.isEmpty() ? shown.ownerName : tr.artist, x + 44, y + 19, w - 50, tc | 0xB3B3B3);
        }
        long pos = Math.min(tr.durationMs, shown.position(ClientState.serverNow()));
        int bw = w - 50;
        Ui.rect(x + 44, y + 33, bw, 2, a | 0x4D4D4D);
        Ui.rect(x + 44, y + 33, (int) (bw * (tr.durationMs <= 0 ? 0 : pos / (double) tr.durationMs)), 2, a | 0x1DB954);
        GlStateManager.disableBlend();
    }
}
