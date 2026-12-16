package com.boombox.client.render;

import com.boombox.Boombox;
import com.boombox.client.ClientState;
import com.boombox.client.audio.AudioEngine;
import com.boombox.common.BlockBoombox;
import com.boombox.common.BoomboxConfig;
import com.boombox.common.TileBoombox;
import com.boombox.state.BoomboxData;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Pulsing speaker cones on top of the static block model. */
public class TileBoomboxRenderer extends TileEntitySpecialRenderer<TileBoombox> {
    private static final ResourceLocation CONE = new ResourceLocation(Boombox.MODID, "textures/blocks/speaker_cone.png");
    private static final Map<UUID, Float> smooth = new HashMap<>();

    @Override
    public void render(TileBoombox te, double x, double y, double z, float partial, int destroyStage, float alpha) {
        UUID id = te.getId();
        if (id == null || !BoomboxConfig.client.effects) return;
        BoomboxData d = ClientState.boxes.get(id);
        if (d == null || !d.playing) {
            smooth.remove(id);
            return;
        }
        float target = AudioEngine.level(id);
        float s = smooth.getOrDefault(id, 0f);
        s += (target - s) * (target > s ? 0.6f : 0.15f);
        smooth.put(id, s);
        IBlockState state = te.getWorld().getBlockState(te.getPos());
        if (!(state.getBlock() instanceof BlockBoombox)) return;
        EnumFacing facing = state.getValue(BlockBoombox.FACING);

        GlStateManager.pushMatrix();
        GlStateManager.translate(x + 0.5, y, z + 0.5);
        GlStateManager.rotate(-facing.getHorizontalAngle() + 180, 0, 1, 0);
        bindTexture(CONE);
        GlStateManager.disableLighting();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240f, 240f);
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        float push = 0.004f + s * 0.035f;
        float grow = 1f + s * 0.12f;
        // the model's front (speakers) is its north face, at z = 4.5/16, i.e. -3.5/16 from the centre
        GlStateManager.disableCull();
        cone(-4f / 16f, 5.0f / 16f, -3.5f / 16f - push, 2.6f / 16f * grow);
        cone(4f / 16f, 5.0f / 16f, -3.5f / 16f - push, 2.6f / 16f * grow);
        GlStateManager.enableCull();
        GlStateManager.disableBlend();
        GlStateManager.enableLighting();
        GlStateManager.popMatrix();
    }

    private static void cone(float cx, float cy, float z, float r) {
        Tessellator t = Tessellator.getInstance();
        BufferBuilder b = t.getBuffer();
        b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        b.pos(cx - r, cy - r, z).tex(1, 1).endVertex();
        b.pos(cx - r, cy + r, z).tex(1, 0).endVertex();
        b.pos(cx + r, cy + r, z).tex(0, 0).endVertex();
        b.pos(cx + r, cy - r, z).tex(0, 1).endVertex();
        t.draw();
    }

    @Override
    public boolean isGlobalRenderer(TileBoombox te) {
        return false;
    }
}
