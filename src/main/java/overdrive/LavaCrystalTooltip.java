package overdrive;

import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

/** Tooltip line that names the modifier, so the crystal is not mistaken for look-alike items. */
@Mod.EventBusSubscriber(modid = LavaCrystalItem.MOD_ID, value = Side.CLIENT)
public final class LavaCrystalTooltip {
    private static final String KEY = "item.tinkersoverdrive.lava_crystal.tooltip";

    private LavaCrystalTooltip() {}

    @SubscribeEvent
    public static void describe(ItemTooltipEvent event) {
        if (event.getItemStack().func_190926_b() || !LavaCrystalItem.isCrystal(event.getItemStack().func_77973_b())) {
            return;
        }
        @SuppressWarnings("deprecation")
        String text = net.minecraft.util.text.translation.I18n.func_74838_a(KEY);
        String[] lines = text.split("\\\\n");
        for (int i = 0; i < lines.length; i++) {
            event.getToolTip().add(Math.min(1 + i, event.getToolTip().size()), lines[i]);
        }
    }
}
