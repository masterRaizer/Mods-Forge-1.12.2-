package guidetinker;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/** Client -> server: turn the book on a lectern to a spread. The client knows the book's length, the server doesn't. */
public class PacketLecternPage implements IMessage {

    private BlockPos pos;
    private int page;

    public PacketLecternPage() {
    }

    public PacketLecternPage(BlockPos pos, int page) {
        this.pos = pos;
        this.page = page;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        pos = BlockPos.fromLong(buf.readLong());
        page = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeLong(pos.toLong());
        buf.writeInt(page);
    }

    public static class Handler implements IMessageHandler<PacketLecternPage, IMessage> {
        @Override
        public IMessage onMessage(PacketLecternPage msg, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() -> {
                if (!player.world.isBlockLoaded(msg.pos) || player.getDistanceSqToCenter(msg.pos) > 64) {
                    return;
                }
                TileEntity te = player.world.getTileEntity(msg.pos);
                if (te instanceof TileGuideLectern && ((TileGuideLectern) te).hasBook()) {
                    ((TileGuideLectern) te).setPage(msg.page);
                }
            });
            return null;
        }
    }
}
