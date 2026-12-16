package com.boombox.common;

import com.boombox.Boombox;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.GameRegistry;

@Mod.EventBusSubscriber(modid = Boombox.MODID)
public final class Registration {
    public static BlockBoombox BLOCK;
    public static ItemBoombox ITEM;

    private Registration() {}

    @SubscribeEvent
    public static void blocks(RegistryEvent.Register<Block> e) {
        BLOCK = new BlockBoombox();
        e.getRegistry().register(BLOCK);
        GameRegistry.registerTileEntity(TileBoombox.class, new ResourceLocation(Boombox.MODID, "boombox"));
    }

    @SubscribeEvent
    public static void items(RegistryEvent.Register<Item> e) {
        ITEM = new ItemBoombox(BLOCK);
        e.getRegistry().register(ITEM);
    }
}
