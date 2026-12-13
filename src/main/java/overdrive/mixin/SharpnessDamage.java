package overdrive.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import overdrive.MinecraftRuntime;
import overdrive.TinkersOverdrive;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.tools.ToolCore;
import slimeknights.tconstruct.library.utils.TinkerUtil;
import slimeknights.tconstruct.library.utils.ToolHelper;

@Mixin(value = ToolHelper.class, remap = false)
public abstract class SharpnessDamage {
    private static final String ATTACK = "attackEntity(Lnet/minecraft/item/ItemStack;Lslimeknights/tconstruct/library/tools/ToolCore;Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/entity/Entity;Lnet/minecraft/entity/Entity;Z)Z";
    private static final String CUTOFF = "Lslimeknights/tconstruct/library/utils/ToolHelper;calcCutoffDamage(FF)F";
    private static final String ATTRIBUTE_VALUE = "Lnet/minecraft/entity/ai/attributes/IAttributeInstance;func_111126_e()D";

    @Redirect(method = ATTACK, at = @At(value = "INVOKE", target = ATTRIBUTE_VALUE))
    private static double readExpandedToolDamage(IAttributeInstance attribute, ItemStack stack, ToolCore tool,
                                                 EntityLivingBase attacker, Entity target, Entity projectile, boolean critical) {
        double clamped = MinecraftRuntime.attributeValue(attribute);
        // The vanilla attack attribute stops at 2048. Any extended stat (sharpness, gems, netherite, material
        // multipliers) can exceed it, so read the raw value for every Tinkers attack, not only sharpened ones.
        if (TinkersOverdrive.extendedModifiers()) {
            double raw = MinecraftRuntime.rawAttribute(attribute);
            if (Double.isFinite(raw) && raw > clamped) {
                return Math.min(Float.MAX_VALUE, raw);
            }
        }
        return clamped;
    }

    @Redirect(method = ATTACK, at = @At(value = "INVOKE", target = CUTOFF))
    private static float useExtendedCombatDamage(float raw, float cutoff, ItemStack stack, ToolCore tool,
                                                 EntityLivingBase attacker, Entity target, Entity projectile, boolean critical) {
        return ToolHelper.calcCutoffDamage(raw, cutoff * overdriveDamageScale(stack));
    }

    @Redirect(method = "getActualDamage", at = @At(value = "INVOKE", target = CUTOFF))
    private static float useExtendedDisplayedDamage(float raw, float cutoff, ItemStack stack, EntityLivingBase player) {
        return ToolHelper.calcCutoffDamage(raw, cutoff * overdriveDamageScale(stack));
    }

    @Unique
    private static float overdriveDamageScale(ItemStack stack) {
        if (!TinkersOverdrive.extendedModifiers()) {
            return 1f;
        }
        int sharpness = ModifierNBT.readTag(TinkerUtil.getModifierTag(stack, "sharpness")).level;
        int netherite = ModifierNBT.readTag(TinkerUtil.getModifierTag(stack, "netherite")).level;
        // Attack raised by other extended modifiers moves the soft cap too. Up to 100 attack, which covers ordinary
        // Tinkers builds, the cutoff stays as Tinkers ships it; above that it grows linearly with the stat.
        float attack = slimeknights.tconstruct.library.utils.TagUtil.getToolStats(stack).attack;
        float byAttack = Float.isFinite(attack) ? attack / 100f : 1f;
        return Math.max(1f, Math.max(Math.max(sharpness / 5f, netherite), byAttack));
    }
}
