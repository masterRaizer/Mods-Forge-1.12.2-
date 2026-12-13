package overdrive;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

@Mod.EventBusSubscriber(modid = "tinkersoverdrive")
public final class ExtendedFrostWalker {
    private static final String MODIFIER = "frostwalker_armor";
    private static final Map<EntityPlayerMP, Work> PENDING = new LinkedHashMap<>();
    private static final int CANDIDATES_PER_PLAYER = 16;

    private ExtendedFrostWalker() {}

    public static void step(EntityPlayerMP wearer, WorldServer world, BlockPos position, int level) {
        int y = MinecraftRuntime.y(position) - 1;
        if (!FrostRuntime.grounded(wearer) || y < 0 || y + 1 >= MinecraftRuntime.height(world)) {
            return;
        }
        ItemStack boots = FrostRuntime.boots(wearer);
        Work work = PENDING.get(wearer);
        if (work == null || work.world != world || work.boots != boots) {
            work = new Work(world, boots);
            PENDING.put(wearer, work);
        }
        Request request = new Request(position, level + 2);
        // Keep the customary four-block path immediate. Queue the rest without loading any chunks.
        for (int x = request.x - 4; x <= request.x + 4; x++) {
            for (int z = request.z - 4; z <= request.z + 4; z++) {
                if (request.includes(x, z, 4)) {
                    freeze(wearer, work, new BlockPos(x, y, z));
                }
            }
        }
        work.next = request;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || PENDING.isEmpty()) {
            return;
        }
        long start = System.nanoTime();
        int remaining = Math.min(64, AreaMining.candidatesPerTick);
        for (EntityPlayerMP wearer : new ArrayList<>(PENDING.keySet())) {
            if (remaining <= 0 || System.nanoTime() - start >= AreaMining.nanosPerTick) {
                break;
            }
            Work work = PENDING.remove(wearer);
            if (work == null || !FrostRuntime.stillWorn(wearer, work.world, work.boots)
                || slimeknights.tconstruct.library.modifiers.ModifierNBT.readTag(
                    slimeknights.tconstruct.library.utils.TinkerUtil.getModifierTag(work.boots, MODIFIER)).level <= 2) {
                continue;
            }

            int limit = Math.min(remaining, CANDIDATES_PER_PLAYER);
            while (limit-- > 0 && System.nanoTime() - start < AreaMining.nanosPerTick && work.advance(wearer)) {
                remaining--;
            }
            if (work.scan != null || work.next != null) {
                PENDING.put(wearer, work);
            }
        }
    }

    @SubscribeEvent
    public static void disconnect(PlayerEvent.PlayerLoggedOutEvent event) {
        PENDING.remove(event.player);
    }

    @SubscribeEvent
    public static void changeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        PENDING.remove(event.player);
    }

    private static void freeze(EntityPlayerMP player, Work work, BlockPos pos) {
        WorldServer world = work.world;
        if (!MinecraftRuntime.inLoadedChunk(world, pos)) {
            return;
        }
        IBlockState previous = FrostRuntime.waterToFreeze(world, player, work.boots, pos);
        if (previous == null) {
            return;
        }
        BlockSnapshot snapshot = new BlockSnapshot(world, pos, previous);
        BlockEvent.PlaceEvent event = new BlockEvent.PlaceEvent(snapshot, FrostRuntime.below(world, pos), player,
            FrostRuntime.placementHand()) {
            @Override public IBlockState getPlacedBlock() { return FrostRuntime.ice(); }
            @Override public IBlockState getState() { return FrostRuntime.ice(); }
        };
        if (!MinecraftForge.EVENT_BUS.post(event)) {
            FrostRuntime.placeIce(world, player, pos, previous);
        }
    }

    private static final class Work {
        final WorldServer world;
        final ItemStack boots;
        Request next;
        Scan scan;

        Work(WorldServer world, ItemStack boots) {
            this.world = world;
            this.boots = boots;
        }

        boolean advance(EntityPlayerMP wearer) {
            if (scan == null) {
                if (next == null) {
                    return false;
                }
                scan = new Scan(world, next);
                next = null;
            }
            WeakReference<Chunk> reference = scan.chunks.peek();
            if (reference == null) {
                scan = null;
                return next != null;
            }
            Chunk chunk = reference.get();
            if (chunk == null || !MinecraftRuntime.activeChunk(chunk)) {
                scan.chunks.remove();
                scan.index = 0;
                return true;
            }
            int x = (MinecraftRuntime.chunkX(chunk) << 4) + (scan.index & 15);
            int z = (MinecraftRuntime.chunkZ(chunk) << 4) + (scan.index >>> 4);
            if (scan.request.includes(x, z, scan.request.radius) && !scan.request.includes(x, z, 4)) {
                freeze(wearer, this, new BlockPos(x, scan.request.y, z));
            }
            if (++scan.index == 256) {
                scan.chunks.remove();
                scan.index = 0;
            }
            return true;
        }
    }

    private static final class Scan {
        final Request request;
        final Deque<WeakReference<Chunk>> chunks = new ArrayDeque<>();
        int index;

        Scan(WorldServer world, Request request) {
            this.request = request;
            List<Chunk> candidates = new ArrayList<>();
            for (Chunk chunk : MinecraftRuntime.loadedChunks(world)) {
                int x = MinecraftRuntime.chunkX(chunk) << 4;
                int z = MinecraftRuntime.chunkZ(chunk) << 4;
                long dx = Math.max(0, Math.max(x - request.x, request.x - (x + 15)));
                long dz = Math.max(0, Math.max(z - request.z, request.z - (z + 15)));
                if (dx * dx + dz * dz <= (long) request.radius * request.radius) {
                    candidates.add(chunk);
                }
            }
            candidates.sort(Comparator.comparingInt(chunk -> Math.abs((request.x >> 4) - MinecraftRuntime.chunkX(chunk))
                + Math.abs((request.z >> 4) - MinecraftRuntime.chunkZ(chunk))));
            for (Chunk chunk : candidates) {
                chunks.add(new WeakReference<>(chunk));
            }
        }
    }

    private static final class Request {
        final int x;
        final int y;
        final int z;
        final int radius;

        Request(BlockPos center, int radius) {
            x = MinecraftRuntime.x(center);
            y = MinecraftRuntime.y(center) - 1;
            z = MinecraftRuntime.z(center);
            this.radius = radius;
        }

        boolean includes(int blockX, int blockZ, int range) {
            long dx = blockX - x;
            long dz = blockZ - z;
            return dx * dx + dz * dz + 1 <= (long) range * range;
        }
    }
}