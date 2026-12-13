package overdrivecheck;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import net.minecraft.world.IWorldEventListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerControllerMP;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

public final class ClientProbe {
    private static final BlockPos ORIGIN = new BlockPos(15, 96, 3);
    private static final BlockPos PROTECTED = new BlockPos(14, 96, 3);
    private static final BlockPos EXTRA = new BlockPos(16, 96, 3);

    private static final BlockPos DISTANT = new BlockPos(23, 96, 3);
    private int waited;
    private boolean predicted;
    private boolean tried;
    private boolean protectedFlicker;
    private boolean sawCorrection;
    private IWorldEventListener observer;
    private boolean done;

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) throws ReflectiveOperationException {
        if (done || event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft game = (Minecraft) Minecraft.class.getMethod("func_71410_x").invoke(null);
        World world = (World) field(Minecraft.class, "field_71441_e").get(game);
        if (world == null || ((net.minecraft.world.WorldProvider) field(World.class, "field_73011_w").get(world)).getDimension() != -1 || field(Minecraft.class, "field_71439_g").get(game) == null) {
            return;
        }
        Method isAir = World.class.getMethod("func_175623_d", BlockPos.class);
        if (!predicted) {
            if (air(isAir, world, ORIGIN) || air(isAir, world, PROTECTED) || air(isAir, world, EXTRA) || air(isAir, world, DISTANT)) {
                return;
            }

            PlayerControllerMP controller = (PlayerControllerMP) field(Minecraft.class, "field_71442_b").get(game);
            if (controller == null || ++waited < 25) {
                return;
            }
            observer = (IWorldEventListener) Proxy.newProxyInstance(IWorldEventListener.class.getClassLoader(),
                new Class<?>[] {IWorldEventListener.class}, (proxy, method, args) -> {
                    if ("func_184376_a".equals(method.getName())) {
                        if (PROTECTED.equals(args[1]) && air(isAir, world, PROTECTED)) {
                            protectedFlicker = true;
                        }
                        if (ORIGIN.equals(args[1]) && !air(isAir, world, ORIGIN)) {
                            sawCorrection = true;
                        }
                    }
                    if ("equals".equals(method.getName())) {
                        return proxy == args[0];
                    }
                    if ("hashCode".equals(method.getName())) {
                        return System.identityHashCode(proxy);
                    }
                    return null;
                });
            World.class.getMethod("func_72954_a", IWorldEventListener.class).invoke(world, observer);
            predicted = true;
            waited = 0;
            Object started = PlayerControllerMP.class.getMethod("func_180511_b", BlockPos.class, EnumFacing.class)
                .invoke(controller, ORIGIN, EnumFacing.NORTH);
            if (!Boolean.TRUE.equals(started) || air(isAir, world, PROTECTED) || air(isAir, world, EXTRA) || air(isAir, world, DISTANT)) {
                throw new IllegalStateException("Client speculated an extra block or could not start the test strike");
            }
            if (!air(isAir, world, ORIGIN)) {
                throw new IllegalStateException("Missing local instant-break prediction for the origin fixture");
            }
            System.out.println("OVERDRIVE_CLIENT_NO_PREDICTION_OK");
            return;
        }

        if (!tried) {
            if (air(isAir, world, ORIGIN)) {
                if (++waited > 200) {
                    throw new IllegalStateException("Client never received the authoritative origin correction");
                }
                return;
            }
            if (air(isAir, world, EXTRA) || air(isAir, world, PROTECTED) || air(isAir, world, DISTANT)) {
                throw new IllegalStateException("The refused origin triggered collateral mining");
            }
            if (!sawCorrection) {
                throw new IllegalStateException("Origin was restored without the block-update observer firing");
            }
            System.out.println("OVERDRIVE_CLIENT_ORIGIN_RESTORED_OK");
            PlayerControllerMP controller = (PlayerControllerMP) field(Minecraft.class, "field_71442_b").get(game);
            PlayerControllerMP.class.getMethod("func_180511_b", BlockPos.class, EnumFacing.class)
                .invoke(controller, ORIGIN, EnumFacing.NORTH);
            tried = true;
            waited = 0;
            return;
        }

        if (protectedFlicker || air(isAir, world, PROTECTED)) {
            throw new IllegalStateException("The protected block disappeared from the client");
        }
        if (air(isAir, world, ORIGIN) && air(isAir, world, EXTRA) && air(isAir, world, DISTANT)) {
            Method boxes = World.class.getMethod("func_184144_a", net.minecraft.entity.Entity.class,
                net.minecraft.util.math.AxisAlignedBB.class);
            net.minecraft.util.math.AxisAlignedBB allowed = new net.minecraft.util.math.AxisAlignedBB(16.1, 96.1, 3.1, 16.9, 96.9, 3.9);
            net.minecraft.util.math.AxisAlignedBB protectedBox = new net.minecraft.util.math.AxisAlignedBB(14.1, 96.1, 3.1, 14.9, 96.9, 3.9);
            net.minecraft.util.math.AxisAlignedBB distantBox = new net.minecraft.util.math.AxisAlignedBB(23.1, 96.1, 3.1, 23.9, 96.9, 3.9);
            if (!((java.util.List<?>) boxes.invoke(world, null, distantBox)).isEmpty()
                || !((java.util.List<?>) boxes.invoke(world, null, allowed)).isEmpty()
                || ((java.util.List<?>) boxes.invoke(world, null, protectedBox)).isEmpty()) {
                throw new IllegalStateException("Client collision boxes differ from the expected block states");
            }
            World.class.getMethod("func_72848_b", IWorldEventListener.class).invoke(world, observer);
            done = true;
            System.out.println("OVERDRIVE_CLIENT_DISTANT_OK cleared collision eight blocks from the origin");
            System.out.println("OVERDRIVE_CLIENT_SYNC_OK client saw the authorized break and retained protected netherrack");
        } else if (++waited > 300) {
            throw new IllegalStateException("Client never received the expected block updates");
        }
    }

    private boolean air(Method isAir, World world, BlockPos pos) throws ReflectiveOperationException {
        return Boolean.TRUE.equals(isAir.invoke(world, pos));
    }

    private Field field(Class<?> type, String name) throws ReflectiveOperationException {
        return type.getField(name);
    }
}



