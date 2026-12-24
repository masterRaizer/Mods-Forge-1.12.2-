package com.boombox.client.gui;

import com.boombox.client.ClientState;
import com.boombox.client.Covers;
import com.boombox.client.Downloads;
import com.boombox.client.audio.AudioEngine;
import com.boombox.common.BoomboxConfig;
import com.boombox.library.Track;
import com.boombox.net.Net;
import com.boombox.state.BoomboxData;
import com.boombox.state.PlayerMusicData;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** Full-screen, Spotify-like player menu of one boombox. */
public class GuiPlayer extends GuiScreen {
    private enum View { HOME, SEARCH, FAVORITES, QUEUE, FOLDER, PLAYLIST, SETTINGS }

    private static final int SIDE_W = 168;
    private static final int BAR_H = 66;
    private static final int TOP_H = 30;
    private static final int ROW_H = 22;
    private static final int HEADER_H = 92;

    /** Remembered between openings, like Spotify keeps your place. */
    private static View lastView = View.HOME;
    private static String lastArg = "";

    private final UUID boxId;
    private View view = lastView;
    private String arg = lastArg;

    private int ui = 2;
    private int vw, vh;
    private int mx, my;

    private static final class Row {
        final Track track;
        final int src;

        Row(Track track, int src) {
            this.track = track;
            this.src = src;
        }
    }

    private List<Row> rows = new ArrayList<>();
    private int builtRev = -1;
    private View builtView;
    private String builtArg;
    private String builtQuery;
    private float scroll;
    private float sideScroll;
    private int sideContentH;

    private GuiTextField search;
    private GuiTextField radiusField;
    private GuiTextField allowField;
    private GuiTextField dialogField;
    private String dialogTitle;
    private Consumer<String> dialogAction;
    private Menu menu;

    private static final int DRAG_NONE = 0, DRAG_SEEK = 1, DRAG_VOLUME = 2, DRAG_ROW = 3, DRAG_SCROLL = 4;
    private int drag = DRAG_NONE;
    private int dragRow = -1;
    private int dragStartY;
    private boolean dragMoved;
    private long seekPreview = -1;
    private int volumePreview = -1;
    private long lastClick;
    private int lastClickRow = -1;
    private String toast;
    private long toastUntil;
    private int lastRadius = Integer.MIN_VALUE;

    public GuiPlayer(UUID boxId) {
        this.boxId = boxId;
        com.boombox.client.OpenKey.lastOpened = boxId;
    }

    // ------------------------------------------------------------------ setup

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        computeScale();
        search = field(search, 64);
        radiusField = field(radiusField, 4);
        allowField = field(allowField, 16);
        dialogField = field(dialogField, 64);
        if (view == View.SEARCH) search.setFocused(true);
    }

    private GuiTextField field(GuiTextField old, int max) {
        GuiTextField f = new GuiTextField(0, fontRenderer, 0, 0, 100, 12);
        f.setEnableBackgroundDrawing(false);
        f.setMaxStringLength(max);
        f.setTextColor(Ui.TEXT);
        if (old != null) {
            f.setText(old.getText());
            f.setFocused(old.isFocused());
        }
        return f;
    }

    private void computeScale() {
        ui = Math.max(1, mc.displayHeight / 340);
        vw = mc.displayWidth / ui;
        vh = mc.displayHeight / ui;
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        lastView = view == View.SEARCH ? View.SEARCH : view;
        lastArg = arg;
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private BoomboxData box() {
        return ClientState.boxes.get(boxId);
    }

    private UUID me() {
        return mc.player == null ? null : mc.player.getUniqueID();
    }

    private boolean canControl() {
        BoomboxData d = box();
        return d != null && d.canControl(me(), ClientState.op);
    }

    private boolean isOwner() {
        BoomboxData d = box();
        return d != null && d.isOwner(me(), ClientState.op);
    }

    private static String t(String key, Object... args) {
        return I18n.format("boombox.gui." + key, args);
    }

    // ------------------------------------------------------------------ server calls

    private void ctl(String op, NBTTagCompound extra) {
        if (!canControl()) {
            toast(t("noAccess", box() == null ? "?" : box().ownerName));
            return;
        }
        NBTTagCompound t = extra == null ? new NBTTagCompound() : extra;
        t.setUniqueId("box", boxId);
        t.setString("op", op);
        Net.toServer("ctl", t);
    }

    private void ctl(String op) {
        ctl(op, null);
    }

    private void lists(String op, NBTTagCompound t) {
        t.setString("op", op);
        Net.toServer("lists", t);
    }

    private void toggleFav(Track tr) {
        NBTTagCompound t = new NBTTagCompound();
        t.setString("id", tr.id);
        t.setBoolean("on", !ClientState.lists.favorites.contains(tr.id));
        lists("fav", t);
    }

    private void addToPlaylist(String pid, List<String> ids) {
        NBTTagCompound t = new NBTTagCompound();
        t.setString("pid", pid);
        t.setTag("ids", Net.stringList(ids));
        lists("add", t);
        toast(t("added"));
    }

    private void playRows(int index) {
        if (rows.isEmpty()) return;
        if (view == View.QUEUE) {
            NBTTagCompound t = new NBTTagCompound();
            t.setInteger("i", rows.get(index).src);
            ctl("qJump", t);
            return;
        }
        List<String> ids = new ArrayList<>(rows.size());
        for (Row r : rows) ids.add(r.track.id);
        NBTTagCompound t = new NBTTagCompound();
        t.setTag("ids", Net.stringList(ids));
        t.setInteger("index", index);
        t.setString("context", title());
        ctl("playList", t);
    }

    private void toast(String s) {
        toast = s;
        toastUntil = System.currentTimeMillis() + 2500;
    }

    // ------------------------------------------------------------------ rows

    private void rebuildIfNeeded() {
        String q = search.getText();
        if (builtRev == ClientState.revision && builtView == view && arg.equals(builtArg)
                && (view != View.SEARCH || q.equals(builtQuery))) return;
        boolean viewChanged = builtView != view || !arg.equals(builtArg);
        builtRev = ClientState.revision;
        builtView = view;
        builtArg = arg;
        builtQuery = q;
        rows = buildRows();
        if (viewChanged) scroll = 0;
    }

    private List<Row> buildRows() {
        List<Row> out = new ArrayList<>();
        switch (view) {
            case HOME:
                for (Track tr : ClientState.tracks) out.add(new Row(tr, out.size()));
                break;
            case SEARCH: {
                String[] words = search.getText().toLowerCase(Locale.ROOT).trim().split("\\s+");
                if (search.getText().trim().isEmpty()) break;
                for (Track tr : ClientState.tracks) {
                    String s = tr.searchText();
                    boolean all = true;
                    for (String w : words) {
                        if (!s.contains(w)) {
                            all = false;
                            break;
                        }
                    }
                    if (all) out.add(new Row(tr, out.size()));
                }
                break;
            }
            case FAVORITES: {
                List<String> ids = new ArrayList<>(ClientState.lists.favorites);
                for (int i = ids.size() - 1; i >= 0; i--) {
                    Track tr = ClientState.track(ids.get(i));
                    if (tr != null) out.add(new Row(tr, i));
                }
                break;
            }
            case FOLDER: {
                List<Track> l = ClientState.folders.get(arg);
                if (l != null) for (Track tr : l) out.add(new Row(tr, out.size()));
                break;
            }
            case PLAYLIST: {
                PlayerMusicData.Playlist p = ClientState.lists.playlists.get(arg);
                if (p != null) {
                    for (int i = 0; i < p.tracks.size(); i++) {
                        Track tr = ClientState.track(p.tracks.get(i));
                        if (tr != null) out.add(new Row(tr, i));
                    }
                }
                break;
            }
            case QUEUE: {
                BoomboxData d = box();
                if (d != null) {
                    for (int i = Math.max(0, d.index); i < d.queue.size(); i++) {
                        Track tr = ClientState.track(d.queue.get(i));
                        if (tr != null) out.add(new Row(tr, i));
                    }
                }
                break;
            }
            default:
                break;
        }
        return out;
    }

    private String title() {
        switch (view) {
            case HOME:
                return t("allTracks");
            case SEARCH:
                return t("search");
            case FAVORITES:
                return t("favorites");
            case QUEUE:
                return t("queue");
            case FOLDER:
                return arg.contains("/") ? arg.substring(arg.lastIndexOf('/') + 1) : arg;
            case PLAYLIST: {
                PlayerMusicData.Playlist p = ClientState.lists.playlists.get(arg);
                return p == null ? "?" : p.name;
            }
            case SETTINGS:
                return t("settings");
            default:
                return "";
        }
    }

    private void open(View v, String a) {
        view = v;
        arg = a;
        menu = null;
        search.setFocused(v == View.SEARCH);
        radiusField.setFocused(false);
        allowField.setFocused(false);
        lastRadius = Integer.MIN_VALUE;
    }

    // ------------------------------------------------------------------ layout values

    private int listTop() {
        return TOP_H + (view == View.SEARCH ? 40 : HEADER_H) + 16;
    }

    private int listBottom() {
        return vh - BAR_H;
    }

    private int listX() {
        return SIDE_W + 12;
    }

    private int listW() {
        return vw - SIDE_W - 24;
    }

    private int maxScroll() {
        return Math.max(0, rows.size() * ROW_H - (listBottom() - listTop()));
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        computeScale();
        mx = Mouse.getX() / ui;
        my = (mc.displayHeight - Mouse.getY() - 1) / ui;
        rebuildIfNeeded();
        scroll = Math.max(0, Math.min(maxScroll(), scroll));

        GlStateManager.pushMatrix();
        float s = ui / (float) new net.minecraft.client.gui.ScaledResolution(mc).getScaleFactor();
        GlStateManager.scale(s, s, 1);

        Ui.rect(0, 0, vw, vh, Ui.BG);
        drawSidebar();
        drawMain();
        drawBar();
        if (dialogTitle != null) drawDialog();
        if (menu != null) menu.draw(mx, my, vw, vh);
        if (toast != null && System.currentTimeMillis() < toastUntil) {
            int w = Ui.width(toast) + 24;
            Ui.pill(vw / 2 - w / 2, vh - BAR_H - 34, w, 20, 0xFF2E77D0);
            Ui.textCentered(toast, vw / 2, vh - BAR_H - 28, Ui.TEXT);
        }
        GlStateManager.popMatrix();
    }

    // ---------------- sidebar

    private int sideItem(int y, String[] icon, String label, boolean selected, boolean hover) {
        if (selected || hover) Ui.rect(8, y, SIDE_W - 16, 20, selected ? Ui.SELECTED : 0xFF1A1A1A);
        Ui.icon(icon, 16, y + 6, 1, selected ? Ui.TEXT : Ui.SUB);
        Ui.textFit(label, 32, y + 6, SIDE_W - 48, selected ? Ui.TEXT : Ui.SUB);
        return y + 22;
    }

    private void drawSidebar() {
        Ui.rect(0, 0, SIDE_W, vh - BAR_H, Ui.SIDEBAR);
        Ui.icon(Icons.NOTE, 14, 12, 1, Ui.ACCENT);
        Ui.text(t("title"), 30, 13, Ui.TEXT);
        int y = 34;
        y = sideItem(y, Icons.HOME, t("allTracks"), view == View.HOME, hoverSide(y));
        y = sideItem(y, Icons.SEARCH, t("search"), view == View.SEARCH, hoverSide(y));
        y = sideItem(y, Icons.HEART, t("favorites"), view == View.FAVORITES, hoverSide(y));
        y = sideItem(y, Icons.QUEUE, t("queue"), view == View.QUEUE, hoverSide(y));
        y = sideItem(y, Icons.GEAR, t("settings"), view == View.SETTINGS, hoverSide(y));
        Ui.rect(12, y + 4, SIDE_W - 24, 1, 0xFF282828);
        int top = y + 10;
        int bottom = vh - BAR_H - 4;
        scissor(0, top, SIDE_W, bottom - top);
        int ly = top - (int) sideScroll;
        Ui.text(t("myPlaylists"), 14, ly + 4, Ui.SUB);
        boolean plusHover = Ui.in(mx, my, SIDE_W - 26, ly, 16, 16) && my >= top;
        Ui.icon(Icons.PLUS, SIDE_W - 22, ly + 4, 1, plusHover ? Ui.TEXT : Ui.SUB);
        ly += 18;
        for (Map.Entry<String, PlayerMusicData.Playlist> e : ClientState.lists.playlists.entrySet()) {
            ly = sideItem(ly, Icons.LIST, e.getValue().name, view == View.PLAYLIST && arg.equals(e.getKey()),
                    hoverSide(ly) && my >= top && my < bottom);
        }
        if (ClientState.lists.playlists.isEmpty()) {
            Ui.text(t("noPlaylists"), 16, ly + 2, Ui.DIM);
            ly += 14;
        }
        ly += 6;
        if (!ClientState.folders.isEmpty()) {
            Ui.text(t("folders"), 14, ly + 4, Ui.SUB);
            ly += 18;
            for (String f : ClientState.folders.keySet()) {
                int depth = f.length() - f.replace("/", "").length();
                String name = f.contains("/") ? f.substring(f.lastIndexOf('/') + 1) : f;
                boolean sel = view == View.FOLDER && arg.equals(f);
                boolean hov = hoverSide(ly) && my >= top && my < bottom;
                if (sel || hov) Ui.rect(8, ly, SIDE_W - 16, 20, sel ? Ui.SELECTED : 0xFF1A1A1A);
                int ix = 16 + depth * 8;
                Ui.icon(Icons.FOLDER, ix, ly + 7, 1, sel ? Ui.TEXT : Ui.SUB);
                Ui.textFit(name, ix + 16, ly + 6, SIDE_W - ix - 30, sel ? Ui.TEXT : Ui.SUB);
                ly += 22;
            }
        }
        sideContentH = ly + (int) sideScroll - top;
        endScissor();
        sideScroll = Math.max(0, Math.min(Math.max(0, sideContentH - (bottom - top)), sideScroll));
    }

    private boolean hoverSide(int y) {
        return menu == null && dialogTitle == null && Ui.in(mx, my, 8, y, SIDE_W - 16, 20);
    }

    // ---------------- main area

    private void drawMain() {
        int x0 = SIDE_W;
        int w = vw - SIDE_W;
        Ui.rect(x0, 0, w, vh - BAR_H, Ui.BG);
        BoomboxData d = box();
        // top line: whose boombox + library button
        String who = d == null ? t("loading") : t("ownerLine", d.ownerName.isEmpty() ? "?" : d.ownerName);
        Ui.textFit(who, x0 + 14, 11, w - 200, Ui.SUB);
        if (d != null && !canControl()) Ui.text(t("viewOnly"), x0 + 14 + Ui.width(who) + 10, 11, 0xFFE0A040);
        if (ClientState.op) {
            String label = ClientState.scanRunning ? t("scanning", ClientState.scanDone, ClientState.scanTotal) : t("refresh");
            int bw = Ui.width(label) + 30;
            int bx = vw - bw - 12;
            boolean hov = Ui.in(mx, my, bx, 6, bw, 18);
            Ui.pill(bx, 6, bw, 18, hov ? 0xFF3A3A3A : 0xFF2A2A2A);
            Ui.icon(Icons.REFRESH, bx + 9, 12, 1, ClientState.scanRunning ? Ui.ACCENT : Ui.TEXT);
            Ui.text(label, bx + 22, 11, Ui.TEXT);
        }
        if (view == View.SETTINGS) {
            drawSettings();
            return;
        }
        if (view == View.SEARCH) {
            int fx = x0 + 14, fy = TOP_H + 6, fw = Math.min(360, w - 28);
            Ui.pill(fx, fy, fw, 24, search.isFocused() ? 0xFF3A3A3A : 0xFF2A2A2A);
            Ui.icon(Icons.SEARCH, fx + 10, fy + 8, 1, Ui.SUB);
            search.x = fx + 26;
            search.y = fy + 8;
            search.width = fw - 36;
            search.height = 10;
            if (search.getText().isEmpty() && !search.isFocused()) Ui.text(t("searchHint"), fx + 26, fy + 8, Ui.DIM);
            search.drawTextBox();
        } else {
            drawHeader();
        }
        drawList();
    }

    private void drawHeader() {
        int x0 = SIDE_W;
        int w = vw - SIDE_W;
        int y = TOP_H;
        Track coverTrack = null;
        for (Row r : rows) {
            if (r.track.hasCover) {
                coverTrack = r.track;
                break;
            }
        }
        int base = view == View.FAVORITES ? 0xFF5038A0 : view == View.HOME ? 0xFF1E6B3A
                : view == View.QUEUE ? 0xFF2E4A7A : Ui.colorFor(title());
        Ui.gradientV(x0, y, w, HEADER_H + 16, Ui.mix(base, 0xFF121212, 0.35f), Ui.BG);
        int cs = 72;
        int cx = x0 + 16, cy = y + 8;
        ResourceLocation cover = view == View.FOLDER || view == View.PLAYLIST ? Covers.get(coverTrack) : null;
        Ui.rect(cx + 2, cy + 2, cs, cs, 0x66000000);
        if (cover != null) {
            Ui.texture(cover, cx, cy, cs, cs);
        } else {
            Ui.gradientV(cx, cy, cs, cs, Ui.mix(base, 0xFFFFFFFF, 0.25f), base);
            String[] icon = view == View.FAVORITES ? Icons.HEART : view == View.QUEUE ? Icons.QUEUE
                    : view == View.FOLDER ? Icons.FOLDER : Icons.NOTE;
            Ui.icon(icon, cx + cs / 2 - 13, cy + cs / 2 - 13, 3, 0xDDFFFFFF);
        }
        int tx = cx + cs + 14;
        String kind = view == View.FOLDER ? t("kindFolder") : view == View.PLAYLIST ? t("kindPlaylist")
                : view == View.QUEUE ? t("kindQueue") : t("kindLibrary");
        Ui.text(kind, tx, cy + 6, Ui.SUB);
        Ui.bigText(title(), tx, cy + 20, 2.4f, w - (tx - x0) - 20, Ui.TEXT);
        long total = 0;
        for (Row r : rows) total += r.track.durationMs;
        Ui.text(t("summary", rows.size(), Ui.time(total)), tx, cy + 48, Ui.SUB);
        // big play button
        int px = tx + 12, py = cy + 72;
        boolean hov = Ui.in(mx, my, px - 12, py - 12, 24, 24) && menu == null;
        if (!rows.isEmpty()) {
            Ui.circle(px, py, hov ? 12.5 : 12, hov ? Ui.ACCENT_HI : Ui.ACCENT);
            Ui.triangle(px - 3, py - 5, px - 3, py + 5, px + 5, py, 0xFF000000);
        }
        if (view == View.QUEUE && box() != null && box().queue.size() > 1) {
            String c = t("clearQueue");
            int bx = px + 24, bw = Ui.width(c) + 20;
            boolean h2 = Ui.in(mx, my, bx, py - 9, bw, 18);
            Ui.pill(bx, py - 9, bw, 18, h2 ? 0xFF3A3A3A : 0xFF2A2A2A);
            Ui.text(c, bx + 10, py - 4, Ui.TEXT);
        }
    }

    private int colTitleX() {
        return listX() + 30;
    }

    private int colAlbumX() {
        return listX() + (int) (listW() * 0.58);
    }

    private int colHeartX() {
        return listX() + listW() - 66;
    }

    private void drawList() {
        int x = listX(), w = listW();
        int top = listTop(), bottom = listBottom();
        int hy = top - 14;
        Ui.text("#", x + 8, hy, Ui.SUB);
        Ui.text(t("colTitle"), colTitleX(), hy, Ui.SUB);
        if (w > 360) Ui.text(t("colAlbum"), colAlbumX(), hy, Ui.SUB);
        String dur = t("colTime");
        Ui.text(dur, x + w - 8 - Ui.width(dur), hy, Ui.SUB);
        Ui.rect(x, top - 3, w, 1, 0xFF2A2A2A);
        if (rows.isEmpty()) {
            String msg = view == View.SEARCH ? (search.getText().trim().isEmpty() ? t("searchEmpty") : t("nothingFound"))
                    : ClientState.tracks.isEmpty() ? t("emptyLibrary") : t("emptyList");
            int ly = top + 30;
            for (String line : fontRenderer.listFormattedStringToWidth(msg, Math.max(50, w - 40))) {
                Ui.textCentered(line, x + w / 2, ly, Ui.DIM);
                ly += 11;
            }
            return;
        }
        BoomboxData d = box();
        String current = d == null ? null : d.currentTrack();
        int currentIndex = d == null ? -1 : d.index;
        scissor(x, top, w, bottom - top);
        int first = Math.max(0, (int) (scroll / ROW_H));
        int last = Math.min(rows.size(), first + (bottom - top) / ROW_H + 2);
        for (int i = first; i < last; i++) {
            int ry = top + i * ROW_H - (int) scroll;
            if (drag == DRAG_ROW && dragMoved && i == dragRow) continue;
            drawRow(rows.get(i), i, x, ry, w, current, currentIndex, d != null && d.playing);
        }
        if (drag == DRAG_ROW && dragMoved && dragRow >= 0 && dragRow < rows.size()) {
            int target = dropIndex();
            int ly = top + target * ROW_H - (int) scroll;
            Ui.rect(x, ly - 1, w, 2, Ui.ACCENT);
            drawRow(rows.get(dragRow), dragRow, x, my - ROW_H / 2, w, current, currentIndex, false);
        }
        endScissor();
        // scrollbar
        int total = rows.size() * ROW_H;
        int visible = bottom - top;
        if (total > visible) {
            int bh = Math.max(20, visible * visible / total);
            int by = top + (int) ((visible - bh) * (scroll / Math.max(1f, maxScroll())));
            boolean hov = Ui.in(mx, my, x + w - 6, top, 8, visible) || drag == DRAG_SCROLL;
            Ui.rect(x + w - 4, by, 4, bh, hov ? 0xAAFFFFFF : 0x55FFFFFF);
        }
    }

    private void drawRow(Row r, int i, int x, int y, int w, String current, int currentIndex, boolean playing) {
        boolean hover = menu == null && dialogTitle == null && Ui.in(mx, my, x, y, w, ROW_H)
                && my >= listTop() && my < listBottom();
        boolean isCurrent = view == View.QUEUE ? r.src == currentIndex : r.track.id.equals(current);
        if (hover || drag == DRAG_ROW && i == dragRow) Ui.rect(x, y, w, ROW_H, Ui.HOVER);
        int numColor = isCurrent ? Ui.ACCENT : Ui.SUB;
        if (hover) {
            Ui.triangle(x + 8, y + 7, x + 8, y + 15, x + 14, y + 11, Ui.TEXT);
        } else if (isCurrent && playing) {
            // little equalizer bars
            long tm = System.currentTimeMillis();
            for (int b = 0; b < 3; b++) {
                int h = 3 + (int) (Math.abs(Math.sin(tm / 180.0 + b * 1.7)) * 6);
                Ui.rect(x + 6 + b * 3, y + 15 - h, 2, h, Ui.ACCENT);
            }
        } else {
            String n = Integer.toString(i + 1);
            Ui.text(n, x + 16 - Ui.width(n) / 2, y + 7, numColor);
        }
        int tx = colTitleX();
        ResourceLocation cover = Covers.get(r.track);
        if (cover != null) {
            Ui.texture(cover, tx, y + 2, 18, 18);
        } else {
            Ui.rect(tx, y + 2, 18, 18, Ui.mix(Ui.colorFor(r.track.album + r.track.folder), 0xFF202020, 0.4f));
            Ui.icon(Icons.NOTE, tx + 5, y + 7, 1, 0x88FFFFFF);
        }
        int titleW = (w > 360 ? colAlbumX() : colHeartX()) - tx - 30;
        Ui.textFit(r.track.title, tx + 24, y + 2, titleW, isCurrent ? Ui.ACCENT : Ui.TEXT);
        String artist = r.track.artist.isEmpty() ? t("unknownArtist") : r.track.artist;
        Ui.textFit(artist, tx + 24, y + 12, titleW, Ui.SUB);
        if (w > 360) Ui.textFit(r.track.album, colAlbumX(), y + 7, colHeartX() - colAlbumX() - 8, Ui.SUB);
        boolean fav = ClientState.lists.favorites.contains(r.track.id);
        if (fav || hover) Ui.icon(fav ? Icons.HEART : Icons.HEART_EMPTY, colHeartX(), y + 7, 1, fav ? Ui.ACCENT : Ui.SUB);
        String dur = Ui.time(r.track.durationMs);
        Ui.text(dur, x + w - 8 - Ui.width(dur), y + 7, Ui.SUB);
    }

    private int dropIndex() {
        int idx = (my - listTop() + (int) scroll + ROW_H / 2) / ROW_H;
        return Math.max(0, Math.min(rows.size() - 1, idx));
    }

    // ---------------- settings

    private int settingsY(int i) {
        return TOP_H + 10 + i;
    }

    private void drawSettings() {
        int x = SIDE_W + 20;
        int y = settingsY(0);
        BoomboxData d = box();
        Ui.bigText(t("settings"), x, y, 2f, 400, Ui.TEXT);
        y += 30;
        if (d == null) {
            Ui.text(t("loading"), x, y, Ui.SUB);
            return;
        }
        boolean owner = isOwner();
        // radius
        Ui.text(t("radius"), x, y, Ui.TEXT);
        y += 14;
        if (lastRadius != d.radius && !radiusField.isFocused()) {
            radiusField.setText(Integer.toString(d.radius));
            lastRadius = d.radius;
        }
        Ui.rect(x, y, 70, 20, radiusField.isFocused() ? 0xFF3A3A3A : 0xFF2A2A2A);
        radiusField.x = x + 6;
        radiusField.y = y + 6;
        radiusField.width = 60;
        radiusField.height = 10;
        radiusField.setEnabled(owner);
        radiusField.drawTextBox();
        Ui.text(t("blocks"), x + 78, y + 6, Ui.SUB);
        if (owner) button(x + 130, y, t("save"), true);
        Ui.text(t("radiusHint", ClientState.minRadius, ClientState.maxRadius), x, y + 26, Ui.DIM);
        y += 46;
        // volume shown as number too
        Ui.text(t("volumeLine", d.volume), x, y, Ui.SUB);
        y += 22;
        // access
        Ui.text(t("access"), x, y, Ui.TEXT);
        y += 14;
        Ui.text(t("ownerIs", d.ownerName.isEmpty() ? "?" : d.ownerName), x, y, Ui.SUB);
        y += 14;
        if (d.allowed.isEmpty()) {
            Ui.text(t("nobodyAllowed"), x, y, Ui.DIM);
            y += 14;
        }
        for (Map.Entry<UUID, String> e : d.allowed.entrySet()) {
            Ui.text(e.getValue(), x + 6, y + 4, Ui.TEXT);
            if (owner) {
                boolean h = Ui.in(mx, my, x + 150, y, 60, 16);
                Ui.text(t("remove"), x + 150, y + 4, h ? Ui.RED : Ui.SUB);
            }
            y += 18;
        }
        if (owner) {
            Ui.rect(x, y + 2, 140, 20, allowField.isFocused() ? 0xFF3A3A3A : 0xFF2A2A2A);
            allowField.x = x + 6;
            allowField.y = y + 8;
            allowField.width = 130;
            allowField.height = 10;
            if (allowField.getText().isEmpty() && !allowField.isFocused()) Ui.text(t("nickHint"), x + 6, y + 8, Ui.DIM);
            allowField.drawTextBox();
            button(x + 148, y + 2, t("allow"), true);
            y += 28;
        }
        y += 10;
        // client options
        Ui.text(t("thisComputer"), x, y, Ui.TEXT);
        y += 16;
        checkbox(x, y, t("showHud"), BoomboxConfig.client.showHud);
        y += 18;
        checkbox(x, y, t("effects"), BoomboxConfig.client.effects);
        y += 22;
        if (ClientState.op) {
            Ui.text(t("library"), x, y, Ui.TEXT);
            y += 14;
            Ui.text(t("libraryLine", ClientState.tracks.size()), x, y, Ui.SUB);
            y += 12;
            if (!ClientState.serverHasFfmpeg) {
                Ui.text(t("noFfmpeg"), x, y, 0xFFE0A040);
                y += 12;
            }
            if (!ClientState.scanResult.isEmpty() && !ClientState.scanRunning) {
                Ui.textFit(t("lastScan", ClientState.scanCounts != null && ClientState.scanCounts.length == 4
                        ? t("scanSummary", ClientState.scanCounts[0], ClientState.scanCounts[1], ClientState.scanCounts[2], ClientState.scanCounts[3])
                        : ClientState.scanResult), x, y, vw - x - 20, Ui.DIM);
            }
        }
    }

    private void button(int x, int y, String label, boolean enabled) {
        int w = Ui.width(label) + 24;
        boolean h = enabled && Ui.in(mx, my, x, y, w, 20);
        Ui.pill(x, y, w, 20, !enabled ? 0xFF2A2A2A : h ? Ui.ACCENT_HI : Ui.ACCENT);
        Ui.text(label, x + 12, y + 6, enabled ? 0xFF000000 : Ui.DIM);
    }

    private boolean buttonHit(int x, int y, String label) {
        return Ui.in(mx, my, x, y, Ui.width(label) + 24, 20);
    }

    private void checkbox(int x, int y, String label, boolean on) {
        Ui.pill(x, y, 22, 12, on ? Ui.ACCENT : 0xFF535353);
        Ui.circle(on ? x + 16 : x + 6, y + 6, 4.5, Ui.TEXT);
        Ui.text(label, x + 30, y + 2, Ui.TEXT);
    }

    // ---------------- bottom bar

    private int barY() {
        return vh - BAR_H;
    }

    private void drawBar() {
        int y0 = barY();
        Ui.rect(0, y0, vw, BAR_H, Ui.PANEL);
        Ui.rect(0, y0, vw, 1, 0xFF282828);
        BoomboxData d = box();
        Track tr = d == null ? null : ClientState.track(d.currentTrack());
        boolean ctl = canControl();
        // left: now playing
        int leftW = Math.min(260, vw / 3 - 10);
        if (tr != null) {
            ResourceLocation c = Covers.get(tr);
            if (c != null) Ui.texture(c, 10, y0 + 10, 46, 46);
            else {
                Ui.rect(10, y0 + 10, 46, 46, Ui.mix(Ui.colorFor(tr.album + tr.folder), 0xFF202020, 0.3f));
                Ui.icon(Icons.NOTE, 24, y0 + 24, 2, 0x99FFFFFF);
            }
            Ui.textFit(tr.title, 64, y0 + 18, leftW - 84, Ui.TEXT);
            Ui.textFit(tr.artist.isEmpty() ? t("unknownArtist") : tr.artist, 64, y0 + 30, leftW - 84, Ui.SUB);
            float p = Downloads.progress(tr);
            if (p >= 0) Ui.text(t("downloading", (int) (p * 100)), 64, y0 + 42, Ui.ACCENT);
            else if (d.playing && AudioEngine.playedMs(boxId) < 0 && AudioEngine.distance(d) > d.radius + 2) {
                Ui.text(t("tooFar"), 64, y0 + 42, Ui.DIM);
            }
            boolean fav = ClientState.lists.favorites.contains(tr.id);
            boolean h = Ui.in(mx, my, leftW - 14, y0 + 22, 12, 12);
            Ui.icon(fav ? Icons.HEART : Icons.HEART_EMPTY, leftW - 12, y0 + 24, 1, fav ? Ui.ACCENT : h ? Ui.TEXT : Ui.SUB);
        } else {
            Ui.text(d == null ? t("loading") : t("nothingPlaying"), 14, y0 + 28, Ui.DIM);
        }
        // center controls
        int cx = vw / 2;
        int by = y0 + 20;
        int col = ctl ? Ui.SUB : 0xFF4A4A4A;
        boolean shuffle = d != null && d.shuffle;
        Ui.icon(Icons.SHUFFLE, cx - 76, by - 3, 1, shuffle ? Ui.ACCENT : hoverCol(cx - 80, by - 8, col));
        if (shuffle) Ui.rect(cx - 73, by + 6, 2, 2, Ui.ACCENT);
        // prev
        int pc = hoverCol(cx - 50, by - 8, col);
        Ui.rect(cx - 46, by - 5, 2, 10, pc);
        Ui.triangle(cx - 36, by - 5, cx - 44, by, cx - 36, by + 5, pc);
        // play / pause
        boolean playing = d != null && d.playing;
        boolean ph = Ui.in(mx, my, cx - 13, by - 13, 26, 26);
        Ui.circle(cx, by, ph && ctl ? 13 : 12, ctl ? Ui.TEXT : 0xFF6A6A6A);
        if (playing) {
            Ui.rect(cx - 4, by - 5, 3, 10, 0xFF000000);
            Ui.rect(cx + 1, by - 5, 3, 10, 0xFF000000);
        } else {
            Ui.triangle(cx - 3, by - 5, cx - 3, by + 5, cx + 5, by, 0xFF000000);
        }
        // next
        int nc = hoverCol(cx + 30, by - 8, col);
        Ui.triangle(cx + 36, by - 5, cx + 36, by + 5, cx + 44, by, nc);
        Ui.rect(cx + 44, by - 5, 2, 10, nc);
        // repeat
        int rep = d == null ? 0 : d.repeat;
        Ui.icon(Icons.REPEAT, cx + 66, by - 3, 1, rep != 0 ? Ui.ACCENT : hoverCol(cx + 62, by - 8, col));
        if (rep == BoomboxData.REPEAT_ONE) {
            Ui.circle(cx + 76, by - 4, 3.5, Ui.ACCENT);
            Ui.text("1", cx + 74, by - 8, 0xFF000000);
        }
        if (rep != 0) Ui.rect(cx + 69, by + 6, 2, 2, Ui.ACCENT);
        // stop
        Ui.rect(cx + 94, by - 4, 8, 8, hoverCol(cx + 90, by - 8, col));
        // progress
        long dur = tr == null ? 0 : tr.durationMs;
        long pos = d == null ? 0 : Math.min(dur, d.position(ClientState.serverNow()));
        if (seekPreview >= 0) pos = seekPreview;
        int pw = Math.min(460, vw - 2 * leftW - 120);
        int px = cx - pw / 2, py = y0 + 46;
        Ui.text(Ui.time(pos), px - 8 - Ui.width(Ui.time(pos)), py - 3, Ui.SUB);
        Ui.text(Ui.time(dur), px + pw + 8, py - 3, Ui.SUB);
        boolean ph2 = Ui.in(mx, my, px, py - 5, pw, 10) || drag == DRAG_SEEK;
        Ui.pill(px, py, pw, 4, 0xFF4D4D4D);
        int fill = dur <= 0 ? 0 : (int) (pw * pos / (double) dur);
        Ui.pill(px, py, Math.max(4, fill), 4, ph2 && ctl ? Ui.ACCENT : Ui.TEXT);
        if (ph2 && ctl && dur > 0) Ui.circle(px + fill, py + 2, 5, Ui.TEXT);
        // right: queue + volume
        int vx = vw - 120;
        boolean qh = Ui.in(mx, my, vx - 26, by - 8, 16, 16);
        Ui.icon(Icons.QUEUE, vx - 24, by - 4, 1, view == View.QUEUE ? Ui.ACCENT : qh ? Ui.TEXT : Ui.SUB);
        int vol = volumePreview >= 0 ? volumePreview : d == null ? 0 : d.volume;
        Ui.icon(vol == 0 ? Icons.MUTE : Icons.VOLUME, vx, by - 3, 1, Ui.SUB);
        int vbx = vx + 16, vbw = 84;
        boolean vh2 = Ui.in(mx, my, vbx, by - 5, vbw, 10) || drag == DRAG_VOLUME;
        Ui.pill(vbx, by - 2, vbw, 4, 0xFF4D4D4D);
        Ui.pill(vbx, by - 2, Math.max(4, vbw * vol / 100), 4, vh2 && ctl ? Ui.ACCENT : Ui.TEXT);
        if (vh2 && ctl) Ui.circle(vbx + vbw * vol / 100, by, 5, Ui.TEXT);
    }

    private int hoverCol(int x, int y, int normal) {
        return canControl() && Ui.in(mx, my, x, y, 16, 16) ? Ui.TEXT : normal;
    }

    // ---------------- dialog

    private void openDialog(String title, String initial, Consumer<String> action) {
        dialogTitle = title;
        dialogAction = action;
        dialogField.setText(initial);
        dialogField.setFocused(true);
        dialogField.setCursorPositionEnd();
        search.setFocused(false);
    }

    private void drawDialog() {
        Ui.rect(0, 0, vw, vh, 0xAA000000);
        int w = 280, h = 100;
        int x = vw / 2 - w / 2, y = vh / 2 - h / 2;
        Ui.rect(x, y, w, h, 0xFF282828);
        Ui.text(dialogTitle, x + 16, y + 14, Ui.TEXT);
        Ui.rect(x + 16, y + 32, w - 32, 22, 0xFF3E3E3E);
        dialogField.x = x + 22;
        dialogField.y = y + 39;
        dialogField.width = w - 44;
        dialogField.height = 10;
        dialogField.drawTextBox();
        String cancel = t("cancel");
        button(x + w - 16 - Ui.width(t("ok")) - 24, y + h - 32, t("ok"), !dialogField.getText().trim().isEmpty());
        Ui.text(cancel, x + w - 16 - Ui.width(t("ok")) - 34 - Ui.width(cancel), y + h - 26, Ui.SUB);
    }

    private void dialogClick() {
        int w = 280, h = 100;
        int x = vw / 2 - w / 2, y = vh / 2 - h / 2;
        String ok = t("ok");
        int okX = x + w - 16 - Ui.width(ok) - 24;
        if (buttonHit(okX, y + h - 32, ok)) {
            confirmDialog();
            return;
        }
        String cancel = t("cancel");
        int cX = okX - 10 - Ui.width(cancel);
        if (Ui.in(mx, my, cX, y + h - 30, Ui.width(cancel), 16) || !Ui.in(mx, my, x, y, w, h)) {
            dialogTitle = null;
            return;
        }
        dialogField.mouseClicked(mx, my, 0);
    }

    private void confirmDialog() {
        String s = dialogField.getText().trim();
        if (s.isEmpty()) return;
        Consumer<String> a = dialogAction;
        dialogTitle = null;
        dialogAction = null;
        if (a != null) a.accept(s);
    }

    // ------------------------------------------------------------------ input

    @Override
    public void handleMouseInput() throws IOException {
        int x = Mouse.getEventX() / ui;
        int y = (mc.displayHeight - Mouse.getEventY() - 1) / ui;
        mx = x;
        my = y;
        int button = Mouse.getEventButton();
        if (button >= 0) {
            if (Mouse.getEventButtonState()) press(button);
            else release(button);
        } else if (drag != DRAG_NONE) {
            dragTo();
        }
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && menu == null && dialogTitle == null) devWheel(wheel, mx < SIDE_W);
    }

    private void press(int button) {
        if (dialogTitle != null) {
            if (button == 0) dialogClick();
            return;
        }
        if (menu != null) {
            boolean inside = menu.contains(mx, my);
            boolean done = button == 0 && menu.click(mx, my);
            if (done || !inside) menu = null;
            if (inside) return;
        }
        if (button == 0) leftClick();
        else if (button == 1) rightClick();
    }

    private void leftClick() {
        BoomboxData d = box();
        // fields
        search.mouseClicked(mx, my, 0);
        if (view == View.SETTINGS) {
            radiusField.mouseClicked(mx, my, 0);
            allowField.mouseClicked(mx, my, 0);
        }
        // refresh button
        if (ClientState.op) {
            String label = ClientState.scanRunning ? t("scanning", ClientState.scanDone, ClientState.scanTotal) : t("refresh");
            int bw = Ui.width(label) + 30;
            if (Ui.in(mx, my, vw - bw - 12, 6, bw, 18)) {
                Net.toServer("reload", new NBTTagCompound());
                return;
            }
        }
        if (my >= barY()) {
            barClick(d);
            return;
        }
        if (mx < SIDE_W) {
            sideClick();
            return;
        }
        if (view == View.SETTINGS) {
            settingsClick(d);
            return;
        }
        if (view != View.SEARCH) {
            int px = SIDE_W + 16 + 72 + 14 + 12, py = TOP_H + 8 + 72;
            if (Ui.in(mx, my, px - 12, py - 12, 24, 24) && !rows.isEmpty()) {
                if (view == View.QUEUE) ctl(d != null && d.playing ? "pause" : "resume");
                else playRows(0);
                return;
            }
            if (view == View.QUEUE && d != null && d.queue.size() > 1) {
                String c = t("clearQueue");
                if (Ui.in(mx, my, px + 24, py - 9, Ui.width(c) + 20, 18)) {
                    ctl("qClear");
                    return;
                }
            }
        }
        // scrollbar
        int x = listX(), w = listW(), top = listTop(), bottom = listBottom();
        if (Ui.in(mx, my, x + w - 8, top, 10, bottom - top) && maxScroll() > 0) {
            drag = DRAG_SCROLL;
            dragTo();
            return;
        }
        int i = rowAt();
        if (i < 0) return;
        Row r = rows.get(i);
        if (Ui.in(mx, my, colHeartX() - 3, top + i * ROW_H - (int) scroll + 3, 15, 15)) {
            toggleFav(r.track);
            return;
        }
        if (mx < x + 24) {
            playRows(i);
            return;
        }
        long now = System.currentTimeMillis();
        if (lastClickRow == i && now - lastClick < 350) {
            playRows(i);
            lastClickRow = -1;
            return;
        }
        lastClickRow = i;
        lastClick = now;
        if (view == View.QUEUE || view == View.PLAYLIST) {
            drag = DRAG_ROW;
            dragRow = i;
            dragStartY = my;
            dragMoved = false;
        }
    }

    private int rowAt() {
        int top = listTop(), bottom = listBottom();
        if (my < top || my >= bottom || mx < listX() || mx >= listX() + listW()) return -1;
        int i = (my - top + (int) scroll) / ROW_H;
        return i >= 0 && i < rows.size() ? i : -1;
    }

    private void sideClick() {
        int y = 34;
        View[] nav = {View.HOME, View.SEARCH, View.FAVORITES, View.QUEUE, View.SETTINGS};
        for (View v : nav) {
            if (Ui.in(mx, my, 8, y, SIDE_W - 16, 20)) {
                open(v, "");
                return;
            }
            y += 22;
        }
        int top = y + 10;
        if (my < top || my >= vh - BAR_H - 4) return;
        int ly = top - (int) sideScroll;
        if (Ui.in(mx, my, SIDE_W - 26, ly, 16, 16)) {
            openDialog(t("newPlaylist"), "", name -> {
                NBTTagCompound tg = new NBTTagCompound();
                tg.setString("name", name);
                lists("create", tg);
            });
            return;
        }
        ly += 18;
        for (String pid : ClientState.lists.playlists.keySet()) {
            if (Ui.in(mx, my, 8, ly, SIDE_W - 16, 20)) {
                open(View.PLAYLIST, pid);
                return;
            }
            ly += 22;
        }
        if (ClientState.lists.playlists.isEmpty()) ly += 14;
        ly += 6;
        if (!ClientState.folders.isEmpty()) {
            ly += 18;
            for (String f : ClientState.folders.keySet()) {
                if (Ui.in(mx, my, 8, ly, SIDE_W - 16, 20)) {
                    open(View.FOLDER, f);
                    return;
                }
                ly += 22;
            }
        }
    }

    private String sidePlaylistAt() {
        int y = 34 + 22 * 5 + 10;
        if (my < y || my >= vh - BAR_H - 4) return null;
        int ly = y - (int) sideScroll + 18;
        for (String pid : ClientState.lists.playlists.keySet()) {
            if (Ui.in(mx, my, 8, ly, SIDE_W - 16, 20)) return pid;
            ly += 22;
        }
        return null;
    }

    private void settingsClick(BoomboxData d) {
        if (d == null) return;
        int x = SIDE_W + 20;
        int y = settingsY(0) + 30 + 14;
        boolean owner = isOwner();
        if (owner && buttonHit(x + 130, y, t("save"))) {
            saveRadius();
            return;
        }
        y += 46 + 22 + 14 + 14;
        if (d.allowed.isEmpty()) y += 14;
        for (UUID u : new ArrayList<>(d.allowed.keySet())) {
            if (owner && Ui.in(mx, my, x + 150, y, 60, 16)) {
                NBTTagCompound tg = new NBTTagCompound();
                tg.setString("uuid", u.toString());
                ctl("allowRemove", tg);
                return;
            }
            y += 18;
        }
        if (owner) {
            if (buttonHit(x + 148, y + 2, t("allow"))) {
                addAllowed();
                return;
            }
            y += 28;
        }
        y += 10 + 16;
        if (Ui.in(mx, my, x, y - 2, 200, 16)) {
            BoomboxConfig.client.showHud = !BoomboxConfig.client.showHud;
            BoomboxConfig.save();
            return;
        }
        y += 18;
        if (Ui.in(mx, my, x, y - 2, 200, 16)) {
            BoomboxConfig.client.effects = !BoomboxConfig.client.effects;
            BoomboxConfig.save();
        }
    }

    private void saveRadius() {
        try {
            int r = Integer.parseInt(radiusField.getText().trim());
            int clamped = Math.max(ClientState.minRadius, Math.min(ClientState.maxRadius, r));
            if (clamped != r) toast(t("radiusClamped", clamped));
            NBTTagCompound tg = new NBTTagCompound();
            tg.setInteger("value", clamped);
            ctl("radius", tg);
            radiusField.setFocused(false);
            radiusField.setText(Integer.toString(clamped));
        } catch (NumberFormatException e) {
            toast(t("notNumber"));
        }
    }

    private void addAllowed() {
        String n = allowField.getText().trim();
        if (n.isEmpty()) return;
        NBTTagCompound tg = new NBTTagCompound();
        tg.setString("name", n);
        ctl("allowAdd", tg);
        allowField.setText("");
    }

    private void barClick(BoomboxData d) {
        int y0 = barY();
        int cx = vw / 2;
        int by = y0 + 20;
        int leftW = Math.min(260, vw / 3 - 10);
        Track tr = d == null ? null : ClientState.track(d.currentTrack());
        if (tr != null && Ui.in(mx, my, leftW - 14, y0 + 22, 12, 12)) {
            toggleFav(tr);
            return;
        }
        int vx = vw - 120;
        if (Ui.in(mx, my, vx - 26, by - 8, 16, 16)) {
            open(view == View.QUEUE ? View.HOME : View.QUEUE, "");
            return;
        }
        if (d == null) return;
        if (Ui.in(mx, my, cx - 13, by - 13, 26, 26)) {
            ctl(d.playing ? "pause" : "resume");
        } else if (Ui.in(mx, my, cx - 80, by - 8, 16, 16)) {
            NBTTagCompound tg = new NBTTagCompound();
            tg.setBoolean("on", !d.shuffle);
            ctl("shuffle", tg);
        } else if (Ui.in(mx, my, cx - 50, by - 8, 16, 16)) {
            ctl("prev");
        } else if (Ui.in(mx, my, cx + 30, by - 8, 16, 16)) {
            ctl("next");
        } else if (Ui.in(mx, my, cx + 62, by - 8, 16, 16)) {
            NBTTagCompound tg = new NBTTagCompound();
            tg.setInteger("mode", (d.repeat + 1) % 3);
            ctl("repeat", tg);
        } else if (Ui.in(mx, my, cx + 90, by - 8, 16, 16)) {
            ctl("stop");
        } else {
            int pw = Math.min(460, vw - 2 * leftW - 120);
            int px = cx - pw / 2, py = y0 + 46;
            if (Ui.in(mx, my, px - 4, py - 6, pw + 8, 14) && tr != null) {
                if (!canControl()) {
                    toast(t("noAccess", d.ownerName));
                    return;
                }
                drag = DRAG_SEEK;
                dragTo();
                return;
            }
            int vbx = vx + 16, vbw = 84;
            if (Ui.in(mx, my, vbx - 4, by - 6, vbw + 8, 12)) {
                if (!canControl()) {
                    toast(t("noAccess", d.ownerName));
                    return;
                }
                drag = DRAG_VOLUME;
                dragTo();
            }
        }
    }

    private void dragTo() {
        BoomboxData d = box();
        switch (drag) {
            case DRAG_SEEK: {
                Track tr = d == null ? null : ClientState.track(d.currentTrack());
                if (tr == null) return;
                int leftW = Math.min(260, vw / 3 - 10);
                int pw = Math.min(460, vw - 2 * leftW - 120);
                int px = vw / 2 - pw / 2;
                double f = Math.max(0, Math.min(1, (mx - px) / (double) pw));
                seekPreview = (long) (f * tr.durationMs);
                break;
            }
            case DRAG_VOLUME: {
                int vbx = vw - 120 + 16;
                volumePreview = (int) Math.round(Math.max(0, Math.min(1, (mx - vbx) / 84.0)) * 100);
                break;
            }
            case DRAG_ROW:
                if (Math.abs(my - dragStartY) > 4) dragMoved = true;
                break;
            case DRAG_SCROLL: {
                int top = listTop(), bottom = listBottom();
                double f = Math.max(0, Math.min(1, (my - top) / (double) (bottom - top)));
                scroll = (float) (f * maxScroll());
                break;
            }
            default:
                break;
        }
    }

    private void release(int button) {
        if (button != 0) return;
        switch (drag) {
            case DRAG_SEEK:
                if (seekPreview >= 0) {
                    NBTTagCompound tg = new NBTTagCompound();
                    tg.setLong("ms", seekPreview);
                    ctl("seek", tg);
                }
                break;
            case DRAG_VOLUME:
                if (volumePreview >= 0) {
                    NBTTagCompound tg = new NBTTagCompound();
                    tg.setInteger("value", volumePreview);
                    ctl("volume", tg);
                }
                break;
            case DRAG_ROW:
                if (dragMoved && dragRow >= 0 && dragRow < rows.size()) {
                    int to = dropIndex();
                    if (to != dragRow) {
                        NBTTagCompound tg = new NBTTagCompound();
                        tg.setInteger("from", rows.get(dragRow).src);
                        tg.setInteger("to", rows.get(to).src);
                        if (view == View.QUEUE) {
                            ctl("qMove", tg);
                        } else {
                            tg.setString("pid", arg);
                            lists("move", tg);
                        }
                    }
                }
                break;
            default:
                break;
        }
        drag = DRAG_NONE;
        dragRow = -1;
        dragMoved = false;
        // keep previews until the server answers, then they are cleared on the next state
        seekPreviewClearAt = System.currentTimeMillis() + 600;
    }

    private long seekPreviewClearAt;

    @Override
    public void updateScreen() {
        search.updateCursorCounter();
        radiusField.updateCursorCounter();
        allowField.updateCursorCounter();
        dialogField.updateCursorCounter();
        if (drag == DRAG_NONE && seekPreviewClearAt > 0 && System.currentTimeMillis() > seekPreviewClearAt) {
            seekPreview = -1;
            volumePreview = -1;
            seekPreviewClearAt = 0;
        }
    }

    private void rightClick() {
        if (mx < SIDE_W) {
            String pid = sidePlaylistAt();
            if (pid == null) return;
            PlayerMusicData.Playlist p = ClientState.lists.playlists.get(pid);
            if (p == null) return;
            List<Menu.Item> items = Menu.list();
            items.add(new Menu.Item(t("play"), () -> {
                open(View.PLAYLIST, pid);
                rebuildIfNeeded();
                playRows(0);
            }, !p.tracks.isEmpty() && canControl()));
            items.add(new Menu.Item(t("rename"), () -> openDialog(t("renamePlaylist"), p.name, name -> {
                NBTTagCompound tg = new NBTTagCompound();
                tg.setString("pid", pid);
                tg.setString("name", name);
                lists("rename", tg);
            }), true));
            items.add(new Menu.Item(t("delete"), () -> {
                NBTTagCompound tg = new NBTTagCompound();
                tg.setString("pid", pid);
                lists("delete", tg);
                if (view == View.PLAYLIST && arg.equals(pid)) open(View.HOME, "");
            }, true));
            menu = new Menu(items, mx, my, vw, vh);
            return;
        }
        int i = rowAt();
        if (i < 0) return;
        Row r = rows.get(i);
        boolean ctl = canControl();
        List<Menu.Item> items = Menu.list();
        final int idx = i;
        items.add(new Menu.Item(t("play"), () -> playRows(idx), ctl));
        items.add(new Menu.Item(t("playNext"), () -> {
            NBTTagCompound tg = new NBTTagCompound();
            tg.setString("id", r.track.id);
            ctl("playNext", tg);
            toast(t("addedNext"));
        }, ctl));
        items.add(new Menu.Item(t("addQueue"), () -> {
            NBTTagCompound tg = new NBTTagCompound();
            List<String> one = new ArrayList<>();
            one.add(r.track.id);
            tg.setTag("ids", Net.stringList(one));
            ctl("enqueue", tg);
            toast(t("addedQueue"));
        }, ctl));
        boolean fav = ClientState.lists.favorites.contains(r.track.id);
        items.add(new Menu.Item(fav ? t("unfavorite") : t("favorite"), () -> toggleFav(r.track), true));
        List<Menu.Item> sub = Menu.list();
        sub.add(new Menu.Item(t("newPlaylistDots"), () -> openDialog(t("newPlaylist"), "", name -> {
            NBTTagCompound tg = new NBTTagCompound();
            tg.setString("name", name);
            List<String> one = new ArrayList<>();
            one.add(r.track.id);
            tg.setTag("ids", Net.stringList(one));
            lists("create", tg);
        }), true));
        for (Map.Entry<String, PlayerMusicData.Playlist> e : ClientState.lists.playlists.entrySet()) {
            List<String> one = new ArrayList<>();
            one.add(r.track.id);
            sub.add(new Menu.Item(Ui.fit(e.getValue().name, 160), () -> addToPlaylist(e.getKey(), one), true));
        }
        items.add(new Menu.Item(t("addPlaylist"), sub));
        if (view == View.PLAYLIST) {
            items.add(new Menu.Item(t("removeFromPlaylist"), () -> {
                NBTTagCompound tg = new NBTTagCompound();
                tg.setString("pid", arg);
                tg.setInteger("i", r.src);
                lists("remove", tg);
            }, true));
        }
        if (view == View.QUEUE) {
            items.add(new Menu.Item(t("removeFromQueue"), () -> {
                NBTTagCompound tg = new NBTTagCompound();
                tg.setInteger("i", r.src);
                ctl("qRemove", tg);
            }, ctl));
        }
        menu = new Menu(items, mx, my, vw, vh);
    }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        if (dialogTitle != null) {
            if (key == Keyboard.KEY_ESCAPE) dialogTitle = null;
            else if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) confirmDialog();
            else dialogField.textboxKeyTyped(c, key);
            return;
        }
        if (key == Keyboard.KEY_ESCAPE) {
            if (menu != null) {
                menu = null;
                return;
            }
            if (search.isFocused() || radiusField.isFocused() || allowField.isFocused()) {
                search.setFocused(false);
                radiusField.setFocused(false);
                allowField.setFocused(false);
                return;
            }
            mc.displayGuiScreen(null);
            return;
        }
        if (search.isFocused()) {
            search.textboxKeyTyped(c, key);
            return;
        }
        if (radiusField.isFocused()) {
            if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) saveRadius();
            else if (Character.isDigit(c) || key == Keyboard.KEY_BACK || key == Keyboard.KEY_DELETE
                    || key == Keyboard.KEY_LEFT || key == Keyboard.KEY_RIGHT || c == 0) radiusField.textboxKeyTyped(c, key);
            return;
        }
        if (allowField.isFocused()) {
            if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) addAllowed();
            else allowField.textboxKeyTyped(c, key);
            return;
        }
        BoomboxData d = box();
        if (key == Keyboard.KEY_SPACE && d != null) {
            ctl(d.playing ? "pause" : "resume");
        } else if (key == Keyboard.KEY_F && GuiScreen.isCtrlKeyDown()) {
            open(View.SEARCH, "");
        } else if (key == Keyboard.KEY_RIGHT && GuiScreen.isCtrlKeyDown()) {
            ctl("next");
        } else if (key == Keyboard.KEY_LEFT && GuiScreen.isCtrlKeyDown()) {
            ctl("prev");
        } else if (mc.gameSettings.keyBindInventory.isActiveAndMatches(key)
                || com.boombox.client.OpenKey.KEY.isActiveAndMatches(key)) {
            mc.displayGuiScreen(null);
        }
    }

    // ------------------------------------------------------------------ dev autotest hooks

    void devOpen(String v, String a) {
        open(View.valueOf(v), a);
    }

    void devSearch(String text) {
        open(View.SEARCH, "");
        search.setText(text);
    }

    void devPlay(int row) {
        rebuildIfNeeded();
        playRows(row);
    }

    void devRightClickRow(int row) {
        mx = listX() + 120;
        my = listTop() + row * ROW_H + ROW_H / 2 - (int) scroll;
        rightClick();
    }

    void devCloseMenu() {
        menu = null;
    }

    void devCtl(String op, NBTTagCompound t) {
        ctl(op, t);
    }

    UUID devBoxId() {
        return boxId;
    }

    void devKey(int key) {
        try {
            keyTyped((char) 0, key);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Mouse wheel: used by the real input handler and by the dev autotest. */
    void devWheel(int wheel, boolean sidebar) {
        float step = wheel > 0 ? -ROW_H * 3 : ROW_H * 3;
        if (sidebar) sideScroll += step;
        else scroll = Math.max(0, Math.min(maxScroll(), scroll + step));
    }

    float devScroll() {
        return scroll;
    }

    int devMaxScroll() {
        return maxScroll();
    }

    int devFirstVisible() {
        return (int) (scroll / ROW_H);
    }

    int devRows() {
        rebuildIfNeeded();
        return rows.size();
    }

    // ------------------------------------------------------------------ scissor

    private void scissor(int x, int y, int w, int h) {
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(x * ui, mc.displayHeight - (y + h) * ui, Math.max(0, w * ui), Math.max(0, h * ui));
    }

    private void endScissor() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }
}
