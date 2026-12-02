package guidetech;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import slimeknights.mantle.client.gui.book.element.BookElement;

/** Vanilla-looking inventory slot drawn with plain rectangles (no texture, so no alpha/scale surprises). */
@SideOnly(Side.CLIENT)
public class ElementSlot extends BookElement {

    private final int size;

    public ElementSlot(int x, int y, int size) {
        super(x, y);
        this.size = size;
    }

    @Override
    public void draw(int mouseX, int mouseY, float partialTicks, FontRenderer fontRenderer) {
        int x1 = x + size;
        int y1 = y + size;
        Gui.drawRect(x, y, x1, y1, 0xFF8B8B8B);          // fill
        Gui.drawRect(x, y, x1 - 1, y + 1, 0xFF373737);    // top
        Gui.drawRect(x, y, x + 1, y1 - 1, 0xFF373737);    // left
        Gui.drawRect(x + 1, y1 - 1, x1, y1, 0xFFFFFFFF);  // bottom
        Gui.drawRect(x1 - 1, y + 1, x1, y1, 0xFFFFFFFF);  // right
        GlStateManager.color(1f, 1f, 1f, 1f);
    }
}
