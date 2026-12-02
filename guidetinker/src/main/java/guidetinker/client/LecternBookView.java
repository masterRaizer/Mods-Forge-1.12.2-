package guidetinker.client;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.item.ItemStack;
import slimeknights.mantle.client.book.data.BookData;
import slimeknights.mantle.client.gui.book.GuiBook;

/**
 * The book drawn off screen for a lectern: same drawing as the real book, but it never sees the mouse
 * (no hover tooltips) and shows only the previous/next arrows as a hint where to click.
 */
public class LecternBookView extends GuiBook {

    public LecternBookView(BookData book, ItemStack item) {
        super(book, item);
    }

    /** Spread as Mantle counts it: -1 cover, 0 first spread. Returns the spread actually shown. */
    public int showSpread(int spread) {
        int last = book.getFullPageCount(advancementCache) - 1;
        spread = Math.max(-1, Math.min(last, spread));
        if (spread == -1) {
            openCover();
        } else {
            _setPage(spread);
        }
        updateScreen();
        for (GuiButton b : buttonList) {
            if (b.id == 2 || b.id == 3) { // "back" and "to contents" arrows: they only make sense in the open book
                b.visible = false;
            }
        }
        return spread;
    }

    @Override
    protected int getMouseX(boolean rightSide) {
        return -10000;
    }

    @Override
    protected int getMouseY() {
        return -10000;
    }

    @Override
    public void onGuiClosed() {
        // never shown as a screen
    }
}
