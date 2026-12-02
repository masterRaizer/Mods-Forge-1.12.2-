package guidetinker;

import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.item.Item;
import guidetinker.client.LecternDisplays;
import guidetinker.client.LecternGui;
import guidetinker.client.LecternRenderer;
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
        MinecraftForge.EVENT_BUS.register(LecternDisplays.INSTANCE);
        ClientRegistry.bindTileEntitySpecialRenderer(TileGuideLectern.class, new LecternRenderer());
        String test = System.getProperty("guidetinker.selftest");
        if (test != null) {
            MinecraftForge.EVENT_BUS.register(new ClientSelfTest(new java.io.File(test)));
        }
    }

    @SubscribeEvent
    public void models(ModelRegistryEvent event) {
        ModelLoader.setCustomModelResourceLocation(GuideTinker.book, 0,
                new ModelResourceLocation(GuideTinker.book.getRegistryName(), "inventory"));
        Item lectern = Item.getItemFromBlock(GuideTinker.lectern);
        ModelLoader.setCustomModelResourceLocation(lectern, 0,
                new ModelResourceLocation(GuideTinker.lectern.getRegistryName(), "inventory"));
    }

    @Override
    public void lecternClicked(TileGuideLectern lectern, int dir) {
        Minecraft mc = Minecraft.getMinecraft();
        BOOK.load();
        int page = lectern.getPage();
        if (dir == 0) {
            ensureFont();
            mc.displayGuiScreen(new LecternGui(BOOK, lectern.getBook(), lectern.getPos(), page));
            return;
        }
        int last = BOOK.getFullPageCount() - 1;
        int next = Math.max(-1, Math.min(last, page + dir));
        if (next != page) {
            GuideTinker.NET.sendToServer(new PacketLecternPage(lectern.getPos(), next));
        }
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
