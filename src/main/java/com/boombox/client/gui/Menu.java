package com.boombox.client.gui;

import java.util.ArrayList;
import java.util.List;

/** A right-click menu with optional one-level submenus. */
final class Menu {
    static final int ITEM_H = 16;
    static final int PAD = 4;

    static final class Item {
        final String label;
        final Runnable action;
        final boolean enabled;
        final List<Item> sub;

        Item(String label, Runnable action, boolean enabled) {
            this.label = label;
            this.action = action;
            this.enabled = enabled;
            this.sub = null;
        }

        Item(String label, List<Item> sub) {
            this.label = label;
            this.action = null;
            this.enabled = !sub.isEmpty();
            this.sub = sub;
        }
    }

    final List<Item> items;
    int x, y, w;
    private int subOpen = -1;
    private int subX, subY, subW;

    Menu(List<Item> items, int x, int y, int screenW, int screenH) {
        this.items = items;
        this.w = widthOf(items);
        int h = items.size() * ITEM_H + PAD * 2;
        this.x = Math.min(x, screenW - w - 2);
        this.y = Math.min(y, screenH - h - 2);
    }

    private static int widthOf(List<Item> items) {
        int w = 80;
        for (Item i : items) w = Math.max(w, Ui.width(i.label) + 28);
        return w;
    }

    void draw(int mx, int my, int screenW, int screenH) {
        int h = items.size() * ITEM_H + PAD * 2;
        Ui.rect(x - 1, y - 1, w + 2, h + 2, 0xFF3E3E3E);
        Ui.rect(x, y, w, h, 0xFF282828);
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            int iy = y + PAD + i * ITEM_H;
            boolean hover = Ui.in(mx, my, x, iy, w, ITEM_H) || subOpen == i;
            if (hover && it.enabled) Ui.rect(x + 2, iy, w - 4, ITEM_H, 0xFF3E3E3E);
            Ui.text(it.label, x + 10, iy + 4, it.enabled ? Ui.TEXT : Ui.DIM);
            if (it.sub != null) Ui.triangle(x + w - 10, iy + 4, x + w - 10, iy + 12, x + w - 6, iy + 8, Ui.SUB);
            if (Ui.in(mx, my, x, iy, w, ITEM_H) && it.sub != null && it.enabled) {
                subOpen = i;
                subW = widthOf(it.sub);
                int sh = it.sub.size() * ITEM_H + PAD * 2;
                subX = x + w + subW > screenW ? x - subW : x + w;
                subY = Math.min(iy - PAD, screenH - sh - 2);
            } else if (Ui.in(mx, my, x, iy, w, ITEM_H)) {
                subOpen = -1;
            }
        }
        if (subOpen >= 0) {
            List<Item> sub = items.get(subOpen).sub;
            int sh = sub.size() * ITEM_H + PAD * 2;
            Ui.rect(subX - 1, subY - 1, subW + 2, sh + 2, 0xFF3E3E3E);
            Ui.rect(subX, subY, subW, sh, 0xFF282828);
            for (int i = 0; i < sub.size(); i++) {
                Item it = sub.get(i);
                int iy = subY + PAD + i * ITEM_H;
                if (Ui.in(mx, my, subX, iy, subW, ITEM_H) && it.enabled) Ui.rect(subX + 2, iy, subW - 4, ITEM_H, 0xFF3E3E3E);
                Ui.text(it.label, subX + 10, iy + 4, it.enabled ? Ui.TEXT : Ui.DIM);
            }
        }
    }

    /** @return true if the click hit the menu (the menu should then close). */
    boolean click(int mx, int my) {
        if (subOpen >= 0) {
            List<Item> sub = items.get(subOpen).sub;
            for (int i = 0; i < sub.size(); i++) {
                int iy = subY + PAD + i * ITEM_H;
                if (Ui.in(mx, my, subX, iy, subW, ITEM_H)) {
                    Item it = sub.get(i);
                    if (it.enabled && it.action != null) it.action.run();
                    return true;
                }
            }
        }
        for (int i = 0; i < items.size(); i++) {
            int iy = y + PAD + i * ITEM_H;
            if (Ui.in(mx, my, x, iy, w, ITEM_H)) {
                Item it = items.get(i);
                if (it.sub != null) return false;
                if (it.enabled && it.action != null) it.action.run();
                return true;
            }
        }
        return false;
    }

    boolean contains(int mx, int my) {
        int h = items.size() * ITEM_H + PAD * 2;
        if (Ui.in(mx, my, x, y, w, h)) return true;
        if (subOpen >= 0) {
            int sh = items.get(subOpen).sub.size() * ITEM_H + PAD * 2;
            return Ui.in(mx, my, subX, subY, subW, sh);
        }
        return false;
    }

    static List<Item> list() {
        return new ArrayList<>();
    }
}
