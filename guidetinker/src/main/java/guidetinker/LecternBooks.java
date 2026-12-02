package guidetinker;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import java.util.HashSet;
import java.util.Set;

/**
 * Which items the lectern accepts. The guide itself, plus items other mods register with the IMC message
 * "lecternBook" (string value "modid:item"). On the client such an item's class must have a method
 * {@code public slimeknights.mantle.client.book.data.BookData getLecternBook(ItemStack)} (may be client-only);
 * the lectern draws and opens that book.
 */
public final class LecternBooks {

    private static final Set<ResourceLocation> EXTRA = new HashSet<>();

    private LecternBooks() {
    }

    public static void register(String id) {
        EXTRA.add(new ResourceLocation(id));
    }

    public static boolean accepts(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        return item == GuideTinker.book || EXTRA.contains(item.getRegistryName());
    }
}
