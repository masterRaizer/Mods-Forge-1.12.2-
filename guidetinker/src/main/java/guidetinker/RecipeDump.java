package guidetinker;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import slimeknights.tconstruct.library.TinkerRegistry;
import slimeknights.tconstruct.library.materials.IMaterialStats;
import slimeknights.tconstruct.library.materials.Material;
import slimeknights.tconstruct.library.smeltery.AlloyRecipe;
import slimeknights.tconstruct.library.smeltery.MeltingRecipe;
import slimeknights.tconstruct.library.traits.ITrait;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Writes the Tinkers registries of the running game: materials, alloys, melting, fuels (development only). */
final class RecipeDump {

    private RecipeDump() {
    }

    private static String item(ItemStack s) {
        return s == null || s.isEmpty() ? null : s.getItem().getRegistryName() + "@" + s.getMetadata() + " (" + s.getDisplayName() + ")";
    }

    private static Map<String, Object> fluid(FluidStack f) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("fluid", f.getFluid().getName());
        m.put("amount", f.amount);
        FLUIDS.add(f.getFluid());
        return m;
    }

    /** every fluid the dump mentions: its owner mod, translation key and temperature (for the alloy tables) */
    private static final java.util.Set<net.minecraftforge.fluids.Fluid> FLUIDS = new java.util.LinkedHashSet<>();

    private static Map<String, Object> fluidInfo() {
        Map<String, Object> out = new java.util.TreeMap<>();
        for (net.minecraftforge.fluids.Fluid f : FLUIDS) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("owner", net.minecraftforge.fluids.FluidRegistry.getDefaultFluidName(f));
            e.put("unloc", f.getUnlocalizedName());
            e.put("name", f.getLocalizedName(new FluidStack(f, 1000)));
            e.put("temperature", f.getTemperature());
            out.put(f.getName(), e);
        }
        return out;
    }

    /** ore blocks of the Tinkers family and every *_ore / ore* block: harvest tool and level per state */
    private static List<Object> ores() {
        List<Object> out = new ArrayList<>();
        java.util.Set<String> family = new java.util.HashSet<>(java.util.Arrays.asList("tconstruct", "taiga",
                "moartinkers", "materialis", "tinkers_reforged", "tinkersbackports", "tcomplement", "tinkersarsenal",
                "tinkersaddons", "conarm"));
        for (net.minecraft.block.Block b : net.minecraftforge.fml.common.registry.ForgeRegistries.BLOCKS) {
            net.minecraft.util.ResourceLocation id = b.getRegistryName();
            if (id == null || !(family.contains(id.getNamespace()) && id.getPath().contains("ore")
                    || id.getNamespace().equals("taiga") && (id.getPath().contains("ore") || id.getPath().contains("block")))) {
                continue;
            }
            for (net.minecraft.block.state.IBlockState st : b.getBlockState().getValidStates()) {
                Map<String, Object> e = new LinkedHashMap<>();
                int meta = b.getMetaFromState(st);
                e.put("id", id + "@" + meta);
                e.put("state", st.toString());
                e.put("unloc", b.getTranslationKey());
                ItemStack drop = new ItemStack(b, 1, b.damageDropped(st));
                e.put("item", item(drop));
                e.put("itemUnloc", drop.isEmpty() ? null : drop.getTranslationKey());
                e.put("tool", b.getHarvestTool(st));
                e.put("level", b.getHarvestLevel(st));
                try {
                    e.put("hardness", st.getBlockHardness(null, net.minecraft.util.math.BlockPos.ORIGIN));
                } catch (Exception ex) {
                    e.put("hardness", null);
                }
                out.add(e);
            }
        }
        return out;
    }

    private static Object reflect(Object o, String name) {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
            try {
                java.lang.reflect.Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                Object v = f.get(o);
                if (v instanceof java.util.Collection) {
                    List<String> l = new ArrayList<>();
                    for (Object x : (java.util.Collection<?>) v) {
                        l.add(x instanceof net.minecraft.item.Item ? String.valueOf(((net.minecraft.item.Item) x).getRegistryName()) : String.valueOf(x));
                    }
                    return l;
                }
                return v;
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static String firstInput(slimeknights.mantle.util.RecipeMatch m) {
        if (m == null) {
            return "-";
        }
        List<ItemStack> in = m.getInputs();
        return (in.isEmpty() ? "?" : item(in.get(0))) + " x" + m.amountNeeded;
    }

    private static Map<String, Object> modifier(slimeknights.tconstruct.library.modifiers.IModifier m) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("id", m.getIdentifier());
        e.put("name", m.getLocalizedName());
        List<String> items = new ArrayList<>();
        Object q = m instanceof slimeknights.mantle.util.RecipeMatchRegistry ? reflectRaw(m, "items") : null;
        if (q instanceof java.util.Collection) {
            for (Object rm : (java.util.Collection<?>) q) {
                if (rm instanceof slimeknights.mantle.util.RecipeMatch) {
                    items.add(firstInput((slimeknights.mantle.util.RecipeMatch) rm) + " (+" + ((slimeknights.mantle.util.RecipeMatch) rm).amountMatched + ")");
                }
            }
        }
        e.put("items", items);
        return e;
    }

    private static Object reflectRaw(Object o, String name) {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
            try {
                java.lang.reflect.Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(o);
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static List<Object> casting(List<slimeknights.tconstruct.library.smeltery.ICastingRecipe> list) {
        List<Object> out = new ArrayList<>();
        for (slimeknights.tconstruct.library.smeltery.ICastingRecipe r : list) {
            if (!(r instanceof slimeknights.tconstruct.library.smeltery.CastingRecipe)) {
                out.add(r.getClass().getName());
                continue;
            }
            slimeknights.tconstruct.library.smeltery.CastingRecipe c = (slimeknights.tconstruct.library.smeltery.CastingRecipe) r;
            ItemStack o = (ItemStack) reflectRaw(c, "output");
            FluidStack f = (FluidStack) reflectRaw(c, "fluid");
            if (o == null || o.getItem() instanceof slimeknights.tconstruct.library.tools.IToolPart) {
                continue;
            }
            out.add(item(o) + " <- " + (f == null ? "?" : f.getFluid().getName() + " " + f.amount) + " on " + firstInput(c.cast)
                    + (c.consumesCast() ? " (cast consumed)" : ""));
        }
        return out;
    }

    private static Map<String, Object> fields(Object o) {
        return fields(o, 0);
    }

    private static Object deep(Object v, int depth) {
        if (v instanceof FluidStack) {
            return ((FluidStack) v).getFluid().getName() + " " + ((FluidStack) v).amount;
        }
        if (v instanceof ItemStack) {
            return item((ItemStack) v);
        }
        if (v instanceof slimeknights.mantle.util.RecipeMatch) {
            return firstInput((slimeknights.mantle.util.RecipeMatch) v);
        }
        if (v == null || v instanceof Number || v instanceof String || v instanceof Boolean || v instanceof Enum) {
            return v == null ? null : String.valueOf(v);
        }
        if (depth > 3) {
            return String.valueOf(v);
        }
        if (v instanceof Map) {
            Map<String, Object> mm = new LinkedHashMap<>();
            for (Map.Entry<?, ?> en : ((Map<?, ?>) v).entrySet()) {
                mm.put(String.valueOf(en.getKey()), deep(en.getValue(), depth + 1));
            }
            return mm;
        }
        if (v instanceof java.util.Collection) {
            List<Object> l = new ArrayList<>();
            for (Object x : (java.util.Collection<?>) v) {
                l.add(deep(x, depth + 1));
            }
            return l;
        }
        if (v.getClass().getName().startsWith("knightminer")) {
            return fields(v, depth + 1);
        }
        return String.valueOf(v);
    }

    private static Map<String, Object> fields(Object o, int depth) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("class", o.getClass().getSimpleName());
        for (Class<?> c = o.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                try {
                    f.setAccessible(true);
                    Object v = deep(f.get(o), depth);
                    m.put(f.getName(), v);
                } catch (Exception ignored) {
                }
            }
        }
        return m;
    }

    static void write(File file) {
        Map<String, Object> out = new LinkedHashMap<>();
        List<Object> mods = new ArrayList<>();
        for (ModContainer mod : Loader.instance().getActiveModList()) {
            mods.add(mod.getModId() + " " + mod.getVersion());
        }
        out.put("mods", mods);
        List<Object> mats = new ArrayList<>();
        for (Material m : TinkerRegistry.getAllMaterials()) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("id", m.getIdentifier());
            e.put("name", m.getLocalizedName());
            e.put("hidden", m.isHidden());
            e.put("craftable", m.isCraftable());
            e.put("castable", m.isCastable());
            e.put("fluid", m.hasFluid() ? m.getFluid().getName() : null);
            if (m.hasFluid()) {
                FLUIDS.add(m.getFluid());
            }
            e.put("item", item(m.getRepresentativeItem()));
            List<String> stats = new ArrayList<>();
            for (IMaterialStats s : m.getAllStats()) {
                stats.add(s.getIdentifier() + ": " + String.join(", ", s.getLocalizedInfo()));
            }
            e.put("stats", stats);
            List<String> traits = new ArrayList<>();
            for (ITrait t : m.getAllTraits()) {
                traits.add(t.getIdentifier());
            }
            e.put("traits", traits);
            mats.add(e);
        }
        out.put("materials", mats);
        List<Object> alloys = new ArrayList<>();
        for (AlloyRecipe a : TinkerRegistry.getAlloys()) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("result", fluid(a.getResult()));
            List<Object> in = new ArrayList<>();
            for (FluidStack f : a.getFluids()) {
                in.add(fluid(f));
            }
            e.put("inputs", in);
            alloys.add(e);
        }
        out.put("alloys", alloys);
        List<Object> melting = new ArrayList<>();
        for (MeltingRecipe r : TinkerRegistry.getAllMeltingRecipies()) {
            Map<String, Object> e = new LinkedHashMap<>();
            List<String> inputs = new ArrayList<>();
            for (ItemStack s : r.input.getInputs()) {
                inputs.add(item(s));
                if (inputs.size() >= 3) {
                    break;
                }
            }
            e.put("inputs", inputs);
            e.put("output", fluid(r.output));
            e.put("temperature", r.getTemperature());
            melting.add(e);
        }
        out.put("melting", melting);
        List<Object> fuels = new ArrayList<>();
        for (FluidStack f : TinkerRegistry.getSmelteryFuels()) {
            Map<String, Object> e = fluid(f);
            e.put("temperature", f.getFluid().getTemperature(f));
            fuels.add(e);
        }
        out.put("fuels", fuels);
        // modifiers (tools and armour): their recipe items
        List<Object> mods2 = new ArrayList<>();
        java.util.List<slimeknights.tconstruct.library.modifiers.IModifier> allMods = new ArrayList<>(TinkerRegistry.getAllModifiers());
        try {
            Class<?> ar = Class.forName("c4.conarm.lib.ArmoryRegistry");
            @SuppressWarnings("unchecked")
            java.util.Collection<slimeknights.tconstruct.library.modifiers.IModifier> armour =
                    (java.util.Collection<slimeknights.tconstruct.library.modifiers.IModifier>) ar.getMethod("getAllArmorModifiers").invoke(null);
            for (slimeknights.tconstruct.library.modifiers.IModifier m : armour) {
                Map<String, Object> e = modifier(m);
                e.put("armour", true);
                mods2.add(e);
            }
        } catch (Exception ignored) {
        }
        for (slimeknights.tconstruct.library.modifiers.IModifier m : allMods) {
            mods2.add(modifier(m));
        }
        out.put("modifiers", mods2);
        // tools: required parts
        List<Object> tools = new ArrayList<>();
        for (slimeknights.tconstruct.library.tools.ToolCore t : TinkerRegistry.getTools()) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("id", String.valueOf(t.getRegistryName()));
            e.put("name", t.getLocalizedName());
            List<String> parts = new ArrayList<>();
            for (slimeknights.tconstruct.library.tinkering.PartMaterialType pmt : t.getRequiredComponents()) {
                parts.add(String.valueOf(reflect(pmt, "neededPart")));
            }
            e.put("parts", parts);
            tools.add(e);
        }
        out.put("tools", tools);
        // casting (not tool parts)
        out.put("ores", ores());
        List<Object> levels = new ArrayList<>();
        for (int i = 0; i <= 12; i++) {
            levels.add(slimeknights.tconstruct.library.utils.HarvestLevels.getHarvestLevelName(i));
        }
        out.put("harvest_levels", levels);
        out.put("table_casting", casting(TinkerRegistry.getAllTableCastingRecipes()));
        out.put("basin_casting", casting(TinkerRegistry.getAllBasinCastingRecipes()));
        List<Object> drying = new ArrayList<>();
        for (slimeknights.tconstruct.library.DryingRecipe r : TinkerRegistry.getAllDryingRecipes()) {
            drying.add(firstInput(r.input) + " -> " + item(r.output) + " in " + r.time + " ticks");
        }
        out.put("drying", drying);
        // Tinkers' Complement high oven
        try {
            Class<?> reg = Class.forName("knightminer.tcomplement.library.TCompRegistry");
            List<Object> mix = new ArrayList<>();
            for (Object r : (java.util.List<?>) reg.getMethod("getAllMixRecipes").invoke(null)) {
                mix.add(fields(r));
            }
            out.put("high_oven_mix", mix);
            List<Object> heat = new ArrayList<>();
            for (Object r : (java.util.List<?>) reg.getMethod("getAllHeatRecipes").invoke(null)) {
                heat.add(fields(r));
            }
            out.put("high_oven_heat", heat);
            List<Object> fuel = new ArrayList<>();
            for (Object r : (java.util.List<?>) reg.getMethod("getAllHighOvenFuels").invoke(null)) {
                fuel.add(fields(r));
            }
            out.put("high_oven_fuels", fuel);
        } catch (Exception e) {
            out.put("high_oven_error", e.toString());
        }
        // crafting recipes of the Tinkers family
        List<Object> crafting = new ArrayList<>();
        java.util.Set<String> ns = new java.util.HashSet<>(java.util.Arrays.asList("tconstruct", "tcomplement", "conarm",
                "tinkersbackports", "tinkersaddons", "tinkersarsenal", "tinkers_reforged", "moartinkers", "guidetinker"));
        for (net.minecraft.item.crafting.IRecipe r : net.minecraftforge.fml.common.registry.ForgeRegistries.RECIPES) {
            ItemStack o = r.getRecipeOutput();
            if (o.isEmpty() || !ns.contains(o.getItem().getRegistryName().getNamespace())) {
                continue;
            }
            List<String> ing = new ArrayList<>();
            for (net.minecraft.item.crafting.Ingredient i : r.getIngredients()) {
                ItemStack[] m = i.getMatchingStacks();
                ing.add(m.length == 0 ? "-" : item(m[0]));
            }
            String shape = r instanceof net.minecraftforge.common.crafting.IShapedRecipe
                    ? ((net.minecraftforge.common.crafting.IShapedRecipe) r).getRecipeWidth() + "x"
                    + ((net.minecraftforge.common.crafting.IShapedRecipe) r).getRecipeHeight() : "shapeless";
            crafting.add(item(o) + " x" + o.getCount() + " [" + shape + "] <- " + String.join(" | ", ing));
        }
        out.put("crafting", crafting);
        out.put("fluids", fluidInfo());
        Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        try (Writer w = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
            gson.toJson(out, w);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
