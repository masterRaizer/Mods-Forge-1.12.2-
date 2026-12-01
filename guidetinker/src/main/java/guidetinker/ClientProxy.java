package guidetinker;

import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import slimeknights.mantle.client.book.BookLoader;
import slimeknights.mantle.client.book.BookTransformer;
import slimeknights.mantle.client.book.data.BookData;
import slimeknights.mantle.client.book.repository.FileRepository;
import slimeknights.tconstruct.library.book.TinkerBook;
import slimeknights.tconstruct.library.book.sectiontransformer.BowMaterialSectionTransformer;
import slimeknights.tconstruct.library.book.sectiontransformer.MaterialSectionTransformer;

public class ClientProxy extends CommonProxy {

    public static BookData BOOK;

    @Override
    public void preInit() {
        // Tinkers' page types (toolmaterial, modifier, ...) are registered when TinkerBook loads.
        if (TinkerBook.INSTANCE == null) {
            throw new IllegalStateException("Tinkers' book is missing");
        }
        BOOK = BookLoader.registerBook(GuideTinker.MODID, false, false, new FileRepository(GuideTinker.MODID + ":book"));
        // The sections "materials" and "bowmaterials" fill themselves with every registered material, addons too.
        BOOK.addTransformer(new MaterialSectionTransformer());
        BOOK.addTransformer(new BowMaterialSectionTransformer());
        BOOK.addTransformer(BookTransformer.IndexTranformer());
        MinecraftForge.EVENT_BUS.register(this);
        String test = System.getProperty("guidetinker.selftest");
        if (test != null) {
            MinecraftForge.EVENT_BUS.register(new ClientSelfTest(new java.io.File(test)));
        }
    }

    @SubscribeEvent
    public void models(ModelRegistryEvent event) {
        ModelLoader.setCustomModelResourceLocation(GuideTinker.book, 0,
                new ModelResourceLocation(GuideTinker.book.getRegistryName(), "inventory"));
    }

    @Override
    public void openBook(ItemStack stack) {
        ensureFont();
        BOOK.openGui(stack);
    }

    /** Tinkers' material pages measure text with the book's font; Tinkers sets it only on its own book. */
    static void ensureFont() {
        if (BOOK.fontRenderer == null) {
            BOOK.fontRenderer = TinkerBook.INSTANCE.fontRenderer != null ? TinkerBook.INSTANCE.fontRenderer
                    : net.minecraft.client.Minecraft.getMinecraft().fontRenderer;
        }
    }
}
