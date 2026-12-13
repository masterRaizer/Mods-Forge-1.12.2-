package overdrivecheck;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.SPacketBlockChange;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumHand;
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
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import slimeknights.tconstruct.library.events.TinkerToolEvent;

public final class GhostBlockProbe {
    private static final BlockPos TARGET = new BlockPos(15, 96, 3);

    @SubscribeEvent
    public void deny(BlockEvent.BreakEvent event) {
        if (TARGET.equals(event.getPos())) {
            event.setCanceled(true);
        }
    }

    private static final class RecordingHandler extends NetHandlerPlayServer {
        private final List<SPacketBlockChange> sent = new ArrayList<>();

        RecordingHandler(MinecraftServer server, EntityPlayerMP player) {
            super(server, new NetworkManager(EnumPacketDirection.SERVERBOUND), player);
        }

        public void func_147359_a(Packet<?> packet) {
            if (packet instanceof SPacketBlockChange) {
                sent.add((SPacketBlockChange) packet);
            }
        }
    }

    static void verify(ItemStack once, ItemStack limit, String id) throws Exception {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        WorldServer world = (WorldServer) MinecraftServer.class.getMethod("func_71218_a", int.class).invoke(server, -1);
        FakePlayer user = FakePlayerFactory.get(world, new GameProfile(
            UUID.fromString("dd37feac-2a90-4c98-9b3b-b8824ca2a4c5"), "[GhostCheck]"));
        RecordingHandler handler = new RecordingHandler(server, user);
        Block rock = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("minecraft", "netherrack"));
        IBlockState state = (IBlockState) Block.class.getMethod("func_176223_P").invoke(rock);
        World.class.getMethod("func_180501_a", BlockPos.class, IBlockState.class, int.class).invoke(world, TARGET, state, 3);
        Method equip = EntityPlayer.class.getMethod("func_184611_a", EnumHand.class, ItemStack.class);
        Class<?> runtime = Class.forName("overdrive.MinecraftRuntime");
        Method harvest = runtime.getMethod("harvest", EntityPlayerMP.class, BlockPos.class);
        GhostBlockProbe veto = new GhostBlockProbe();
        MinecraftForge.EVENT_BUS.register(veto);
        try {
            for (ItemStack tool : new ItemStack[] {once, limit}) {
                equip.invoke(user, EnumHand.MAIN_HAND, tool);
                Class<?> mining = Class.forName("overdrive.AreaMining");
                mining.getMethod("beginSelection", ItemStack.class, EntityPlayer.class).invoke(null, tool, user);
                TinkerToolEvent.ExtraBlockBreak event;
                try {
                    event = TinkerToolEvent.ExtraBlockBreak.fireEvent(tool, user, state, 3, 3, 1, -1);
                } finally {
                    mining.getMethod("endSelection").invoke(null);
                }
                int level = tool == limit ? 100000 : 1;
                int width = "harvestwidth".equals(id) ? 3 + 2 * level : 3;
                int height = "harvestheight".equals(id) ? 3 + 2 * level : 3;
                if (event.width != width || event.height != height || event.distance != level + 2) {
                    throw new IllegalStateException("Incorrect " + id + " area " + event.width + "x" + event.height
                        + ", distance=" + event.distance);
                }
                System.out.println("OVERDRIVE_AREA_OK " + id + " " + event.width + "x" + event.height + " distance=" + event.distance);
            }
            ItemStack vanilla = new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation("minecraft", "iron_pickaxe")));
            for (ItemStack tool : new ItemStack[] {limit, vanilla}) {
                equip.invoke(user, EnumHand.MAIN_HAND, tool);
                handler.sent.clear();
                boolean broke = (Boolean) harvest.invoke(null, user, TARGET);
                int expected = tool == vanilla ? 2 : 1;
                if (broke || handler.sent.size() != expected
                    || SPacketBlockChange.class.getField("field_148883_d").get(handler.sent.get(expected - 1)) != state) {
                    throw new IllegalStateException("Protection returned incorrect state or packet count " + handler.sent.size()
                        + ", expected " + expected);
                }
            }
        } finally {
            MinecraftForge.EVENT_BUS.unregister(veto);
        }
        System.out.println("OVERDRIVE_CANCEL_OK protected target confirmed, vanilla packet flow preserved");
    }
}
