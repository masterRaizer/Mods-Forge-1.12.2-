package overdrive;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.Map;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import slimeknights.tconstruct.library.tinkering.TinkersItem;
import java.util.Random;
import java.util.WeakHashMap;
import net.minecraft.block.Block;
import net.minecraft.block.BlockOre;
import net.minecraft.block.BlockRedstoneOre;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

@Mod.EventBusSubscriber(modid = "tinkersoverdrive")
public final class LootBudget {
    private static final ThreadLocal<HarvestScope> HARVEST = new ThreadLocal<>();
    private static final Map<WorldServer, DeferredLoot> QUEUES = new WeakHashMap<>();
    static int stacksPerTick = 16;

    private LootBudget() {}

    public static HarvestScope begin(World world, ItemStack tool) {
        HarvestScope previous = HARVEST.get();
        if (ExtendedLuck.enabled() && world instanceof WorldServer && MinecraftRuntime.item(tool) instanceof TinkersItem
            && MinecraftRuntime.fortune(tool) > 64) {
            HARVEST.set(new HarvestScope((WorldServer) world));
        } else {
            HARVEST.remove();
        }
        return previous;
    }

    public static void end(HarvestScope previous) {
        if (previous == null) {
            HARVEST.remove();
        } else {
            HARVEST.set(previous);
        }
    }

    public static boolean defer(World world, BlockPos pos, ItemStack stack) {
        HarvestScope active = HARVEST.get();
        if (active == null || active.world != world || !MinecraftRuntime.doTileDrops(world)
            || world.restoringBlockSnapshots || MinecraftRuntime.empty(stack)) {
            return false;
        }
        queue(active.world, true).add(pos, stack);
        return true;
    }

    public static boolean groupVanillaDrops(Block block, NonNullList<ItemStack> drops, IBlockAccess access, IBlockState state,
                                            int fortune) {
        HarvestScope active = HARVEST.get();
        if (active == null || access != active.world || fortune <= 64
            || (block.getClass() != BlockOre.class && block.getClass() != BlockRedstoneOre.class)) {
            return false;
        }
        Random random = MinecraftRuntime.random(active.world);
        int count = block.quantityDropped(state, fortune, random);
        if (count > 0) {
            Item item = MinecraftRuntime.droppedItem(block, state, random, fortune);
            int metadata = MinecraftRuntime.droppedMetadata(block, state);
            ItemStack exemplar = new ItemStack(item, 1, metadata);
            int maxStack = Math.max(1, MinecraftRuntime.stackLimit(exemplar));
            while (count > 0) {
                int portion = Math.min(count, maxStack);
                ItemStack drop = new ItemStack(item, 1, metadata);
                MinecraftRuntime.updateStackCount(drop, portion);
                drops.add(drop);
                active.grouped.add(drop);
                count -= portion;
            }
        }
        return true;
    }

    public static void restoreIndependentDropRolls(List<ItemStack> drops, float chance) {
        HarvestScope scope = HARVEST.get();
        if (scope == null || scope.grouped.isEmpty() || chance >= 1f || chance < 0f) {
            return;
        }

        List<ItemStack> expanded = new ArrayList<>();
        for (ItemStack drop : drops) {
            if (scope.grouped.contains(drop)) {
                int count = MinecraftRuntime.stackCount(drop);
                for (int i = 0; i < count; i++) {
                    expanded.add(MinecraftRuntime.copyOne(drop));
                }
            } else {
                expanded.add(drop);
            }
        }
        drops.clear();
        drops.addAll(expanded);
    }

    public static final class HarvestScope {
        final WorldServer world;
        final Set<ItemStack> grouped = Collections.newSetFromMap(new IdentityHashMap<>());

        HarvestScope(WorldServer world) {
            this.world = world;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void deferUnownedMobLoot(LivingDropsEvent event) {
        if (!ExtendedLuck.enabled() || event.getLootingLevel() <= 64) {
            return;
        }

        Entity source = MinecraftRuntime.source(event.getSource());
        World world = MinecraftRuntime.world(event.getEntityLiving());
        if (!(source instanceof EntityLivingBase) || !(world instanceof WorldServer)) {
            return;
        }
        ItemStack weapon = MinecraftRuntime.heldTool((EntityLivingBase) source);
        if (!(MinecraftRuntime.item(weapon) instanceof TinkersItem) || MinecraftRuntime.looting(weapon) <= 64) {
            return;
        }

        WorldServer server = (WorldServer) world;
        Iterator<EntityItem> drops = event.getDrops().iterator();
        while (drops.hasNext()) {
            EntityItem drop = drops.next();
            if (drop.getClass() != EntityItem.class || MinecraftRuntime.hasPickupOwner(drop)) {
                continue;
            }

            ItemStack stack = MinecraftRuntime.droppedStack(drop);
            if (!MinecraftRuntime.empty(stack)) {
                queue(server, true).add(MinecraftRuntime.position(drop), stack);
                drops.remove();
            }
        }
    }

    @SubscribeEvent
    public static void drain(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.world instanceof WorldServer)) {
            return;
        }
        WorldServer world = (WorldServer) event.world;
        DeferredLoot queue = queue(world, false);
        if (queue != null) {
            queue.drain(world, stacksPerTick);
        }
    }

    static DeferredLoot queue(WorldServer world, boolean create) {
        DeferredLoot queue = QUEUES.get(world);
        if (queue == null && (create || !QUEUES.containsKey(world))) {
            queue = DeferredLoot.get(world, MinecraftRuntime.provider(world).getDimension(), create);
            QUEUES.put(world, queue);
        }
        return queue;
    }
}





