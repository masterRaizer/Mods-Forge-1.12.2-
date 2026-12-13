package overdrivecheck;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

@Mod.EventBusSubscriber(modid = "overdrivecheck", value = Side.CLIENT)
public final class IntegratedProbe {
    private static boolean launched;

    @SubscribeEvent
    public static void launchWorld(TickEvent.ClientTickEvent event) throws ReflectiveOperationException {
        String worldName = System.getProperty("tinkersoverdrive.integratedProbeWorld");
        if (worldName == null || launched || event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft game = (Minecraft) Minecraft.class.getMethod("func_71410_x").invoke(null);
        if (!(Minecraft.class.getField("field_71462_r").get(game) instanceof GuiMainMenu)) {
            return;
        }
        launched = true;
        WorldType type = (WorldType) WorldType.class.getField("field_77137_b").get(null);
        WorldSettings settings = new WorldSettings(556918L, GameType.SURVIVAL, false, false, type);
        Minecraft.class.getMethod("func_71371_a", String.class, String.class, WorldSettings.class)
            .invoke(game, worldName, "Overdrive regression", settings);
    }
}