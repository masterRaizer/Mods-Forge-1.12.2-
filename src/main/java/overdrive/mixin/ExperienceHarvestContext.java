package overdrive.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import overdrive.ExperienceBudget;
import overdrive.MinecraftRuntime;

@Mixin(value = PlayerInteractionManager.class, remap = false)
public abstract class ExperienceHarvestContext {
    @WrapMethod(method = {"func_180237_b", "tryHarvestBlock"})
    private boolean preserveExtendedExperience(BlockPos pos, Operation<Boolean> original) {
        boolean previous = ExperienceBudget.begin(MinecraftRuntime.managerPlayer((PlayerInteractionManager) (Object) this));
        try {
            return original.call(pos);
        } finally {
            ExperienceBudget.end(previous);
        }
    }
}

