package com.boombox.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

/** A typed NBT message; subclasses fix the direction. */
public abstract class MsgNbt implements IMessage {
    public String type = "";
    public NBTTagCompound tag = new NBTTagCompound();

    protected MsgNbt() {}

    protected MsgNbt(String type, NBTTagCompound tag) {
        this.type = type;
        this.tag = tag;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        type = ByteBufUtils.readUTF8String(buf);
        NBTTagCompound t = ByteBufUtils.readTag(buf);
        tag = t == null ? new NBTTagCompound() : t;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeUTF8String(buf, type);
        ByteBufUtils.writeTag(buf, tag);
    }

    public static final class ToServer extends MsgNbt {
        public ToServer() {}

        public ToServer(String type, NBTTagCompound tag) {
            super(type, tag);
        }
    }

    public static final class ToClient extends MsgNbt {
        public ToClient() {}

        public ToClient(String type, NBTTagCompound tag) {
            super(type, tag);
        }
    }
}
