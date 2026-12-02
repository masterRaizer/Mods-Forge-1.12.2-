package guidetinker;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLInterModComms;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * "Справочник Тинкерса": a Mantle book like Tinkers' own, about Tinkers' Construct and the addons of the pack. A
 * separate mod inside the tinkersbackports jar; it touches nothing of that mod.
 */
@Mod(modid = GuideTinker.MODID, name = "Guide Tinker", version = "1.1.0",
        // Only what is needed: the book's pages are built when it is first opened, so the addons' load order
        // does not matter; extra "after:" entries reshuffled the load order of the whole pack.
        dependencies = "required-after:mantle;required-after:tconstruct")
@Mod.EventBusSubscriber(modid = GuideTinker.MODID)
public final class GuideTinker {

    public static final String MODID = "guidetinker";

    @SidedProxy(clientSide = "guidetinker.ClientProxy", serverSide = "guidetinker.CommonProxy")
    public static CommonProxy proxy;

    public static Item book;
    public static Block lectern;
    public static final SimpleNetworkWrapper NET = NetworkRegistry.INSTANCE.newSimpleChannel(MODID);

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        NET.registerMessage(PacketLecternPage.Handler.class, PacketLecternPage.class, 0, Side.SERVER);
        GameRegistry.registerTileEntity(TileGuideLectern.class, new net.minecraft.util.ResourceLocation(MODID, "lectern"));
        proxy.preInit();
    }

    /** IMC "lecternBook" = "modid:item": that item can lie on the lectern too (see LecternBooks). */
    @Mod.EventHandler
    public void imc(FMLInterModComms.IMCEvent event) {
        for (FMLInterModComms.IMCMessage m : event.getMessages()) {
            if ("lecternBook".equals(m.key) && m.isStringMessage()) {
                LecternBooks.register(m.getStringValue());
            }
        }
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
    public static void registerBlocks(RegistryEvent.Register<Block> event) {
        lectern = new BlockGuideLectern().setRegistryName(MODID, "lectern").setTranslationKey(MODID + ".lectern")
                .setCreativeTab(CreativeTabs.MISC);
        event.getRegistry().register(lectern);
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        book = new ItemGuideBook().setRegistryName(MODID, "guide").setTranslationKey(MODID + ".guide")
                .setCreativeTab(CreativeTabs.MISC).setMaxStackSize(1);
        event.getRegistry().register(book);
        event.getRegistry().register(new ItemBlock(lectern).setRegistryName(lectern.getRegistryName()));
    }
}
