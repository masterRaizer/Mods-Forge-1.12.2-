package com.boombox.client.gui;

import com.boombox.Boombox;
import com.boombox.client.ClientState;
import com.boombox.client.audio.AudioEngine;
import com.boombox.common.ItemBoombox;
import com.boombox.common.TileBoombox;
import com.boombox.library.Track;
import com.boombox.state.BoomboxData;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.UUID;

/**
 * Development-only scripted client check (enabled with -Dboombox.autotest=1, excluded from the release jar).
 * Drives the real menu, server and audio path and logs "AUTOTEST" lines plus screenshots.
 */
public class DevAutotest {
    private int step;
    private int wait = 0;
    private UUID box;
    private GuiPlayer gui;
    private int pass, fail;
    private long seekTarget;
    private BlockPos placed;
    private int retries;

    private static void log(String s) {
        Boombox.LOG.info("AUTOTEST " + s);
    }

    private void check(boolean ok, String what) {
        if (ok) pass++;
        else fail++;
        log((ok ? "PASS " : "FAIL ") + what);
    }

    private void shot(String name) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.ingameGUI.getChatGUI().clearChatMessages(false);
        ScreenShotHelper.saveScreenshot(mc.gameDir, "boombox-" + name + ".png", mc.displayWidth, mc.displayHeight,
                mc.getFramebuffer());
        log("screenshot " + name);
    }

    private void cmd(String c) {
        Minecraft.getMinecraft().player.sendChatMessage(c);
    }

    private BoomboxData data() {
        return box == null ? null : ClientState.boxes.get(box);
    }

    private void ctl(String op, NBTTagCompound t) {
        gui.devCtl(op, t == null ? new NBTTagCompound() : t);
    }

    private void openGui() {
        Minecraft mc = Minecraft.getMinecraft();
        gui = new GuiPlayer(box);
        mc.displayGuiScreen(gui);
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        if (wait > 0) {
            wait--;
            return;
        }
        BoomboxData d = data();
        long now = ClientState.serverNow();
        switch (step++) {
            case 0:
                log("start, tracks known: " + ClientState.tracks.size());
                if (ClientState.tracks.isEmpty()) {
                    step = 0;
                    wait = 20;
                    return;
                }
                if (mc.player.getHealth() <= 0) {
                    mc.player.respawnPlayer();
                    mc.displayGuiScreen(null);
                    step = 0;
                    wait = 40;
                    return;
                }
                cmd("/difficulty peaceful");
                cmd("/gamemode creative");
                cmd("/time set 6000");
                cmd("/weather clear 100000");
                cmd("/gamerule doDaylightCycle false");
                cmd("/tp " + mc.player.getName() + " 0.5 4 0.5 180 20");
                cmd("/clear " + mc.player.getName() + " boombox:boombox");
                cmd("/fill -2 4 -4 2 5 2 air");
                cmd("/kill @e[type=item]");
                cmd("/give " + mc.player.getName() + " boombox:boombox");
                wait = 60;
                break;
            case 1: {
                for (int i = 0; i < 9; i++) {
                    ItemStack s = mc.player.inventory.getStackInSlot(i);
                    if (s.getItem() instanceof ItemBoombox && ItemBoombox.getId(s) != null) {
                        mc.player.inventory.currentItem = i;
                        box = ItemBoombox.getId(s);
                    }
                }
                if (box == null && retries++ < 10) {
                    step = 1;
                    wait = 20;
                    return;
                }
                check(box != null, "boombox item received and got an id");
                if (box == null) {
                    finish();
                    return;
                }
                openGui();
                wait = 80;
                break;
            }
            case 2:
                check(d != null && d.owner != null && d.owner.equals(mc.player.getUniqueID()), "server knows the boombox, owner is me");
                check(gui.devRows() == ClientState.tracks.size(), "home view lists all " + ClientState.tracks.size() + " tracks");
                shot("01-home");
                gui.devPlay(0);
                wait = 120;
                break;
            case 3: {
                check(d != null && d.playing, "playing after Play");
                long played = AudioEngine.playedMs(box);
                long want = d == null ? -1 : d.position(now);
                log("server position " + want + " ms, client plays " + played + " ms");
                check(played > 0, "client audio is running");
                check(played > 0 && Math.abs(played - want) < 700, "client is in sync with the server (drift " + (played - want) + " ms)");
                shot("02-playing");
                gui.devOpen("FOLDER", "Chill");
                wait = 30;
                break;
            }
            case 4:
                check(gui.devRows() >= 3, "folder Chill lists its tracks");
                shot("03-folder");
                gui.devSearch("track 2");
                wait = 20;
                break;
            case 5:
                check(gui.devRows() == 1, "search 'track 2' finds one track (found " + gui.devRows() + ")");
                shot("04-search");
                gui.devOpen("QUEUE", "");
                wait = 20;
                break;
            case 6:
                check(gui.devRows() >= 2, "queue shows current and next tracks");
                gui.devRightClickRow(1);
                wait = 10;
                break;
            case 7:
                shot("05-queue-menu");
                gui.devCloseMenu();
                ctl("pause", null);
                wait = 40;
                break;
            case 8: {
                check(d != null && !d.playing, "pause stops playback on the server");
                check(AudioEngine.playedMs(box) < 0, "pause stops audio on the client");
                long p = d == null ? 0 : d.position(now);
                log("paused at " + p);
                ctl("resume", null);
                wait = 60;
                break;
            }
            case 9: {
                check(d != null && d.playing, "resume continues");
                long played = AudioEngine.playedMs(box);
                check(played > 0, "audio back after resume (" + played + " ms)");
                seekTarget = 12000;
                NBTTagCompound t = new NBTTagCompound();
                t.setLong("ms", seekTarget);
                ctl("seek", t);
                wait = 80;
                break;
            }
            case 10: {
                long played = AudioEngine.playedMs(box);
                long want = d == null ? -1 : d.position(now);
                log("after seek: server " + want + " client " + played);
                check(want >= seekTarget && want < seekTarget + 8000, "server position moved by seek");
                check(played > 0 && Math.abs(played - want) < 700, "client follows the seek (drift " + (played - want) + " ms)");
                gui.devOpen("SETTINGS", "");
                wait = 20;
                break;
            }
            case 11:
                shot("06-settings");
                NBTTagCompound r = new NBTTagCompound();
                r.setInteger("value", 20);
                ctl("radius", r);
                wait = 20;
                break;
            case 12:
                check(d != null && d.radius == 20, "radius saved (" + (d == null ? -1 : d.radius) + ")");
                gui.devOpen("HOME", "");
                mc.displayGuiScreen(null);
                wait = 60;
                break;
            case 13:
                check(d != null && d.locType == BoomboxData.LOC_PLAYER, "boombox plays from the player");
                shot("07-hud-in-hand");
                // place it on the ground in front of the player
                mc.player.rotationPitch = 60;
                placed = new BlockPos(0, 4, -2);
                mc.playerController.processRightClickBlock(mc.player, mc.world, placed.down(), EnumFacing.UP,
                        new Vec3d(0.5, 4, -1.5), EnumHand.MAIN_HAND);
                wait = 40;
                break;
            case 14: {
                TileEntity te = mc.world.getTileEntity(placed);
                check(te instanceof TileBoombox && box.equals(((TileBoombox) te).getId()), "placed block carries the boombox id");
                check(d != null && d.locType == BoomboxData.LOC_BLOCK, "server tracks it as a placed block");
                check(d != null && d.playing, "keeps playing after placing");
                cmd("/tp " + mc.player.getName() + " 0.5 4 1.5 180 15");
                wait = 60;
                break;
            }
            case 15:
                AudioEngine.devListenAsGuest = true; // radius checks below are for other players
                shot("08-placed-block");
                log("gain near: " + AudioEngine.gain(box));
                check(AudioEngine.gain(box) > 0.5f, "loud next to it");
                cmd("/tp " + mc.player.getName() + " 0.5 4 10 180 15");
                wait = 60;
                break;
            case 16: {
                float g = AudioEngine.gain(box);
                log("gain at 12 blocks (radius 20): " + g);
                check(g > 0.01f && g < 0.6f, "quieter farther away");
                cmd("/tp " + mc.player.getName() + " 0.5 4 40 180 15");
                wait = 60;
                break;
            }
            case 17:
                check(AudioEngine.playedMs(box) < 0, "guest: silent outside the radius");
                AudioEngine.devListenAsGuest = false;
                cmd("/tp " + mc.player.getName() + " 0.5 4 400 180 15");
                wait = 100;
                step = 30;
                break;
            case 30: {
                check(mc.world.getTileEntity(placed) == null || mc.player.getDistanceSq(placed) > 300 * 300, "owner is 400 blocks away");
                log("owner far away: played " + AudioEngine.playedMs(box) + " gain " + AudioEngine.gain(box));
                check(AudioEngine.playedMs(box) > 0 && AudioEngine.gain(box) > 0.5f, "owner hears own boombox far outside the radius");
                cmd("/tp " + mc.player.getName() + " 0.5 4 1.5 180 15");
                wait = 60;
                step = 18;
                break;
            }
            case 18: {
                String before = d == null ? null : d.currentTrack();
                openGui();
                ctl("next", null);
                seekTarget = before == null ? 0 : before.hashCode();
                wait = 80;
                break;
            }
            case 19: {
                Track t = d == null ? null : ClientState.track(d.currentTrack());
                check(d != null && d.currentTrack() != null && d.currentTrack().hashCode() != (int) seekTarget, "next switches the track");
                check(AudioEngine.playedMs(box) > 0, "new track plays (" + (t == null ? "?" : t.title) + ")");
                shot("09-next-track");
                mc.displayGuiScreen(null);
                wait = 20;
                break;
            }
            case 20:
                mc.displayGuiScreen(null);
                openGui();
                wait = 40;
                break;
            case 21: {
                log("home rows " + gui.devRows() + ", max scroll " + gui.devMaxScroll());
                check(gui.devRows() > 40 && gui.devMaxScroll() > 0, "long list (" + gui.devRows() + " tracks) can scroll");
                for (int i = 0; i < 4; i++) gui.devWheel(-120, false);
                wait = 10;
                break;
            }
            case 22:
                check(gui.devScroll() > 0 && gui.devFirstVisible() >= 10, "mouse wheel scrolls the list down (first visible row " + gui.devFirstVisible() + ")");
                shot("11-scrolled");
                for (int i = 0; i < 100; i++) gui.devWheel(-120, false);
                wait = 10;
                break;
            case 23:
                check(gui.devScroll() == gui.devMaxScroll(), "scroll stops at the last track");
                shot("12-scrolled-end");
                for (int i = 0; i < 100; i++) gui.devWheel(120, false);
                wait = 10;
                break;
            case 24:
                check(gui.devScroll() == 0, "scrolling up returns to the top");
                mc.displayGuiScreen(null);
                wait = 10;
                break;
            default:
                finish();
        }
    }

    private void finish() {
        log("DONE pass=" + pass + " fail=" + fail);
        Minecraft.getMinecraft().shutdown();
        step = 1000;
        wait = Integer.MAX_VALUE;
    }
}
