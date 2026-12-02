package guidetinker;

import net.minecraft.item.ItemStack;

public class CommonProxy {

    public void preInit() {
    }

    public void openBook(ItemStack stack) {
    }

    /** Client only: the player right-clicked a lectern holding the guide; dir -1 back, 1 forward, 0 open. */
    public void lecternClicked(TileGuideLectern lectern, int dir) {
    }
}
