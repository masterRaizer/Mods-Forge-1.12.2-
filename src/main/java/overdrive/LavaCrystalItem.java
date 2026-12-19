package overdrive;

import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import slimeknights.tconstruct.library.TinkerRegistry;

/**
 * Puts the Lava Crystal into the Tinkers' Construct creative tab. JEI lists only items that
 * belong to a creative tab, so without one the crystal and its recipe were invisible in JEI.
 * Kept out of TinkersOverdrive.java so that it builds without client classes.
 */
@Mod.EventBusSubscriber(modid = LavaCrystalItem.MOD_ID)
public final class LavaCrystalItem {
    static final String MOD_ID = "tinkersoverdrive";
    public static final ResourceLocation ID = new ResourceLocation(MOD_ID, "lava_crystal");

    private LavaCrystalItem() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void assignCreativeTab(RegistryEvent.Register<Item> event) {
        Item crystal = event.getRegistry().getValue(ID);
        if (crystal == null) {
            throw new IllegalStateException("[TinkersOverdrive] Lava Crystal was not registered");
        }
        crystal.func_77637_a(TinkerRegistry.tabGeneral);
    }

    public static boolean isCrystal(Item item) {
        return item != null && ID.equals(item.getRegistryName());
    }
}
