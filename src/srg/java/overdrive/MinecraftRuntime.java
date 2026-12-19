package overdrive;

import java.util.Collection;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.play.client.CPacketPlayerDigging;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.World;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3i;
import slimeknights.tconstruct.library.tools.ToolCore;
import net.minecraft.world.chunk.Chunk;

public final class MinecraftRuntime {
    private MinecraftRuntime() {}

    public static boolean canContinue(EntityPlayerMP player, WorldServer world, ItemStack tool) {
        return player.field_70170_p == world && player.func_70089_S()
            && player.func_184614_ca() == tool;
    }

    public static boolean onGround(net.minecraft.entity.Entity entity) {
        return entity.field_70122_E;
    }

    public static boolean isMainHand(EntityPlayerMP player, ItemStack tool) {
        return player.func_184614_ca() == tool;
    }

    public static Collection<Chunk> loadedChunks(WorldServer world) {
        return world.func_72863_F().func_189548_a();
    }

    public static int chunkX(Chunk chunk) { return chunk.field_76635_g; }
    public static int chunkZ(Chunk chunk) { return chunk.field_76647_h; }
    public static int x(BlockPos pos) { return pos.func_177958_n(); }
    public static int y(BlockPos pos) { return pos.func_177956_o(); }
    public static int z(BlockPos pos) { return pos.func_177952_p(); }
    public static int height(WorldServer world) { return world.func_72800_K(); }

    public static boolean inLoadedChunk(WorldServer world, BlockPos pos) {
        return world.func_72863_F().func_73149_a(x(pos) >> 4, z(pos) >> 4)
            && world.func_175723_af().func_177746_a(pos);
    }

    public static boolean emptySection(Chunk chunk, int y) {
        if (y < 0 || y >> 4 >= chunk.func_76587_i().length) {
            return true;
        }
        net.minecraft.world.chunk.storage.ExtendedBlockStorage section = chunk.func_76587_i()[y >> 4];
        return section == Chunk.field_186036_a || section.func_76663_a();
    }

    public static boolean activeChunk(Chunk chunk) {
        // Calling getLoadedChunk cancels a pending unload. Check the original chunk without touching the provider.
        return chunk.func_177410_o() && !chunk.field_189550_d;
    }

    public static boolean mayMine(World world, EntityPlayer player, BlockPos pos) {
        return world.func_175660_a(player, pos);
    }

    public static boolean usingTinkerTool(NetHandlerPlayServer connection) {
        return connection.field_147369_b.func_184614_ca().func_77973_b() instanceof ToolCore;
    }

    public static void confirmDiggingStart(NetHandlerPlayServer connection, CPacketPlayerDigging packet) {
        if (packet.func_180762_c() != CPacketPlayerDigging.Action.START_DESTROY_BLOCK || !usingTinkerTool(connection)) {
            return;
        }
        EntityPlayerMP player = connection.field_147369_b;
        WorldServer world = player.func_71121_q();
        BlockPos pos = packet.func_179715_a();
        if (y(pos) < 0 || y(pos) >= height(world)
            || !world.func_184164_w().func_72694_a(player, x(pos) >> 4, z(pos) >> 4)
            || !world.func_72863_F().func_73149_a(x(pos) >> 4, z(pos) >> 4)) {
            return;
        }
        // The client may have predicted an instant break, while the server is still digging.
        // Resend non-air and tile data through the normal per-chunk batch without forcing a chunk load.
        if (!world.func_175623_d(pos)) {
            world.func_184164_w().func_180244_a(pos);
        }
    }

    public static net.minecraft.block.state.IBlockState state(World world, BlockPos pos) {
        return world.func_180495_p(pos);
    }

    public static net.minecraft.block.Block block(net.minecraft.block.state.IBlockState state) {
        return state.func_177230_c();
    }

    public static net.minecraft.item.Item item(ItemStack stack) {
        return stack.func_77973_b();
    }

    public static RayTraceResult findHit(ToolCore tool, World world, EntityPlayer player, BlockPos origin) {
        RayTraceResult ray = tool.func_77621_a(world, player, true);
        if (ray == null || !origin.equals(ray.func_178782_a())) {
            ray = tool.func_77621_a(world, player, false);
        }
        return ray != null && ray.field_178784_b != null && origin.equals(ray.func_178782_a()) ? ray : null;
    }

    public static int[] dimensions(RayTraceResult ray, EntityPlayer player, int width, int height, int depth) {
        EnumFacing side = ray.field_178784_b;
        Vec3i normal = side.func_176730_m();
        int nx = normal.func_177958_n();
        int ny = normal.func_177956_o();
        int nz = normal.func_177952_p();
        if (ny != 0) {
            Vec3i facing = player.func_174811_aO().func_176730_m();
            int fx = facing.func_177958_n();
            int fz = facing.func_177952_p();
            return new int[] {fx * height + fz * width, -ny * depth, fx * width + fz * height};
        }
        if (nx != 0) {
            return new int[] {-nx * depth, height, width};
        }
        return new int[] {width, height, -nz * depth};
    }

    public static BlockPos firstBlock(RayTraceResult ray, BlockPos origin, int[] dimensions) {
        Vec3i normal = ray.field_178784_b.func_176730_m();
        int startX = x(origin) + centeredOffset(dimensions[0], normal.func_177958_n(), ray.field_72307_f.field_72450_a - x(origin));
        int startY = y(origin) + centeredOffset(dimensions[1], normal.func_177956_o(), ray.field_72307_f.field_72448_b - y(origin));
        int startZ = z(origin) + centeredOffset(dimensions[2], normal.func_177952_p(), ray.field_72307_f.field_72449_c - z(origin));
        return new BlockPos(startX, startY, startZ);
    }

    private static int centeredOffset(int length, int normal, double hit) {
        if (normal != 0) {
            return 0;
        }
        int sign = Integer.signum(length);
        return -length / 2 + (length % 2 == 0 && (hit - 0.5d) * sign > 0 ? sign : 0);
    }


    public static net.minecraft.world.GameType gameType(EntityPlayerMP player) {
        return player.field_71134_c.func_73081_b();
    }

    public static void onBlockDestroyed(ItemStack stack, World world, net.minecraft.block.state.IBlockState state,
                                        BlockPos pos, EntityPlayer player) {
        stack.func_179548_a(world, state, pos, player);
    }

    public static ItemStack heldTool(net.minecraft.entity.EntityLivingBase player) {
        return player.func_184614_ca();
    }

    public static double rawAttackSpeed(EntityPlayer player) {
        return rawAttribute(player.func_110148_a(net.minecraft.entity.SharedMonsterAttributes.field_188790_f));
    }

    public static double attributeValue(net.minecraft.entity.ai.attributes.IAttributeInstance attribute) {
        return attribute.func_111126_e();
    }

    public static double rawAttribute(net.minecraft.entity.ai.attributes.IAttributeInstance attribute) {
        double base = attribute.func_111125_b();
        for (net.minecraft.entity.ai.attributes.AttributeModifier modifier : attribute.func_111130_a(0)) {
            base += modifier.func_111164_d();
        }
        double result = base;
        for (net.minecraft.entity.ai.attributes.AttributeModifier modifier : attribute.func_111130_a(1)) {
            result += base * modifier.func_111164_d();
        }
        for (net.minecraft.entity.ai.attributes.AttributeModifier modifier : attribute.func_111130_a(2)) {
            result *= 1d + modifier.func_111164_d();
        }
        return result;
    }

    public static int stackCount(ItemStack stack) { return stack.func_190916_E(); }

    public static ItemStack copyOne(ItemStack stack) {
        ItemStack copy = stack.func_77946_l();
        copy.func_190920_e(1);
        return copy;
    }

    public static int stackLimit(ItemStack stack) { return stack.func_77976_d(); }

    public static void updateStackCount(ItemStack stack, int count) {
        stack.func_190920_e(count);
    }

    public static net.minecraft.entity.Entity source(net.minecraft.util.DamageSource damage) {
        return damage.func_76346_g();
    }

    public static World world(net.minecraft.entity.Entity entity) { return entity.field_70170_p; }
    public static BlockPos position(net.minecraft.entity.Entity entity) { return entity.func_180425_c(); }
    public static ItemStack droppedStack(net.minecraft.entity.item.EntityItem drop) { return drop.func_92059_d(); }

    public static boolean hasPickupOwner(net.minecraft.entity.item.EntityItem drop) {
        return drop.func_145798_i() != null || drop.func_145800_j() != null;
    }

    public static int looting(ItemStack stack) {
        return net.minecraft.enchantment.EnchantmentHelper.func_77506_a(net.minecraft.init.Enchantments.field_185304_p, stack);
    }

    public static int fortune(ItemStack stack) {
        return net.minecraft.enchantment.EnchantmentHelper.func_77506_a(net.minecraft.init.Enchantments.field_185308_t, stack);
    }

    public static boolean empty(ItemStack stack) { return stack.func_190926_b(); }
    public static boolean doTileDrops(World world) { return world.func_82736_K().func_82766_b("doTileDrops"); }
    public static net.minecraft.world.WorldProvider provider(World world) { return world.field_73011_w; }
    public static java.util.Random random(World world) { return world.field_73012_v; }

    public static net.minecraft.item.Item droppedItem(net.minecraft.block.Block block, net.minecraft.block.state.IBlockState state,
                                                        java.util.Random random, int fortune) {
        return block.func_180660_a(state, random, fortune);
    }

    public static int droppedMetadata(net.minecraft.block.Block block, net.minecraft.block.state.IBlockState state) {
        return block.func_180651_a(state);
    }

    public static boolean hasSilkTouch(ItemStack stack) {
        return net.minecraft.enchantment.EnchantmentHelper.func_77506_a(net.minecraft.init.Enchantments.field_185306_r, stack) > 0;
    }

    public static EntityPlayerMP managerPlayer(net.minecraft.server.management.PlayerInteractionManager manager) {
        return manager.field_73090_b;
    }

    public static int readInt(net.minecraft.nbt.NBTTagCompound tag, String key) { return tag.func_74762_e(key); }
    public static float readFloat(net.minecraft.nbt.NBTTagCompound tag, String key) { return tag.func_74760_g(key); }
    public static void writeInt(net.minecraft.nbt.NBTTagCompound tag, String key, int value) { tag.func_74768_a(key, value); }
    public static void writeFloat(net.minecraft.nbt.NBTTagCompound tag, String key, float value) { tag.func_74776_a(key, value); }

    public static boolean harvest(EntityPlayerMP player, BlockPos pos) {
        return player.field_71134_c.func_180237_b(pos);
    }
}











