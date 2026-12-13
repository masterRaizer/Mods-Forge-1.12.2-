package overdrive;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.List;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import slimeknights.tconstruct.library.TinkerRegistry;
import slimeknights.tconstruct.library.modifiers.ModifierAspect;
import slimeknights.tconstruct.library.tinkering.Category;
import slimeknights.tconstruct.tools.TinkerTraits;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLLoadCompleteEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import org.apache.logging.log4j.Logger;

@Mod(modid = "tinkersoverdrive", name = "Tinkers Overdrive", version = "0.2.0",
     acceptedMinecraftVersions = "[1.12.2]", dependencies = "required-after:mixinbooter;required-after:tconstruct;required-after:tinkersaddons")
public final class TinkersOverdrive {
    private static final String PREFIX = "[TinkersOverdrive] ";
    private static final String LIBRARY = "slimeknights.tconstruct.library.";
    private static final String SLOT_ADDER = "com.oitsjustjose.tinkers_addons.modifiers.ModExtraModifier";

    private static final String MOD_ID = "tinkersoverdrive";
    private static Item lavaCrystal;

    @Mod.EventBusSubscriber(modid = MOD_ID)
    public static final class Items {
        @SubscribeEvent
        public static void register(RegistryEvent.Register<Item> event) {
            lavaCrystal = new Item() {
                // The runtime uses the SRG name. Keep the equivalent name for the development environment.
                public String func_77658_a() {
                    return "item.tinkersoverdrive.lava_crystal";
                }

                public String getUnlocalizedName() {
                    return func_77658_a();
                }
            };
            lavaCrystal.setRegistryName(MOD_ID, "lava_crystal");
            event.getRegistry().register(lavaCrystal);
        }
    }

    @Mod.EventBusSubscriber(modid = MOD_ID, value = Side.CLIENT)
    public static final class Models {
        @SubscribeEvent
        public static void register(ModelRegistryEvent event) {
            ModelLoader.setCustomModelResourceLocation(lavaCrystal, 0,
                new ModelResourceLocation(MOD_ID + ":lava_crystal", "inventory"));
        }
    }

    private static boolean ghostBlockFix = true;
    private static boolean extendedModifiers = true;
    private static boolean freeModifierSlots;

    public static boolean skipSlotConsumption() {
        return freeModifierSlots;
    }
    private int maxModifierLevel;
    private int maxModifierApplications;
    private boolean enableExtendedEnchantments;
    private int maxExpanderApplications;

    public static boolean fixExtraBlockPrediction() {
        return ghostBlockFix;
    }

    public static boolean extendedModifiers() {
        return extendedModifiers;
    }

    private static final class AttackTag {
        static final Method READ = ReflectionHelper.findMethod(NBTTagCompound.class, "getFloat",
            "func_74760_g", String.class);
        static final Method WRITE = ReflectionHelper.findMethod(NBTTagCompound.class, "setFloat",
            "func_74776_a", String.class, float.class);
    }

    public static void addAttack(NBTTagCompound tag, float delta) {
        try {
            float attack = (Float) AttackTag.READ.invoke(tag, "Attack");
            AttackTag.WRITE.invoke(tag, "Attack", attack + delta);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(PREFIX + "Could not update the sharpness attack value", error);
        }
    }

    private Logger logger;
    private int maxApplications;
    private boolean enabled;
    private boolean debug;

    @Mod.EventHandler
    public void configure(FMLPreInitializationEvent event) {
        logger = event.getModLog();
        overdrive.crafting.RecipeChoiceNetwork.register();
        Configuration config = new Configuration(event.getSuggestedConfigurationFile());
        config.load();
        LootBudget.stacksPerTick = config.getInt("fortuneDropStacksPerDimensionTick", "general", 16, 1, 128,
            "Maximum deferred Fortune item stacks emitted per dimension per tick.");
        boolean preserveSlots = config.getBoolean("preserveModifierSlotConsumption", "general", true,
            "Keep the normal slot cost of Tinkers modifiers.");
        freeModifierSlots = !preserveSlots || config.getBoolean("unlimitedFreeModifierSlots", "general", true,
            "Upgrades consume no free modifier slots. Set to false to restore the normal Tinkers slot cost.");
        enableExtendedEnchantments = config.getBoolean("enableExtendedEnchantments", "general", true,
            "Read extended Fortune and Looting levels from Tinkers modifier data.");
        boolean extendExpanders = config.getBoolean("enableExtendedExpanders", "general", true, "Allow repeated area expander applications.");
        AreaMining.enabled = extendExpanders && config.getBoolean("enableOptimizedAreaMining", "general", true,
            "Process large areas in the server tick queue.");
        maxExpanderApplications = config.getInt("maxExpanderApplications", "general", 100000, 1, 100000,
            "Maximum applications of each existing area expander.");
        AreaMining.queueLimit = config.getInt("areaQueuePerPlayer", "general", 4, 1, 32,
            "Maximum number of pending large mining operations per player.");
        AreaMining.candidatesPerTick = config.getInt("areaCandidatesPerTick", "general", 128, 1, 4096,
            "Maximum number of candidate block positions considered per tick.");
        AreaMining.candidatesPerPlayer = config.getInt("areaCandidatesPerPlayerTick", "general", 32, 1, 4096,
            "Maximum candidate positions per player and tick before allowing other players to proceed.");
        AreaMining.nanosPerTick = config.getInt("areaBudgetMicros", "general", 2000, 100, 20000,
            "Maximum scheduling time for queued mining each tick, in microseconds.") * 1000;
        ghostBlockFix = config.getBoolean("enableGhostBlockFix", "general", true,
            "Wait for server updates for extra blocks mined by Tinkers tools.");
        extendedModifiers = config.getBoolean("enableExtendedModifiers", "general", true,
            "Extend verified modifiers with scalable rebuilds.");
        maxModifierApplications = config.getInt("maxModifierApplications", "general", 100000, 1, 100000,
            "Maximum applications of a verified one-ingredient-per-level modifier.");
        maxModifierLevel = config.getInt("maxModifierLevel", "general", 100000, 5, 100000,
            "Maximum level for verified multi-level modifiers.");
        enabled = config.getBoolean("enableExtendedSlotAdder", "general", true, "Extend existing TinkersAddons kits.");
        maxApplications = config.getInt("maxSlotAdderApplications", "general", 100000, 1, 100000,
            "Maximum applications of each existing slot-adding kit.");
        debug = config.getBoolean("enableDebugLogging", "general", false, "Log modifier implementations.");
        if (config.hasChanged()) {
            config.save();
        }
    }

    @Mod.EventHandler
    public void configureModifiers(FMLLoadCompleteEvent event) {
        try {
            registerLavaCrystalModifier();
        } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
            throw new IllegalStateException(PREFIX + "Could not register the Lava Crystal for Autosmelt", error);
        }

        applyChange("slot adders", this::updateSlotAdders);
        if (extendedModifiers) {
            extendStandardModifiers();
            if (enableExtendedEnchantments) {
                applyChange("Fortune and Looting", this::extendLuck);
            }
        }
        if (AreaMining.enabled) {
            applyChange("harvestwidth", () -> extendExpander("harvestwidth"));
            applyChange("harvestheight", () -> extendExpander("harvestheight"));
        }
        logger.info(PREFIX + "Server-confirmed extra blocks enabled: {}", ghostBlockFix);
    }

    private void applyChange(String name, ModifierChange change) {
        try {
            change.apply();
        } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
            logger.error(PREFIX + "Could not extend " + name, error);
        }
    }

    @FunctionalInterface
    private interface ModifierChange {
        void apply() throws ReflectiveOperationException;
    }

    private void registerLavaCrystalModifier() throws ReflectiveOperationException {
        if (TinkerRegistry.getModifier("autosmelt") != TinkerTraits.autosmelt) {
            throw new IllegalStateException("The Autosmelt registry entry differs from the installed Tinkers trait");
        }

        Field field = Class.forName(LIBRARY + "modifiers.Modifier").getDeclaredField("aspects");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<ModifierAspect> aspects = (List<ModifierAspect>) field.get(TinkerTraits.autosmelt);
        aspects.add(new ModifierAspect.CategoryAspect(Category.HARVEST));
        aspects.add(new ModifierAspect.FreeModifierAspect(1));
        TinkerTraits.autosmelt.addItem(new ItemStack(lavaCrystal), 1, 1);
        logger.info(PREFIX + "Lava Crystal registered for the existing Autosmelt trait");
    }

    private void extendLuck() throws ReflectiveOperationException {
        slimeknights.tconstruct.tools.modifiers.ModLuck modifier = slimeknights.tconstruct.tools.TinkerModifiers.modLuck;
        if (modifier == null || TinkerRegistry.getModifier("luck") != modifier) {
            throw new IllegalStateException("Unexpected Luck implementation");
        }
        Field aspect = slimeknights.tconstruct.tools.modifiers.ModLuck.class.getDeclaredField("aspect");
        Field aspectLevels = ModifierAspect.MultiAspect.class.getDeclaredField("levelAspect");
        Field levelLimit = ModifierAspect.LevelAspect.class.getDeclaredField("maxLevel");
        Field traitLimit = slimeknights.tconstruct.library.modifiers.ModifierTrait.class.getDeclaredField("maxLevel");
        aspect.setAccessible(true);
        aspectLevels.setAccessible(true);
        levelLimit.setAccessible(true);
        traitLimit.setAccessible(true);

        Object limiter = aspectLevels.get(aspect.get(modifier));
        if (levelLimit.getInt(limiter) != 3 || traitLimit.getInt(modifier) != 3) {
            throw new IllegalStateException("Unrecognized Luck level limit");
        }
        levelLimit.setInt(limiter, maxModifierLevel);
        traitLimit.setInt(modifier, maxModifierLevel);
        ExtendedLuck.enable();
        logger.info(PREFIX + "Luck level limit 3 -> {}", maxModifierLevel);
    }

    private void extendExpander(String id) throws ReflectiveOperationException {
        slimeknights.tconstruct.library.modifiers.IModifier modifier = TinkerRegistry.getModifier(id);
        if (!(modifier instanceof slimeknights.tconstruct.tools.modifiers.ModHarvestSize)) {
            throw new IllegalStateException("Unexpected implementation of " + id);
        }

        makeRepeatable(modifier, maxExpanderApplications);
    }

    private void extendNumericSingle(String id, String expectedImplementation) {
        slimeknights.tconstruct.library.modifiers.IModifier modifier = TinkerRegistry.getModifier(id);
        if (modifier != null && modifier.getClass().getName().equals(expectedImplementation)) {
            applyChange(id, () -> makeRepeatable(modifier, Math.min(maxModifierLevel, maxModifierApplications)));
        }
    }

    private void makeRepeatable(slimeknights.tconstruct.library.modifiers.IModifier modifier, int target)
        throws ReflectiveOperationException {
        String id = modifier.getIdentifier();
        Field field = Class.forName(LIBRARY + "modifiers.Modifier").getDeclaredField("aspects");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<ModifierAspect> aspects = (List<ModifierAspect>) field.get(modifier);
        for (int i = 0; i < aspects.size(); i++) {
            if (aspects.get(i).getClass() == ModifierAspect.SingleAspect.class) {
                if (modifier instanceof slimeknights.tconstruct.library.modifiers.ModifierTrait) {
                    Field traitLimit = slimeknights.tconstruct.library.modifiers.ModifierTrait.class
                        .getDeclaredField("maxLevel");
                    traitLimit.setAccessible(true);
                    if (traitLimit.getInt(modifier) == 0) {
                        traitLimit.setInt(modifier, target);
                    }
                }
                aspects.set(i, new RepeatedApplicationAspect(modifier, target));
                logger.info(PREFIX + "{} application limit 1 -> {}", id, target);
                return;
            }
        }
        if (("netherite".equals(id) || "overslime".equals(id))
            && modifier instanceof slimeknights.tconstruct.library.modifiers.ModifierTrait) {
            Field traitLimit = slimeknights.tconstruct.library.modifiers.ModifierTrait.class.getDeclaredField("maxLevel");
            traitLimit.setAccessible(true);
            if (traitLimit.getInt(modifier) == 0) {
                traitLimit.setInt(modifier, target);
                aspects.add(0, new RepeatedApplicationAspect(modifier, target));
                logger.info(PREFIX + "{} application limit 1 -> {}", id, target);
                return;
            }
        }
        throw new IllegalStateException("No single-use limiter for " + id);
    }

    private void extendStandardModifiers() {
        extendToolModifier("haste", "ModHaste", 5);
        extendToolModifier("sharpness", "ModSharpness", 5);
        extendToolModifier("fiery", "ModFiery", 5);
        extendToolModifier("knockback", "ModKnockback", 99);
        extendToolModifier("necrotic", "ModNecrotic", 10);
        extendToolModifier("beheading", "ModBeheading", 10);
        extendToolModifier("smite", "ModAntiMonsterType", 5);
        extendToolModifier("bane_of_arthopods", "ModAntiMonsterType", 5);
        extendToolModifier("reinforced", "ModReinforced", 5);
        extendToolModifier("mending_moss", "ModMendingMoss", 3);
        extendToolModifier("webbed", "ModWebbed", 3);
        extendToolModifier("blasting", "ModBlasting", 3);
        if (TinkerRegistry.getModifier("reach") != null) {
            applyChange("reach", () -> extendModifier("reach", "slimeknights.tconstruct.library.modifiers.ModifierTrait",
                2, slimeknights.tconstruct.library.modifiers.ModifierTrait.class));
        }
        extendNumericSingle("netherite", "tinkersbackports.modifiers.TBModifiers$1");
        extendNumericSingle("overslime", "tinkersbackports.traits.TraitOverslime");
        extendToolModifier("shulking", "ModShulking", 1);
        applyChange("auto-repair", () -> extendModifier("auto-repair", "com.oitsjustjose.tinkers_addons.modifiers.ModAutoRepair",
            5, slimeknights.tconstruct.library.modifiers.ModifierTrait.class));
        if (TinkerRegistry.getModifier("experienced") != null) {
            applyChange("experienced", () -> extendModifier("experienced", "slimeknights.tconstruct.library.modifiers.ModifierTrait",
                3, slimeknights.tconstruct.library.modifiers.ModifierTrait.class));
        }
        extendBackportsModifier("blast_mining", 2, 5);
        extendBackportsModifier("hydraulic", 3, 5);
        extendBackportsModifier("lightspeed", 4, 5);
        extendBackportsModifier("killager", 5, 5);
        extendBackportsModifier("antiaquatic", 6, 5);
        extendBackportsModifier("cooling", 7, 5);
        extendBackportsModifier("swiftstrike", 8, 5);
        extendBackportsModifier("pierce", 9, 3);
        extendBackportsModifier("padded", 10, 3);
        extendNumericSingle("diamond", "slimeknights.tconstruct.tools.modifiers.ModDiamond");
        extendNumericSingle("emerald", "slimeknights.tconstruct.tools.modifiers.ModEmerald");
        extendNumericSingle("diamond_armor", "c4.conarm.common.armor.modifiers.ModDiamond");
        extendNumericSingle("emerald_armor", "c4.conarm.common.armor.modifiers.ModEmerald");
        extendNumericSingle("ref_tanzanite", "mrthomas20121.tinkers_reforged.trait.modifier.ModTanzanite");
        extendNumericSingle("ref_topaz", "mrthomas20121.tinkers_reforged.trait.modifier.ModTopaz");
        extendNumericSingle("ref_amber", "mrthomas20121.tinkers_reforged.trait.modifier.ModAmber");
        extendNumericSingle("ref_malachite", "mrthomas20121.tinkers_reforged.trait.modifier.ModMalachite");
        extendNumericSingle("ref_terrestrial_artifact", "mrthomas20121.tinkers_reforged.trait.modifier.ModTerrestrialArtifact");
        extendArmorModifier("reinforced_armor", "ModReinforced", 5);
        extendArmorModifier("mending_armor", "ModMending", 3);
        extendArmorModifier("speedy_armor", "ModSpeedy", 3);
        extendArmorModifier("high_stride_armor", "ModHighStride", 2);
        extendArmorModifier("shulkerweight_armor", "ModShulkerweight", 1);
        extendArmorModifier("resistant_armor", "ModResistantType", 8);
        extendArmorModifier("fire_resistant_armor", "ModResistantType", 8);
        extendArmorModifier("projectile_resistant_armor", "ModResistantType", 8);
        extendArmorModifier("blast_resistant_armor", "ModResistantType", 8);
        extendArmorModifier("frostwalker_armor", "ModFrostWalker", 2);
    }

    private void extendArmorModifier(String id, String expectedImplementation, int originalLimit) {
        if (TinkerRegistry.getModifier(id) != null) {
            applyChange(id, () -> extendModifier(id, "c4.conarm.common.armor.modifiers." + expectedImplementation,
                originalLimit, Class.forName("c4.conarm.lib.modifiers.ArmorModifierTrait")));
        }
    }

    private void extendBackportsModifier(String id, int classNumber, int originalLimit) {
        if (TinkerRegistry.getModifier(id) != null) {
            applyChange(id, () -> extendModifier(id, "tinkersbackports.modifiers.TBModifiers$" + classNumber,
                originalLimit, slimeknights.tconstruct.library.modifiers.ModifierTrait.class));
        }
    }

    private void extendToolModifier(String id, String expectedImplementation, int originalLimit) {
        applyChange(id, () -> extendModifier(id, "slimeknights.tconstruct.tools.modifiers." + expectedImplementation,
            originalLimit, slimeknights.tconstruct.library.modifiers.ModifierTrait.class));
    }

    private void extendModifier(String id, String expectedImplementation, int originalLimit, Class<?> traitClass)
        throws ReflectiveOperationException {
        Object modifier = TinkerRegistry.getModifier(id);
        if (modifier == null || !modifier.getClass().getName().equals(expectedImplementation)) {
            throw new IllegalStateException("Unexpected implementation of " + id);
        }

        Field aspects = Class.forName(LIBRARY + "modifiers.Modifier").getDeclaredField("aspects");
        Class<?> multiAspect = ModifierAspect.MultiAspect.class;
        Field levels = multiAspect.getDeclaredField("levelAspect");
        Field limit = ModifierAspect.LevelAspect.class.getDeclaredField("maxLevel");
        aspects.setAccessible(true);
        levels.setAccessible(true);
        limit.setAccessible(true);

        Object limiter = null;
        int targetLimit = maxModifierLevel;
        for (Object aspect : (Iterable<?>) aspects.get(modifier)) {
            Object candidate = null;
            if (aspect.getClass() == multiAspect) {
                candidate = levels.get(aspect);
            } else if (aspect.getClass() == ModifierAspect.LevelAspect.class) {
                candidate = aspect;
                targetLimit = Math.min(maxModifierApplications, maxModifierLevel);
            }
            if (candidate == null) {
                continue;
            }
            if (limiter != null) {
                throw new IllegalStateException(id + " has multiple level limiters");
            }
            limiter = candidate;
        }
        if (limiter == null || limit.getInt(limiter) != originalLimit) {
            throw new IllegalStateException("Unrecognized level limiter for " + id);
        }

        Field traitLimit = null;
        if (traitClass.isInstance(modifier)) {
            traitLimit = traitClass.getDeclaredField("maxLevel");
            traitLimit.setAccessible(true);
            if (traitLimit.getInt(modifier) != originalLimit) {
                throw new IllegalStateException("Unrecognized trait limiter for " + id);
            }
        }

        limit.setInt(limiter, targetLimit);
        if (traitLimit != null) {
            traitLimit.setInt(modifier, targetLimit);
        }
        logger.info(PREFIX + "{} level limit {} -> {}", id, originalLimit, targetLimit);
    }

    private void updateSlotAdders() throws ReflectiveOperationException {
        Class<?> registry = Class.forName(LIBRARY + "TinkerRegistry");
        Class<?> modifierType = Class.forName(LIBRARY + "modifiers.Modifier");
        Class<?> levelAspect = Class.forName(LIBRARY + "modifiers.ModifierAspect$LevelAspect");
        Field aspects = modifierType.getDeclaredField("aspects");
        Field maxLevel = levelAspect.getDeclaredField("maxLevel");
        aspects.setAccessible(true);
        maxLevel.setAccessible(true);

        Collection<?> registered = (Collection<?>) registry.getMethod("getAllModifiers").invoke(null);
        Map<Object, Boolean> seen = new IdentityHashMap<>();
        Map<Object, Integer> previousLimits = new IdentityHashMap<>();
        Map<Object, String> identifiers = new IdentityHashMap<>();
        Method armorRecipes = debug ? findArmorRecipes() : null;
        for (Object modifier : registered) {
            if (seen.put(modifier, Boolean.TRUE) != null) {
                continue;
            }

            String implementation = modifier.getClass().getName();
            if (debug) {
                logger.info(PREFIX + "Registered modifier {} ({}) recipe={} limits={}",
                    modifier.getClass().getMethod("getIdentifier").invoke(modifier), implementation,
                    hasModifierRecipe((slimeknights.tconstruct.library.modifiers.IModifier) modifier, armorRecipes),
                    describeLimits(modifier, aspects));
            }
            if (!enabled || !SLOT_ADDER.equals(implementation)) {
                continue;
            }

            String identifier = (String) modifier.getClass().getMethod("getIdentifier").invoke(modifier);
            Object limiter = findLimiter((Iterable<?>) aspects.get(modifier), levelAspect, identifier);
            int oldLimit = maxLevel.getInt(limiter);
            if (oldLimit != 1000) {
                throw new IllegalStateException(identifier + " has an unexpected existing level limit " + oldLimit);
            }
            previousLimits.put(limiter, oldLimit);
            identifiers.put(limiter, identifier);
        }

        try {
            for (Object limiter : previousLimits.keySet()) {
                maxLevel.setInt(limiter, maxApplications);
                if (maxLevel.getInt(limiter) != maxApplications) {
                    throw new IllegalStateException("Could not verify the new level limit");
                }
            }
        } catch (IllegalAccessException | RuntimeException error) {
            for (Map.Entry<Object, Integer> entry : previousLimits.entrySet()) {
                try {
                    maxLevel.setInt(entry.getKey(), entry.getValue());
                } catch (IllegalAccessException | RuntimeException rollbackError) {
                    error.addSuppressed(rollbackError);
                }
            }
            throw error;
        }

        for (Object limiter : previousLimits.keySet()) {
            logger.info(PREFIX + "{} application limit {} -> {}", identifiers.get(limiter),
                previousLimits.get(limiter), maxApplications);
        }
        logger.info(PREFIX + "{} unique modifiers, {} slot adders updated", seen.size(), previousLimits.size());
    }

    private Method findArmorRecipes() {
        if (!net.minecraftforge.fml.common.Loader.isModLoaded("conarm")) {
            return null;
        }
        try {
            return Class.forName("c4.conarm.lib.utils.RecipeMatchHolder")
                .getMethod("getRecipes", slimeknights.tconstruct.library.modifiers.IModifier.class);
        } catch (ReflectiveOperationException | LinkageError error) {
            logger.warn(PREFIX + "Could not read the Construct's Armory recipe registry", error);
            return null;
        }
    }

    private boolean hasModifierRecipe(slimeknights.tconstruct.library.modifiers.IModifier modifier, Method armorRecipes) {
        if (modifier.hasItemsToApplyWith()) {
            return true;
        }
        if (armorRecipes == null) {
            return false;
        }
        try {
            java.util.Optional<?> recipes = (java.util.Optional<?>) armorRecipes.invoke(null, modifier);
            return recipes.isPresent() && !((Collection<?>) recipes.get()).isEmpty();
        } catch (ReflectiveOperationException error) {
            logger.warn(PREFIX + "Could not read armor recipes for {}", modifier.getIdentifier(), error);
            return false;
        }
    }

    private String describeLimits(Object modifier, Field aspectsField) throws ReflectiveOperationException {
        if (!aspectsField.getDeclaringClass().isInstance(modifier)) {
            return "external";
        }

        Field max = ModifierAspect.LevelAspect.class.getDeclaredField("maxLevel");
        Field multi = ModifierAspect.MultiAspect.class.getDeclaredField("levelAspect");
        max.setAccessible(true);
        multi.setAccessible(true);
        List<String> limits = new java.util.ArrayList<>();

        for (Object aspect : (Iterable<?>) aspectsField.get(modifier)) {
            if (aspect instanceof ModifierAspect.SingleAspect) {
                limits.add("single");
            } else if (aspect instanceof ModifierAspect.LevelAspect) {
                limits.add("level:" + max.getInt(aspect));
            } else if (aspect instanceof ModifierAspect.MultiAspect) {
                Object limit = multi.get(aspect);
                limits.add(limit == null ? "multi:custom" : "multi:" + max.getInt(limit));
            }
        }
        return limits.isEmpty() ? "none" : String.join(",", limits);
    }


    private Object findLimiter(Iterable<?> aspects, Class<?> levelAspect, String identifier) {
        Object limiter = null;
        for (Object aspect : aspects) {
            if (aspect.getClass() == levelAspect) {
                if (limiter != null) {
                    throw new IllegalStateException(identifier + " has multiple level limiters");
                }
                limiter = aspect;
            }
        }
        if (limiter == null) {
            throw new IllegalStateException(identifier + " has no recognized level limiter");
        }
        return limiter;
    }
}



















