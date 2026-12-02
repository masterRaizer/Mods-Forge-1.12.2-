package guidetech;

import java.util.ArrayList;

import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import slimeknights.mantle.client.book.data.BookData;
import slimeknights.mantle.client.book.data.content.PageContent;
import slimeknights.mantle.client.book.data.element.ImageData;
import slimeknights.mantle.client.book.data.element.ItemStackData;
import slimeknights.mantle.client.book.data.element.TextData;
import slimeknights.mantle.client.gui.book.GuiBook;
import slimeknights.mantle.client.gui.book.element.BookElement;
import slimeknights.mantle.client.gui.book.element.ElementImage;
import slimeknights.mantle.client.gui.book.element.ElementItem;
import slimeknights.mantle.client.gui.book.element.ElementText;

/**
 * Page type "guidetech:machine": a machine recipe.
 * Inputs on the left (up to 3 per row), an arrow, outputs on the right (up to 2 per row),
 * the machine under them, then free text (energy, time, fluids, explanation).
 * Every slot is a list of alternatives that cycle like in JEI.
 */
@SideOnly(Side.CLIENT)
public class ContentMachine extends PageContent {

    private static final ResourceLocation FURNACE = new ResourceLocation("textures/gui/container/furnace.png");
    private static final ImageData SLOT = new ImageData(FURNACE, 55, 16, 18, 18, 256, 256);
    private static final ImageData ARROW = new ImageData(FURNACE, 176, 14, 24, 17, 256, 256);
    private static final float SCALE = 1.5f;
    private static final int CELL = 26;   // a slot at 1.5x is 27 px, cells overlap one pixel of border

    public String title;
    public ItemStackData machine;
    public ItemStackData[][] inputs;
    public ItemStackData[][] outputs;
    public TextData[] description;

    @Override
    public void build(BookData book, ArrayList<BookElement> list, boolean rightSide) {
        int y = 0;
        if (title != null && !title.isEmpty()) {
            addTitle(list, title);
            y = TITLE_HEIGHT;
        }
        int inRows = rows(inputs, 3);
        int outRows = rows(outputs, 2);
        int rowsH = Math.max(1, Math.max(inRows, outRows)) * CELL;
        int inCols = Math.min(3, count(inputs));
        int outCols = Math.min(2, count(outputs));
        int width = Math.max(1, inCols) * CELL + 34 + Math.max(1, outCols) * CELL;
        int x0 = Math.max(0, (GuiBook.PAGE_WIDTH - width) / 2);
        int top = y + 2;

        slots(list, inputs, 3, x0, top + (rowsH - inRows * CELL) / 2);
        int arrowX = x0 + Math.max(1, inCols) * CELL + 5;
        list.add(new ElementImage(arrowX, top + rowsH / 2 - 8, 24, 17, ARROW));
        slots(list, outputs, 2, arrowX + 29, top + (rowsH - outRows * CELL) / 2);
        y = top + rowsH + 2;

        if (machine != null && machine.id != null && !machine.id.isEmpty()) {
            NonNullList<ItemStack> m = machine.getItems();
            int mx = arrowX;
            list.add(new ElementItem(mx + 4, y, 1.0f, m));
            y += 18;
        }
        if (description != null && description.length > 0) {
            list.add(new ElementText(0, y + 2, GuiBook.PAGE_WIDTH, GuiBook.PAGE_HEIGHT - y - 2, description));
        }
    }

    private static int count(ItemStackData[][] slots) {
        return slots == null ? 0 : slots.length;
    }

    private static int rows(ItemStackData[][] slots, int perRow) {
        return (count(slots) + perRow - 1) / perRow;
    }

    private static void slots(ArrayList<BookElement> list, ItemStackData[][] slots, int perRow, int x0, int y0) {
        if (slots == null) {
            return;
        }
        for (int i = 0; i < slots.length; i++) {
            int x = x0 + (i % perRow) * CELL;
            int y = y0 + (i / perRow) * CELL;
            list.add(new ElementImage(x, y, 27, 27, SLOT));
            NonNullList<ItemStack> stacks = NonNullList.create();
            if (slots[i] != null) {
                for (ItemStackData d : slots[i]) {
                    if (d != null && d.id != null && !d.id.isEmpty()) {
                        stacks.addAll(d.getItems());
                    }
                }
            }
            if (!stacks.isEmpty()) {
                list.add(new ElementItem(x + 2, y + 2, SCALE, stacks));
            }
        }
    }
}
