package overdrive.crafting;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.RenderItem;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

public final class ClientCraftingRuntime {
    private ClientCraftingRuntime() {}

    public static Container container(GuiContainer gui) { return gui.field_147002_h; }
    public static void schedule(Runnable work) { Minecraft.func_71410_x().func_152344_a(work); }

    public static Container openContainer() {
        net.minecraft.entity.player.EntityPlayer player = Minecraft.func_71410_x().field_71439_g;
        return player == null ? null : player.field_71070_bA;
    }

    public static World world() { return Minecraft.func_71410_x().field_71441_e; }
    public static int width(GuiScreen gui) { return gui.field_146294_l; }
    public static int height(GuiScreen gui) { return gui.field_146295_m; }
    public static int mouseX(GuiScreen gui, int x) { return x * width(gui) / Minecraft.func_71410_x().field_71443_c; }
    public static int mouseY(GuiScreen gui, int y) { return height(gui) - y * height(gui) / Minecraft.func_71410_x().field_71440_d - 1; }

    public static void rect(int x, int y, int width, int height, int color) {
        Gui.func_73734_a(x, y, x + width, y + height, color);
    }

    public static String local(String key) { return I18n.func_135052_a(key); }
    public static String name(ItemStack stack) { return stack.func_82833_r(); }
    public static void text(String content, int x, int y, int color) {
        Minecraft.func_71410_x().field_71466_p.func_175063_a(content, x, y, color);
    }
    public static int textWidth(String content) { return Minecraft.func_71410_x().field_71466_p.func_78256_a(content); }
    public static String trim(String content, int width) {
        return Minecraft.func_71410_x().field_71466_p.func_78269_a(content, width);
    }

    public static void beginOverlay() {
        GlStateManager.func_179094_E();
        GlStateManager.func_179109_b(0f, 0f, 300f);
    }

    public static void endOverlay() {
        GlStateManager.func_179121_F();
    }

    public static void item(ItemStack stack, int x, int y) {
        Minecraft client = Minecraft.func_71410_x();
        RenderItem renderer = client.func_175599_af();
        RenderHelper.func_74520_c();
        renderer.func_180450_b(stack, x, y);
        renderer.func_180453_a(client.field_71466_p, stack, x, y, null);
        RenderHelper.func_74518_a();
    }
}


