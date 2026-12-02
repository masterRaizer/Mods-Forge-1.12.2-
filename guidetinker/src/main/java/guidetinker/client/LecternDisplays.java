package guidetinker.client;

import guidetinker.ClientProxy;
import guidetinker.TileGuideLectern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Off-screen pictures of the books lying on lecterns. Each visible lectern gets a framebuffer with its open
 * spread drawn by Mantle exactly as in the book GUI; the lectern renderer then lays that picture on the desk.
 * Pictures are redrawn when the page changes, about once a second up close (cycling items, structures), and
 * dropped a few seconds after the lectern goes out of view.
 */
public final class LecternDisplays {

    /** The open book in GUI units (two Mantle pages, 206 x 200 each). */
    public static final int W = 412;
    public static final int H = 200;
    /** Pixels per GUI unit in the picture: 4 keeps small text sharp on a 1.3-block-wide book. */
    private static final int SCALE = 4;
    private static final int MAX_DISPLAYS = 6;
    private static final long REFRESH_MS = 1000;
    private static final double REFRESH_DIST_SQ = 8 * 8;
    private static final long FORGET_MS = 5000;

    public static final LecternDisplays INSTANCE = new LecternDisplays();

    static final class Display {
        Framebuffer fb;
        LecternBookView view;
        ItemStack stack = ItemStack.EMPTY;
        int wantedPage;
        int shownPage = Integer.MIN_VALUE;
        long lastRender;
        long lastSeen;
        double distSq;
        boolean ready;
    }

    private final Map<BlockPos, Display> displays = new HashMap<>();
    private boolean mipmaps;
    private boolean disabled;

    private LecternDisplays() {
    }

    /**
     * Called by the renderer every frame the lectern is drawn; returns the texture to draw, or -1 while there is
     * no picture yet (or framebuffers are unavailable).
     */
    public int texture(TileGuideLectern te, double distSq) {
        if (disabled || !OpenGlHelper.isFramebufferEnabled()) {
            return -1;
        }
        Display d = displays.get(te.getPos());
        if (d == null) {
            if (displays.size() >= MAX_DISPLAYS && !evictFarthest(distSq)) {
                return -1;
            }
            d = new Display();
            displays.put(te.getPos().toImmutable(), d);
        }
        if (!ItemStack.areItemStacksEqual(d.stack, te.getBook())) {
            d.stack = te.getBook().copy();
            d.view = null;
            d.shownPage = Integer.MIN_VALUE;
        }
        d.wantedPage = te.getPage();
        d.lastSeen = Minecraft.getSystemTime();
        d.distSq = distSq;
        return d.ready ? d.fb.framebufferTexture : -1;
    }

    private boolean evictFarthest(double distSq) {
        BlockPos far = null;
        double farDist = distSq;
        for (Map.Entry<BlockPos, Display> e : displays.entrySet()) {
            if (e.getValue().distSq > farDist) {
                far = e.getKey();
                farDist = e.getValue().distSq;
            }
        }
        if (far == null) {
            return false;
        }
        free(displays.remove(far));
        return true;
    }

    @SubscribeEvent
    public void renderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || displays.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.player == null) {
            clear();
            return;
        }
        long now = Minecraft.getSystemTime();
        Display next = null;
        for (Iterator<Display> it = displays.values().iterator(); it.hasNext(); ) {
            Display d = it.next();
            if (now - d.lastSeen > FORGET_MS || d.stack.isEmpty()) {
                free(d);
                it.remove();
                continue;
            }
            boolean due = d.shownPage != d.wantedPage || !d.ready
                    || (d.distSq < REFRESH_DIST_SQ && now - d.lastRender > REFRESH_MS);
            if (due && (next == null || d.distSq < next.distSq)) {
                next = d;
            }
        }
        if (next != null) { // one picture per frame is plenty
            try {
                draw(mc, next, event.renderTickTime);
            } catch (Throwable t) {
                // never take the game down for a picture: switch the feature off for this session
                disabled = true;
                clear();
                org.apache.logging.log4j.LogManager.getLogger("guidetinker").error("Lectern book picture failed, "
                        + "lecterns will show no pages until restart", t);
                restoreState(mc);
            }
        }
    }

    @SubscribeEvent
    public void worldUnload(WorldEvent.Unload event) {
        if (event.getWorld().isRemote) {
            clear();
        }
    }

    private void draw(Minecraft mc, Display d, float partialTicks) {
        if (d.fb == null) {
            d.fb = new Framebuffer(W * SCALE, H * SCALE, true);
            d.fb.setFramebufferColor(0F, 0F, 0F, 0F);
            d.fb.setFramebufferFilter(GL11.GL_LINEAR);
            mipmaps = GLContext.getCapabilities().OpenGL30;
        }
        if (d.view == null) {
            ClientProxy.ensureFont();
            ClientProxy.BOOK.load();
            d.view = new LecternBookView(ClientProxy.BOOK, d.stack);
            d.view.setWorldAndResolution(mc, W, H);
        }
        d.shownPage = d.wantedPage;
        d.view.showSpread(d.wantedPage);

        d.fb.framebufferClear();
        d.fb.bindFramebuffer(true);
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.ortho(0, W, H, 0, 1000, 3000);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.translate(0, 0, -2000);
        GlStateManager.enableDepth();
        GlStateManager.enableAlpha();
        GlStateManager.enableBlend();
        // keep the page opaque in the picture's alpha channel too
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        GlStateManager.color(1F, 1F, 1F, 1F);
        RenderHelper.disableStandardItemLighting();
        try {
            d.view.drawScreen(-10000, -10000, partialTicks);
        } finally {
            GlStateManager.matrixMode(GL11.GL_PROJECTION);
            GlStateManager.popMatrix();
            GlStateManager.matrixMode(GL11.GL_MODELVIEW);
            GlStateManager.popMatrix();
            restoreState(mc);
        }
        if (mipmaps) {
            GlStateManager.bindTexture(d.fb.framebufferTexture);
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            GlStateManager.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
            GlStateManager.bindTexture(0);
        }
        d.ready = true;
        d.lastRender = Minecraft.getSystemTime();
    }

    private static void restoreState(Minecraft mc) {
        mc.getFramebuffer().bindFramebuffer(true);
        GlStateManager.disableBlend();
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        GlStateManager.enableDepth();
        GlStateManager.color(1F, 1F, 1F, 1F);
        RenderHelper.disableStandardItemLighting();
    }

    private static void free(Display d) {
        if (d != null && d.fb != null) {
            d.fb.deleteFramebuffer();
            d.fb = null;
        }
    }

    public void clear() {
        for (Display d : displays.values()) {
            free(d);
        }
        displays.clear();
    }
}
