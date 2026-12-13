package overdrive.mixin;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import overdrive.ExtendedFrostWalker;
import overdrive.FrostRuntime;
import overdrive.TinkersOverdrive;

@Mixin(targets = "c4.conarm.common.armor.modifiers.ModFrostWalker", remap = false)
public abstract class ArmorFrostWalker {
    @Redirect(method = "onArmorTick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/enchantment/EnchantmentFrostWalker;func_185266_a(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;I)V"))
    private void freezeWater(EntityLivingBase wearer, World world, BlockPos pos, int level) {
        if (TinkersOverdrive.extendedModifiers() && level > 2 && wearer instanceof EntityPlayerMP && world instanceof WorldServer) {
            ExtendedFrostWalker.step((EntityPlayerMP) wearer, (WorldServer) world, pos, level);
        } else {
            FrostRuntime.vanilla(wearer, world, pos, level);
        }
    }
}