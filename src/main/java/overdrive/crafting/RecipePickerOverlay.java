package overdrive.crafting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import slimeknights.mantle.client.gui.GuiMultiModule;

@Mod.EventBusSubscriber(modid = "tinkersoverdrive", value = Side.CLIENT)
public final class RecipePickerOverlay {
    private static final int PANEL_WIDTH = 154;
    private static final int BUTTON_SIZE = 16;
    private static final int ROW_HEIGHT = 22;
    private static final int HEADER_HEIGHT = 20;
    private static final String OLD_BUTTON = "assets.recipehandler.GuiEventHandler$CreativeButton";

    private static Model model;

    private RecipePickerOverlay() {}

    static void selectionFinished(Container container) {
        if (model != null && model.container == container) {
            model.pending = false;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void replaceCycleButton(GuiScreenEvent.InitGuiEvent.Post event) {
        if (handles(event.getGui())) {
            event.getButtonList().removeIf(button -> OLD_BUTTON.equals(button.getClass().getName()));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void draw(GuiScreenEvent.DrawScreenEvent.Post event) {
        Model current = refresh(event.getGui());
        if (current == null || current.entries.size() <= 1) {
            return;
        }

        Layout layout = new Layout(current);
        ClientCraftingRuntime.beginOverlay();
        try {
            int mouseX = event.getMouseX();
            int mouseY = event.getMouseY();
            int color = layout.toggle.contains(mouseX, mouseY) ? 0xff627488 : 0xff394757;
            framed(layout.toggle, color);
            String count = current.entries.size() > 99 ? "+" : Integer.toString(current.entries.size());
            ClientCraftingRuntime.text(count, layout.toggle.x + (count.length() == 1 ? 5 : 2), layout.toggle.y + 4, 0xffffff);
            if (current.open) {
                drawList(current, layout, mouseX, mouseY);
            } else if (layout.toggle.contains(mouseX, mouseY)) {
                String hint = ClientCraftingRuntime.local("tinkersoverdrive.recipe_picker.title");
                int x = Math.max(2, Math.min(mouseX + 6, ClientCraftingRuntime.width(current.screen) - 122));
                int y = Math.max(2, mouseY - 15);
                framed(new Rect(x, y, 120, 14), 0xff202731);
                ClientCraftingRuntime.text(ClientCraftingRuntime.trim(hint, 112), x + 4, y + 3, 0xf3f6fa);
            }
        } finally {
            ClientCraftingRuntime.endOverlay();
        }
    }

    private static void drawList(Model current, Layout layout, int mouseX, int mouseY) {
        Rect panel = layout.panel;
        framed(panel, 0xff202731);
        String title = ClientCraftingRuntime.local("tinkersoverdrive.recipe_picker.title");
        ClientCraftingRuntime.text(ClientCraftingRuntime.trim(title, 105), panel.x + 7, panel.y + 6, 0xf4f7fb);
        if (current.entries.size() > layout.visible) {
            String page = (current.offset + 1) + "/" + current.entries.size();
            ClientCraftingRuntime.text(page, panel.x + PANEL_WIDTH - 32, panel.y + 6, 0xa9bbc9);
        }

        ResourceLocation active = ((RecipeChoiceAccess) current.grid.matrix).overdriveRecipeChoice();
        ItemStack existing = CraftingRuntime.output(current.grid.result);
        ResourceLocation selectedRecipe = null;
        for (RecipeChoices.Entry entry : current.entries) {
            if (entry.recipe.equals(active) && CraftingRuntime.equal(entry.output, existing)) {
                selectedRecipe = active;
                break;
            }
            if (selectedRecipe == null && CraftingRuntime.equal(entry.output, existing)) {
                selectedRecipe = entry.recipe;
            }
        }
        for (int i = 0; i < layout.visible; i++) {
            RecipeChoices.Entry entry = current.entries.get(current.offset + i);
            Rect row = layout.row(i);
            boolean selected = entry.recipe.equals(selectedRecipe);
            int color = row.contains(mouseX, mouseY) ? 0xff53667b : selected ? 0xff415569 : 0xff313c49;
            ClientCraftingRuntime.rect(row.x, row.y, row.width, row.height, color);
            if (selected) {
                ClientCraftingRuntime.rect(row.x, row.y, 2, row.height, 0xffa6d2fb);
            }
            ClientCraftingRuntime.item(entry.output, row.x + 5, row.y + 2);
            String item = ClientCraftingRuntime.trim(ClientCraftingRuntime.name(entry.output), row.width - 29);
            ClientCraftingRuntime.text(item, row.x + 25, row.y + 2, 0xf3f6fa);
            String id = ClientCraftingRuntime.trim(entry.recipe.toString(), row.width - 29);
            ClientCraftingRuntime.text(id, row.x + 25, row.y + 11, 0xafc2d4);
        }
    }

    @SubscribeEvent
    public static void mouse(GuiScreenEvent.MouseInputEvent.Pre event) {
        Model current = refresh(event.getGui());
        if (current == null || current.entries.size() <= 1) {
            return;
        }

        Layout layout = new Layout(current);
        int x = ClientCraftingRuntime.mouseX(current.screen, Mouse.getEventX());
        int y = ClientCraftingRuntime.mouseY(current.screen, Mouse.getEventY());
        int wheel = Mouse.getEventDWheel();
        if (current.open && wheel != 0 && layout.panel.contains(x, y)) {
            current.offset = Math.max(0, Math.min(current.entries.size() - layout.visible,
                current.offset - Integer.signum(wheel)));
            event.setCanceled(true);
            return;
        }

        if (Mouse.getEventButton() < 0 || !Mouse.getEventButtonState()) {
            return;
        }
        if (click(event.getGui(), x, y, Mouse.getEventButton())) {
            event.setCanceled(true);
        }
    }

    private static boolean click(GuiScreen screen, int x, int y, int button) {
        Model current = refresh(screen);
        if (current == null || current.entries.size() <= 1) {
            return false;
        }
        Layout layout = new Layout(current);
        if (current.pending && (layout.result.contains(x, y) || layout.toggle.contains(x, y))) {
            return true;
        }
        if (layout.toggle.contains(x, y)) {
            if (button == 0) {
                current.open = !current.open;
                current.offset = 0;
            }
            return true;
        }
        if (!current.open) {
            return false;
        }
        if (!layout.panel.contains(x, y)) {
            current.open = false;
            return false;
        }

        int row = (y - layout.panel.y - HEADER_HEIGHT) / ROW_HEIGHT;
        if (button == 0 && row >= 0 && row < layout.visible && layout.row(row).contains(x, y)) {
            RecipeChoices.Entry entry = current.entries.get(current.offset + row);
            current.pending = true;
            RecipeChoiceNetwork.request(CraftingRuntime.windowId(current.container), entry.recipe);
            current.open = false;
        }
        return true;
    }

    @SubscribeEvent
    public static void keyboard(GuiScreenEvent.KeyboardInputEvent.Pre event) {
        if (model != null && model.screen == event.getGui() && model.open && Keyboard.getEventKeyState()
            && Keyboard.getEventKey() == Keyboard.KEY_ESCAPE) {
            model.open = false;
            event.setCanceled(true);
        }
    }

    public static boolean handles(GuiScreen screen) {
        if (!(screen instanceof GuiContainer)) {
            return false;
        }
        Container container = ClientCraftingRuntime.container((GuiContainer) screen);
        return RecipeChoices.supports(container) && RecipeChoices.grid(container) != null;
    }

    private static Model refresh(GuiScreen screen) {
        if (model == null || model.screen != screen) {
            if (!handles(screen)) {
                model = null;
                return null;
            }
            GuiContainer gui = (GuiContainer) screen;
            Container container = ClientCraftingRuntime.container(gui);
            model = new Model(gui, container, RecipeChoices.grid(container));
        }

        if (model.ingredientsChanged()) {
            model.entries = RecipeChoices.choices(model.grid.matrix, ClientCraftingRuntime.world());
            model.offset = 0;
            if (model.entries.size() <= 1) {
                model.open = false;
            }
        }
        return model;
    }

    private static void framed(Rect rect, int fill) {
        ClientCraftingRuntime.rect(rect.x, rect.y, rect.width, rect.height, 0xff10151c);
        ClientCraftingRuntime.rect(rect.x + 1, rect.y + 1, rect.width - 2, rect.height - 2, 0xff6d8294);
        ClientCraftingRuntime.rect(rect.x + 2, rect.y + 2, rect.width - 4, rect.height - 4, fill);
    }

    private static final class Model {
        final GuiContainer screen;
        final Container container;
        final RecipeChoices.Grid grid;
        final List<ItemStack> snapshot = new ArrayList<>();
        List<RecipeChoices.Entry> entries = Collections.emptyList();
        boolean open;
        boolean pending;
        int offset;

        Model(GuiContainer screen, Container container, RecipeChoices.Grid grid) {
            this.screen = screen;
            this.container = container;
            this.grid = grid;
        }

        boolean ingredientsChanged() {
            int size = CraftingRuntime.size(grid.matrix);
            boolean changed = snapshot.size() != size;
            for (int i = 0; i < size; i++) {
                ItemStack stack = CraftingRuntime.ingredient(grid.matrix, i);
                if (i == snapshot.size()) {
                    snapshot.add(CraftingRuntime.copy(stack));
                } else if (!CraftingRuntime.equal(stack, snapshot.get(i))) {
                    snapshot.set(i, CraftingRuntime.copy(stack));
                    changed = true;
                }
            }
            return changed;
        }
    }

    private static final class Layout {
        final Rect toggle;
        final Rect result;
        final Rect panel;
        final int visible;

        Layout(Model model) {
            int left = model.screen.getGuiLeft();
            int top = model.screen.getGuiTop();
            if (model.screen instanceof GuiMultiModule) {
                GuiMultiModule mantle = (GuiMultiModule) model.screen;
                left = mantle.cornerX;
                top = mantle.cornerY;
            }
            int originX = left + CraftingRuntime.x(model.grid.result);
            int originY = top + CraftingRuntime.y(model.grid.result);
            int width = ClientCraftingRuntime.width(model.screen);
            int height = ClientCraftingRuntime.height(model.screen);
            int x = Math.max(2, Math.min(originX + 20, width - BUTTON_SIZE - 2));
            result = new Rect(originX - 1, originY - 1, 18, 18);
            toggle = new Rect(x, originY, BUTTON_SIZE, BUTTON_SIZE);
            visible = Math.min(model.entries.size(), Math.max(1, Math.min(6, (height - HEADER_HEIGHT - 4) / ROW_HEIGHT)));
            int panelHeight = HEADER_HEIGHT + visible * ROW_HEIGHT + 3;
            int panelX = Math.max(2, Math.min(originX - PANEL_WIDTH + 12, width - PANEL_WIDTH - 2));
            int panelY = Math.max(2, Math.min(originY + 19, height - panelHeight - 2));
            panel = new Rect(panelX, panelY, PANEL_WIDTH, panelHeight);
        }

        Rect row(int row) {
            return new Rect(panel.x + 4, panel.y + HEADER_HEIGHT + row * ROW_HEIGHT, PANEL_WIDTH - 8, ROW_HEIGHT - 1);
        }
    }

    private static final class Rect {
        final int x;
        final int y;
        final int width;
        final int height;

        Rect(int x, int y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        boolean contains(int px, int py) {
            return px >= x && px < x + width && py >= y && py < y + height;
        }
    }
}






