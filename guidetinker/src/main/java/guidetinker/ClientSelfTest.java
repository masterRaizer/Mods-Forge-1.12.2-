package guidetinker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ScreenShotHelper;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import slimeknights.mantle.client.book.data.PageData;
import slimeknights.mantle.client.book.data.SectionData;
import slimeknights.mantle.client.book.data.content.ContentError;
import slimeknights.mantle.client.gui.book.GuiBook;

import java.io.File;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;

/**
 * Development check, only with -Dguidetinker.selftest=&lt;dir&gt;: at the main menu loads the book, writes every
 * section and page (and any page that failed to load), then opens the book and screenshots chosen pages.
 */
final class ClientSelfTest {

    private final File dir;
    private int ticks;
    private int step = -1;
    private int[] shots;
    private GuiBook gui;

    ClientSelfTest(File dir) {
        this.dir = dir;
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (step == -1) {
            if (!(mc.currentScreen instanceof GuiMainMenu)) {
                return;
            }
            report();
            net.minecraft.world.WorldSettings settings = new net.minecraft.world.WorldSettings(1L,
                    net.minecraft.world.GameType.CREATIVE, false, false, net.minecraft.world.WorldType.FLAT);
            mc.launchIntegratedServer("guidetinker-selftest", "guidetinker-selftest", settings);
            step = -2;
            return;
        }
        if (step == -2) {
            if (mc.player == null || mc.world == null || ++ticks < 100) {
                return;
            }
            ClientProxy.ensureFont();
            gui = new GuiBook(ClientProxy.BOOK, new ItemStack(GuideTinker.book));
            mc.displayGuiScreen(gui);
            step = 0;
            ticks = 0;
            return;
        }
        if (step >= shots.length) {
            return;
        }
        ticks++;
        if (ticks == 5) {
            if (shots[step] == -2) {
                gui.openCover();
            } else if (shots[step] == -1) {
                gui._setPage(0); // the first spread: the section list
            } else {
                gui.openPage(shots[step]);
            }
        }
        if (ticks == 25) {
            ScreenShotHelper.saveScreenshot(dir, "page_" + shots[step] + ".png", mc.displayWidth, mc.displayHeight,
                    mc.getFramebuffer());
            step++;
            ticks = 0;
            if (step >= shots.length) {
                mc.shutdown();
            }
        }
    }

    private void report() {
        ClientProxy.BOOK.load();
        int errors = 0;
        java.util.List<Integer> firsts = new java.util.ArrayList<>();
        dir.mkdirs();
        try (PrintWriter w = new PrintWriter(new File(dir, "book-report.txt"), StandardCharsets.UTF_8.name())) {
            int n = 0;
            for (SectionData s : ClientProxy.BOOK.sections) {
                w.println("SECTION " + s.name + " pages=" + s.pages.size());
                firsts.add(ClientProxy.BOOK.getFirstPageNumber(s));
                for (PageData p : s.pages) {
                    boolean err = p.content instanceof ContentError;
                    errors += err ? 1 : 0;
                    w.println("  " + (n++) + " " + p.name + " " + p.type + " " + p.content.getClass().getSimpleName() + (err ? " ERROR" : ""));
                }
            }
            String stacks = System.getProperty("guidetinker.stacks");
            if (stacks != null) {
                for (String line : java.nio.file.Files.readAllLines(new File(stacks).toPath())) {
                    String[] f = line.trim().split(" ");
                    net.minecraft.item.Item item = net.minecraftforge.fml.common.registry.ForgeRegistries.ITEMS
                            .getValue(new net.minecraft.util.ResourceLocation(f[0]));
                    String name = item == null ? null : new ItemStack(item, 1, Integer.parseInt(f[1])).getDisplayName();
                    boolean bad = item == null || name.endsWith(".name") || name.isEmpty();
                    errors += bad ? 1 : 0;
                    w.println("STACK " + line + " -> " + (item == null ? "MISSING" : name) + (bad ? " ERROR" : ""));
                }
            }
            w.println("LANG " + Minecraft.getMinecraft().getLanguageManager().getCurrentLanguage().getLanguageCode()
                    + " client=" + net.minecraft.client.resources.I18n.hasKey("item.guidetinker.guide.name")
                    + " legacy=" + net.minecraft.util.text.translation.I18n.canTranslate("item.guidetinker.guide.name")
                    + " key=" + GuideTinker.book.getTranslationKey());
            try {
                w.println("LANGFILE " + new String(org.apache.commons.io.IOUtils.toByteArray(Minecraft.getMinecraft()
                        .getResourceManager().getResource(new net.minecraft.util.ResourceLocation(GuideTinker.MODID,
                        "lang/en_us.lang")).getInputStream()), StandardCharsets.UTF_8).trim());
            } catch (Exception e) {
                w.println("LANGFILE missing " + e);
            }
            w.println("DOMAINS " + Minecraft.getMinecraft().getResourceManager().getResourceDomains());
            for (String r : new String[]{"textures/items/guide.png", "book/index.json", "models/item/guide.json", "lang/ru_ru.lang"}) {
                try {
                    Minecraft.getMinecraft().getResourceManager().getResource(new net.minecraft.util.ResourceLocation(GuideTinker.MODID, r));
                    w.println("RES " + r + " ok");
                } catch (Exception e) {
                    w.println("RES " + r + " " + e);
                }
            }
            w.println("ERRORS " + errors);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        // a few pages of each section; the book shows two pages per spread
        String want = System.getProperty("guidetinker.shots");
        if (want != null) {
            String[] parts = want.split(",");
            shots = new int[parts.length];
            for (int i = 0; i < parts.length; i++) {
                shots[i] = Integer.parseInt(parts[i].trim());
            }
        } else {
            shots = firsts.stream().mapToInt(Integer::intValue).toArray();
        }
    }
}
