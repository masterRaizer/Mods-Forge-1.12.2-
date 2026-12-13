package overdrive;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.tinkering.TinkersItem;
import slimeknights.tconstruct.library.utils.TinkerUtil;

@Mod.EventBusSubscriber(modid = "tinkersoverdrive")
public final class ExperienceBudget {
    private static final ThreadLocal<Boolean> ACTIVE = new ThreadLocal<>();

    private ExperienceBudget() {}

    public static boolean begin(EntityPlayer player) {
        boolean previous = Boolean.TRUE.equals(ACTIVE.get());
        if (extendedExperience(player)) {
            ACTIVE.set(true);
        } else {
            ACTIVE.remove();
        }
        return previous;
    }

    public static void end(boolean previous) {
        if (previous) {
            ACTIVE.set(true);
        } else {
            ACTIVE.remove();
        }
    }

    public static boolean deferBlockExperience(World world, BlockPos pos, int experience) {
        if (Boolean.TRUE.equals(ACTIVE.get()) && world instanceof WorldServer && experience > 2477) {
            LootBudget.queue((WorldServer) world, true).addExperience(pos, experience);
            return true;
        }
        return false;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void deferMobExperience(LivingExperienceDropEvent event) {
        World world = MinecraftRuntime.world(event.getEntityLiving());
        if (!(world instanceof WorldServer) || event.getDroppedExperience() <= 2477
            || !extendedExperience(event.getAttackingPlayer())) {
            return;
        }

        LootBudget.queue((WorldServer) world, true).addExperience(MinecraftRuntime.position(event.getEntityLiving()),
            event.getDroppedExperience());
        event.setDroppedExperience(0);
    }

    private static boolean extendedExperience(EntityPlayer player) {
        if (player == null || !TinkersOverdrive.extendedModifiers()) {
            return false;
        }
        ItemStack held = MinecraftRuntime.heldTool(player);
        return MinecraftRuntime.item(held) instanceof TinkersItem
            && ModifierNBT.readTag(TinkerUtil.getModifierTag(held, "experienced")).level > 3;
    }
}

