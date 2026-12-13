package overdrivecheck;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.UUID;
import com.google.common.collect.Multimap;
import com.mojang.authlib.GameProfile;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AbstractAttributeMap;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import slimeknights.tconstruct.library.TinkerRegistry;
import slimeknights.tconstruct.library.materials.Material;
import slimeknights.tconstruct.library.modifiers.IModifier;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.tinkering.TinkersItem;
import slimeknights.tconstruct.library.tools.ToolCore;
import slimeknights.tconstruct.library.tools.ranged.BowCore;
import slimeknights.tconstruct.library.utils.TagUtil;
import slimeknights.tconstruct.library.utils.ToolHelper;
import slimeknights.tconstruct.tools.TinkerMaterials;
import slimeknights.tconstruct.tools.common.entity.EntityArrow;

public final class ModifierCombatProbe {
    private ModifierCombatProbe() {}

    public static void verify() throws Exception {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        WorldServer world = (WorldServer) MinecraftServer.class.getMethod("func_71218_a", int.class).invoke(server, 0);
        FakePlayer attacker = FakePlayerFactory.get(world, new GameProfile(UUID.randomUUID(), "[Overdrive Combat Test]"));
        new net.minecraft.network.NetHandlerPlayServer(server,
            new net.minecraft.network.NetworkManager(net.minecraft.network.EnumPacketDirection.SERVERBOUND), attacker);
        Method attributes = EntityLivingBase.class.getMethod("func_110140_aT");
        AbstractAttributeMap map = (AbstractAttributeMap) attributes.invoke(attacker);
        Method apply = AbstractAttributeMap.class.getMethod("func_111147_b", Multimap.class);
        Method remove = AbstractAttributeMap.class.getMethod("func_111148_a", Multimap.class);
        Method equip = EntityLivingBase.class.getMethod("func_184611_a", EnumHand.class, ItemStack.class);
        IAttribute attribute = (IAttribute) SharedMonsterAttributes.class.getField("field_111264_e").get(null);
        IAttributeInstance damage = (IAttributeInstance) EntityLivingBase.class
            .getMethod("func_110148_a", IAttribute.class).invoke(attacker, attribute);
        Method currentValue = IAttributeInstance.class.getMethod("func_111126_e");
        double originalDamage = (Double) currentValue.invoke(damage);

        ItemStack sword = tool("broadsword", TinkerMaterials.iron, TinkerMaterials.wood, TinkerMaterials.stone);
        addLevel(sword, "sharpness", 100000, 72);
        EntityZombie meleeTarget = new EntityZombie(world);
        DamageSample melee = new DamageSample(meleeTarget);
        MinecraftForge.EVENT_BUS.register(melee);
        double clamped;
        try {
            @SuppressWarnings("unchecked")
            Multimap<String, AttributeModifier> equipment = (Multimap<String, AttributeModifier>) ItemStack.class
                .getMethod("func_111283_C", EntityEquipmentSlot.class).invoke(sword, EntityEquipmentSlot.MAINHAND);
            apply.invoke(map, equipment);
            equip.invoke(attacker, EnumHand.MAIN_HAND, sword);
            try {
                clamped = (Double) currentValue.invoke(damage);
                ToolHelper.attackEntity(sword, (ToolCore) ForgeRegistries.ITEMS.getValue(new ResourceLocation("tconstruct", "broadsword")),
                    attacker, meleeTarget, null, false);
            } finally {
                remove.invoke(map, equipment);
                equip.invoke(attacker, EnumHand.MAIN_HAND, ItemStack.class.getField("field_190927_a").get(null));
            }
        } finally {
            MinecraftForge.EVENT_BUS.unregister(melee);
        }

        ItemStack bow = tool("shortbow", TinkerMaterials.wood, TinkerMaterials.wood, TinkerMaterials.string);
        BowCore launcher = (BowCore) ForgeRegistries.ITEMS.getValue(new ResourceLocation("tconstruct", "shortbow"));
        Method drawProgress = BowCore.class.getDeclaredMethod("getDrawbackProgress", ItemStack.class, int.class);
        drawProgress.setAccessible(true);
        float normalDraw = (Float) drawProgress.invoke(launcher, bow, 1);
        addLevel(bow, "haste", 100000, 50);
        float expandedDraw = (Float) drawProgress.invoke(launcher, bow, 1);
        if (normalDraw >= 1f || expandedDraw != 1f) {
            throw new IllegalStateException("Unexpected Tinkers bow charge in one tick: " + normalDraw + " -> " + expandedDraw);
        }

        ItemStack ammo = tool("arrow", TinkerMaterials.wood, TinkerMaterials.iron, TinkerMaterials.feather);
        addLevel(ammo, "sharpness", 100000, 72);
        EntityArrow projectile = new EntityArrow(world, attacker, 3f, 0f, 1f, ammo, bow);
        EntityZombie projectileTarget = new EntityZombie(world);
        DamageSample ranged = new DamageSample(projectileTarget);
        MinecraftForge.EVENT_BUS.register(ranged);
        try {
            projectile.onHitEntity(new RayTraceResult(projectileTarget));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(ranged);
        }

        double restored = (Double) currentValue.invoke(damage);
        if (melee.amount < 10000f || ranged.amount < 10000f || restored != originalDamage) {
            throw new IllegalStateException("Extended combat damage mismatch, melee=" + melee.amount + ", arrow=" + ranged.amount
                + ", capped attribute=" + clamped + ", restored=" + restored);
        }
        System.out.println("OVERDRIVE_COMBAT_OK melee=" + melee.amount + ", arrow=" + ranged.amount
            + ", vanilla attribute cap=" + clamped + ", one-tick draw=" + expandedDraw);
        verifyUnsharpenedAttack(world, attacker, map, apply, remove, equip);
        verifyOverslime(world, attacker);
        verifyArmorMovement(world, attacker);
    }

    private static void verifyOverslime(WorldServer world, FakePlayer player) throws Exception {
        IModifier modifier = TinkerRegistry.getModifier("overslime");
        if (modifier == null) {
            return;
        }
        Class<?> configuration = Class.forName("tinkersbackports.TBConfig");
        int base = configuration.getField("overslimeBase").getInt(null);
        int period = configuration.getField("overslimeRegenTicks").getInt(null);
        Method capacity = modifier.getClass().getMethod("capacity", ItemStack.class);
        Material[] materials = {TinkerMaterials.iron, TinkerMaterials.wood, TinkerMaterials.stone};
        ItemStack pick = tool("pickaxe", materials);
        @SuppressWarnings("unchecked")
        net.minecraft.util.NonNullList<ItemStack> ingredients = (net.minecraft.util.NonNullList<ItemStack>)
            net.minecraft.util.NonNullList.class.getMethod("func_191196_a").invoke(null);
        ingredients.add(new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation("tconstruct", "materials")), 1, 10));
        ItemStack once = slimeknights.tconstruct.library.utils.ToolBuilder.tryModifyTool(ingredients, pick, true);
        ingredients.set(0, new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation("tconstruct", "materials")), 1, 10));
        ItemStack twice = slimeknights.tconstruct.library.utils.ToolBuilder.tryModifyTool(ingredients, once, true);
        if ((Integer) capacity.invoke(null, once) != base || (Integer) capacity.invoke(null, twice) != base * 2
            || ToolHelper.getFreeModifiers(twice) != ToolHelper.getFreeModifiers(pick) - 2) {
            throw new IllegalStateException("Overslime did not retain the old first tier and charge one slot per improvement");
        }

        NBTTagCompound display = slimeknights.tconstruct.library.utils.TinkerUtil.getModifierTag(twice, "overslime");
        NBTTagList stored = TagUtil.getBaseModifiersTagList(twice);
        NBTTagCompound previous = (NBTTagCompound) NBTTagList.class.getMethod("func_150305_b", int.class).invoke(stored, 0);
        Method intTag = NBTTagCompound.class.getMethod("func_74768_a", String.class, int.class);
        intTag.invoke(display, "level", 99999);
        intTag.invoke(previous, "level", 99999);
        ingredients.set(0, new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation("tconstruct", "materials")), 1, 10));
        ItemStack extreme = slimeknights.tconstruct.library.utils.ToolBuilder.tryModifyTool(ingredients, twice, true);
        int extremeCapacity = (Integer) capacity.invoke(null, extreme);
        if (extremeCapacity != base * 100000) {
            throw new IllegalStateException("Overslime at level 100000 has " + extremeCapacity + " capacity");
        }
        intTag.invoke(TagUtil.getTagSafe(extreme), "TBOverslime", 0);
        Method totalTime = net.minecraft.world.World.class.getMethod("func_82737_E");
        Object info = net.minecraft.world.World.class.getMethod("func_72912_H").invoke(world);
        Method setTotalTime = net.minecraft.world.storage.WorldInfo.class.getMethod("func_82572_b", long.class);
        long oldTime = (Long) totalTime.invoke(world);
        slimeknights.tconstruct.library.traits.ITrait trait = (slimeknights.tconstruct.library.traits.ITrait) modifier;
        try {
            setTotalTime.invoke(info, (oldTime / period) * period);
            trait.onUpdate(extreme, world, player, 0, true);
        } finally {
            setTotalTime.invoke(info, oldTime);
        }
        int remainder = trait.onToolDamage(extreme, 100001, 100001, player);
        if (remainder != 1) {
            throw new IllegalStateException("Overslime did not regenerate and absorb 100000 durability");
        }
        System.out.println("OVERDRIVE_OVERSLIME_OK capacity=" + extremeCapacity + ", refill and absorbed durability=100000");
    }

    private static void verifyArmorMovement(WorldServer world, FakePlayer player) throws Exception {
        IModifier stride = TinkerRegistry.getModifier("high_stride_armor");
        IModifier jump = TinkerRegistry.getModifier("shulkerweight_armor");
        if (stride == null || jump == null) {
            return;
        }
        Method accessor = Class.forName("c4.conarm.lib.utils.RecipeMatchHolder").getMethod("getRecipes", IModifier.class);
        Class<?> armorBuilder = Class.forName("c4.conarm.lib.tinkering.ArmorBuilder");
        Method modify = armorBuilder.getMethod("tryModifyArmor", net.minecraft.util.NonNullList.class, ItemStack.class, boolean.class);
        ItemStack boots = buildArmor("boots");
        ItemStack second = applyArmorModifier(modify, accessor, boots, stride);
        ItemStack levelTwo = applyArmorModifier(modify, accessor, second, stride);
        ItemStack fast = highestArmorLevel(modify, accessor, levelTwo, stride, 1, false);
        if (ToolHelper.getFreeModifiers(fast) != ToolHelper.getFreeModifiers(boots) - 3) {
            throw new IllegalStateException("Stride did not charge one slot per applied level");
        }

        java.lang.reflect.Field stepHeight = Entity.class.getField("field_70138_W");
        float oldHeight = stepHeight.getFloat(player);
        Method tickArmor = stride.getClass().getMethod("onArmorTick", ItemStack.class, net.minecraft.world.World.class,
            net.minecraft.entity.player.EntityPlayer.class);
        tickArmor.invoke(stride, fast, world, player);
        float highestStep = stepHeight.getFloat(player);
        stride.getClass().getMethod("onArmorRemoved", ItemStack.class, net.minecraft.entity.player.EntityPlayer.class, int.class)
            .invoke(stride, fast, player, 0);
        if (highestStep <= 8f || highestStep > 8.6f || stepHeight.getFloat(player) != oldHeight) {
            throw new IllegalStateException("Server step height did not increase safely and restore its previous state: " + highestStep);
        }

        ItemStack legwear = buildArmor("leggings");
        ItemStack firstJump = applyArmorModifier(modify, accessor, legwear, jump);
        ModifierNBT.IntegerNBT jumpData = ModifierNBT.readInteger(
            slimeknights.tconstruct.library.utils.TinkerUtil.getModifierTag(firstJump, jump.getIdentifier()));
        if (jumpData.current <= 0) {
            throw new IllegalStateException("The original Shulkerweight ingredients did not count toward the tier");
        }
        ItemStack seed = (ItemStack) ItemStack.class.getMethod("func_77946_l").invoke(firstJump);
        ItemStack longJump = highestArmorLevel(modify, accessor, seed, jump, jumpData.max, true);
        java.lang.reflect.Field motionY = Entity.class.getField("field_70181_x");
        double originalMotion = motionY.getDouble(player);
        Method jumping = jump.getClass().getMethod("onJumping", ItemStack.class, net.minecraft.entity.player.EntityPlayer.class,
            net.minecraftforge.event.entity.living.LivingEvent.LivingJumpEvent.class);
        double boostedMotion;
        try {
            motionY.setDouble(player, 0.42d);
            net.minecraftforge.event.entity.living.LivingEvent.LivingJumpEvent event =
                new net.minecraftforge.event.entity.living.LivingEvent.LivingJumpEvent(player);
            jumping.invoke(jump, firstJump, player, event);
            // ConArm divides by the ingredient count of one tier (the modifier's own max field). The NBT max
            // grows with the level once the expanded limiter lets the first tier complete.
            java.lang.reflect.Field tierSize = jump.getClass().getDeclaredField("max");
            tierSize.setAccessible(true);
            double originalBonus = 0.4d * jumpData.current / tierSize.getInt(jump);
            if (Math.abs(motionY.getDouble(player) - (0.42d + originalBonus)) > 0.0001d) {
                throw new IllegalStateException("First Shulkerweight tier changed: motion=" + motionY.getDouble(player)
                    + ", current=" + jumpData.current + ", nbtMax=" + jumpData.max + ", tier=" + tierSize.getInt(jump));
            }
            motionY.setDouble(player, 0.42d);
            jumping.invoke(jump, longJump, player, event);
            boostedMotion = motionY.getDouble(player);
        } finally {
            motionY.setDouble(player, originalMotion);
        }
        if (boostedMotion <= 3d || boostedMotion >= 3.9d) {
            throw new IllegalStateException("Expanded Shulkerweight exceeds the expected jump envelope: " + boostedMotion);
        }
        System.out.println("OVERDRIVE_ARMOR_MOVEMENT_OK 100000 stride=" + highestStep + ", jump velocity=" + boostedMotion);
    }

    private static ItemStack buildArmor(String name) throws Exception {
        net.minecraft.item.Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation("conarm", name));
        if (item == null) {
            throw new IllegalStateException("Missing expected armor " + name);
        }
        return (ItemStack) item.getClass().getMethod("buildItem", java.util.List.class)
            .invoke(item, Arrays.asList(TinkerMaterials.iron, TinkerMaterials.iron, TinkerMaterials.iron));
    }

    private static ItemStack applyArmorModifier(Method modify, Method accessor, ItemStack armor, IModifier modifier)
        throws Exception {
        java.util.Optional<?> recipes = (java.util.Optional<?>) accessor.invoke(null, modifier);
        java.util.PriorityQueue<?> data = (java.util.PriorityQueue<?>) recipes.get();
        slimeknights.mantle.util.RecipeMatch recipe = (slimeknights.mantle.util.RecipeMatch) data.element();
        @SuppressWarnings("unchecked")
        net.minecraft.util.NonNullList<ItemStack> ingredients = (net.minecraft.util.NonNullList<ItemStack>)
            net.minecraft.util.NonNullList.class.getMethod("func_191196_a").invoke(null);
        Method copy = ItemStack.class.getMethod("func_77946_l");
        for (ItemStack ingredient : recipe.getInputs()) {
            ingredients.add((ItemStack) copy.invoke(ingredient));
        }
        return (ItemStack) modify.invoke(null, ingredients, armor, true);
    }

    private static ItemStack highestArmorLevel(Method modify, Method accessor, ItemStack armor, IModifier modifier,
                                               int cost, boolean multi) throws Exception {
        NBTTagCompound display = slimeknights.tconstruct.library.utils.TinkerUtil.getModifierTag(armor, modifier.getIdentifier());
        NBTTagCompound stored = (NBTTagCompound) NBTTagList.class.getMethod("func_150305_b", int.class)
            .invoke(TagUtil.getBaseModifiersTagList(armor), 0);
        Method write = NBTTagCompound.class.getMethod("func_74768_a", String.class, int.class);
        for (NBTTagCompound tag : new NBTTagCompound[] {display, stored}) {
            write.invoke(tag, "level", 99999);
            if (multi) {
                write.invoke(tag, "current", Math.multiplyExact(99999, cost));
                write.invoke(tag, "max", Math.multiplyExact(99999, cost));
            }
        }
        ItemStack highest = applyArmorModifier(modify, accessor, armor, modifier);
        ModifierNBT tag = ModifierNBT.readTag(
            slimeknights.tconstruct.library.utils.TinkerUtil.getModifierTag(highest, modifier.getIdentifier()));
        if (tag.level != 100000) {
            throw new IllegalStateException(modifier.getIdentifier() + " did not permit its 100000th application: " + tag.level);
        }
        return highest;
    }

    // An Attack stat raised by something other than sharpness (gems, netherite, material scaling) must not stop at
    // the 2048 vanilla attribute cap or at the unscaled Tinkers soft cap. Before the fix both swords hit for ~30.
    private static void verifyUnsharpenedAttack(WorldServer world, FakePlayer attacker, AbstractAttributeMap map,
                                                Method apply, Method remove, Method equip) throws Exception {
        float low = meleeWithAttack(world, attacker, map, apply, remove, equip, 3000f);
        float high = meleeWithAttack(world, attacker, map, apply, remove, equip, 100000f);
        if (!(high > low * 10f)) {
            throw new IllegalStateException("Attack above the attribute cap was clamped: 3000 -> " + low + ", 100000 -> " + high);
        }
        System.out.println("OVERDRIVE_UNSHARPENED_ATTACK_OK attack 3000 -> " + low + ", attack 100000 -> " + high);
    }

    private static float meleeWithAttack(WorldServer world, FakePlayer attacker, AbstractAttributeMap map, Method apply,
                                         Method remove, Method equip, float attack) throws Exception {
        ItemStack sword = tool("broadsword", TinkerMaterials.iron, TinkerMaterials.wood, TinkerMaterials.stone);
        NBTTagCompound stats = TagUtil.getToolTag(sword);
        NBTTagCompound.class.getMethod("func_74776_a", String.class, float.class).invoke(stats, "Attack", attack);
        EntityZombie target = new EntityZombie(world);
        DamageSample sample = new DamageSample(target);
        MinecraftForge.EVENT_BUS.register(sample);
        try {
            @SuppressWarnings("unchecked")
            Multimap<String, AttributeModifier> equipment = (Multimap<String, AttributeModifier>) ItemStack.class
                .getMethod("func_111283_C", EntityEquipmentSlot.class).invoke(sword, EntityEquipmentSlot.MAINHAND);
            apply.invoke(map, equipment);
            equip.invoke(attacker, EnumHand.MAIN_HAND, sword);
            try {
                ToolHelper.attackEntity(sword, (ToolCore) ForgeRegistries.ITEMS.getValue(new ResourceLocation("tconstruct", "broadsword")),
                    attacker, target, null, false);
            } finally {
                remove.invoke(map, equipment);
                equip.invoke(attacker, EnumHand.MAIN_HAND, ItemStack.class.getField("field_190927_a").get(null));
            }
        } finally {
            MinecraftForge.EVENT_BUS.unregister(sample);
        }
        return sample.amount;
    }

    private static ItemStack tool(String id, Material... materials) {
        TinkersItem tool = (TinkersItem) ForgeRegistries.ITEMS.getValue(new ResourceLocation("tconstruct", id));
        if (tool == null) {
            throw new IllegalStateException("Missing expected tool " + id);
        }
        return tool.buildItem(Arrays.asList(materials));
    }

    private static void addLevel(ItemStack tool, String id, int level, int perLevel) throws Exception {
        IModifier modifier = TinkerRegistry.getModifier(id);
        ModifierNBT.IntegerNBT data = new ModifierNBT.IntegerNBT(modifier, perLevel, 0);
        data.level = level;
        data.current = Math.multiplyExact(level, perLevel);
        data.max = data.current;
        NBTTagCompound tag = new NBTTagCompound();
        data.write(tag);
        NBTTagList modifiers = TagUtil.getModifiersTagList(tool);
        NBTTagList.class.getMethod("func_74742_a", NBTBase.class).invoke(modifiers, tag);
        TagUtil.setModifiersTagList(tool, modifiers);
        modifier.applyEffect(TagUtil.getTagSafe(tool), tag);
    }

    public static final class DamageSample {
        private final Entity target;
        private float amount;

        DamageSample(Entity target) {
            this.target = target;
        }

        @SubscribeEvent
        public void onAttack(LivingAttackEvent event) {
            if (event.getEntity() == target) {
                amount = event.getAmount();
            }
        }
    }
}
