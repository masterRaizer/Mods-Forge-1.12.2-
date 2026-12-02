package guidetinker.client;

import guidetinker.BlockGuideLectern;
import guidetinker.TileGuideLectern;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import org.lwjgl.opengl.GL11;

/**
 * Lays the open book on the lectern's sloped desk. The model's desk rises 22.5 degrees towards the back; the
 * book is drawn in the model's own frame (reader on the +Z side) and turned with the block's facing.
 */
public class LecternRenderer extends TileEntitySpecialRenderer<TileGuideLectern> {

    private static final double TILT = Math.toRadians(22.5);
    /** Book width across the desk, in blocks; height follows the spread's 412:200 shape. */
    private static final double BOOK_W = 1.3;
    private static final double BOOK_H = BOOK_W * LecternDisplays.H / LecternDisplays.W;
    /** Centre of the desk's top surface in the model frame (see models/block/lectern.json). */
    private static final double CY = (13.5 + 1.5 * Math.cos(TILT)) / 16.0;
    private static final double CZ = (8 + 1.5 * Math.sin(TILT)) / 16.0;
    private static final double LIFT = 0.004;

    @Override
    public void render(TileGuideLectern te, double x, double y, double z, float partialTicks, int destroyStage,
            float alpha) {
        if (!te.hasBook()) {
            return;
        }
        IBlockState state = te.getWorld().getBlockState(te.getPos());
        if (!(state.getBlock() instanceof BlockGuideLectern)) {
            return;
        }
        double distSq = x * x + y * y + z * z;
        int tex = LecternDisplays.INSTANCE.texture(te, distSq);
        if (tex < 0) {
            return;
        }
        EnumFacing facing = state.getValue(BlockGuideLectern.FACING);

        GlStateManager.pushMatrix();
        GlStateManager.translate(x + 0.5, y, z + 0.5);
        // the model is built with the reader on the south (+Z) side
        GlStateManager.rotate(-facing.getHorizontalAngle(), 0F, 1F, 0F);
        GlStateManager.translate(-0.5, 0, -0.5);

        // unit vectors in the model frame: across the book (right), up the desk (towards the back), desk normal
        double sin = Math.sin(TILT), cos = Math.cos(TILT);
        double upY = sin, upZ = -cos;
        double nY = cos, nZ = sin;
        double cx = 0.5, cy = CY + nY * LIFT, cz = CZ + nZ * LIFT;
        double hw = BOOK_W / 2, hh = BOOK_H / 2;

        GlStateManager.bindTexture(tex);
        GlStateManager.disableLighting();
        RenderHelper.disableStandardItemLighting();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        GlStateManager.enableAlpha();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.01F);
        GlStateManager.disableCull();
        GlStateManager.color(1F, 1F, 1F, 1F);

        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        // framebuffer textures are bottom-up: v = 1 is the top of the page
        buf.pos(cx - hw, cy + upY * hh, cz + upZ * hh).tex(0, 1).endVertex(); // top left (far edge)
        buf.pos(cx - hw, cy - upY * hh, cz - upZ * hh).tex(0, 0).endVertex(); // bottom left (near edge)
        buf.pos(cx + hw, cy - upY * hh, cz - upZ * hh).tex(1, 0).endVertex(); // bottom right
        buf.pos(cx + hw, cy + upY * hh, cz + upZ * hh).tex(1, 1).endVertex(); // top right
        tess.draw();

        GlStateManager.enableCull();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1F);
        GlStateManager.disableBlend();
        GlStateManager.enableLighting();
        bindTexture(net.minecraft.client.renderer.texture.TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.popMatrix();
    }

    @Override
    public boolean isGlobalRenderer(TileGuideLectern te) {
        return false;
    }
}
