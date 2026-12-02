package guidetech;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;

import java.io.File;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;

/** Development dump of the running game (client, /gtdump): items with names, blocks, fluids, ore names, JEI recipes. */
final class Dump {

    private Dump() {
    }

    static String stack(ItemStack s) {
        if (s == null || s.isEmpty()) {
            return "-";
        }
        String id = s.getItem().getRegistryName() + "@" + (s.getMetadata() == OreDictionary.WILDCARD_VALUE ? "*" : s.getMetadata());
        return id + (s.getCount() > 1 ? " x" + s.getCount() : "") + " (" + name(s) + ")";
    }

    static String name(ItemStack s) {
        try {
            return s.getDisplayName();
        } catch (Throwable t) {
            return "?";
        }
    }

    static String write(File dir) throws Exception {
        dir.mkdirs();
        int items = 0;
        try (PrintWriter w = new PrintWriter(new File(dir, "items.tsv"), StandardCharsets.UTF_8.name())) {
            for (Item item : ForgeRegistries.ITEMS) {
                NonNullList<ItemStack> subs = NonNullList.create();
                try {
                    item.getSubItems(CreativeTabs.SEARCH, subs);
                } catch (Throwable t) {
                    // some items throw outside a world
                }
                if (subs.isEmpty()) {
                    subs.add(new ItemStack(item));
                }
                for (ItemStack s : subs) {
                    StringBuilder ores = new StringBuilder();
                    if (!s.isEmpty()) {
                        for (int id : OreDictionary.getOreIDs(s)) {
                            ores.append(ores.length() == 0 ? "" : ",").append(OreDictionary.getOreName(id));
                        }
                    }
                    w.println(item.getRegistryName() + "@" + s.getMetadata() + "\t" + name(s) + "\t" + ores
                            + (s.hasTagCompound() ? "\tNBT " + s.getTagCompound() : ""));
                    items++;
                }
            }
        }
        try (PrintWriter w = new PrintWriter(new File(dir, "blocks.tsv"), StandardCharsets.UTF_8.name())) {
            for (Block b : ForgeRegistries.BLOCKS) {
                w.println(b.getRegistryName() + "\t" + b.getLocalizedName() + "\t" + b.getBlockState().getProperties());
            }
        }
        try (PrintWriter w = new PrintWriter(new File(dir, "fluids.tsv"), StandardCharsets.UTF_8.name())) {
            for (Fluid f : FluidRegistry.getRegisteredFluids().values()) {
                w.println(f.getName() + "\t" + I18n.format(f.getUnlocalizedName()) + "\t" + f.getBlock());
            }
        }
        try (PrintWriter w = new PrintWriter(new File(dir, "mods.tsv"), StandardCharsets.UTF_8.name())) {
            for (net.minecraftforge.fml.common.ModContainer m : Loader.instance().getActiveModList()) {
                w.println(m.getModId() + "\t" + m.getName() + "\t" + m.getVersion());
            }
        }
        String mb = "";
        if (Loader.isModLoaded("immersiveengineering")) {
            mb = ", ie multiblocks " + ieMultiblocks(new File(dir, "multiblocks_ie.txt"));
        }
        String jei = "no jei";
        if (Loader.isModLoaded("jei")) {
            jei = "jei categories " + JeiHook.dump(dir);
        }
        return "items " + items + ", " + jei + mb + ", lang " + Minecraft.getMinecraft().getLanguageManager().getCurrentLanguage().getLanguageCode();
    }

    /**
     * IE multiblocks by reflection: "## name scale", layers "h=N" (bottom first), one row per l,
     * cells "block@meta" (state used by the manual render) or "-", then "total: stack | stack".
     */
    static int ieMultiblocks(File file) {
        int n = 0;
        try (PrintWriter w = new PrintWriter(file, StandardCharsets.UTF_8.name())) {
            Class<?> handler = Class.forName("blusunrize.immersiveengineering.api.MultiblockHandler");
            java.util.List<?> list = (java.util.List<?>) handler.getMethod("getMultiblocks").invoke(null);
            for (Object m : list) {
                Class<?> c = Class.forName("blusunrize.immersiveengineering.api.MultiblockHandler$IMultiblock");
                String name = (String) c.getMethod("getUniqueName").invoke(m);
                ItemStack[][][] st = (ItemStack[][][]) c.getMethod("getStructureManual").invoke(m);
                w.println("## " + name + " " + c.getMethod("getManualScale").invoke(m) + " class " + m.getClass().getName());
                java.lang.reflect.Method toState = c.getMethod("getBlockstateFromStack", int.class, ItemStack.class);
                int idx = 0;
                for (int h = 0; h < st.length; h++) {
                    w.println("h=" + h);
                    for (int l = 0; l < st[h].length; l++) {
                        StringBuilder row = new StringBuilder();
                        for (int x = 0; x < st[h][l].length; x++) {
                            ItemStack s = st[h][l][x];
                            String cell = "-";
                            if (s != null && !s.isEmpty()) {
                                cell = s.getItem().getRegistryName() + "@" + s.getMetadata() + "(item)";
                                try {
                                    net.minecraft.block.state.IBlockState bs = (net.minecraft.block.state.IBlockState) toState.invoke(m, idx, s);
                                    if (bs != null) {
                                        cell = bs.getBlock().getRegistryName() + "@" + bs.getBlock().getMetaFromState(bs);
                                    }
                                } catch (Throwable t) {
                                    // keep the item id
                                }
                            }
                            idx++;
                            row.append(x == 0 ? "" : " ").append(cell);
                        }
                        w.println(row);
                    }
                }
                StringBuilder tot = new StringBuilder();
                try {
                    Object[] mats = (Object[]) c.getMethod("getTotalMaterials").invoke(m);
                    for (Object is : mats) {
                        Object ex = is.getClass().getMethod("getExampleStack").invoke(is);
                        tot.append(tot.length() == 0 ? "" : " | ").append(stack((ItemStack) ex));
                    }
                } catch (Throwable t) {
                    tot.append("? ").append(t);
                }
                w.println("total: " + tot);
                n++;
            }
        } catch (Throwable t) {
            return -1;
        }
        return n;
    }
}
