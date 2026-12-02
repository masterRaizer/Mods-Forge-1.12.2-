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

    private static final java.util.Map<Class<?>, java.lang.reflect.Method> LECTERN_METHODS = new java.util.HashMap<>();

    /** The Mantle book of a stack on a lectern: our guide, or another mod's item with getLecternBook(ItemStack). */
    public static BookData bookOf(ItemStack stack) {
        if (stack.isEmpty() || stack.getItem() == GuideTinker.book) {
            return BOOK;
        }
        Class<?> c = stack.getItem().getClass();
        java.lang.reflect.Method m = LECTERN_METHODS.computeIfAbsent(c, k -> {
            try {
                return k.getMethod("getLecternBook", ItemStack.class);
            } catch (NoSuchMethodException e) {
                return null;
            }
        });
        if (m != null) {
            try {
                Object b = m.invoke(stack.getItem(), stack);
                if (b instanceof BookData) {
                    return (BookData) b;
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        }
        return BOOK;
    }

    /** Ready to draw: loaded, and with a font (Tinkers' pages measure text with the book's font). */
    public static BookData prepare(BookData book) {
        book.load();
        if (book == BOOK) {
            ensureFont();
        } else if (book.fontRenderer == null) {
            book.fontRenderer = Minecraft.getMinecraft().fontRenderer;
        }
        return book;
    }

    @Override
    public void lecternClicked(TileGuideLectern lectern, int dir) {
        Minecraft mc = Minecraft.getMinecraft();
        BookData book = prepare(bookOf(lectern.getBook()));
        int page = lectern.getPage();
        if (dir == 0) {
            mc.displayGuiScreen(new LecternGui(book, lectern.getBook(), lectern.getPos(), page));
            return;
        }
        int last = book.getFullPageCount() - 1;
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
