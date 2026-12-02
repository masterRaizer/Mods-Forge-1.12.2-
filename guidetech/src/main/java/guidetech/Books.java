package guidetech;

import net.minecraftforge.fml.common.Loader;

/** The books of the mod: one item meta per book. The order is the item meta: never reorder, only append. */
public final class Books {

    public static final class Def {
        public final int meta;
        public final String key;
        /** the book shows when any of these mods is loaded */
        public final String[] mods;

        Def(int meta, String key, String... mods) {
            this.meta = meta;
            this.key = key;
            this.mods = mods;
        }

        public boolean available() {
            if (mods.length == 0) {
                return true;
            }
            for (String m : mods) {
                if (Loader.isModLoaded(m)) {
                    return true;
                }
            }
            return false;
        }
    }

    public static final Def[] ALL = {
            new Def(0, "energy"),
            new Def(1, "ic2", "ic2"),
            new Def(2, "mekanism", "mekanism"),
            new Def(3, "thermal", "thermalexpansion", "thermalfoundation"),
            new Def(4, "ie", "immersiveengineering"),
            new Def(5, "ae2", "appliedenergistics2"),
            new Def(6, "enderio", "enderio"),
            new Def(7, "draconic", "draconicevolution"),
            new Def(8, "buildcraft", "buildcraftcore"),
            new Def(9, "forestry", "forestry"),
            new Def(10, "flux", "fluxnetworks"),
    };

    private Books() {
    }

    public static Def byMeta(int meta) {
        return meta >= 0 && meta < ALL.length ? ALL[meta] : ALL[0];
    }

    public static Def byKey(String key) {
        for (Def d : ALL) {
            if (d.key.equals(key)) {
                return d;
            }
        }
        return null;
    }
}
