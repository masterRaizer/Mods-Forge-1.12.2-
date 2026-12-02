package guidetinker;

import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.AxisAlignedBB;

/** The lectern's book and the spread it is open at (Mantle numbering: -1 cover, 0 first spread). */
public class TileGuideLectern extends TileEntity {

    /** Highest spread number accepted from a client; the real book is far shorter. */
    public static final int MAX_PAGE = 4096;

    private ItemStack book = ItemStack.EMPTY;
    private int page = 0;

    public ItemStack getBook() {
        return book;
    }

    public boolean hasBook() {
        return !book.isEmpty();
    }

    public int getPage() {
        return page;
    }

    public void setBook(ItemStack stack) {
        book = stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
        if (!book.isEmpty()) {
            book.setCount(1);
        }
        page = 0;
        changed();
    }

    public void setPage(int newPage) {
        newPage = Math.max(-1, Math.min(MAX_PAGE, newPage));
        if (newPage != page) {
            page = newPage;
            changed();
        }
    }

    private void changed() {
        markDirty();
        if (world != null && !world.isRemote) {
            IBlockState state = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, state, state, 3);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        readBook(tag);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        writeBook(tag);
        return tag;
    }

    private void readBook(NBTTagCompound tag) {
        book = tag.hasKey("Book") ? new ItemStack(tag.getCompoundTag("Book")) : ItemStack.EMPTY;
        page = tag.getInteger("Page");
    }

    private void writeBook(NBTTagCompound tag) {
        if (!book.isEmpty()) {
            tag.setTag("Book", book.writeToNBT(new NBTTagCompound()));
        }
        tag.setInteger("Page", page);
    }

    @Override
    public NBTTagCompound getUpdateTag() {
        NBTTagCompound tag = super.getUpdateTag();
        writeBook(tag);
        return tag;
    }

    @Override
    public void handleUpdateTag(NBTTagCompound tag) {
        super.handleUpdateTag(tag);
        readBook(tag);
    }

    @Override
    public SPacketUpdateTileEntity getUpdatePacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeBook(tag);
        return new SPacketUpdateTileEntity(pos, 0, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity packet) {
        readBook(packet.getNbtCompound());
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        // the open book hangs a little over the block's sides
        return new AxisAlignedBB(pos.add(-1, 0, -1), pos.add(2, 2, 2));
    }
}
