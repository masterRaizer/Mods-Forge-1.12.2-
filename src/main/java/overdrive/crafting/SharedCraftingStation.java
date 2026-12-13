package overdrive.crafting;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCraftResult;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import slimeknights.tconstruct.tools.common.inventory.ContainerCraftingStation;

@Mod.EventBusSubscriber(modid = "tinkersoverdrive")
public final class SharedCraftingStation {
    private SharedCraftingStation() {}

    static boolean select(EntityPlayerMP actor, ContainerCraftingStation station, IRecipe recipe) {
        World world = CraftingRuntime.world(actor);
        List<Viewer> viewers = viewers(actor, station);
        for (Viewer view : viewers) {
            if (!CraftingRuntime.unlocked(view.player, recipe, world)
                || !CraftingRuntime.matches(recipe, view.grid.matrix, world)) {
                return false;
            }
        }

        for (Viewer view : viewers) {
            view.choice().overdriveChooseRecipe(recipe.getRegistryName());
        }
        boolean accepted = false;
        try {
            for (Viewer view : viewers) {
                CraftingRuntime.update(view.container, view.grid.matrix);
                InventoryCraftResult result = (InventoryCraftResult) CraftingRuntime.inventory(view.grid.result);
                if (CraftingRuntime.used(result) != recipe) {
                    return false;
                }
            }
            accepted = true;
        } finally {
            if (!accepted) {
                for (Viewer view : viewers) {
                    view.choice().overdriveChooseRecipe(view.previous);
                }
                for (Viewer view : viewers) {
                    CraftingRuntime.update(view.container, view.grid.matrix);
                }
            }
        }

        for (Viewer view : viewers) {
            if (view.player != actor) {
                RecipeChoiceNetwork.confirm(view.player, CraftingRuntime.windowId(view.container), recipe.getRegistryName());
            }
        }
        return true;
    }

    @SubscribeEvent
    public static void onOpen(PlayerContainerEvent.Open event) {
        if (!(event.getEntityPlayer() instanceof EntityPlayerMP) || !(event.getContainer() instanceof ContainerCraftingStation)) {
            return;
        }
        EntityPlayerMP actor = (EntityPlayerMP) event.getEntityPlayer();
        ContainerCraftingStation station = (ContainerCraftingStation) event.getContainer();
        if (CraftingRuntime.openContainer(actor) != station) {
            return;
        }

        List<Viewer> viewers = viewers(actor, station);
        for (Viewer peer : viewers) {
            if (peer.player == actor || peer.previous == null) {
                continue;
            }

            IRecipe recipe = RecipeChoices.matchingChoice(peer.grid.matrix, CraftingRuntime.world(peer.player));
            if (recipe != null && RecipeChoices.select(actor, CraftingRuntime.windowId(station), peer.previous)) {
                RecipeChoiceNetwork.confirm(actor, CraftingRuntime.windowId(station), peer.previous);
            } else {
                for (Viewer view : viewers) {
                    view.choice().overdriveChooseRecipe(null);
                }
                for (Viewer view : viewers) {
                    CraftingRuntime.update(view.container, view.grid.matrix);
                    RecipeChoiceNetwork.confirm(view.player, CraftingRuntime.windowId(view.container), null);
                }
            }
            break;
        }
    }

    private static List<Viewer> viewers(EntityPlayerMP actor, ContainerCraftingStation station) {
        List<Viewer> list = new ArrayList<>();
        RecipeChoices.Grid grid = RecipeChoices.grid(station);
        if (grid != null) {
            list.add(new Viewer(actor, station, grid));
        }
        World world = CraftingRuntime.world(actor);
        if (world instanceof WorldServer) {
            for (EntityPlayerMP peer : CraftingRuntime.players((WorldServer) world)) {
                Container container = CraftingRuntime.openContainer(peer);
                if (peer == actor || !(container instanceof ContainerCraftingStation)
                    || ((ContainerCraftingStation) container).getTile() != station.getTile()) {
                    continue;
                }
                RecipeChoices.Grid other = RecipeChoices.grid(container);
                if (other != null) {
                    list.add(new Viewer(peer, container, other));
                }
            }
        }
        return list;
    }

    private static final class Viewer {
        final EntityPlayerMP player;
        final Container container;
        final RecipeChoices.Grid grid;
        final ResourceLocation previous;

        Viewer(EntityPlayerMP player, Container container, RecipeChoices.Grid grid) {
            this.player = player;
            this.container = container;
            this.grid = grid;
            this.previous = choice().overdriveRecipeChoice();
        }

        RecipeChoiceAccess choice() { return (RecipeChoiceAccess) grid.matrix; }
    }
}

