package overdrive;

import net.minecraft.entity.player.EntityPlayer;

final class ArmorMovementRuntime {
    private ArmorMovementRuntime() {}

    static float stepHeight(EntityPlayer player) {
        return player.field_70138_W;
    }

    static void setStepHeight(EntityPlayer player, float value) {
        player.field_70138_W = value;
    }

    static boolean sneaking(EntityPlayer player) {
        return player.func_70093_af();
    }
}
