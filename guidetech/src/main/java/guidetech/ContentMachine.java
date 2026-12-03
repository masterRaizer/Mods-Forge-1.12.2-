package guidetech;

import java.util.ArrayList;

import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import slimeknights.mantle.client.book.data.BookData;
import slimeknights.mantle.client.book.data.content.PageContent;
import slimeknights.mantle.client.book.data.element.ItemStackData;
import slimeknights.mantle.client.book.data.element.TextData;
import slimeknights.mantle.client.gui.book.GuiBook;
import slimeknights.mantle.client.gui.book.element.BookElement;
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

    private static final float SCALE = 1.5f;
    private static final int SLOT = 28;   // 1.5x item is 24 px + 2 px border each side
    private static final int CELL = 27;   // neighbouring slots share one pixel of border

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
        list.add(new ElementArrow(arrowX + 1, top + rowsH / 2 - 8));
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
            list.add(new ElementSlot(x, y, SLOT));
            NonNullList<ItemStack> stacks = NonNullList.create();
            int amount = 1;
            if (slots[i] != null) {
                for (ItemStackData d : slots[i]) {
                    if (d != null && d.id != null && !d.id.isEmpty()) {
                        stacks.addAll(d.getItems());
                        amount = Math.max(amount, d.amount);
                    }
                }
            }
            if (!stacks.isEmpty()) {
                list.add(new ElementItem(x + 2, y + 2, SCALE, stacks));
                if (amount > 1) {
                    list.add(new ElementCount(x + SLOT - 1, y + SLOT - 1, amount));
                }
            }
        }
    }
}
