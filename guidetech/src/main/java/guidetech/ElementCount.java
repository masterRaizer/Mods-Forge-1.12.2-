package guidetech;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import slimeknights.mantle.client.gui.book.element.BookElement;

/** Stack size drawn over the bottom-right corner of a slot, above the item. */
@SideOnly(Side.CLIENT)
public class ElementCount extends BookElement {

    private final String text;
    private final int right;
    private final int bottom;

    public ElementCount(int right, int bottom, int count) {
        super(right, bottom);
        this.text = String.valueOf(count);
        this.right = right;
        this.bottom = bottom;
    }

    @Override
    public void draw(int mouseX, int mouseY, float partialTicks, FontRenderer fontRenderer) {
        GlStateManager.pushMatrix();
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        GlStateManager.translate(0, 0, 300);
        fontRenderer.drawStringWithShadow(text, right - fontRenderer.getStringWidth(text), bottom - 8, 0xFFFFFF);
        GlStateManager.enableDepth();
        GlStateManager.popMatrix();
        GlStateManager.color(1f, 1f, 1f, 1f);
    }
}
