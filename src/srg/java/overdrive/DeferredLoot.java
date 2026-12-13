package overdrive;

import java.util.ArrayDeque;
import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;

public final class DeferredLoot extends WorldSavedData {
    private final ArrayDeque<Drop> drops = new ArrayDeque<>();

    public DeferredLoot(String name) {
        super(name);
    }

    public static DeferredLoot get(WorldServer world, int dimension, boolean create) {
        MapStorage storage = world.func_175693_T();
        String id = "tinkersoverdrive_loot_" + dimension;
        DeferredLoot queue = (DeferredLoot) storage.func_75742_a(DeferredLoot.class, id);
        if (queue == null && create) {
            queue = new DeferredLoot(id);
            storage.func_75745_a(id, queue);
        }
        return queue;
    }

    public void add(BlockPos pos, ItemStack stack) {
        int count = stack.func_190916_E();
        if (count <= 0) {
            return;
        }
        Drop last = drops.peekLast();
        if (last != null && last.item != null && last.pos.equals(pos) && ItemStack.func_179545_c(last.item, stack)
            && ItemStack.func_77970_a(last.item, stack) && last.count <= Long.MAX_VALUE - count) {
            last.count += count;
        } else {
            ItemStack item = stack.func_77946_l();
            item.func_190920_e(1);
            drops.addLast(new Drop(pos, item, count));
        }
        func_76185_a();
    }

    public void addExperience(BlockPos pos, int amount) {
        Drop last = drops.peekLast();
        if (last != null && last.item == null && last.pos.equals(pos) && last.count <= Long.MAX_VALUE - amount) {
            last.count += amount;
        } else {
            drops.addLast(new Drop(pos, null, amount));
        }
        func_76185_a();
    }

    public void drain(WorldServer world, int stackBudget) {
        int scans = Math.min(drops.size(), stackBudget * 8);
        while (!drops.isEmpty() && stackBudget > 0 && scans-- > 0) {
            Drop drop = drops.removeFirst();
            if (MinecraftRuntime.inLoadedChunk(world, drop.pos)) {
                drop.count -= deliver(world, drop);
                stackBudget--;
                func_76185_a();
            }
            if (drop.count > 0) {
                drops.addLast(drop);
                if (scans < 1 && stackBudget > 0 && drops.size() == 1
                    && MinecraftRuntime.inLoadedChunk(world, drop.pos)) {
                    scans = stackBudget;
                }
            }
        }
    }

    private static int deliver(WorldServer world, Drop drop) {
        if (drop.item == null) {
            int amount = net.minecraft.entity.item.EntityXPOrb.func_70527_a((int) Math.min(Integer.MAX_VALUE, drop.count));
            world.func_72838_d(new net.minecraft.entity.item.EntityXPOrb(world, MinecraftRuntime.x(drop.pos) + 0.5,
                MinecraftRuntime.y(drop.pos) + 0.5, MinecraftRuntime.z(drop.pos) + 0.5, amount));
            return amount;
        }

        int amount = (int) Math.min(drop.count, Math.max(1, drop.item.func_77976_d()));
        ItemStack stack = drop.item.func_77946_l();
        stack.func_190920_e(amount);
        Block.func_180635_a(world, drop.pos, stack);
        return amount;
    }

    @Override
    public void func_76184_a(NBTTagCompound tag) {
        drops.clear();
        NBTTagList list = tag.func_150295_c("Items", 10);
        for (int i = 0; i < list.func_74745_c(); i++) {
            NBTTagCompound entry = list.func_150305_b(i);
            ItemStack stack = new ItemStack(entry.func_74775_l("Item"));
            long amount = entry.func_74763_f("Amount");
            if (amount > 0 && entry.func_74767_n("Experience")) {
                drops.addLast(new Drop(BlockPos.func_177969_a(entry.func_74763_f("Place")), null, amount));
            } else if (amount > 0 && !stack.func_190926_b()) {
                drops.addLast(new Drop(BlockPos.func_177969_a(entry.func_74763_f("Place")), stack, amount));
            }
        }
    }

    @Override
    public NBTTagCompound func_189551_b(NBTTagCompound tag) {
        NBTTagList list = new NBTTagList();
        for (Drop drop : drops) {
            NBTTagCompound entry = new NBTTagCompound();
            entry.func_74772_a("Place", drop.pos.func_177986_g());
            entry.func_74772_a("Amount", drop.count);
            if (drop.item == null) {
                entry.func_74757_a("Experience", true);
            } else {
                entry.func_74782_a("Item", drop.item.func_77955_b(new NBTTagCompound()));
            }
            list.func_74742_a(entry);
        }
        tag.func_74782_a("Items", list);
        return tag;
    }

    private static final class Drop {
        final BlockPos pos;
        final ItemStack item;
        long count;

        Drop(BlockPos pos, ItemStack item, long count) {
            this.pos = pos;
            this.item = item;
            this.count = count;
        }
    }
}






