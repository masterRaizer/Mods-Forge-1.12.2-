package guidetech;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import slimeknights.mantle.client.book.BookTransformer;
import slimeknights.mantle.client.book.data.BookData;
import slimeknights.mantle.client.book.data.PageData;
import slimeknights.mantle.client.book.data.SectionData;
import slimeknights.mantle.client.book.data.content.ContentSectionList;
import slimeknights.mantle.client.gui.book.GuiBook;
import slimeknights.mantle.client.gui.book.element.BookElement;
import slimeknights.mantle.client.gui.book.element.ElementSection;

/**
 * Mantle's index draws each section title in one full-size line over a 47 px cell, so Russian
 * titles run into each other. Same index, but titles are wrapped and drawn smaller under the icon.
 */
public final class SectionIndex {
    private SectionIndex() {}

    static final float SCALE = 0.6f;

    public static BookTransformer transformer() {
        return new BookTransformer() {
            @Override
            public void transform(BookData book) {
                SectionData index = new SectionData(true) {
                    @Override
                    public void update(GuiBook.AdvancementCache cache) {
                        pages.clear();
                        List<SectionData> visible = parent.getVisibleSections(cache);
                        if (visible.isEmpty()) return;
                        visible.remove(0);
                        PageData[] out = new PageData[(int) Math.ceil(visible.size() / 9f)];
                        for (int i = 0; i < out.length; i++) {
                            out[i] = new PageData(true);
                            out[i].name = "page" + (i + 1);
                            Content c = new Content();
                            out[i].content = c;
                            for (int j = i * 9; j < Math.min(i * 9 + 9, visible.size()); j++) c.addSection(visible.get(j));
                        }
                        pages = new ArrayList<>(Arrays.asList(out));
                    }
                };
                index.name = "index";
                book.sections.add(0, index);
            }
        };
    }

    public static class Content extends ContentSectionList {
        @Override
        public void build(BookData book, ArrayList<BookElement> list, boolean rightSide) {
            int before = list.size();
            super.build(book, list, rightSide);
            int k = 0;
            for (int i = before; i < list.size() && k < sections.size(); i++) {
                BookElement e = list.get(i);
                if (e instanceof ElementSection) list.set(i, new Cell(e.x, e.y, sections.get(k++)));
            }
        }
    }

    public static class Cell extends ElementSection {
        private final SectionData section;

        public Cell(int x, int y, SectionData section) {
            super(x, y, section);
            this.section = section;
        }

        @Override
        public void draw(int mouseX, int mouseY, float partialTicks, FontRenderer fr) {
            String title = section.getTitle();
            String saved = section.parent.strings.put(section.name, "");
            try {
                super.draw(mouseX, mouseY, partialTicks, fr);
            } finally {
                if (saved == null) section.parent.strings.remove(section.name);
                else section.parent.strings.put(section.name, saved);
            }
            boolean on = section.isUnlocked(parent.advancementCache) && isHovered(mouseX, mouseY);
            int color = on ? 0xFF000000 : 0x7F000000;
            List<String> lines = fr.listFormattedStringToWidth(title, (int) ((WIDTH + 4) / SCALE));
            if (lines.size() > 2) lines = lines.subList(0, 2);
            float lh = fr.FONT_HEIGHT * SCALE;
            float top = y + 36 + (lines.size() == 1 ? lh / 2 : 0);
            for (int i = 0; i < lines.size(); i++) {
                String s = lines.get(i);
                GlStateManager.pushMatrix();
                GlStateManager.translate(x + WIDTH / 2f, top + i * lh, 0);
                GlStateManager.scale(SCALE, SCALE, 1);
                fr.drawString(s, -fr.getStringWidth(s) / 2, 0, color);
                GlStateManager.popMatrix();
            }
        }
    }
}
