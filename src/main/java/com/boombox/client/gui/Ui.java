package com.boombox.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

/** Drawing helpers for the dark player UI. */
public final class Ui {
    public static final int BG = 0xFF121212;
    public static final int SIDEBAR = 0xFF000000;
    public static final int PANEL = 0xFF181818;
    public static final int CARD = 0xFF242424;
    public static final int HOVER = 0xFF2A2A2A;
    public static final int SELECTED = 0xFF333333;
    public static final int TEXT = 0xFFFFFFFF;
    public static final int SUB = 0xFFB3B3B3;
    public static final int DIM = 0xFF6A6A6A;
    public static final int ACCENT = 0xFF1DB954;
    public static final int ACCENT_HI = 0xFF1ED760;
    public static final int RED = 0xFFE5534B;

    private Ui() {}

    public static FontRenderer font() {
        return Minecraft.getMinecraft().fontRenderer;
    }

    public static void rect(int x, int y, int w, int h, int color) {
        if (w <= 0 || h <= 0) return;
        Gui.drawRect(x, y, x + w, y + h, color);
    }

    public static void gradientV(int x, int y, int w, int h, int top, int bottom) {
        float a1 = (top >>> 24) / 255f, r1 = (top >> 16 & 255) / 255f, g1 = (top >> 8 & 255) / 255f, b1 = (top & 255) / 255f;
        float a2 = (bottom >>> 24) / 255f, r2 = (bottom >> 16 & 255) / 255f, g2 = (bottom >> 8 & 255) / 255f, b2 = (bottom & 255) / 255f;
        begin();
        BufferBuilder b = Tessellator.getInstance().getBuffer();
        b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        b.pos(x + w, y, 0).color(r1, g1, b1, a1).endVertex();
        b.pos(x, y, 0).color(r1, g1, b1, a1).endVertex();
        b.pos(x, y + h, 0).color(r2, g2, b2, a2).endVertex();
        b.pos(x + w, y + h, 0).color(r2, g2, b2, a2).endVertex();
        Tessellator.getInstance().draw();
        end();
    }

    private static void begin() {
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
    }

    private static void end() {
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.enableAlpha();
        GlStateManager.enableTexture2D();
    }

    private static void color(BufferBuilder b, double x, double y, int c) {
        b.pos(x, y, 0).color((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f, (c >>> 24) / 255f).endVertex();
    }

    public static void triangle(double x1, double y1, double x2, double y2, double x3, double y3, int c) {
        begin();
        BufferBuilder b = Tessellator.getInstance().getBuffer();
        b.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
        color(b, x1, y1, c);
        color(b, x2, y2, c);
        color(b, x3, y3, c);
        Tessellator.getInstance().draw();
        end();
    }

    public static void circle(double cx, double cy, double r, int c) {
        begin();
        BufferBuilder b = Tessellator.getInstance().getBuffer();
        b.begin(GL11.GL_TRIANGLE_FAN, DefaultVertexFormats.POSITION_COLOR);
        color(b, cx, cy, c);
        int seg = 32;
        for (int i = seg; i >= 0; i--) {
            double a = Math.PI * 2 * i / seg;
            color(b, cx + Math.cos(a) * r, cy + Math.sin(a) * r, c);
        }
        Tessellator.getInstance().draw();
        end();
    }

    /** Rectangle with rounded ends (for bars and pills). */
    public static void pill(int x, int y, int w, int h, int c) {
        if (w <= 0) return;
        double r = h / 2.0;
        if (w <= h) {
            circle(x + w / 2.0, y + r, Math.min(r, w / 2.0), c);
            return;
        }
        rect((int) (x + r), y, (int) (w - 2 * r), h, c);
        circle(x + r, y + r, r, c);
        circle(x + w - r, y + r, r, c);
    }

    public static void text(String s, int x, int y, int c) {
        font().drawString(s, x, y, c);
    }

    public static void textShadow(String s, int x, int y, int c) {
        font().drawStringWithShadow(s, x, y, c);
    }

    public static int width(String s) {
        return font().getStringWidth(s);
    }

    /** Cuts text to fit, adding "..." when it was cut. */
    public static String fit(String s, int w) {
        if (s == null) return "";
        if (w <= 0) return "";
        FontRenderer f = font();
        if (f.getStringWidth(s) <= w) return s;
        int dots = f.getStringWidth("...");
        return f.trimStringToWidth(s, Math.max(0, w - dots)).trim() + "...";
    }

    public static void textFit(String s, int x, int y, int w, int c) {
        text(fit(s, w), x, y, c);
    }

    public static void textCentered(String s, int cx, int y, int c) {
        text(s, cx - width(s) / 2, y, c);
    }

    /** Text drawn at a larger scale; returns its scaled width. */
    public static int bigText(String s, int x, int y, float scale, int maxW, int c) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0);
        GlStateManager.scale(scale, scale, 1);
        String t = fit(s, (int) (maxW / scale));
        font().drawString(t, 0, 0, c);
        GlStateManager.popMatrix();
        return (int) (width(t) * scale);
    }

    public static void texture(ResourceLocation rl, int x, int y, int w, int h) {
        Minecraft.getMinecraft().getTextureManager().bindTexture(rl);
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.enableBlend();
        Gui.drawModalRectWithCustomSizedTexture(x, y, 0, 0, w, h, w, h);
    }

    /** Draws a pixel-art icon: each 'X' is one unit square. */
    public static void icon(String[] rows, int x, int y, int unit, int c) {
        for (int r = 0; r < rows.length; r++) {
            String row = rows[r];
            int start = -1;
            for (int i = 0; i <= row.length(); i++) {
                boolean on = i < row.length() && row.charAt(i) == 'X';
                if (on && start < 0) start = i;
                if (!on && start >= 0) {
                    rect(x + start * unit, y + r * unit, (i - start) * unit, unit, c);
                    start = -1;
                }
            }
        }
    }

    public static boolean in(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    public static String time(long ms) {
        if (ms < 0) ms = 0;
        long s = ms / 1000;
        long h = s / 3600;
        long m = s / 60 % 60;
        long sec = s % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, sec) : String.format("%d:%02d", m, sec);
    }

    public static int mix(int a, int b, float t) {
        int ar = a >> 16 & 255, ag = a >> 8 & 255, ab = a & 255, aa = a >>> 24;
        int br = b >> 16 & 255, bg = b >> 8 & 255, bb = b & 255, ba = b >>> 24;
        return (int) (aa + (ba - aa) * t) << 24 | (int) (ar + (br - ar) * t) << 16 | (int) (ag + (bg - ag) * t) << 8
                | (int) (ab + (bb - ab) * t);
    }

    /** A stable colour for a name, used for generated covers. */
    public static int colorFor(String s) {
        int h = s.hashCode();
        float hue = (h & 0xffff) / 65535f;
        int rgb = java.awt.Color.HSBtoRGB(hue, 0.55f, 0.55f);
        return 0xFF000000 | rgb & 0xFFFFFF;
    }
}
