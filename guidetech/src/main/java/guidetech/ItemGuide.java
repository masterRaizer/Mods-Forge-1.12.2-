package guidetech;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

public class ItemGuide extends Item {

    public ItemGuide() {
        setHasSubtypes(true);
        setMaxDamage(0);
    }

    @Override
    public String getTranslationKey(ItemStack stack) {
        return super.getTranslationKey() + "." + Books.byMeta(stack.getMetadata()).key;
    }

    @Override
    public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> items) {
        if (isInCreativeTab(tab)) {
            for (Books.Def d : Books.ALL) {
                if (d.available()) {
                    items.add(new ItemStack(this, 1, d.meta));
                }
            }
        }
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        if (world.isRemote) {
            GuideTech.proxy.openBook(stack);
        }
        return new ActionResult<>(EnumActionResult.SUCCESS, stack);
    }

    /** Called by the lectern of guidetinker (found by reflection). */
    @SideOnly(Side.CLIENT)
    public slimeknights.mantle.client.book.data.BookData getLecternBook(ItemStack stack) {
        return ClientProxy.book(stack.getMetadata());
    }
}
