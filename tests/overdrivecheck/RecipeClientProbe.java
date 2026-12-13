package overdrivecheck;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.multiplayer.PlayerControllerMP;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.ScreenShotHelper;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;

@Mod.EventBusSubscriber(modid = "overdrivecheck", value = Side.CLIENT)
public final class RecipeClientProbe {
    private static int phase;
    private static int frames;
    private static InventoryCrafting completedMatrix;
    private static GuiScreen active;
    private static boolean station;

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void draw(GuiScreenEvent.DrawScreenEvent.Post event) throws Exception {
        if (!Boolean.getBoolean("tinkersoverdrive.recipeProbeClient") || !(event.getGui() instanceof GuiContainer)) {
            return;
        }

        if (active != event.getGui()) {
            active = event.getGui();
            station = active.getClass().getName().contains("GuiCraftingStation");
            phase = 0;
            frames = 0;
            System.out.println("OVERDRIVE_RECIPE_GUI " + active.getClass().getName());
        }
        if (phase == 4) {
            return;
        }
        if (phase == 3) {
            Object remainder = InventoryCrafting.class.getMethod("func_70301_a", int.class).invoke(completedMatrix, 0);
            Object remainderItem = ItemStack.class.getMethod("func_77973_b").invoke(remainder);
            if (remainderItem == ForgeRegistries.ITEMS.getValue(new ResourceLocation("minecraft", "iron_ingot"))) {
                phase = 4;
                System.out.println("OVERDRIVE_RECIPE_" + (station ? "STATION_" : "") + "CLIENT_OK opened menu, selected magma, received the correct remainder");
            } else if (++frames > 600) {
                throw new IllegalStateException("Client never received the selected recipe remainder");
            }
            return;
        }

        Class<?> overlay = Class.forName("overdrive.crafting.RecipePickerOverlay");
        Method refresh = overlay.getDeclaredMethod("refresh", GuiScreen.class);
        refresh.setAccessible(true);
        Object model = refresh.invoke(null, event.getGui());
        if (model == null) {
            return;
        }

        Field entriesField = model.getClass().getDeclaredField("entries");
        entriesField.setAccessible(true);
        List<?> entries = (List<?>) entriesField.get(model);
        int target = -1;
        for (int i = 0; i < entries.size(); i++) {
            Object value = entries.get(i).getClass().getField("recipe").get(entries.get(i));
            if (CraftingProbe.SECOND.equals(value)) {
                target = i;
                break;
            }
        }
        if (target < 0 && phase < 3) {
            return;
        }

        Class<?> layoutClass = Class.forName("overdrive.crafting.RecipePickerOverlay$Layout");
        Constructor<?> layoutCtor = layoutClass.getDeclaredConstructor(model.getClass());
        layoutCtor.setAccessible(true);
        Object layout = layoutCtor.newInstance(model);
        Method click = overlay.getDeclaredMethod("click", GuiScreen.class, int.class, int.class, int.class);
        click.setAccessible(true);
        Object grid = member(model, "grid");
        InventoryCrafting matrix = (InventoryCrafting) grid.getClass().getField("matrix").get(grid);
        Slot slot = (Slot) grid.getClass().getField("result").get(grid);
        Minecraft game = (Minecraft) Minecraft.class.getMethod("func_71410_x").invoke(null);

        if (phase == 0) {
            Object resultZone = member(layout, "result");
            int slotX = (Integer) member(resultZone, "x") + 4;
            int slotY = (Integer) member(resultZone, "y") + 4;
            Method overSlot = GuiContainer.class.getDeclaredMethod("func_146981_a", Slot.class, int.class, int.class);
            overSlot.setAccessible(true);
            if (!Boolean.TRUE.equals(overSlot.invoke(event.getGui(), slot, slotX, slotY))) {
                throw new IllegalStateException("Recipe menu must be aligned with the actual crafting result");
            }
            Object toggle = member(layout, "toggle");
            if (!Boolean.TRUE.equals(click.invoke(null, event.getGui(), (Integer) member(toggle, "x") + 5,
                (Integer) member(toggle, "y") + 5, 0))) {
                throw new IllegalStateException("Recipe menu button did not open");
            }
            phase = 1;
            return;
        }

        if (phase == 1) {
            if (++frames < 12) {
                return;
            }
            File gameDir = new File(System.getProperty("user.dir"));
            int width = Minecraft.class.getField("field_71443_c").getInt(game);
            int height = Minecraft.class.getField("field_71440_d").getInt(game);
            Screenshot.capture(game, gameDir, width, height, station);

            Method row = layoutClass.getDeclaredMethod("row", int.class);
            row.setAccessible(true);
            Object choice = row.invoke(layout, target);
            if (!Boolean.TRUE.equals(click.invoke(null, event.getGui(), (Integer) member(choice, "x") + 8,
                (Integer) member(choice, "y") + 8, 0))) {
                throw new IllegalStateException("Recipe menu did not consume the click");
            }
            phase = 2;
            return;
        }

        Method item = ItemStack.class.getMethod("func_77973_b");
        if (phase == 2) {
            Class<?> access = Class.forName("overdrive.crafting.RecipeChoiceAccess");
            Object chosen = access.getMethod("overdriveRecipeChoice").invoke(matrix);
            ItemStack output = (ItemStack) Slot.class.getMethod("func_75211_c").invoke(slot);
            if (!CraftingProbe.SECOND.equals(chosen)
                || item.invoke(output) != ForgeRegistries.ITEMS.getValue(new ResourceLocation("minecraft", "magma"))) {
                return;
            }

            Container container = (Container) member(model, "container");
            int window = Container.class.getField("field_75152_c").getInt(container);
            int index = Slot.class.getField("field_75222_d").getInt(slot);
            PlayerControllerMP controller = (PlayerControllerMP) Minecraft.class.getField("field_71442_b").get(game);
            EntityPlayer player = (EntityPlayer) Minecraft.class.getField("field_71439_g").get(game);
            PlayerControllerMP.class.getMethod("func_187098_a", int.class, int.class, int.class, ClickType.class, EntityPlayer.class)
                .invoke(controller, window, index, 0, ClickType.PICKUP, player);
            frames = 0;
            completedMatrix = matrix;
            phase = 3;
        }
    }

    private static Object member(Object target, String name) throws ReflectiveOperationException {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }

    private static final class Screenshot {
        static void capture(Minecraft game, File directory, int width, int height, boolean station) throws Exception {
            Framebuffer buffer = (Framebuffer) Minecraft.class.getMethod("func_147110_a").invoke(game);
            ScreenShotHelper.class.getMethod("func_148259_a", File.class, String.class, int.class, int.class, Framebuffer.class)
                .invoke(null, directory, station ? "overdrive-recipe-station.png" : "overdrive-recipe-menu.png", width, height, buffer);
        }
    }
}

