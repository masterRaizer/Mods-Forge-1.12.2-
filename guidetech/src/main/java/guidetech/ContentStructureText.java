package guidetech;

import java.util.ArrayList;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import slimeknights.mantle.client.book.data.BookData;
import slimeknights.mantle.client.book.data.content.ContentStructure;
import slimeknights.mantle.client.book.data.element.TextData;
import slimeknights.mantle.client.gui.book.GuiBook;
import slimeknights.mantle.client.gui.book.element.BookElement;
import slimeknights.mantle.client.gui.book.element.ElementText;

/**
 * Page type "guidetech:structure": Mantle's structure page, but the caption is drawn after the
 * structure in a taller box (Mantle's own 30 px caption box did not show our captions in game).
 */
@SideOnly(Side.CLIENT)
public class ContentStructureText extends ContentStructure {

    private static final int TEXT_H = 40;

    @Override
    public void build(BookData book, ArrayList<BookElement> list, boolean rightSide) {
        int before = list.size();
        super.build(book, list, rightSide);
        if (text == null || text.trim().isEmpty()) {
            return;
        }
        for (int i = list.size() - 1; i >= before; i--) {
            if (list.get(i) instanceof ElementText) {
                list.remove(i);
            }
        }
        TextData[] caption = { new TextData(text) };
        list.add(new ElementText(0, GuiBook.PAGE_HEIGHT - TEXT_H, GuiBook.PAGE_WIDTH, TEXT_H, caption));
    }
}
