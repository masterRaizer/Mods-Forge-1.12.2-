package overdrivecheck;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.CPacketPlayerDigging;
import net.minecraft.network.play.server.SPacketBlockChange;
import net.minecraft.network.play.server.SPacketChunkData;
import net.minecraft.network.play.server.SPacketMultiBlockChange;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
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
 * A virtual game client on a real server connection. It digs a netherrack tunnel in the Nether with a hammer the way
 * the 1.12.2 client does: every START_DESTROY_BLOCK packet is preceded by the client's own instant-break prediction of
 * the clicked block (the client does not predict the hammer's extra blocks with Overdrive installed). Every packet the
 * server sends back (single and multi block changes, chunk data) is applied to the client's copy of the world.
 *
 * After every server tick the client copy is compared with the server world. A block that is air for the client but
 * solid on the server is exactly the invisible obstacle that makes a player stick in mid-air or rubber-band.
 *
 * Phases: a plain 3x3 hammer, a hammer with 100000 width and height expanders (queued area mining), and both while the
 * player is airborne every third tick (the server then digs 5 times slower than the client predicted). One block in
 * each tunnel is protected by a cancelled BreakEvent. The tunnels cross the chunk border at x = 16.
 * Enable with -Dtinkersoverdrive.virtualClientProbe=true.
 */
public final class VirtualClientProbe {
    private static final int Y = 93;
    private static final int END_X = 28;
    // Negative control: run with enableGhostBlockFix=false and this property to model the stock client prediction.
    private static final boolean PREDICT_EXTRAS = Boolean.getBoolean("tinkersoverdrive.virtualClientPredictExtras");
    // Negative control with areaMineHarderBlocks=false: report ore and obsidian plugs instead of failing on them.
    private static final boolean ALLOW_PLUGS = Boolean.getBoolean("tinkersoverdrive.virtualClientAllowPlugs");

    private final MinecraftServer server;
    private final WorldServer world;
    private final FakePlayer player;
    private final Capture connection;
    private final Map<BlockPos, IBlockState> client = new HashMap<>();
    private final List<String> phases = new ArrayList<>();
    private final ItemStack plainHammer;
    private final ItemStack expandedHammer;
    private final ItemStack expandedPickaxe;
    private static final int TOOLS = 3;
    private static final int PHASES = TOOLS * 2;
    private int phase = -1;
    private int z;
    private double x;
    private int ticks;
    private int settle;
    private int digs;
    private int predictedWrong;
    private int rubberBands;
    private int worstGhosts;
    private int ghostTicks;
    private BlockPos protectedPos;
    private float phaseSpeed;
    private int denied;

    private static final class Capture extends NetHandlerPlayServer {
        final List<Packet<?>> out = new ArrayList<>();

        Capture(MinecraftServer server, EntityPlayerMP player) {
            super(server, new NetworkManager(EnumPacketDirection.CLIENTBOUND), player);
        }

        @Override
        public void func_147359_a(Packet<?> packet) {
            out.add(packet);
        }
    }

    private VirtualClientProbe(MinecraftServer server, WorldServer world, FakePlayer player, Capture connection,
                               ItemStack plainHammer, ItemStack expandedHammer, ItemStack expandedPickaxe) {
        this.server = server;
        this.world = world;
        this.player = player;
        this.connection = connection;
        this.plainHammer = plainHammer;
        this.expandedHammer = expandedHammer;
        this.expandedPickaxe = expandedPickaxe;
    }

    static void start() throws Exception {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        WorldServer overworld = server.func_71218_a(0);
        if (overworld.func_72912_H().func_82573_f() == 0L) {
            overworld.func_72912_H().func_82572_b(1L);
        }
        WorldServer nether = server.func_71218_a(-1);
        FakePlayer player = FakePlayerFactory.get(nether, new GameProfile(
            UUID.fromString("4b1a9f0e-0d6e-4d0a-9a1c-7f3e2b5c6d71"), "[VirtualClient]"));
        Capture connection = new Capture(server, player);
        player.func_71033_a(GameType.SURVIVAL);
        VirtualClientProbe probe = new VirtualClientProbe(server, nether, player, connection,
            hammer(false), hammer(true), pickaxe(100));
        MinecraftForge.EVENT_BUS.register(probe);
        System.out.println("OVERDRIVE_VIRTUAL_CLIENT_STARTED");
    }

    private static ItemStack hammer(boolean expanded) throws Exception {
        TinkersItem hammer = (TinkersItem) ForgeRegistries.ITEMS.getValue(new ResourceLocation("tconstruct", "hammer"));
        ItemStack tool = hammer.buildItem(Arrays.asList(TinkerMaterials.iron, TinkerMaterials.wood,
            TinkerMaterials.stone, TinkerMaterials.iron));
        return expanded ? expand(hammer, tool, 100000) : fast(tool);
    }

    /** A Tinkers pickaxe with the given number of width and height expanders each (the user's "100 expanders"). */
    private static ItemStack pickaxe(int expanders) throws Exception {
        TinkersItem pickaxe = (TinkersItem) ForgeRegistries.ITEMS.getValue(new ResourceLocation("tconstruct", "pickaxe"));
        ItemStack tool = pickaxe.buildItem(Arrays.asList(TinkerMaterials.iron, TinkerMaterials.wood, TinkerMaterials.stone));
        return expand(pickaxe, tool, expanders);
    }

    private static ItemStack expand(TinkersItem item, ItemStack tool, int level) throws Exception {
        {
            net.minecraft.item.Item materials = ForgeRegistries.ITEMS.getValue(new ResourceLocation("tconstruct", "materials"));
            NonNullList<ItemStack> components = NonNullList.func_191196_a();
            for (int meta : new int[] {12, 13}) {
                components.clear();
                components.add(new ItemStack(materials, 1, meta));
                tool = ToolBuilder.tryModifyTool(components, tool, true);
            }
            for (String id : new String[] {"harvestwidth", "harvestheight"}) {
                NBTTagCompound display = TinkerUtil.getModifierTag(tool, id);
                display.func_74768_a("level", level);
                NBTTagList base = TagUtil.getBaseModifiersTagList(tool);
                for (int i = 0; i < base.func_74745_c(); i++) {
                    if (id.equals(base.func_150305_b(i).func_74779_i("identifier"))) {
                        base.func_150305_b(i).func_74768_a("level", level);
                    }
                }
            }
            ToolBuilder.rebuildTool(TagUtil.getTagSafe(tool), item);
        }
        return fast(tool);
    }

    private static ItemStack fast(ItemStack tool) {
        // Instant netherrack on the ground, and still instant in the air: Haste 100000 territory.
        NBTTagCompound stats = TagUtil.getToolTag(tool);
        stats.func_74776_a("MiningSpeed", 300000f);
        stats.func_74768_a("Durability", 1000000000);
        // Obsidian needs harvest level 3 (an iron head has 2). The tunnel tests hardness, not the head's level.
        stats.func_74768_a("HarvestLevel", 4);
        return tool;
    }

    // Pick a mining speed that breaks netherrack instantly on the ground but not in the air (Forge divides by 5),
    // so the server really rejects the client's instant-break prediction on airborne ticks.
    private void calibrateAirbornePenalty(ItemStack tool) {
        BlockPos sample = new BlockPos(2, Y, z);
        IBlockState rock = world.func_180495_p(sample);
        NBTTagCompound stats = TagUtil.getToolTag(tool);
        for (float speed : new float[] {4f, 6f, 8f, 10f, 12f, 15f, 20f, 25f, 30f, 40f, 50f, 60f, 80f, 100f}) {
            stats.func_74776_a("MiningSpeed", speed);
            player.field_70122_E = true;
            float ground = rock.func_185903_a(player, world, sample);
            player.field_70122_E = false;
            float air = rock.func_185903_a(player, world, sample);
            if (ground >= 1f && air < 1f) {
                System.out.println("OVERDRIVE_VIRTUAL_CLIENT_SPEED " + speed + " ground=" + ground + " air=" + air);
                return;
            }
        }
        throw new IllegalStateException("No speed separates grounded and airborne instant mining");
    }

    private boolean airborneTick() {
        return phase >= TOOLS && ticks % 3 == 0;
    }

    private void beginPhase() {
        phase++;
        int toolIndex = phase % TOOLS;
        z = 44 + phase * 8;
        x = 1.5;
        ticks = 0;
        settle = 0;
        denied = 0;
        IBlockState rock = Blocks.field_150424_aL.func_176223_P();
        IBlockState air = Blocks.field_150350_a.func_176223_P();
        // A solid netherrack slab around the lane, open only at the start.
        // Bedrock shell first, so Nether lava around the test area cannot reach the lane. Obsidian would no longer do:
        // the hammer now mines obsidian next to netherrack.
        IBlockState shell = Blocks.field_150357_h.func_176223_P();
        for (int bx = -1; bx <= END_X + 5; bx++) {
            for (int by = Y - 2; by <= Y + 4; by++) {
                for (int bz = z - 4; bz <= z + 4; bz++) {
                    world.func_180501_a(new BlockPos(bx, by, bz), shell, 2);
                }
            }
        }
        for (int bx = 0; bx <= END_X + 3; bx++) {
            for (int by = Y - 1; by <= Y + 3; by++) {
                for (int bz = z - 3; bz <= z + 3; bz++) {
                    world.func_180501_a(new BlockPos(bx, by, bz), rock, 2);
                }
            }
        }
        // Obsidian and Nether quartz ore inside the 3x3 cross-section of the tunnel. Netherrack is clicked; these are
        // the hammer's extra blocks and used to stay behind as plugs (more than 10x harder than netherrack).
        IBlockState obsidian = Blocks.field_150343_Z.func_176223_P();
        IBlockState quartz = Blocks.field_150449_bY.func_176223_P();
        for (int bx = 4; bx <= END_X - 3; bx += 3) {
            world.func_180501_a(new BlockPos(bx, Y, z), obsidian, 2);
            world.func_180501_a(new BlockPos(bx, Y + 2, z - 1), obsidian, 2);
            world.func_180501_a(new BlockPos(bx + 1, Y + 1, z + 1), quartz, 2);
            world.func_180501_a(new BlockPos(bx + 1, Y, z - 1), obsidian, 2);
        }
        world.func_180501_a(new BlockPos(1, Y, z), air, 2);
        world.func_180501_a(new BlockPos(1, Y + 1, z), air, 2);
        // Above head height, so only the hammer's 3x3 around a clicked block can reach it.
        protectedPos = new BlockPos(12, Y + 2, z);
        player.func_70080_a(x, Y, z + 0.5, -90f, 0f);
        ItemStack tool = toolIndex == 0 ? plainHammer : toolIndex == 1 ? expandedHammer : expandedPickaxe;
        player.func_184611_a(EnumHand.MAIN_HAND, tool);
        if (phase >= TOOLS) {
            calibrateAirbornePenalty(tool);
        }
        phaseSpeed = TagUtil.getToolTag(tool).func_74760_g("MiningSpeed");
        // Join the chunk map like a logged-in player, so the server streams chunks and block changes to us.
        world.func_184164_w().func_72695_c(player);
        world.func_184164_w().func_72683_a(player);
        connection.out.clear();
        client.clear();
        for (int bx = 0; bx <= END_X + 3; bx++) {
            for (int by = Y - 1; by <= Y + 3; by++) {
                for (int bz = z - 3; bz <= z + 3; bz++) {
                    BlockPos pos = new BlockPos(bx, by, bz);
                    client.put(pos, world.func_180495_p(pos));
                }
            }
        }
        phases.add("");
    }

    @SubscribeEvent
    public void protect(BlockEvent.BreakEvent event) {
        if (event.getWorld() == world && event.getPos().equals(protectedPos)) {
            denied++;
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void clientActs(TickEvent.ServerTickEvent event) throws Exception {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        if (phase < 0) {
            beginPhase();
        }
        player.field_70122_E = !airborneTick();
        // Tool-levelling mods (Tinkers Tool Leveling in the full pack) rebuild the tool on level-up and drop the stats
        // this probe wrote into NBT. Re-assert them every tick, the probe tests desync, not the tool's real stats.
        NBTTagCompound held = TagUtil.getToolTag(player.func_184614_ca());
        held.func_74776_a("MiningSpeed", phaseSpeed);
        held.func_74768_a("HarvestLevel", 4);
        held.func_74768_a("Durability", 1000000000);
        held.func_74757_a("Broken", false);
        // A fast client clicks up to four blocks per tick, always the next block it still sees as solid.
        for (int click = 0; click < 4; click++) {
            BlockPos target = nextTarget();
            if (target == null) {
                break;
            }
            float pitch = target.func_177956_o() == Y + 1 ? -5f : 30f;
            player.func_70080_a(x, Y, z + 0.5, -90f, pitch);
            // Client side: the clicked block disappears at once (instant break prediction).
            client.put(target, Blocks.field_150350_a.func_176223_P());
            if (PREDICT_EXTRAS) {
                // Stock Tinkers client (Overdrive's fix off): the hammer's 3x3 vanishes on the client as well.
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        BlockPos extra = new BlockPos(target.func_177958_n(), target.func_177956_o() + dy, z + dz);
                        if (client.containsKey(extra) && !isAir(client.get(extra)) && extra.func_177956_o() >= Y) {
                            client.put(extra, Blocks.field_150350_a.func_176223_P());
                        }
                    }
                }
            }
            CPacketPlayerDigging packet = new CPacketPlayerDigging();
            set(packet, "field_179717_a", target);
            set(packet, "field_179716_b", EnumFacing.WEST);
            set(packet, "field_149508_e", CPacketPlayerDigging.Action.START_DESTROY_BLOCK);
            connection.func_147345_a(packet);
            digs++;
        }
    }

    private BlockPos nextTarget() {
        int feet = (int) Math.floor(x);
        for (int bx = feet + 1; bx <= Math.min(END_X, feet + 3); bx++) {
            for (int by = Y + 1; by >= Y; by--) {
                BlockPos pos = new BlockPos(bx, by, z);
                // Liquids from the surrounding Nether can flow into the tunnel; a pickaxe cannot mine them.
                if (!pos.equals(protectedPos) && !isAir(client.get(pos)) && !client.get(pos).func_185904_a().func_76224_d()) {
                    return pos;
                }
            }
        }
        return null;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void clientReceives(TickEvent.ServerTickEvent event) throws Exception {
        if (event.phase != TickEvent.Phase.END || phase < 0 || phase >= PHASES) {
            return;
        }
        for (Packet<?> packet : connection.out) {
            if (packet instanceof SPacketBlockChange) {
                apply((BlockPos) get(packet, "field_179828_a"), ((SPacketBlockChange) packet).field_148883_d);
            } else if (packet instanceof SPacketMultiBlockChange) {
                for (SPacketMultiBlockChange.BlockUpdateData data
                    : (SPacketMultiBlockChange.BlockUpdateData[]) get(packet, "field_179845_b")) {
                    apply(data.func_180090_a(), data.func_180088_c());
                }
            } else if (packet instanceof SPacketChunkData) {
                int cx = (Integer) get(packet, "field_149284_a");
                int cz = (Integer) get(packet, "field_149282_b");
                for (BlockPos pos : client.keySet()) {
                    if (pos.func_177958_n() >> 4 == cx && pos.func_177952_p() >> 4 == cz) {
                        client.put(pos, world.func_180495_p(pos));
                    }
                }
            }
        }
        connection.out.clear();

        int ghosts = 0;
        int stale = 0;
        for (Map.Entry<BlockPos, IBlockState> entry : client.entrySet()) {
            boolean clientAir = entry.getValue().func_185904_a() == net.minecraft.block.material.Material.field_151579_a;
            boolean serverAir = world.func_180495_p(entry.getKey()).func_185904_a() == net.minecraft.block.material.Material.field_151579_a;
            if (clientAir && !serverAir) {
                ghosts++;
            } else if (!clientAir && serverAir) {
                stale++;
            }
        }
        if (ghosts > 0) {
            ghostTicks++;
            worstGhosts = Math.max(worstGhosts, ghosts);
        }

        // The client walks into space it sees as free. The server snaps it back if that space is solid there.
        BlockPos feet = new BlockPos((int) Math.floor(x) + 1, Y, z);
        BlockPos head = feet.func_177984_a();
        if (feet.func_177958_n() <= END_X && passable(client.get(feet)) && passable(client.get(head))) {
            if (!passable(world.func_180495_p(feet)) || !passable(world.func_180495_p(head))) {
                rubberBands++;
            } else {
                x += 1;
            }
        }

        ticks++;
        if (ticks == 300) {
            BlockPos stuck = nextTarget();
            if (stuck != null) {
                IBlockState s = world.func_180495_p(stuck);
                System.out.println("OVERDRIVE_VIRTUAL_CLIENT_STUCK at " + stuck + " state=" + s + " strength="
                    + s.func_185903_a(player, world, stuck) + " mayMine=" + world.func_175660_a(player, stuck)
                    + " ground=" + player.field_70122_E + " held=" + player.func_184614_ca() + " pos=" + player.func_180425_c()
                    + " dist=" + player.func_174818_b(stuck));
            }
        }
        boolean done = Math.floor(x) >= END_X - 1 || ticks > 400;
        if (done) {
            settle++;
        }
        if (settle >= 20) {
            boolean protectedKept = !isAir(world.func_180495_p(protectedPos)) && !isAir(client.get(protectedPos));
            // Plugs: solid blocks left in the 3x3 tunnel cross-section the player walked through.
            int plugs = 0;
            for (int bx = 2; bx <= Math.min(END_X - 2, (int) Math.floor(x)); bx++) {
                for (int by = Y; by <= Y + 2; by++) {
                    for (int bz = z - 1; bz <= z + 1; bz++) {
                        BlockPos pos = new BlockPos(bx, by, bz);
                        IBlockState state = world.func_180495_p(pos);
                        if (!pos.equals(protectedPos) && !passable(state)) {
                            plugs++;
                        }
                    }
                }
            }
            String name = new String[] {"hammer 3x3", "hammer expanded 100000x100000", "pickaxe 100+100 expanders"}[phase % TOOLS]
                + (phase >= TOOLS ? " airborne" : " grounded");
            String line = String.format("%s: reached x=%d in %d ticks, digs=%d, ghost blocks now=%d (worst %d, ticks with ghosts %d), "
                    + "client-stale=%d, rubber-bands=%d, protected kept=%s (denied %d), ore/obsidian plugs=%d",
                name, (int) Math.floor(x), ticks, digs, ghosts, worstGhosts, ghostTicks, stale, rubberBands, protectedKept, denied,
                plugs);
            System.out.println("OVERDRIVE_VIRTUAL_CLIENT_PHASE " + line);
            phases.set(phase, line);
            if (!PREDICT_EXTRAS && (ghosts != 0 || ghostTicks != 0 || rubberBands != 0 || !protectedKept || Math.floor(x) < END_X - 1
                || (plugs != 0 && !ALLOW_PLUGS))) {
                throw new IllegalStateException("Virtual client found desync: " + line);
            }
            digs = 0;
            worstGhosts = 0;
            ghostTicks = 0;
            rubberBands = 0;
            if (phase == PHASES - 1) {
                phase = PHASES;
                MinecraftForge.EVENT_BUS.unregister(this);
                world.func_184164_w().func_72695_c(player);
                System.out.println("OVERDRIVE_VIRTUAL_CLIENT_OK no client-only air in " + PHASES + " Nether tunnels across a chunk border, "
                    + "with obsidian and quartz ore in the tunnel");
            } else {
                beginPhase();
            }
        }
    }

    private void apply(BlockPos pos, IBlockState state) {
        if (client.containsKey(pos)) {
            client.put(pos, state);
        }
    }

    private static boolean passable(IBlockState state) {
        return isAir(state) || state.func_185904_a().func_76224_d();
    }

    private static boolean isAir(IBlockState state) {
        return state.func_185904_a() == net.minecraft.block.material.Material.field_151579_a;
    }

    private static void set(Object target, String name, Object value) throws ReflectiveOperationException {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static Object get(Object target, String name) throws ReflectiveOperationException {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }
}
