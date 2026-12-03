package guidetech;

import java.util.ArrayList;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import slimeknights.mantle.client.book.data.BookData;
import slimeknights.mantle.client.book.data.content.ContentStructure;
import slimeknights.mantle.client.book.data.element.TextData;
import slimeknights.mantle.client.gui.book.GuiBook;
import slimeknights.mantle.client.gui.book.element.BookElement;
import slimeknights.mantle.client.gui.book.element.ElementStructure;
import slimeknights.mantle.client.gui.book.element.ElementText;

/**
 * Page type "guidetech:structure": Mantle's structure page, but the caption is drawn after the
 * structure in a taller box, and the caption survives Mantle's load() of the structure file.
 */
@SideOnly(Side.CLIENT)
public class ContentStructureText extends ContentStructure {

    private static final int TEXT_H = 40;

    /** Mantle's load() copies size/structure/text from the structure file, wiping the page caption. */
    @Override
    public void load() {
        String caption = text;
        super.load();
        if ((text == null || text.isEmpty()) && caption != null) {
            text = caption;
        }
    }

    @Override
    public void build(BookData book, ArrayList<BookElement> list, boolean rightSide) {
        int before = list.size();
        super.build(book, list, rightSide);
        if (text == null || text.trim().isEmpty()) {
            return;
        }
        // Mantle adds: [title text], caption text, structure, buttons. Drop only its small caption box.
        boolean hasTitle = title != null && !title.isEmpty();
        for (int i = before; i < list.size(); i++) {
            if (list.get(i) instanceof ElementStructure) {
                int c = i - 1;
                if (c >= before + (hasTitle ? 1 : 0) && list.get(c) instanceof ElementText) {
                    list.remove(c);
                }
                break;
            }
        }
        TextData[] caption = { new TextData(text) };
        list.add(new ElementText(0, GuiBook.PAGE_HEIGHT - TEXT_H, GuiBook.PAGE_WIDTH, TEXT_H, caption));
    }
}
