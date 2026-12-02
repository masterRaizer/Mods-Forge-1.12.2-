package guidetinker.client;

import guidetinker.GuideTinker;
import guidetinker.PacketLecternPage;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import slimeknights.mantle.client.book.data.BookData;
import slimeknights.mantle.client.gui.book.GuiBook;

/** The full book opened from a lectern: starts at the lectern's spread and leaves the lectern at the last one read. */
public class LecternGui extends GuiBook {

    private final BlockPos pos;
    private final int startSpread;

    public LecternGui(BookData book, ItemStack item, BlockPos pos, int spread) {
        super(book, item);
        this.pos = pos;
        this.startSpread = spread;
    }

    @Override
    public void initGui() {
        boolean first = buttonList.isEmpty();
        super.initGui();
        if (first) {
            int last = book.getFullPageCount(advancementCache) - 1;
            int s = Math.max(-1, Math.min(last, startSpread));
            if (s == -1) {
                openCover();
            } else {
                _setPage(s);
            }
        }
    }

    @Override
    public void onGuiClosed() {
        // not super: Mantle would write the page into whatever the player holds
        GuideTinker.NET.sendToServer(new PacketLecternPage(pos, getPage_()));
    }
}
