package guidetech;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLInterModComms;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * "Справочники техники": Mantle books in Russian about the tech mods of the pack (one item, one meta per book).
 * Every tech mod is optional: a book shows only when its mod is loaded.
 */
@Mod(modid = GuideTech.MODID, name = "Guide Tech", version = GuideTech.VERSION,
        dependencies = "required-after:mantle;after:jei;after:guidetinker;after:ic2;after:mekanism;after:thermalexpansion;"
                + "after:immersiveengineering;after:appliedenergistics2;after:enderio;after:draconicevolution;"
                + "after:buildcraftcore;after:forestry;after:fluxnetworks")
@Mod.EventBusSubscriber(modid = GuideTech.MODID)
public final class GuideTech {

    public static final String MODID = "guidetech";
    public static final String VERSION = "1.0.0";

    @SidedProxy(clientSide = "guidetech.ClientProxy", serverSide = "guidetech.CommonProxy")
    public static CommonProxy proxy;

    public static Item book;

    public static final CreativeTabs TAB = new CreativeTabs(MODID) {
        @Override
        public ItemStack createIcon() {
            return new ItemStack(book, 1, 0);
        }
    };

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        proxy.preInit();
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        // the lectern of guidetinker accepts our books (server and client)
        FMLInterModComms.sendMessage("guidetinker", "lecternBook", MODID + ":guide");
        proxy.init();
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        book = new ItemGuide().setRegistryName(MODID, "guide").setTranslationKey(MODID + ".guide")
                .setCreativeTab(TAB).setMaxStackSize(1);
        event.getRegistry().register(book);
    }
}
