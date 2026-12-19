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
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import slimeknights.mantle.client.gui.GuiMultiModule;

@Mod.EventBusSubscriber(modid = "tinkersoverdrive", value = Side.CLIENT)
public final class RecipePickerOverlay {
    // Compact icon grid next to the result slot: at most 6 x 3 cells of 18 px (114 x 60 px).
    private static final int BUTTON_SIZE = 16;
    private static final int CELL = 18;
    private static final int PADDING = 3;
    private static final int MAX_COLUMNS = 6;
    private static final int MAX_ROWS = 3;
    private static final int SCROLLBAR = 4;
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
            int color = current.open ? 0xff4f6a85 : layout.toggle.contains(mouseX, mouseY) ? 0xff627488 : 0xff394757;
            framed(layout.toggle, color);
            String count = current.entries.size() > 99 ? "+" : Integer.toString(current.entries.size());
            ClientCraftingRuntime.text(count, layout.toggle.x + (count.length() == 1 ? 5 : 2), layout.toggle.y + 4, 0xffffff);
            if (current.open) {
                drawGrid(current, layout, mouseX, mouseY);
            } else if (layout.toggle.contains(mouseX, mouseY)) {
                tooltip(current.screen, mouseX, mouseY,
                    ClientCraftingRuntime.local("tinkersoverdrive.recipe_picker.title"), null);
            }
        } finally {
            ClientCraftingRuntime.endOverlay();
        }
    }

    private static void drawGrid(Model current, Layout layout, int mouseX, int mouseY) {
        framed(layout.panel, 0xff202731);
        ResourceLocation selected = selectedRecipe(current);
        RecipeChoices.Entry hovered = null;
        int first = current.offset * layout.columns;
        int last = Math.min(current.entries.size(), first + layout.columns * layout.rows);
        for (int index = first; index < last; index++) {
            RecipeChoices.Entry entry = current.entries.get(index);
            Rect cell = layout.cell(index - first);
            boolean hover = cell.contains(mouseX, mouseY);
            boolean active = entry.recipe.equals(selected);
            if (active) {
                ClientCraftingRuntime.rect(cell.x, cell.y, cell.width, cell.height, 0xffa6d2fb);
                ClientCraftingRuntime.rect(cell.x + 1, cell.y + 1, cell.width - 2, cell.height - 2, 0xff415569);
            } else {
                ClientCraftingRuntime.rect(cell.x, cell.y, cell.width, cell.height, hover ? 0xff53667b : 0xff313c49);
            }
            if (hover && active) {
                ClientCraftingRuntime.rect(cell.x + 1, cell.y + 1, cell.width - 2, cell.height - 2, 0xff53667b);
            }
            ClientCraftingRuntime.item(entry.output, cell.x + 1, cell.y + 1);
            if (hover) {
                hovered = entry;
            }
        }
        if (layout.totalRows > layout.rows) {
            int trackX = layout.panel.x + layout.panel.width - PADDING - SCROLLBAR + 1;
            int trackY = layout.panel.y + PADDING;
            int trackHeight = layout.rows * CELL;
            int thumb = Math.max(6, trackHeight * layout.rows / layout.totalRows);
            int thumbY = trackY + (trackHeight - thumb) * current.offset / (layout.totalRows - layout.rows);
            ClientCraftingRuntime.rect(trackX, trackY, SCROLLBAR - 1, trackHeight, 0xff10151c);
            ClientCraftingRuntime.rect(trackX, thumbY, SCROLLBAR - 1, thumb, 0xffa9bbc9);
        }
        if (hovered != null) {
            tooltip(current.screen, mouseX, mouseY, ClientCraftingRuntime.name(hovered.output), source(hovered.recipe));
        }
    }

    private static ResourceLocation selectedRecipe(Model current) {
        ResourceLocation active = ((RecipeChoiceAccess) current.grid.matrix).overdriveRecipeChoice();
        ItemStack existing = CraftingRuntime.output(current.grid.result);
        ResourceLocation fallback = null;
        for (RecipeChoices.Entry entry : current.entries) {
            if (CraftingRuntime.equal(entry.output, existing)) {
                if (entry.recipe.equals(active)) {
                    return active;
                }
                if (fallback == null) {
                    fallback = entry.recipe;
                }
            }
        }
        return fallback;
    }

    private static String source(ResourceLocation recipe) {
        String id = recipe.toString();
        String namespace = id.indexOf(':') > 0 ? id.substring(0, id.indexOf(':')) : "minecraft";
        ModContainer mod = Loader.instance().getIndexedModList().get(namespace);
        return mod != null ? mod.getName() : namespace;
    }

    private static void tooltip(GuiScreen screen, int mouseX, int mouseY, String title, String detail) {
        int width = ClientCraftingRuntime.textWidth(title);
        if (detail != null) {
            width = Math.max(width, ClientCraftingRuntime.textWidth(detail));
        }
        width = Math.min(width + 8, 180);
        int height = detail == null ? 14 : 24;
        int x = Math.max(2, Math.min(mouseX + 8, ClientCraftingRuntime.width(screen) - width - 2));
        int y = Math.max(2, mouseY - height - 4);
        framed(new Rect(x, y, width, height), 0xff202731);
        ClientCraftingRuntime.text(ClientCraftingRuntime.trim(title, width - 8), x + 4, y + 3, 0xf3f6fa);
        if (detail != null) {
            ClientCraftingRuntime.text(ClientCraftingRuntime.trim(detail, width - 8), x + 4, y + 13, 0x8fa4b8);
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
            current.offset = Math.max(0, Math.min(layout.totalRows - layout.rows,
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

        int first = current.offset * layout.columns;
        int visible = Math.min(current.entries.size() - first, layout.columns * layout.rows);
        for (int i = 0; i < visible; i++) {
            if (button == 0 && layout.cell(i).contains(x, y)) {
                RecipeChoices.Entry entry = current.entries.get(first + i);
                current.pending = true;
                RecipeChoiceNetwork.request(CraftingRuntime.windowId(current.container), entry.recipe);
                current.open = false;
                break;
            }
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
            model.entries = distinctOutputs(RecipeChoices.choices(model.grid.matrix, ClientCraftingRuntime.world()));
            model.offset = 0;
            if (model.entries.size() <= 1) {
                model.open = false;
            }
        }
        return model;
    }

    // Recipes that use the same ingredients but give the same result are not a real choice: keep one of them,
    // so the picker only appears when the same grid can craft different items.
    static List<RecipeChoices.Entry> distinctOutputs(List<RecipeChoices.Entry> entries) {
        List<RecipeChoices.Entry> distinct = new ArrayList<>(entries.size());
        for (RecipeChoices.Entry entry : entries) {
            boolean seen = false;
            for (RecipeChoices.Entry kept : distinct) {
                if (CraftingRuntime.equal(kept.output, entry.output)) {
                    seen = true;
                    break;
                }
            }
            if (!seen) {
                distinct.add(entry);
            }
        }
        return distinct;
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
        final int columns;
        final int rows;
        final int totalRows;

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

            int count = model.entries.size();
            columns = Math.max(1, Math.min(MAX_COLUMNS, count));
            totalRows = (count + columns - 1) / columns;
            rows = Math.max(1, Math.min(MAX_ROWS, Math.min(totalRows, (height - 2 * PADDING - 4) / CELL)));
            int panelWidth = columns * CELL + 2 * PADDING + (totalRows > rows ? SCROLLBAR : 0);
            int panelHeight = rows * CELL + 2 * PADDING;

            // Beside the toggle, level with the result slot; below it when the screen edge is too close.
            int panelX = toggle.x + BUTTON_SIZE + 2;
            int panelY = originY - PADDING;
            if (panelX + panelWidth > width - 2) {
                panelX = toggle.x + BUTTON_SIZE - panelWidth;
                panelY = originY + BUTTON_SIZE + 2;
            }
            panelX = Math.max(2, Math.min(panelX, width - panelWidth - 2));
            panelY = Math.max(2, Math.min(panelY, height - panelHeight - 2));
            panel = new Rect(panelX, panelY, panelWidth, panelHeight);
        }

        Rect cell(int index) {
            return new Rect(panel.x + PADDING + (index % columns) * CELL, panel.y + PADDING + (index / columns) * CELL,
                CELL, CELL);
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
