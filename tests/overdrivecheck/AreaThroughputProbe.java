package overdrivecheck;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import slimeknights.tconstruct.library.tinkering.TinkersItem;
import slimeknights.tconstruct.library.utils.TagUtil;
import slimeknights.tconstruct.library.utils.TinkerUtil;
import slimeknights.tconstruct.library.utils.ToolBuilder;
import slimeknights.tconstruct.tools.TinkerMaterials;

/**
 * Strikes a wall with a hammer that carries 100000 width and 100000 height expanders and measures the queue:
 * blocks broken, positions left, and how long each server tick took. Enable with -Dtinkersoverdrive.areaProbe=true.
 */
public final class AreaThroughputProbe {
    private static final int TICKS = Integer.getInteger("tinkersoverdrive.areaProbeTicks", 200);

    private final FakePlayer miner;
    private final WorldServer world;
    private int ticks;
    private int broken;
    private long tickStart;
    private long totalNanos;
    private long worstNanos;

    private AreaThroughputProbe(FakePlayer miner, WorldServer world) {
        this.miner = miner;
        this.world = world;
    }

    static void start() throws Exception {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        WorldServer world = (WorldServer) MinecraftServer.class.getMethod("func_71218_a", int.class).invoke(server, 0);
        Object info = World.class.getMethod("func_72912_H").invoke(world);
        if ((Long) info.getClass().getMethod("func_82573_f").invoke(info) == 0L) {
            info.getClass().getMethod("func_82572_b", long.class).invoke(info, 1L);
        }

        ItemStack hammer = expandedHammer();
        BlockPos spawn = (BlockPos) World.class.getMethod("func_175694_M").invoke(world);
        BlockPos top = (BlockPos) World.class.getMethod("func_175672_r", BlockPos.class).invoke(world, spawn);
        int x = (Integer) BlockPos.class.getMethod("func_177958_n").invoke(top);
        int y = (Integer) BlockPos.class.getMethod("func_177956_o").invoke(top);
        int z = (Integer) BlockPos.class.getMethod("func_177952_p").invoke(top);

        Method set = World.class.getMethod("func_180501_a", BlockPos.class, IBlockState.class, int.class);
        Method defaultState = Block.class.getMethod("func_176223_P");
        Object air = defaultState.invoke(block("air"));
        Object stone = defaultState.invoke(block("stone"));
        // The miner stands on y and its eyes are at y + 2.62, so the ray meets the block at y + 2.
        BlockPos origin = new BlockPos(x, y + 2, z - 2);
        set.invoke(world, new BlockPos(x, y, z), stone, 3);
        for (int dy = 1; dy <= 3; dy++) {
            set.invoke(world, new BlockPos(x, y + dy, z), air, 3);
            set.invoke(world, new BlockPos(x, y + dy, z - 1), air, 3);
        }
        set.invoke(world, origin, stone, 3);

        FakePlayer miner = FakePlayerFactory.get(world, new GameProfile(
            UUID.fromString("0c5a3a1e-6f6a-4c4e-9a2b-5d1f3c7e8a90"), "[AreaThroughput]"));
        new net.minecraft.network.NetHandlerPlayServer(server,
            new net.minecraft.network.NetworkManager(net.minecraft.network.EnumPacketDirection.SERVERBOUND), miner);
        miner.getClass().getMethod("func_71033_a", net.minecraft.world.GameType.class)
            .invoke(miner, net.minecraft.world.GameType.SURVIVAL);
        // Yaw 180 faces north (-Z); pitch 0 keeps the eye ray on the origin block.
        miner.getClass().getMethod("func_70080_a", double.class, double.class, double.class, float.class, float.class)
            .invoke(miner, x + 0.5, y + 1.0, z + 0.5, 180f, 0f);
        miner.getClass().getMethod("func_184611_a", EnumHand.class, ItemStack.class).invoke(miner, EnumHand.MAIN_HAND, hammer);

        AreaThroughputProbe probe = new AreaThroughputProbe(miner, world);
        MinecraftForge.EVENT_BUS.register(probe);
        Object success = Class.forName("overdrive.MinecraftRuntime")
            .getMethod("harvest", net.minecraft.entity.player.EntityPlayerMP.class, BlockPos.class).invoke(null, miner, origin);
        if (!Boolean.TRUE.equals(success)) {
            throw new IllegalStateException("The area probe could not break its origin block");
        }
        System.out.println("OVERDRIVE_AREA_PROBE_STARTED origin=" + origin);
    }

    private static ItemStack expandedHammer() throws Exception {
        TinkersItem hammer = (TinkersItem) ForgeRegistries.ITEMS.getValue(new ResourceLocation("tconstruct", "hammer"));
        net.minecraft.item.Item materials = ForgeRegistries.ITEMS.getValue(new ResourceLocation("tconstruct", "materials"));
        ItemStack tool = hammer.buildItem(Arrays.asList(TinkerMaterials.iron, TinkerMaterials.wood,
            TinkerMaterials.stone, TinkerMaterials.iron));
        @SuppressWarnings("unchecked")
        NonNullList<ItemStack> components = (NonNullList<ItemStack>) NonNullList.class.getMethod("func_191196_a").invoke(null);
        for (int meta : new int[] {12, 13}) {
            components.clear();
            components.add(new ItemStack(materials, 1, meta));
            tool = ToolBuilder.tryModifyTool(components, tool, true);
        }
        setLevel(tool, "harvestwidth", 100000);
        setLevel(tool, "harvestheight", 100000);
        ToolBuilder.rebuildTool(TagUtil.getTagSafe(tool), hammer);
        // The probe measures throughput, not durability. Keep the iron hammer from breaking mid-run.
        NBTTagCompound stats = TagUtil.getToolTag(tool);
        stats.getClass().getMethod("func_74768_a", String.class, int.class).invoke(stats, "Durability", 1000000000);
        return tool;
    }

    private static void setLevel(ItemStack tool, String id, int level) throws Exception {
        NBTTagCompound display = TinkerUtil.getModifierTag(tool, id);
        NBTTagList base = TagUtil.getBaseModifiersTagList(tool);
        Method count = NBTTagList.class.getMethod("func_74745_c");
        Method at = NBTTagList.class.getMethod("func_150305_b", int.class);
        Method getString = NBTTagCompound.class.getMethod("func_74779_i", String.class);
        Method setInt = NBTTagCompound.class.getMethod("func_74768_a", String.class, int.class);
        setInt.invoke(display, "level", level);
        for (int i = 0; i < (Integer) count.invoke(base); i++) {
            Object stored = at.invoke(base, i);
            if (id.equals(getString.invoke(stored, "identifier"))) {
                setInt.invoke(stored, "level", level);
            }
        }
    }

    @SubscribeEvent
    public void count(BlockEvent.BreakEvent event) {
        if (event.getPlayer() == miner) {
            broken++;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void begin(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            tickStart = System.nanoTime();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void end(TickEvent.ServerTickEvent event) throws Exception {
        if (event.phase != TickEvent.Phase.END || tickStart == 0) {
            return;
        }
        long spent = System.nanoTime() - tickStart;
        totalNanos += spent;
        worstNanos = Math.max(worstNanos, spent);
        if (++ticks < TICKS) {
            return;
        }
        MinecraftForge.EVENT_BUS.unregister(this);
        if (broken == 0) {
            throw new IllegalStateException("The 100000 x 100000 hammer queue broke nothing in " + ticks + " ticks");
        }
        System.out.printf("OVERDRIVE_AREA_THROUGHPUT_OK ticks=%d broken=%d perTick=%.1f avgTickMs=%.2f worstTickMs=%.2f%n",
            ticks, broken, broken / (double) ticks, totalNanos / 1e6 / ticks, worstNanos / 1e6);
    }

    private static Block block(String id) {
        return ForgeRegistries.BLOCKS.getValue(new ResourceLocation("minecraft", id));
    }
}
