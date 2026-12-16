package com.boombox.net;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

/** A piece of a file sent from the server to a client. */
public final class MsgData implements IMessage {
    public static final byte TRACK = 0;
    public static final byte COVER = 1;
    /** The server cannot provide the file. */
    public static final byte MISSING = 2;

    public byte kind;
    public String id = "";
    public String rev = "";
    public int offset;
    public int total;
    public byte[] data = new byte[0];

    public MsgData() {}

    public MsgData(byte kind, String id, String rev, int offset, int total, byte[] data) {
        this.kind = kind;
        this.id = id;
        this.rev = rev;
        this.offset = offset;
        this.total = total;
        this.data = data;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        kind = buf.readByte();
        id = ByteBufUtils.readUTF8String(buf);
        rev = ByteBufUtils.readUTF8String(buf);
        offset = buf.readInt();
        total = buf.readInt();
        int n = buf.readInt();
        if (n < 0 || n > 1 << 20) throw new IllegalArgumentException("bad chunk size " + n);
        data = new byte[n];
        buf.readBytes(data);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(kind);
        ByteBufUtils.writeUTF8String(buf, id);
        ByteBufUtils.writeUTF8String(buf, rev);
        buf.writeInt(offset);
        buf.writeInt(total);
        buf.writeInt(data.length);
        buf.writeBytes(data);
    }
}
