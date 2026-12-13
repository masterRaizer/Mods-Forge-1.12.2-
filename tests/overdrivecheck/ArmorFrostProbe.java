package overdrivecheck;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import slimeknights.tconstruct.library.TinkerRegistry;
import slimeknights.tconstruct.library.modifiers.IModifier;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.utils.TagUtil;

public final class ArmorFrostProbe {
    private static final BlockPos NEAR = new BlockPos(515, 104, 513);
    private static final BlockPos PROTECTED = new BlockPos(529, 104, 513);
    private static final BlockPos FAR = new BlockPos(530, 104, 513);

    private final WorldServer world;
    private final Block water;
    private final Block ice;
    private int ticks;
    private int canceled;

    private ArmorFrostProbe(WorldServer world, Block water, Block ice) {
        this.world = world;
        this.water = water;
        this.ice = ice;
    }

    static void start() throws Exception {
        IModifier modifier = TinkerRegistry.getModifier("frostwalker_armor");
        if (modifier == null) {
            throw new IllegalStateException("Frost Walker modifier is missing");
        }
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        WorldServer world = (WorldServer) MinecraftServer.class.getMethod("func_71218_a", int.class).invoke(server, 0);
        Object provider = WorldServer.class.getMethod("func_72863_F").invoke(world);
        Method supply = provider.getClass().getMethod("func_186025_d", int.class, int.class);
        supply.invoke(provider, 32, 32);
        supply.invoke(provider, 33, 32);

        Block water = block("water");
        Block air = block("air");
        Block ice = block("frosted_ice");
        Method set = World.class.getMethod("func_180501_a", BlockPos.class, IBlockState.class, int.class);
        Method defaultState = Block.class.getMethod("func_176223_P");
        for (BlockPos pos : new BlockPos[] {NEAR, PROTECTED, FAR}) {
            set.invoke(world, pos, defaultState.invoke(water), 2);
            BlockPos above = (BlockPos) BlockPos.class.getMethod("func_177984_a").invoke(pos);
            set.invoke(world, above, defaultState.invoke(air), 2);
        }

        FakePlayer wearer = FakePlayerFactory.get(world, new GameProfile(
            UUID.fromString("65effdb7-0374-4637-805b-1e203c24ec9a"), "[FrostCheck]"));
        EntityPlayer.class.getMethod("func_70080_a", double.class, double.class, double.class, float.class, float.class)
            .invoke(wearer, 513.5d, 105.0d, 513.5d, 0f, 0f);
        Field grounded = net.minecraft.entity.Entity.class.getField("field_70122_E");
        grounded.setBoolean(wearer, true);
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation("conarm", "boots"));
        if (item == null) {
            throw new IllegalStateException("Construct's Armory boots are missing");
        }
        ItemStack boots = new ItemStack(item);
        ModifierNBT.IntegerNBT data = new ModifierNBT.IntegerNBT(modifier, 1, 0);
        data.level = data.current = data.max = 100000;
        NBTTagCompound tag = new NBTTagCompound();
        data.write(tag);
        NBTTagList modifiers = new NBTTagList();
        NBTTagList.class.getMethod("func_74742_a", NBTBase.class).invoke(modifiers, tag);
        TagUtil.setModifiersTagList(boots, modifiers);
        EntityPlayer.class.getMethod("func_184201_a", EntityEquipmentSlot.class, ItemStack.class)
            .invoke(wearer, EntityEquipmentSlot.FEET, boots);

        ArmorFrostProbe probe = new ArmorFrostProbe(world, water, ice);
        MinecraftForge.EVENT_BUS.register(probe);
        modifier.getClass().getMethod("onArmorTick", ItemStack.class, World.class, EntityPlayer.class)
            .invoke(modifier, boots, world, wearer);
        if (probe.at(NEAR) != ice || probe.at(FAR) != water) {
            throw new IllegalStateException("Frost Walker must freeze near water immediately and defer distant water");
        }
    }

    @SubscribeEvent
    public void protect(BlockEvent.PlaceEvent event) {
        if (event.getWorld() == world && PROTECTED.equals(event.getPos())) {
            canceled++;
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void check(TickEvent.ServerTickEvent event) throws Exception {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (at(FAR) == ice) {
            // A frozen neighbour wakes the protected source up, so vanilla may switch it to flowing_water.
            Block kept = at(PROTECTED);
            if ((kept != water && kept != block("flowing_water")) || canceled != 1) {
                throw new IllegalStateException("Frost Walker did not respect the rejected placement: protected=" + kept
                    + ", canceled=" + canceled);
            }
            MinecraftForge.EVENT_BUS.unregister(this);
            System.out.println("OVERDRIVE_FROST_QUEUE_OK level 100000 froze a loaded water source beyond the vanilla radius and kept protected water");
        } else if (++ticks > 200) {
            throw new IllegalStateException("Distant Frost Walker water never froze");
        }
    }

    private Block at(BlockPos pos) throws Exception {
        Object state = World.class.getMethod("func_180495_p", BlockPos.class).invoke(world, pos);
        return (Block) IBlockState.class.getMethod("func_177230_c").invoke(state);
    }

    private static Block block(String id) {
        return ForgeRegistries.BLOCKS.getValue(new ResourceLocation("minecraft", id));
    }
}