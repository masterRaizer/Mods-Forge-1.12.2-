package overdrive.crafting;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

public final class RecipeChoiceNetwork {
    private static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel("td_recipe_picker");

    private RecipeChoiceNetwork() {}

    public static void register() {
        CHANNEL.registerMessage(Choose.Handler.class, Choose.class, 0, Side.SERVER);
        CHANNEL.registerMessage(Confirm.Handler.class, Confirm.class, 1, Side.CLIENT);
    }

    public static void request(int windowId, ResourceLocation recipe) {
        CHANNEL.sendToServer(new Choose(windowId, recipe.toString()));
    }

    static void confirm(EntityPlayerMP player, int windowId, ResourceLocation recipe) {
        CHANNEL.sendTo(new Confirm(windowId, recipe == null ? "" : recipe.toString(), true), player);
    }

    public abstract static class Selection implements IMessage {
        int windowId;
        String id;

        Selection() {}

        Selection(int windowId, String id) {
            this.windowId = windowId;
            this.id = id;
        }

        @Override public void toBytes(ByteBuf out) {
            out.writeInt(windowId);
            ByteBufUtils.writeUTF8String(out, id);
        }

        @Override public void fromBytes(ByteBuf in) {
            windowId = in.readInt();
            id = ByteBufUtils.readUTF8String(in);
        }

        public final ResourceLocation recipe() {
            if (id == null || id.length() > 256 || !id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
                return null;
            }
            return new ResourceLocation(id);
        }
    }

    public static final class Choose extends Selection {
        public Choose() {}

        Choose(int windowId, String id) {
            super(windowId, id);
        }

        public static final class Handler implements IMessageHandler<Choose, IMessage> {
            @Override
            public IMessage onMessage(Choose choice, MessageContext context) {
                ResourceLocation recipe = choice.recipe();
                if (recipe == null) {
                    return null;
                }
                NetHandlerPlayServer connection = context.getServerHandler();
                EntityPlayerMP player = CraftingRuntime.player(connection);
                CraftingRuntime.schedule(FMLCommonHandler.instance().getWorldThread(connection), () -> {
                    boolean accepted = RecipeChoices.select(player, choice.windowId, recipe);
                    CHANNEL.sendTo(new Confirm(choice.windowId, accepted ? choice.id : "", accepted), player);
                });
                return null;
            }
        }
    }

    public static final class Confirm extends Selection {
        boolean updateChoice;

        public Confirm() {}

        Confirm(int windowId, String id, boolean updateChoice) {
            super(windowId, id);
            this.updateChoice = updateChoice;
        }

        @Override public void toBytes(ByteBuf out) {
            super.toBytes(out);
            out.writeBoolean(updateChoice);
        }

        @Override public void fromBytes(ByteBuf in) {
            super.fromBytes(in);
            updateChoice = in.readBoolean();
        }

        public static final class Handler implements IMessageHandler<Confirm, IMessage> {
            @Override public IMessage onMessage(Confirm result, MessageContext context) {
                ClientRecipeAcknowledgment.schedule(result);
                return null;
            }
        }
    }
}



