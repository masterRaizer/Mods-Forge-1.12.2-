package guidetech;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import slimeknights.mantle.client.gui.book.element.BookElement;

/** A right-pointing arrow 22x15 drawn with rectangles. */
@SideOnly(Side.CLIENT)
public class ElementArrow extends BookElement {

    private static final int COLOR = 0xFF6B5A45;

    public ElementArrow(int x, int y) {
        super(x, y);
    }

    @Override
    public void draw(int mouseX, int mouseY, float partialTicks, FontRenderer fontRenderer) {
        Gui.drawRect(x, y + 5, x + 14, y + 10, COLOR);   // shaft
        for (int i = 0; i < 8; i++) {                     // head
            Gui.drawRect(x + 14 + i, y + i, x + 15 + i, y + 15 - i, COLOR);
        }
        GlStateManager.color(1f, 1f, 1f, 1f);
    }
}
