package overdrive.crafting;

import java.util.List;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCraftResult;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.util.IThreadListener;
import net.minecraft.util.NonNullList;
import net.minecraft.world.World;

public final class CraftingRuntime {
    private CraftingRuntime() {}

    public static EntityPlayerMP player(NetHandlerPlayServer handler) { return handler.field_147369_b; }
    public static World world(EntityPlayerMP player) { return player.field_70170_p; }
    public static Container openContainer(EntityPlayerMP player) { return player.field_71070_bA; }
    public static boolean canInteract(Container container, EntityPlayerMP player) { return container.func_75145_c(player); }
    public static int windowId(Container container) { return container.field_75152_c; }
    public static List<Slot> slots(Container container) { return container.field_75151_b; }
    public static Object inventory(Slot slot) { return slot.field_75224_c; }
    public static int x(Slot slot) { return slot.field_75223_e; }
    public static int y(Slot slot) { return slot.field_75221_f; }
    public static ItemStack output(Slot slot) { return slot.func_75211_c(); }
    public static int size(InventoryCrafting grid) { return grid.func_70302_i_(); }
    public static ItemStack ingredient(InventoryCrafting grid, int i) { return grid.func_70301_a(i); }
    public static boolean empty(ItemStack stack) { return stack.func_190926_b(); }
    public static ItemStack copy(ItemStack stack) { return stack.func_77946_l(); }
    public static boolean equal(ItemStack a, ItemStack b) { return ItemStack.func_77989_b(a, b); }

    public static boolean matches(IRecipe recipe, InventoryCrafting grid, World world) {
        return recipe.func_77569_a(grid, world);
    }

    public static ItemStack result(IRecipe recipe, InventoryCrafting grid) {
        return recipe.func_77572_b(grid);
    }

    public static NonNullList<ItemStack> remainder(IRecipe recipe, InventoryCrafting grid) {
        return recipe.func_179532_b(grid);
    }

    public static boolean unlocked(EntityPlayerMP player, IRecipe recipe, World world) {
        return recipe.func_192399_d() || !world.func_82736_K().func_82766_b("doLimitedCrafting")
            || player.func_192037_E().func_193830_f(recipe);
    }

    public static List<EntityPlayerMP> players(net.minecraft.world.WorldServer world) {
        return world.func_73046_m().func_184103_al().func_181057_v();
    }

    public static void record(InventoryCraftResult inventory, IRecipe recipe) { inventory.func_193056_a(recipe); }
    public static IRecipe used(InventoryCraftResult result) { return result.func_193055_i(); }
    public static void update(Container container, InventoryCrafting grid) { container.func_75130_a(grid); }
    public static void schedule(IThreadListener thread, Runnable action) { thread.func_152344_a(action); }
}



