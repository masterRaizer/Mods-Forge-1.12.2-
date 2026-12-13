package overdrive;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.util.math.RayTraceResult;
import slimeknights.tconstruct.library.events.TinkerToolEvent;
import slimeknights.tconstruct.library.tools.ToolCore;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import slimeknights.tconstruct.library.utils.ToolHelper;
import slimeknights.tconstruct.tools.harvest.TinkerHarvestTools;

@Mod.EventBusSubscriber(modid = "tinkersoverdrive")
public final class AreaMining {
    private static final ThreadLocal<Selection> SELECTION = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> HARVESTING = new ThreadLocal<>();
    private static final Map<EntityPlayerMP, ArrayDeque<Job>> QUEUES = new LinkedHashMap<>();
    static boolean enabled;
    static int queueLimit;
    static int candidatesPerTick;
    static int candidatesPerPlayer;
    static int nanosPerTick;
    // 0.2.1 settings. They are read here rather than in TinkersOverdrive, so the server class owns them.
    static volatile boolean mineHarderBlocks = true;
    static boolean speedScaling = true;
    static int maxHarvestsPerPlayer = 1024;
    static long maxNanosPerTick = 20000L * 1000L;
    static int immediateRadius = 1;
    private static boolean settingsLoaded;
    // Air, out-of-range and empty-section positions cost a fraction of a harvest. They get a separate, larger budget
    // so that sparse areas (the Nether, caves, the sky above a wall) do not stall the queue.
    private static final int SCANS_PER_HARVEST = 64;
    private static final int SKIPPED = 1;
    private static final int HARVESTED = 2;
    private static final int DONE = 0;

    private AreaMining() {}

    /** Whether extra blocks may be much harder than the clicked block (ores and obsidian next to netherrack). */
    public static boolean mineHarderBlocks() {
        return mineHarderBlocks;
    }

    static synchronized void loadSettings() {
        if (settingsLoaded) {
            return;
        }
        settingsLoaded = true;
        try {
            java.io.File file = new java.io.File(net.minecraftforge.fml.common.Loader.instance().getConfigDir(), "tinkersoverdrive.cfg");
            net.minecraftforge.common.config.Configuration config = new net.minecraftforge.common.config.Configuration(file);
            config.load();
            mineHarderBlocks = config.getBoolean("areaMineHarderBlocks", "general", true,
                "Extra blocks of an area strike may be much harder than the clicked block (ores and obsidian next to "
                + "netherrack), as long as the tool can harvest them. false restores the Tinkers 10x hardness limit.");
            speedScaling = config.getBoolean("areaSpeedScaling", "general", true,
                "Mining speed (redstone, Haste) raises the per-tick area mining budget up to areaMaxBudgetMicros.");
            maxHarvestsPerPlayer = config.getInt("areaMaxHarvestsPerPlayerTick", "general", 1024, 1, 65536,
                "Upper limit of queued harvests per player and tick for a very fast tool.");
            immediateRadius = config.getInt("areaImmediateRadius", "general", 1, 0, 4,
                "Blocks this close to the clicked block are mined at once, like the stock 3x3 hammer; the rest of the "
                + "area is queued. 1 keeps the tunnel around the player free of plugs even when the queue is busy.");
            maxNanosPerTick = config.getInt("areaMaxBudgetMicros", "general", 20000, 100, 45000,
                "Upper limit of queued mining time per tick, in microseconds, for a very fast tool.") * 1000L;
            if (config.hasChanged()) {
                config.save();
            }
        } catch (RuntimeException | LinkageError error) {
            org.apache.logging.log4j.LogManager.getLogger("tinkersoverdrive")
                .error("[TinkersOverdrive] Could not read the area mining settings, using defaults", error);
        }
        org.apache.logging.log4j.LogManager.getLogger("tinkersoverdrive").info(
            "[TinkersOverdrive] Area mining: harder blocks {}, speed scaling {}, up to {} harvests and {} us per tick",
            mineHarderBlocks, speedScaling, maxHarvestsPerPlayer, maxNanosPerTick / 1000L);
    }

    @SubscribeEvent
    public static void worldLoaded(WorldEvent.Load event) {
        loadSettings();
    }

    public static boolean harvestingExtra() {
        return Boolean.TRUE.equals(HARVESTING.get());
    }

    public static void beginSelection(ItemStack stack, EntityPlayer player) {
        if (!enabled || !(player instanceof EntityPlayerMP) || !MinecraftRuntime.isMainHand((EntityPlayerMP) player, stack) || SELECTION.get() != null) {
            return;
        }

        int width = RepeatedApplicationAspect.applications(stack, "harvestwidth");
        int height = RepeatedApplicationAspect.applications(stack, "harvestheight");
        if (width > 1 || height > 1) {
            SELECTION.set(new Selection(stack, Math.max(0, width - 1), Math.max(0, height - 1)));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void extendNativeArea(TinkerToolEvent.ExtraBlockBreak event) {
        Selection selection = SELECTION.get();
        if (selection == null || selection.stack != event.itemStack) {
            return;
        }
        // ToolEvents accounts for the first expander. Its large-tool distance of three also has to grow.
        int width = selection.width;
        int height = selection.height;
        if (event.tool == TinkerHarvestTools.hammer || event.tool == TinkerHarvestTools.excavator
            || event.tool == TinkerHarvestTools.lumberAxe || event.tool == TinkerHarvestTools.scythe) {
            event.width += width * 2;
            event.height += height * 2;
            if (event.distance == 3) {
                event.distance += width + height;
            }
        } else if (event.tool == TinkerHarvestTools.mattock) {
            event.width += width + height;
            event.height += width + height;
        } else {
            event.width += width;
            event.height += height;
        }
    }

    public static void endSelection() {
        SELECTION.remove();
    }

    public static boolean select(ItemStack stack, World world, EntityPlayer player, BlockPos origin,
                                 int width, int height, int depth, int distance) {
        Selection selection = SELECTION.get();
        if (selection == null || !(world instanceof WorldServer) || !(player instanceof EntityPlayerMP)) {
            return false;
        }

        loadSettings();
        WorldServer server = (WorldServer) world;
        if (!MinecraftRuntime.inLoadedChunk(server, origin)) {
            return true;
        }

        IBlockState reference = MinecraftRuntime.state(server, origin);
        if (MinecraftRuntime.block(reference).isAir(reference, world, origin)
            || !ToolHelper.isToolEffective2(stack, reference)) {
            return true;
        }

        if (!(MinecraftRuntime.item(stack) instanceof ToolCore)) {
            return true;
        }
        ToolCore tool = (ToolCore) MinecraftRuntime.item(stack);
        RayTraceResult ray = MinecraftRuntime.findHit(tool, world, player, origin);
        if (ray == null) {
            return true;
        }

        TinkerToolEvent.ExtraBlockBreak event = TinkerToolEvent.ExtraBlockBreak.fireEvent(stack, player,
            reference, width, height, depth, distance);
        if (event.isCanceled() || event.width <= 0 || event.height <= 0 || event.depth <= 0) {
            return true;
        }

        int[] dimensions = MinecraftRuntime.dimensions(ray, player, event.width, event.height, event.depth);
        BlockPos start = MinecraftRuntime.firstBlock(ray, origin, dimensions);
        Job job = new Job(stack, server, origin, reference, start, dimensions[0], dimensions[1], dimensions[2],
            event.distance, ForgeHooks.blockStrength(reference, player, world, origin),
            speedFactor(reference, player, world, origin));
        ArrayDeque<Job> jobs = QUEUES.computeIfAbsent((EntityPlayerMP) player, ignored -> new ArrayDeque<>());
        if (jobs.size() >= queueLimit) {
            // Prioritize the new strike over unfinished distant work, without shrinking the new area.
            jobs.removeFirst();
        }
        jobs.addLast(job);
        // The blocks right around the clicked one go at once, so a fast player never runs into what the queue has
        // not reached yet (or dropped for a newer strike).
        job.mineImmediate((EntityPlayerMP) player, immediateRadius);
        return true;
    }

    /**
     * How many times faster than an instant break the tool digs the clicked block: the share of the block broken per
     * tick. Redstone (Haste modifier), the Haste effect and efficiency all raise it. Jumping or swimming at the moment
     * of the strike does not lower the budget of the whole queued area.
     */
    static float speedFactor(IBlockState reference, EntityPlayer player, World world, BlockPos origin) {
        float strength = ForgeHooks.blockStrength(reference, player, world, origin);
        if (!MinecraftRuntime.onGround(player)) {
            strength *= 5f;
        }
        if (Float.isNaN(strength) || strength < 1f) {
            return 1f;
        }
        return Math.min(strength, 1e6f);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || QUEUES.isEmpty()) {
            return;
        }
        long start = System.nanoTime();
        // The whole tick gets the largest budget any active job earned with its tool speed, at least the base budget.
        long tickNanos = nanosPerTick;
        int remaining = candidatesPerTick;
        for (ArrayDeque<Job> jobs : QUEUES.values()) {
            Job first = jobs.peekFirst();
            if (first != null) {
                tickNanos = Math.max(tickNanos, first.nanosBudget);
                remaining = Math.max(remaining, first.harvestBudget);
            }
        }
        long scans = (long) remaining * SCANS_PER_HARVEST;
        // A harvest event can synchronously switch dimensions, log out a player, or clear a queue.
        for (EntityPlayerMP player : new ArrayList<>(QUEUES.keySet())) {
            if (remaining <= 0 || scans <= 0 || System.nanoTime() - start >= tickNanos) {
                break;
            }
            ArrayDeque<Job> jobs = QUEUES.get(player);
            if (jobs == null) {
                continue;
            }

            Job job = jobs.getFirst();
            int harvests = Math.min(remaining, job.harvestBudget);
            long playerScans = Math.min(scans, (long) job.harvestBudget * SCANS_PER_HARVEST);
            long playerNanos = Math.min(tickNanos, job.nanosBudget);
            long playerStart = System.nanoTime();
            boolean checkClock = true;
            while (harvests > 0 && playerScans > 0) {
                // Read the clock after every harvest and every 16 cheap skips. Skips cost less than the clock read.
                if (checkClock || (playerScans & 15) == 0) {
                    long now = System.nanoTime();
                    if (now - start >= tickNanos || now - playerStart >= playerNanos) {
                        break;
                    }
                }
                playerScans--;
                scans--;
                int result = job.next(player);
                checkClock = result == HARVESTED;
                if (checkClock) {
                    harvests--;
                    remaining--;
                }
                if (jobs.peekFirst() != job || QUEUES.get(player) != jobs) {
                    break;
                }
                if (result == DONE) {
                    jobs.removeFirst();
                    break;
                }
            }

            if (QUEUES.remove(player, jobs) && !jobs.isEmpty()) {
                QUEUES.put(player, jobs);
            }
        }
    }

    @SubscribeEvent
    public static void worldUnloaded(WorldEvent.Unload event) {
        if (event.getWorld() instanceof WorldServer) {
            QUEUES.values().removeIf(jobs -> jobs.getFirst().world == event.getWorld());
        }
    }

    @SubscribeEvent
    public static void disconnect(PlayerEvent.PlayerLoggedOutEvent event) {
        QUEUES.remove(event.player);
    }

    @SubscribeEvent
    public static void dimensionChanged(PlayerEvent.PlayerChangedDimensionEvent event) {
        QUEUES.remove(event.player);
    }

    private static final class Selection {
        final ItemStack stack;
        final int width;
        final int height;

        Selection(ItemStack stack, int width, int height) {
            this.stack = stack;
            this.width = width;
            this.height = height;
        }
    }

    private static final class Job {
        final ItemStack stack;
        final WorldServer world;
        final BlockPos origin;
        final IBlockState reference;
        final int distance;
        final float referenceStrength;
        final int harvestBudget;
        final long nanosBudget;
        final ArrayDeque<Region> regions = new ArrayDeque<>();
        final int boxMinX;
        final int boxMaxX;
        final int boxMinY;
        final int boxMaxY;
        final int boxMinZ;
        final int boxMaxZ;
        boolean checkedOrigin;

        Job(ItemStack stack, WorldServer world, BlockPos origin, IBlockState reference, BlockPos start,
            int x, int y, int z, int distance, float referenceStrength, float speed) {
            this.stack = stack;
            if (speedScaling && speed > 1f) {
                // A tool that breaks the clicked block N times over in one tick gets N times the base budget.
                this.harvestBudget = (int) Math.min(Math.max(candidatesPerPlayer, maxHarvestsPerPlayer),
                    Math.max(candidatesPerPlayer, (double) candidatesPerPlayer * speed));
                this.nanosBudget = (long) Math.min(Math.max(nanosPerTick, maxNanosPerTick), (double) nanosPerTick * speed);
            } else {
                this.harvestBudget = candidatesPerPlayer;
                this.nanosBudget = nanosPerTick;
            }
            this.world = world;
            this.origin = origin;
            this.reference = reference;
            this.distance = distance;
            this.referenceStrength = referenceStrength;

            int fromX = MinecraftRuntime.x(start);
            int fromY = MinecraftRuntime.y(start);
            int fromZ = MinecraftRuntime.z(start);
            int toX = fromX + x - Integer.signum(x);
            int toY = fromY + y - Integer.signum(y);
            int toZ = fromZ + z - Integer.signum(z);
            int minY = Math.max(0, Math.min(fromY, toY));
            int maxY = Math.min(MinecraftRuntime.height(world) - 1, Math.max(fromY, toY));
            boxMinX = Math.min(fromX, toX);
            boxMaxX = Math.max(fromX, toX);
            boxMinY = minY;
            boxMaxY = maxY;
            boxMinZ = Math.min(fromZ, toZ);
            boxMaxZ = Math.max(fromZ, toZ);
            List<Region> footprint = new ArrayList<>();
            for (Chunk chunk : MinecraftRuntime.loadedChunks(world)) {
                if (!MinecraftRuntime.activeChunk(chunk)) {
                    continue;
                }
                int chunkX = MinecraftRuntime.chunkX(chunk) << 4;
                int chunkZ = MinecraftRuntime.chunkZ(chunk) << 4;
                int minX = Math.max(chunkX, Math.min(fromX, toX));
                int maxX = Math.min(chunkX + 15, Math.max(fromX, toX));
                int minZ = Math.max(chunkZ, Math.min(fromZ, toZ));
                int maxZ = Math.min(chunkZ + 15, Math.max(fromZ, toZ));
                if (minX <= maxX && minY <= maxY && minZ <= maxZ) {
                    footprint.add(new Region(chunk, minX, maxX, minY, maxY, minZ, maxZ, MinecraftRuntime.y(origin)));
                }
            }
            final int originChunkX = MinecraftRuntime.x(origin) >> 4;
            final int originChunkZ = MinecraftRuntime.z(origin) >> 4;
            footprint.sort(Comparator.comparingInt(region -> Math.abs(region.chunkX - originChunkX)
                + Math.abs(region.chunkZ - originChunkZ)));
            regions.addAll(footprint);
        }

        int next(EntityPlayerMP player) {
            if (!MinecraftRuntime.canContinue(player, world, stack) || ToolHelper.isBroken(stack)) {
                return DONE;
            }
            if (!checkedOrigin) {
                checkedOrigin = true;
                if (!MinecraftRuntime.inLoadedChunk(world, origin) || MinecraftRuntime.state(world, origin) == reference) {
                    return DONE;
                }
            }
            Region region = regions.peek();
            if (region == null) {
                return DONE;
            }
            Chunk original = region.chunk.get();
            if (original == null || !MinecraftRuntime.activeChunk(original)) {
                regions.remove();
                return SKIPPED;
            }

            BlockPos pos = region.next(original);
            if (pos == null) {
                regions.remove();
            } else if (withinDistance(pos) && !origin.equals(pos) && MinecraftRuntime.inLoadedChunk(world, pos)) {
                return mine(player, pos) ? HARVESTED : SKIPPED;
            }
            return SKIPPED;
        }

        void mineImmediate(EntityPlayerMP player, int radius) {
            if (radius <= 0) {
                return;
            }
            int ox = MinecraftRuntime.x(origin);
            int oy = MinecraftRuntime.y(origin);
            int oz = MinecraftRuntime.z(origin);
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        int px = ox + dx;
                        int py = oy + dy;
                        int pz = oz + dz;
                        if ((dx | dy | dz) == 0 || px < boxMinX || px > boxMaxX || py < boxMinY || py > boxMaxY
                            || pz < boxMinZ || pz > boxMaxZ) {
                            continue;
                        }
                        if (!MinecraftRuntime.canContinue(player, world, stack) || ToolHelper.isBroken(stack)) {
                            return;
                        }
                        BlockPos pos = new BlockPos(px, py, pz);
                        if (withinDistance(pos) && MinecraftRuntime.inLoadedChunk(world, pos)) {
                            mine(player, pos);
                        }
                    }
                }
            }
        }

        private boolean withinDistance(BlockPos pos) {
            return distance <= 0 || Math.abs(MinecraftRuntime.x(pos) - MinecraftRuntime.x(origin))
                + Math.abs(MinecraftRuntime.y(pos) - MinecraftRuntime.y(origin))
                + Math.abs(MinecraftRuntime.z(pos) - MinecraftRuntime.z(origin)) <= distance;
        }

        /** Returns true when the position cost a real harvest attempt. */
        private boolean mine(EntityPlayerMP player, BlockPos pos) {
            IBlockState target = MinecraftRuntime.state(world, pos);
            if (MinecraftRuntime.block(target).isAir(target, world, pos)) {
                return false;
            }
            if (!MinecraftRuntime.mayMine(world, player, pos) || !ToolHelper.isToolEffective2(stack, target)
                || !ForgeHooks.canHarvestBlock(MinecraftRuntime.block(target), player, world, pos)) {
                return false;
            }

            float strength = ForgeHooks.blockStrength(target, player, world, pos);
            // Unbreakable blocks report zero. The Tinkers 10x hardness ratio left ores and obsidian as plugs in a
            // netherrack tunnel; with areaMineHarderBlocks the harvest checks above decide instead.
            if (strength <= 0 || (!mineHarderBlocks && referenceStrength / strength > 10f)) {
                return false;
            }

            HARVESTING.set(true);
            try {
                boolean sheared = MinecraftRuntime.item(stack) instanceof slimeknights.tconstruct.tools.tools.Scythe
                    && MinecraftRuntime.hasSilkTouch(stack) && ExtraHarvest.tryShear(stack, world, player, pos);
                if (!sheared) {
                    MinecraftRuntime.harvest(player, pos);
                }
            } finally {
                HARVESTING.remove();
            }
            return true;
        }
    }

    private static final class Region {
        final WeakReference<Chunk> chunk;
        final int chunkX;
        final int chunkZ;
        final int minX;
        final int maxX;
        final int minZ;
        final int maxZ;
        final int minY;
        final int maxY;
        int nextUp;
        int nextDown;
        boolean ascending = true;
        int x;
        int y;
        int z;

        Region(Chunk chunk, int minX, int maxX, int minY, int maxY, int minZ, int maxZ, int originY) {
            this.chunk = new WeakReference<>(chunk);
            this.chunkX = MinecraftRuntime.chunkX(chunk);
            this.chunkZ = MinecraftRuntime.chunkZ(chunk);
            this.minX = minX;
            this.maxX = maxX;
            this.minZ = minZ;
            this.maxZ = maxZ;
            this.minY = minY;
            this.maxY = maxY;
            this.x = minX;
            this.y = Math.max(minY, Math.min(originY, maxY));
            this.nextUp = y + 1;
            this.nextDown = y - 1;
            this.z = minZ;
        }

        BlockPos next(Chunk chunk) {
            // Skip whole layers of a 16-block section that holds no blocks at all. Each check reads one array slot.
            while (y <= maxY && x == minX && z == minZ && MinecraftRuntime.emptySection(chunk, y)) {
                nextLayer();
            }
            if (y > maxY) {
                return null;
            }
            BlockPos pos = new BlockPos(x, y, z);
            if (++x > maxX) {
                x = minX;
                if (++z > maxZ) {
                    nextLayer();
                }
            }
            return pos;
        }

        private void nextLayer() {
            x = minX;
            z = minZ;
            if (nextUp <= maxY && (ascending || nextDown < minY)) {
                y = nextUp++;
            } else if (nextDown >= minY) {
                y = nextDown--;
            } else {
                y = maxY + 1;
            }
            ascending = !ascending;
        }
    }
}






