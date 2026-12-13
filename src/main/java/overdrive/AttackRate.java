package overdrive;

import net.minecraft.entity.player.EntityPlayer;
import slimeknights.tconstruct.library.tinkering.TinkersItem;

public final class AttackRate {
    private AttackRate() {}

    public static float cooldownPeriod(EntityPlayer player, float fallback) {
        if (!TinkersOverdrive.extendedModifiers()
            || !(MinecraftRuntime.item(MinecraftRuntime.heldTool(player)) instanceof TinkersItem)) {
            return fallback;
        }
        double raw = MinecraftRuntime.rawAttackSpeed(player);
        double current = 20d / fallback;
        return Double.isFinite(raw) && raw > current * 1.00001d ? (float) (20d / raw) : fallback;
    }
}

