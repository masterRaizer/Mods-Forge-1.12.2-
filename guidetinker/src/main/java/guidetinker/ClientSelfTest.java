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
            gui.openPage(shots[step]);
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
