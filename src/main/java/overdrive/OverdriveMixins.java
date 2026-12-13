package overdrive;

import java.util.ArrayList;
import net.minecraftforge.fml.common.Loader;
import java.util.List;
import zone.rong.mixinbooter.ILateMixinLoader;

public final class OverdriveMixins implements ILateMixinLoader {
    @Override
    public List<String> getMixinConfigs() {
        List<String> configs = new ArrayList<>();
        configs.add("mixins.tinkersoverdrive.json");
        if (Loader.isModLoaded("conarm")) {
            configs.add("mixins.tinkersoverdrive.conarm.json");
        }
        if (Loader.isModLoaded("tinkers_reforged")) {
            configs.add("mixins.tinkersoverdrive.reforged.json");
        }
        if (Loader.isModLoaded("tinkersbackports")) {
            configs.add("mixins.tinkersoverdrive.backports.json");
        }
        if (Loader.isModLoaded("recipehandler")) {
            configs.add("mixins.tinkersoverdrive.recipehandler.json");
        }
        return configs;
    }
}





