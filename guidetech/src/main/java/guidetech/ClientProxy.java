package guidetech;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import slimeknights.mantle.client.book.BookLoader;
import slimeknights.mantle.client.book.BookTransformer;
import slimeknights.mantle.client.book.data.BookData;
import slimeknights.mantle.client.book.repository.FileRepository;

public class ClientProxy extends CommonProxy {

    static final BookData[] BOOKS = new BookData[Books.ALL.length];

    @Override
    public void preInit() {
        BookLoader.registerPageType(GuideTech.MODID + ":machine", ContentMachine.class);
        BookLoader.registerPageType(GuideTech.MODID + ":structure", ContentStructureText.class);
        for (Books.Def d : Books.ALL) {
            BookData b = BookLoader.registerBook(GuideTech.MODID + "_" + d.key, false, false,
                    new FileRepository(GuideTech.MODID + ":books/" + d.key));
            b.addTransformer(BookTransformer.IndexTranformer());
            BOOKS[d.meta] = b;
        }
        MinecraftForge.EVENT_BUS.register(this);
    }

    @Override
    public void init() {
        for (String c : new String[]{"gtbook", "gtdump", "gtshots"}) {
            ClientCommandHandler.instance.registerCommand(new ClientCommands(c));
        }
    }

    @SubscribeEvent
    public void models(ModelRegistryEvent event) {
        for (Books.Def d : Books.ALL) {
            ModelLoader.setCustomModelResourceLocation(GuideTech.book, d.meta,
                    new ModelResourceLocation(GuideTech.MODID + ":guide_" + d.key, "inventory"));
        }
    }

    static BookData book(int meta) {
        BookData b = BOOKS[Books.byMeta(meta).meta];
        if (b.fontRenderer == null) {
            b.fontRenderer = Minecraft.getMinecraft().fontRenderer;
        }
        return b;
    }

    @Override
    public void openBook(ItemStack stack) {
        book(stack.getMetadata()).openGui(stack);
    }
}
