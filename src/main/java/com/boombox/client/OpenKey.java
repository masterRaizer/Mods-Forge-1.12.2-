package com.boombox.client;

import com.boombox.Boombox;
import com.boombox.common.ItemBoombox;
import com.boombox.state.BoomboxData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import org.lwjgl.input.Keyboard;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Key (Controls → Boombox) that opens the player menu without clicking the boombox.
 * Works at any distance: the server keeps every boombox and sends its state to everyone.
 */
public final class OpenKey {
    /** Default "." (Ю on a Russian layout): free in the pack; can be changed in Controls. */
    public static final KeyBinding KEY = new KeyBinding("key.boombox.open", Keyboard.KEY_PERIOD, "key.categories.boombox");

    /** Dev autotest only: pick as a player who owns and may control nothing. */
    public static boolean devAsStranger;

    /** Boombox of the last opened menu (this session). */
    @Nullable
    public static UUID lastOpened;

    private OpenKey() {}

    public static void register() {
        ClientRegistry.registerKeyBinding(KEY);
    }

    /** Called every client tick while no screen is open. */
    public static void tick() {
        Minecraft mc = Minecraft.getMinecraft();
        while (KEY.isPressed()) {
            if (mc.player == null || mc.currentScreen != null) continue;
            UUID box = pick(mc.player);
            if (box == null) {
                mc.player.sendStatusMessage(new TextComponentTranslation("boombox.msg.noBoombox"), true);
            } else {
                Boombox.proxy.openPlayer(box);
            }
        }
    }

    /**
     * Which boombox to open: one in hand, then one in the inventory, then the one opened last, then an own boombox
     * (playing first, then placed, then any), then one the owner allowed me to control (playing first).
     */
    @Nullable
    static UUID pick(EntityPlayer p) {
        for (ItemStack s : new ItemStack[]{p.getHeldItemMainhand(), p.getHeldItemOffhand()}) {
            UUID id = s.getItem() instanceof ItemBoombox ? ItemBoombox.getId(s) : null;
            if (id != null) return id;
        }
        for (int i = 0; i < p.inventory.getSizeInventory(); i++) {
            ItemStack s = p.inventory.getStackInSlot(i);
            UUID id = s.getItem() instanceof ItemBoombox ? ItemBoombox.getId(s) : null;
            if (id != null) return id;
        }
        UUID me = devAsStranger ? new UUID(0, 1) : p.getUniqueID();
        // the boombox whose menu was open last, if it is still mine or I may still control it
        BoomboxData last = lastOpened == null ? null : ClientState.boxes.get(lastOpened);
        if (last != null && (me.equals(last.owner) || last.allowed.containsKey(me))) return last.id;
        BoomboxData ownPlaying = null, ownPlaced = null, ownAny = null, allowedPlaying = null, allowedAny = null;
        for (BoomboxData d : ClientState.boxes.values()) {
            if (me.equals(d.owner)) {
                if (d.playing && ownPlaying == null) ownPlaying = d;
                if (d.locType == BoomboxData.LOC_BLOCK && ownPlaced == null) ownPlaced = d;
                if (ownAny == null) ownAny = d;
            } else if (d.allowed.containsKey(me)) {
                if (d.playing && allowedPlaying == null) allowedPlaying = d;
                if (allowedAny == null) allowedAny = d;
            }
        }
        for (BoomboxData d : new BoomboxData[]{ownPlaying, ownPlaced, ownAny, allowedPlaying, allowedAny}) {
            if (d != null) return d.id;
        }
        return null;
    }
}
