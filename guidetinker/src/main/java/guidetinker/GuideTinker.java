package guidetinker;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * "Справочник Тинкерса": a Mantle book like Tinkers' own, about Tinkers' Construct and the addons of the pack. A
 * separate mod inside the tinkersbackports jar; it touches nothing of that mod.
 */
@Mod(modid = GuideTinker.MODID, name = "Guide Tinker", version = "1.0.0",
        dependencies = "required-after:mantle;required-after:tconstruct;after:conarm;after:tcomplement;"
                + "after:tinkers_reforged;after:tinkersarsenal;after:tinkersaddons;after:moartinkers;after:tinkersbackports")
@Mod.EventBusSubscriber(modid = GuideTinker.MODID)
public final class GuideTinker {

    public static final String MODID = "guidetinker";

    @SidedProxy(clientSide = "guidetinker.ClientProxy", serverSide = "guidetinker.CommonProxy")
    public static CommonProxy proxy;

    public static Item book;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        proxy.preInit();
    }

    @Mod.EventHandler
    public void serverStarted(FMLServerStartedEvent event) {
        // Development aid: -Dguidetinker.dump=<file> writes the recipes the book is written from.
        String dump = System.getProperty("guidetinker.dump");
        if (dump != null) {
            RecipeDump.write(new java.io.File(dump));
        }
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        book = new ItemGuideBook().setRegistryName(MODID, "guide").setTranslationKey(MODID + ".guide")
                .setCreativeTab(CreativeTabs.MISC).setMaxStackSize(1);
        event.getRegistry().register(book);
    }
}
