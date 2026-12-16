package com.boombox.net;

import com.boombox.Boombox;
import com.boombox.common.BoomboxConfig;
import com.boombox.library.MusicLibrary;
import com.boombox.library.Track;
import com.boombox.state.BoomboxData;
import com.boombox.state.BoomboxManager;
import com.boombox.state.PlayerMusicData;
import com.mojang.authlib.GameProfile;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class Net {
    public static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel(Boombox.MODID);
    private static final int PAGE = 200;
    private static final int MAX_NAME = 64;
    private static final int MAX_PLAYLISTS = 500;
    private static final int MAX_LIST = 20000;
    private static int progressTick;
    private static boolean wasScanning;

    private Net() {}

    public static void init() {
        CHANNEL.registerMessage(ServerHandler.class, MsgNbt.ToServer.class, 0, Side.SERVER);
        CHANNEL.registerMessage(ClientHandler.class, MsgNbt.ToClient.class, 1, Side.CLIENT);
        CHANNEL.registerMessage(DataHandler.class, MsgData.class, 2, Side.CLIENT);
    }

    public static final class ClientHandler implements IMessageHandler<MsgNbt.ToClient, IMessage> {
        @Override
        public IMessage onMessage(MsgNbt.ToClient m, MessageContext ctx) {
            Boombox.proxy.onClientMessage(m.type, m.tag);
            return null;
        }
    }

    public static final class DataHandler implements IMessageHandler<MsgData, IMessage> {
        @Override
        public IMessage onMessage(MsgData m, MessageContext ctx) {
            Boombox.proxy.onClientData(m.kind, m.id, m.rev, m.offset, m.total, m.data);
            return null;
        }
    }

    public static final class ServerHandler implements IMessageHandler<MsgNbt.ToServer, IMessage> {
        @Override
        public IMessage onMessage(MsgNbt.ToServer m, MessageContext ctx) {
            EntityPlayerMP p = ctx.getServerHandler().player;
            p.getServerWorld().addScheduledTask(() -> {
                try {
                    handle(p, m.type, m.tag);
                } catch (RuntimeException e) {
                    Boombox.LOG.warn("Boombox: bad message '{}' from {}: {}", m.type, p.getName(), e.toString());
                }
            });
            return null;
        }
    }

    // ------------------------------------------------------------------ helpers

    public static boolean isOp(EntityPlayerMP p) {
        MinecraftServer s = p.getServer();
        return s != null && s.getPlayerList().canSendCommands(p.getGameProfile());
    }

    private static void send(EntityPlayerMP p, String type, NBTTagCompound t) {
        CHANNEL.sendTo(new MsgNbt.ToClient(type, t), p);
    }

    private static void sendAll(String type, NBTTagCompound t) {
        CHANNEL.sendToAll(new MsgNbt.ToClient(type, t));
    }

    public static void sendInitial(EntityPlayerMP p) {
        NBTTagCompound cfg = new NBTTagCompound();
        cfg.setInteger("minRadius", Math.min(BoomboxConfig.server.minRadius, BoomboxConfig.server.maxRadius));
        cfg.setInteger("maxRadius", BoomboxConfig.server.maxRadius);
        cfg.setBoolean("op", isOp(p));
        cfg.setLong("now", System.currentTimeMillis());
        send(p, "hello", cfg);
        sendLibrary(p);
        sendLists(p);
        for (BoomboxData d : BoomboxManager.get(p.getServer()).all()) sendBoxTo(d, p);
        sendProgress(p);
    }

    private static List<NBTTagCompound> libraryPages() {
        MusicLibrary lib = MusicLibrary.get();
        List<Track> tracks = lib == null ? new ArrayList<>() : lib.tracks();
        int pages = Math.max(1, (tracks.size() + PAGE - 1) / PAGE);
        List<NBTTagCompound> out = new ArrayList<>();
        for (int i = 0; i < pages; i++) {
            NBTTagCompound t = new NBTTagCompound();
            t.setInteger("ver", lib == null ? 0 : lib.version());
            t.setInteger("page", i);
            t.setInteger("pages", pages);
            NBTTagList l = new NBTTagList();
            for (int k = i * PAGE; k < Math.min(tracks.size(), (i + 1) * PAGE); k++) l.appendTag(tracks.get(k).toNbt());
            t.setTag("tracks", l);
            out.add(t);
        }
        return out;
    }

    public static void sendLibrary(EntityPlayerMP p) {
        for (NBTTagCompound t : libraryPages()) send(p, "lib", t);
    }

    public static void broadcastLibraryAndProgress() {
        for (NBTTagCompound t : libraryPages()) sendAll("lib", t);
        MinecraftServer s = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (s != null) for (EntityPlayerMP p : s.getPlayerList().getPlayers()) sendProgress(p);
    }

    private static void sendProgress(EntityPlayerMP p) {
        MusicLibrary lib = MusicLibrary.get();
        if (lib == null) return;
        NBTTagCompound t = new NBTTagCompound();
        t.setBoolean("running", lib.scanning());
        t.setInteger("done", lib.progressDone());
        t.setInteger("total", lib.progressTotal());
        t.setString("result", lib.lastResult());
        if (lib.lastCounts() != null) t.setIntArray("counts", lib.lastCounts());
        t.setBoolean("ffmpeg", lib.hasFfmpeg());
        t.setInteger("count", lib.tracks().size());
        send(p, "scan", t);
    }

    public static void tickProgress(MinecraftServer s) {
        MusicLibrary lib = MusicLibrary.get();
        if (lib == null) return;
        boolean sc = lib.scanning();
        if (sc && ++progressTick % 20 == 0 || sc != wasScanning) {
            for (EntityPlayerMP p : s.getPlayerList().getPlayers()) sendProgress(p);
        }
        wasScanning = sc;
    }

    private static NBTTagCompound boxTag(BoomboxData d) {
        NBTTagCompound t = d.save(System.currentTimeMillis(), true);
        if (d.holder != null) t.setUniqueId("holder", d.holder);
        return t;
    }

    public static void broadcastBox(BoomboxData d) {
        if (FMLCommonHandler.instance().getMinecraftServerInstance() == null) return;
        sendAll("box", boxTag(d));
    }

    public static void sendBoxTo(BoomboxData d, EntityPlayerMP p) {
        if (d != null) send(p, "box", boxTag(d));
    }

    public static void sendLists(EntityPlayerMP p) {
        send(p, "lists", PlayerMusicData.get(p.getServer().getWorld(0)).of(p.getUniqueID()).toNbt());
    }

    // ------------------------------------------------------------------ server handling

    static void handle(EntityPlayerMP p, String type, NBTTagCompound t) {
        switch (type) {
            case "req":
                Uploads.request(p, t.getByte("kind"), t.getString("id"), t.getInteger("from"));
                break;
            case "cancel":
                Uploads.cancel(p, t.getString("id"));
                break;
            case "sub": {
                BoomboxData d = BoomboxManager.get(p.getServer()).box(t.getUniqueId("box"));
                sendBoxTo(d, p);
                break;
            }
            case "reload": {
                MusicLibrary lib = MusicLibrary.get();
                if (lib == null || !isOp(p)) return;
                if (!lib.rescan()) p.sendStatusMessage(new TextComponentTranslation("boombox.msg.scanRunning"), true);
                sendProgress(p);
                break;
            }
            case "ctl":
                control(p, t);
                break;
            case "lists":
                lists(p, t);
                break;
            default:
                break;
        }
    }

    private static List<String> strings(NBTTagCompound t, String key, int max) {
        NBTTagList l = t.getTagList(key, Constants.NBT.TAG_STRING);
        List<String> out = new ArrayList<>();
        for (int i = 0; i < Math.min(max, l.tagCount()); i++) out.add(l.getStringTagAt(i));
        return out;
    }

    private static void control(EntityPlayerMP p, NBTTagCompound t) {
        BoomboxManager m = BoomboxManager.get(p.getServer());
        BoomboxData d = m.box(t.getUniqueId("box"));
        if (d == null) return;
        boolean op = isOp(p);
        UUID me = p.getUniqueID();
        if (!d.canControl(me, op)) {
            p.sendStatusMessage(new TextComponentTranslation("boombox.msg.noAccess", d.ownerName), true);
            sendBoxTo(d, p);
            return;
        }
        long now = System.currentTimeMillis();
        String o = t.getString("op");
        switch (o) {
            case "playList": {
                List<String> ids = strings(t, "ids", MAX_LIST);
                if (ids.isEmpty()) return;
                int i = Math.max(0, Math.min(ids.size() - 1, t.getInteger("index")));
                d.queue.clear();
                d.queue.addAll(ids);
                d.context = cut(t.getString("context"));
                if (d.shuffle) {
                    String first = d.queue.remove(i);
                    d.queue.add(0, first);
                    d.playAt(0, now);
                    d.shuffleRest(m.random());
                } else {
                    d.playAt(i, now);
                }
                break;
            }
            case "playNow": {
                String id = t.getString("id");
                if (d.queue.isEmpty() || d.index < 0) {
                    d.queue.add(0, id);
                    d.playAt(0, now);
                } else {
                    d.queue.add(d.index + 1, id);
                    d.playAt(d.index + 1, now);
                }
                break;
            }
            case "playNext": {
                String id = t.getString("id");
                if (d.queue.size() >= MAX_LIST) return;
                if (d.index < 0) {
                    d.queue.add(0, id);
                    d.index = 0;
                } else {
                    d.queue.add(d.index + 1, id);
                }
                break;
            }
            case "enqueue": {
                List<String> ids = strings(t, "ids", MAX_LIST - d.queue.size());
                d.queue.addAll(ids);
                if (d.index < 0 && !d.queue.isEmpty()) d.index = 0;
                break;
            }
            case "pause":
                d.pause(now);
                break;
            case "resume":
                if (d.currentTrack() == null && !d.queue.isEmpty()) d.playAt(0, now);
                else d.resume(now);
                break;
            case "stop":
                d.stop();
                break;
            case "next":
                d.next(now, false);
                break;
            case "prev":
                d.prev(now);
                break;
            case "seek":
                d.seek(t.getLong("ms"), now);
                break;
            case "shuffle":
                d.shuffle = t.getBoolean("on");
                if (d.shuffle) d.shuffleRest(m.random());
                break;
            case "repeat":
                d.repeat = Math.max(0, Math.min(2, t.getInteger("mode")));
                break;
            case "volume":
                d.volume = Math.max(0, Math.min(100, t.getInteger("value")));
                break;
            case "radius":
                if (!d.isOwner(me, op)) return;
                d.radius = BoomboxConfig.clampRadius(t.getInteger("value"));
                break;
            case "qJump": {
                int i = t.getInteger("i");
                if (i >= 0 && i < d.queue.size()) d.playAt(i, now);
                break;
            }
            case "qRemove": {
                int i = t.getInteger("i");
                if (i < 0 || i >= d.queue.size()) return;
                d.queue.remove(i);
                if (i < d.index) {
                    d.index--;
                } else if (i == d.index) {
                    if (d.index >= d.queue.size()) {
                        d.index = d.queue.size() - 1;
                        d.stop();
                    } else if (d.playing) {
                        d.playAt(d.index, now);
                    } else {
                        d.pausedPos = 0;
                    }
                }
                break;
            }
            case "qMove": {
                int from = t.getInteger("from"), to = t.getInteger("to");
                if (from < 0 || from >= d.queue.size() || to < 0 || to >= d.queue.size() || from == to) return;
                String s = d.queue.remove(from);
                d.queue.add(to, s);
                if (d.index == from) d.index = to;
                else if (from < d.index && to >= d.index) d.index--;
                else if (from > d.index && to <= d.index) d.index++;
                break;
            }
            case "qClear": {
                String cur = d.currentTrack();
                d.queue.clear();
                if (cur != null) {
                    d.queue.add(cur);
                    d.index = 0;
                } else {
                    d.index = -1;
                    d.stop();
                }
                break;
            }
            case "allowAdd": {
                if (!d.isOwner(me, op)) return;
                String name = t.getString("name").trim();
                GameProfile gp = null;
                EntityPlayerMP online = p.getServer().getPlayerList().getPlayerByUsername(name);
                if (online != null) gp = online.getGameProfile();
                if (gp == null) gp = p.getServer().getPlayerProfileCache().getGameProfileForUsername(name);
                if (gp == null || gp.getId() == null) {
                    p.sendStatusMessage(new TextComponentTranslation("boombox.msg.noPlayer", name), true);
                    return;
                }
                if (gp.getId().equals(d.owner)) return;
                d.allowed.put(gp.getId(), gp.getName());
                break;
            }
            case "allowRemove": {
                if (!d.isOwner(me, op)) return;
                try {
                    d.allowed.remove(UUID.fromString(t.getString("uuid")));
                } catch (IllegalArgumentException e) {
                    return;
                }
                break;
            }
            default:
                return;
        }
        m.changed(d);
        BoomboxManager.updateBlockLight(p.getServer(), d);
    }

    private static String cut(String s) {
        return s.length() > MAX_NAME ? s.substring(0, MAX_NAME) : s;
    }

    private static void lists(EntityPlayerMP p, NBTTagCompound t) {
        PlayerMusicData data = PlayerMusicData.get(p.getServer().getWorld(0));
        PlayerMusicData.Lists l = data.of(p.getUniqueID());
        String o = t.getString("op");
        String pid = t.getString("pid");
        PlayerMusicData.Playlist pl = l.playlists.get(pid);
        switch (o) {
            case "fav": {
                String id = t.getString("id");
                if (t.getBoolean("on")) {
                    if (l.favorites.size() < MAX_LIST) l.favorites.add(id);
                } else {
                    l.favorites.remove(id);
                }
                break;
            }
            case "create": {
                if (l.playlists.size() >= MAX_PLAYLISTS) return;
                String name = cut(t.getString("name").trim());
                if (name.isEmpty()) return;
                PlayerMusicData.Playlist np = new PlayerMusicData.Playlist(name);
                np.tracks.addAll(strings(t, "ids", MAX_LIST));
                l.playlists.put(UUID.randomUUID().toString().substring(0, 8), np);
                break;
            }
            case "rename": {
                String name = cut(t.getString("name").trim());
                if (pl == null || name.isEmpty()) return;
                pl.name = name;
                break;
            }
            case "delete":
                l.playlists.remove(pid);
                break;
            case "add":
                if (pl == null) return;
                for (String id : strings(t, "ids", MAX_LIST)) {
                    if (pl.tracks.size() < MAX_LIST && !pl.tracks.contains(id)) pl.tracks.add(id);
                }
                break;
            case "remove": {
                int i = t.getInteger("i");
                if (pl == null || i < 0 || i >= pl.tracks.size()) return;
                pl.tracks.remove(i);
                break;
            }
            case "move": {
                int from = t.getInteger("from"), to = t.getInteger("to");
                if (pl == null || from < 0 || from >= pl.tracks.size() || to < 0 || to >= pl.tracks.size()) return;
                pl.tracks.add(to, pl.tracks.remove(from));
                break;
            }
            default:
                return;
        }
        data.markDirty();
        sendLists(p);
    }

    // ------------------------------------------------------------------ client -> server

    public static void toServer(String type, NBTTagCompound t) {
        CHANNEL.sendToServer(new MsgNbt.ToServer(type, t));
    }

    public static NBTTagList stringList(List<String> ids) {
        NBTTagList l = new NBTTagList();
        for (String s : ids) l.appendTag(new NBTTagString(s));
        return l;
    }
}
