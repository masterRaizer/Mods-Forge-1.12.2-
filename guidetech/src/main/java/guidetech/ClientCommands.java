package guidetech;

import net.minecraft.client.Minecraft;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraft.util.ScreenShotHelper;
import slimeknights.mantle.client.book.data.BookData;
import slimeknights.mantle.client.book.data.PageData;
import slimeknights.mantle.client.book.data.SectionData;
import slimeknights.mantle.client.book.data.content.ContentError;
import slimeknights.mantle.client.gui.book.GuiBook;

import java.io.File;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Client commands for checks: /gtbook &lt;book&gt; [spread] opens a book, /gtdump writes the dump of the game,
 * /gtshots &lt;book|all&gt; [from] [to] [repeat] screenshots every spread of a book (repeat &gt; 1: several frames of
 * one spread, for animated structure pages) and writes report.txt.
 */
final class ClientCommands extends CommandBase {

    private final String name;

    ClientCommands(String name) {
        this.name = name;
        Shots.register();
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/gtbook <book> [spread] | /gtdump | /gtshots <book|all> [from] [to] [frames]";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public boolean checkPermission(MinecraftServer server, ICommandSender sender) {
        return true;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) {
        run(name, sender, args);
    }

    static void run(String cmd, ICommandSender sender, String[] args) {
        Minecraft mc = Minecraft.getMinecraft();
        try {
            if (cmd.equals("gtdump")) {
                File dir = new File(mc.gameDir, "guidetech-dump");
                sender.sendMessage(new TextComponentString("[guidetech] dump: " + Dump.write(dir) + " -> " + dir));
                return;
            }
            if (cmd.equals("gtshots")) {
                Deque<Job> jobs = new ArrayDeque<>();
                int from = args.length > 1 ? Integer.parseInt(args[1]) : 0;
                int to = args.length > 2 ? Integer.parseInt(args[2]) : 9999;
                int frames = args.length > 3 ? Integer.parseInt(args[3]) : 1;
                for (Books.Def d : Books.ALL) {
                    if ((args.length == 0 || args[0].equals("all") || args[0].equals(d.key)) && d.available()) {
                        jobs.add(new Job(d, from, to, frames));
                    }
                }
                Shots.start(jobs, sender);
                return;
            }
            Books.Def d = args.length > 0 ? Books.byKey(args[0]) : Books.ALL[0];
            if (d == null) {
                sender.sendMessage(new TextComponentString("[guidetech] no book " + args[0]));
                return;
            }
            BookData b = ClientProxy.book(d.meta);
            b.load();
            GuiBook gui = new GuiBook(b, new ItemStack(GuideTech.book, 1, d.meta));
            Shots.later = gui;
            Shots.laterSpread = args.length > 1 ? Integer.parseInt(args[1]) : -1;
        } catch (Exception e) {
            sender.sendMessage(new TextComponentString("[guidetech] " + e));
        }
    }

    static final class Job {
        final Books.Def def;
        final int from;
        final int to;
        final int frames;

        Job(Books.Def def, int from, int to, int frames) {
            this.def = def;
            this.from = from;
            this.to = to;
            this.frames = frames;
        }
    }

    /** Opens screens one tick after the command (the chat screen closes first) and runs screenshot jobs. */
    static final class Shots {
        static GuiBook later;
        static int laterSpread;
        static Deque<Job> jobs;
        static ICommandSender sender;
        static Job job;
        static GuiBook gui;
        static int spread;
        static int last;
        static int frame;
        static int ticks;
        static File dir;
        static boolean registered;

        static void register() {
            if (!registered) {
                MinecraftForge.EVENT_BUS.register(new Shots());
                registered = true;
            }
        }

        static void start(Deque<Job> j, ICommandSender s) {
            jobs = j;
            sender = s;
            job = null;
        }

        @SubscribeEvent
        public void tick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) {
                return;
            }
            Minecraft mc = Minecraft.getMinecraft();
            if (later != null) {
                if (mc.currentScreen == null || !(mc.currentScreen instanceof net.minecraft.client.gui.GuiChat)) {
                    GuiBook g = later;
                    later = null;
                    mc.displayGuiScreen(g);
                    if (laterSpread >= 0) {
                        g._setPage(laterSpread);
                    }
                }
                return;
            }
            if (jobs == null) {
                return;
            }
            if (job == null) {
                if (mc.currentScreen instanceof net.minecraft.client.gui.GuiChat) {
                    return;
                }
                job = jobs.poll();
                if (job == null) {
                    jobs = null;
                    mc.displayGuiScreen(null);
                    sender.sendMessage(new TextComponentString("[guidetech] shots done"));
                    return;
                }
                BookData b = ClientProxy.book(job.def.meta);
                b.load();
                dir = new File(mc.gameDir, "screenshots/guidetech/" + job.def.key);
                dir.mkdirs();
                String rep = report(b, new File(dir, "report.txt"));
                sender.sendMessage(new TextComponentString("[guidetech] " + job.def.key + ": " + rep));
                gui = new GuiBook(b, new ItemStack(GuideTech.book, 1, job.def.meta));
                mc.displayGuiScreen(gui);
                spread = Math.max(-1, job.from);
                last = Math.min(job.to, b.getFullPageCount()); // Mantle counts spreads here
                frame = 0;
                ticks = 0;
                return;
            }
            ticks++;
            if (ticks == 3 && frame == 0) {
                if (spread < 0) {
                    gui.openCover();
                } else {
                    gui._setPage(spread);
                }
            }
            int at = frame == 0 ? 15 : 15 + frame * 12;
            if (ticks == at) {
                String name = String.format("s%03d%s.png", spread, job.frames > 1 ? "_" + frame : "");
                ScreenShotHelper.saveScreenshot(dir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
                frame++;
                if (frame >= job.frames) {
                    frame = 0;
                    ticks = 0;
                    spread++;
                    if (spread > last) {
                        job = null;
                    }
                }
            }
        }

        private static String report(BookData b, File f) {
            int errors = 0;
            int pages = 0;
            try (PrintWriter w = new PrintWriter(f, StandardCharsets.UTF_8.name())) {
                int n = 0;
                for (SectionData s : b.sections) {
                    w.println("SECTION " + s.name + " pages=" + s.pages.size() + " first=" + b.getFirstPageNumber(s));
                    for (PageData p : s.pages) {
                        boolean err = p.content instanceof ContentError;
                        errors += err ? 1 : 0;
                        pages++;
                        w.println("  " + (n++) + " " + p.name + " " + p.type + " " + p.content.getClass().getSimpleName() + (err ? " ERROR" : ""));
                    }
                }
                w.println("ERRORS " + errors);
            } catch (Exception e) {
                return e.toString();
            }
            return "sections " + b.sections.size() + ", pages " + pages + ", errors " + errors;
        }
    }
}
