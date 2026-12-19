package overdrivecheck;

import java.util.Arrays;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import slimeknights.tconstruct.library.utils.TagUtil;
import slimeknights.tconstruct.library.utils.TinkerUtil;
import slimeknights.tconstruct.library.utils.ToolBuilder;
import slimeknights.tconstruct.library.utils.ToolHelper;
import slimeknights.tconstruct.tools.TinkerMaterials;
import slimeknights.tconstruct.library.tinkering.TinkersItem;

@Mod(modid = "overdrivecheck", name = "Overdrive check", version = "1",
     dependencies = "required-after:tinkersoverdrive")
public class Checks {
    private ItemStack networkHammer;
    private static final net.minecraft.util.math.BlockPos DISTANT = new net.minecraft.util.math.BlockPos(23, 96, 3);
    @Mod.EventHandler
    public void preInit(net.minecraftforge.fml.common.event.FMLPreInitializationEvent event) {
        net.minecraftforge.common.ForgeChunkManager.setForcedChunkLoadingCallback(this, (tickets, world) -> {});
        if (Boolean.getBoolean("tinkersoverdrive.localProbe")) {
            try {
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(Class.forName("overdrivecheck.ClientProbe").newInstance());
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
        }
    }

    @Mod.EventHandler
    public void run(FMLServerStartedEvent event) throws Exception {
        if (Boolean.getBoolean("tinkersoverdrive.recipeProbeServer")) {
            return;
        }
        if (Boolean.getBoolean("tinkersoverdrive.networkProbeServer")) {
            networkHammer = checkExpanders();
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(this);
            return;
        }
        ResourceLocation crystalId = new ResourceLocation("tinkersoverdrive", "lava_crystal");
        if (ForgeRegistries.RECIPES.getValue(crystalId) == null) {
            throw new IllegalStateException("Lava Crystal recipe missing");
        }
        if (ForgeRegistries.RECIPES.getValue(new ResourceLocation("tconstruct", "common/firewood/firewood")) == null) {
            throw new IllegalStateException("Original Firewood recipe missing");
        }
        ItemStack pick = ((TinkersItem) ForgeRegistries.ITEMS.getValue(new ResourceLocation("tconstruct", "pickaxe"))).buildItem(Arrays.asList(TinkerMaterials.iron, TinkerMaterials.wood, TinkerMaterials.stone));
        @SuppressWarnings("unchecked")
        NonNullList<ItemStack> ingredients = (NonNullList<ItemStack>) NonNullList.class.getMethod("func_191196_a").invoke(null);
        net.minecraft.item.Item crystalItem = ForgeRegistries.ITEMS.getValue(crystalId);
        if (crystalItem.func_77640_w() != slimeknights.tconstruct.library.TinkerRegistry.tabGeneral) {
            throw new IllegalStateException("Lava Crystal is not in the Tinkers creative tab, JEI cannot list it");
        }
        System.out.println("OVERDRIVE_CRYSTAL_TAB_OK Lava Crystal in the Tinkers General tab");
        String crystalKey = new ItemStack(crystalItem).func_77977_a();
        if (!"item.tinkersoverdrive.lava_crystal".equals(crystalKey)) {
            throw new IllegalStateException("Lava Crystal stack name key is " + crystalKey + ", JEI search cannot find it");
        }
        System.out.println("OVERDRIVE_CRYSTAL_NAME_OK " + crystalKey);
        HiddenItemsProbe.report();
        ingredients.add(new ItemStack(crystalItem));
        ItemStack result = ToolBuilder.tryModifyTool(ingredients, pick, true);
        if (!TinkerUtil.hasTrait(TagUtil.getTagSafe(result), "autosmelt")) {
            throw new IllegalStateException("Autosmelt missing from the resulting pickaxe");
        }
        if (Boolean.getBoolean("tinkersoverdrive.expectFreeSlots")) {
            // Default configuration: upgrades cost no free modifier slots.
            if (ToolHelper.getFreeModifiers(result) != ToolHelper.getFreeModifiers(pick)) {
                throw new IllegalStateException("Free-slot mode still consumed a slot");
            }
            ItemStack filled = result;
            for (int i = 0; i < 20; i++) {
                filled = ToolBuilder.tryModifyTool(ingredients("redstone", 64), filled, true);
            }
            System.out.println("OVERDRIVE_FREE_SLOTS_OK crystal and 20 haste upgrades kept " + ToolHelper.getFreeModifiers(filled)
                + " free slots");
            return;
        }
        if (ToolHelper.getFreeModifiers(result) != ToolHelper.getFreeModifiers(pick) - 1) {
            throw new IllegalStateException("Crystal did not consume exactly one slot");
        }
        System.out.println("OVERDRIVE_SMOKE_OK crystal, firewood, modifier trait, slot");
        checkGrid(crystalId, new String[] {"blaze_rod", "fire_charge", "blaze_rod", "fire_charge", "lava_bucket",
            "fire_charge", "blaze_rod", "fire_charge", "blaze_rod"}, crystalId);
        ResourceLocation planks = new ResourceLocation("tinkersoverdrive", "lavawood_planks");
        if (!ForgeRegistries.RECIPES.containsKey(planks)) {
            planks = new ResourceLocation("tconstruct", "tools/lavawood");
        }
        checkGrid(planks, new String[] {null, "planks", null, "planks", "lava_bucket", "planks",
            null, "planks", null}, new ResourceLocation("tconstruct", "firewood"));
        checkSmelting(result);
        checkScaling();
        checkExtendedLuck();
        checkDeferredFortune();
        checkExperienceWhenAvailable();
        ItemStack expandedHammer = checkExpanders();
        for (int meta = 1; meta <= 4; meta++) {
            checkSlotKit(pick, ingredients, meta);
        }
        System.out.println("OVERDRIVE_LIMIT_OK all four kits, levels 1, 100, 1000, 10000, 99999, 100000");
        checkMaterialScaling(pick, ingredients);
        checkArmorScaling();
        if (Boolean.getBoolean("tinkersoverdrive.combatProbe")) {
            ModifierCombatProbe.verify();
        }
        if (Boolean.getBoolean("tinkersoverdrive.frostProbe")) {
            ArmorFrostProbe.start();
        }
        if (Boolean.getBoolean("tinkersoverdrive.fakeNetherProbe")) {
            startNetherProbe(expandedHammer);
        }
        CraftingProbe.verify();
        if (Boolean.getBoolean("tinkersoverdrive.virtualClientProbe")) {
            VirtualClientProbe.start();
        }
        if (Boolean.getBoolean("tinkersoverdrive.areaProbe")) {
            AreaThroughputProbe.start();
        }
        System.out.println("OVERDRIVE_CORE_CHECKS_OK");
    }

    @net.minecraftforge.fml.common.eventhandler.SubscribeEvent
    public void onLogin(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent event) throws Exception {
        if (!(event.player instanceof net.minecraft.entity.player.EntityPlayerMP) || networkHammer == null) {
            return;
        }

        net.minecraft.entity.player.EntityPlayerMP player = (net.minecraft.entity.player.EntityPlayerMP) event.player;
        if (!"OverdriveProbe".equals(((com.mojang.authlib.GameProfile) player.getClass().getMethod("func_146103_bH").invoke(player)).getName())) {
            return;
        }
        int dimension = net.minecraft.entity.Entity.class.getField("field_71093_bK").getInt(player);
        if (dimension != -1) {
            player.changeDimension(-1, (destination, entity, yaw) -> {});
        }
        net.minecraft.world.WorldServer world = (net.minecraft.world.WorldServer) player.getClass()
            .getMethod("func_71121_q").invoke(player);

        net.minecraft.util.math.BlockPos origin = new net.minecraft.util.math.BlockPos(15, 96, 3);
        net.minecraft.util.math.BlockPos protectedPosition = new net.minecraft.util.math.BlockPos(14, 96, 3);
        net.minecraft.util.math.BlockPos crossChunk = new net.minecraft.util.math.BlockPos(16, 96, 3);
        java.lang.reflect.Method put = net.minecraft.world.World.class.getMethod("func_180501_a",
            net.minecraft.util.math.BlockPos.class, net.minecraft.block.state.IBlockState.class, int.class);
        net.minecraft.block.Block air = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("minecraft", "air"));
        net.minecraft.block.Block rock = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("minecraft", "netherrack"));
        java.lang.reflect.Method defaultState = net.minecraft.block.Block.class.getMethod("func_176223_P");
        for (int z = 0; z < 3; z++) {
            for (int y = 93; y <= 97; y++) {
                put.invoke(world, new net.minecraft.util.math.BlockPos(15, y, z), defaultState.invoke(air), 3);
            }
            put.invoke(world, new net.minecraft.util.math.BlockPos(15, 93, z), defaultState.invoke(rock), 3);
        }
        for (net.minecraft.util.math.BlockPos pos : Arrays.asList(origin, protectedPosition, crossChunk, DISTANT)) {
            put.invoke(world, pos, defaultState.invoke(rock), 3);
        }

        seedMiningSpeed(networkHammer, 100000);
        System.out.println("OVERDRIVE_NETWORK_HASTE_OK real speed=" + ToolHelper.getActualMiningSpeed(networkHammer));
        player.getClass().getMethod("func_184611_a", net.minecraft.util.EnumHand.class, ItemStack.class)
            .invoke(player, net.minecraft.util.EnumHand.MAIN_HAND, networkHammer);
        Object connection = net.minecraft.entity.player.EntityPlayerMP.class.getField("field_71135_a").get(player);
        connection.getClass().getMethod("func_147364_a", double.class, double.class, double.class, float.class, float.class)
            .invoke(connection, 15.5, 94.0, 0.5, 0f, -12f);

        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new NetworkServerProbe(world, origin, protectedPosition, crossChunk));
        System.out.println("OVERDRIVE_NETWORK_FIXTURE_OK");
    }

    private void seedMiningSpeed(ItemStack hammer, int level) throws Exception {
        slimeknights.tconstruct.library.modifiers.IModifier haste =
            slimeknights.tconstruct.library.TinkerRegistry.getModifier("haste");
        slimeknights.tconstruct.library.modifiers.ModifierNBT.IntegerNBT data =
            new slimeknights.tconstruct.library.modifiers.ModifierNBT.IntegerNBT(haste, 50, 0);
        data.level = level;
        data.current = data.max = Math.multiplyExact(level, 50);
        net.minecraft.nbt.NBTTagCompound modifier = new net.minecraft.nbt.NBTTagCompound();
        data.write(modifier);
        net.minecraft.nbt.NBTTagCompound root = TagUtil.getTagSafe(hammer);
        net.minecraft.nbt.NBTTagList modifiers = TagUtil.getModifiersTagList(root);
        modifiers.getClass().getMethod("func_74742_a", net.minecraft.nbt.NBTBase.class).invoke(modifiers, modifier);
        haste.applyEffect(root, modifier);
        if (levelOf(hammer, "haste") != level || ToolHelper.getActualMiningSpeed(hammer) <= 500f) {
            throw new IllegalStateException("Extreme Haste did not apply to the network probe hammer");
        }
    }

    public static final class NetworkServerProbe {
        final net.minecraft.world.WorldServer world;
        final net.minecraft.util.math.BlockPos origin;
        final net.minecraft.util.math.BlockPos deniedPosition;
        final net.minecraft.util.math.BlockPos allowedPosition;
        int denied;
        int allowed;
        int attackTicks;
        int clicks;
        int centralBreaks;
        int distantBreaks;
        boolean slowed;

        @net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void onClick(net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock event) {
            if (event.getWorld() == world && origin.equals(event.getPos())) {
                clicks++;
            }
        }

        @net.minecraftforge.fml.common.eventhandler.SubscribeEvent(priority = net.minecraftforge.fml.common.eventhandler.EventPriority.LOWEST)
        public void onSpeed(net.minecraftforge.event.entity.player.PlayerEvent.BreakSpeed event) {
            if (event.getEntityPlayer() instanceof net.minecraft.entity.player.EntityPlayerMP
                && clicks == 1 && origin.equals(event.getPos())) {
                // Client will predict an instant strike. The first server START should keep the block intact.
                event.setNewSpeed(0.01f);
                slowed = true;
            }
        }

        NetworkServerProbe(net.minecraft.world.WorldServer world, net.minecraft.util.math.BlockPos origin,
                           net.minecraft.util.math.BlockPos deniedPosition, net.minecraft.util.math.BlockPos allowedPosition) {
            this.world = world;
            this.origin = origin;
            this.deniedPosition = deniedPosition;
            this.allowedPosition = allowedPosition;
        }

        @net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void onBreak(net.minecraftforge.event.world.BlockEvent.BreakEvent event) {
            if (event.getWorld() != world) {
                return;
            }
            if (event.getPos().equals(origin)) {
                centralBreaks++;
            }
            if (event.getPos().equals(DISTANT)) {
                distantBreaks++;
            }
            if (event.getPos().equals(deniedPosition)) {
                denied++;
                event.setCanceled(true);
            }
            if (event.getPos().equals(allowedPosition)) {
                allowed++;
            }
        }

        @net.minecraftforge.fml.common.eventhandler.SubscribeEvent(priority = net.minecraftforge.fml.common.eventhandler.EventPriority.LOWEST)
        public void tick(net.minecraftforge.fml.common.gameevent.TickEvent.ServerTickEvent event) throws Exception {
            if (event.phase != net.minecraftforge.fml.common.gameevent.TickEvent.Phase.END) {
                return;
            }
            java.lang.reflect.Method air = net.minecraft.world.World.class.getMethod("func_175623_d", net.minecraft.util.math.BlockPos.class);
            if (!Boolean.TRUE.equals(air.invoke(world, origin))) {
                return;
            }
            if (Boolean.getBoolean("tinkersoverdrive.probeSlowTicks") && attackTicks < 40) {
                Thread.sleep(60);
            }
            if (++attackTicks < 40 || (distantBreaks == 0 && attackTicks < 180)) {
                return;
            }
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(this);
            if (!Boolean.TRUE.equals(air.invoke(world, allowedPosition)) || Boolean.TRUE.equals(air.invoke(world, deniedPosition))
                || allowed != 1 || denied != 1) {
                throw new IllegalStateException("Server network probe mismatch, allowed=" + allowed + ", denied=" + denied);
            }
            if (!Boolean.TRUE.equals(air.invoke(world, DISTANT)) || distantBreaks != 1) {
                throw new IllegalStateException("Expected one break eight blocks from the origin, got " + distantBreaks);
            }
            System.out.println("OVERDRIVE_SERVER_DISTANT_OK removed netherrack eight blocks from the origin");
            if (!slowed || clicks != 2 || centralBreaks != 1) {
                throw new IllegalStateException("Origin must have one accepted break after two starts, clicks="
                    + clicks + ", breaks=" + centralBreaks + ", slowed=" + slowed);
            }
            System.out.println("OVERDRIVE_SERVER_SYNC_OK two starts and one accepted origin break across a chunk boundary, no duplicate harvest");
        }
    }

    private void startNetherProbe(ItemStack hammer) throws Exception {
        net.minecraft.server.MinecraftServer server = net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance();
        net.minecraft.world.WorldServer world = (net.minecraft.world.WorldServer) net.minecraft.server.MinecraftServer.class
            .getMethod("func_71218_a", int.class).invoke(server, -1);
        net.minecraftforge.common.util.FakePlayer miner = net.minecraftforge.common.util.FakePlayerFactory.get(world,
            new com.mojang.authlib.GameProfile(java.util.UUID.fromString("5813e78a-f70d-4519-82d0-cafb11b63dae"), "[OverdriveProbe]"));
        new net.minecraft.network.NetHandlerPlayServer(server,
            new net.minecraft.network.NetworkManager(net.minecraft.network.EnumPacketDirection.SERVERBOUND), miner);
        miner.getClass().getMethod("func_71033_a", net.minecraft.world.GameType.class).invoke(miner, net.minecraft.world.GameType.SURVIVAL);
        miner.getClass().getMethod("func_70080_a", double.class, double.class, double.class, float.class, float.class)
            .invoke(miner, 15.5, 94.5, 0.5, 0f, 0f);
        miner.getClass().getMethod("func_184611_a", net.minecraft.util.EnumHand.class, ItemStack.class)
            .invoke(miner, net.minecraft.util.EnumHand.MAIN_HAND, hammer);

        net.minecraft.util.math.BlockPos origin = new net.minecraft.util.math.BlockPos(15, 96, 3);
        net.minecraft.util.math.BlockPos protectedPosition = new net.minecraft.util.math.BlockPos(14, 96, 3);
        net.minecraft.util.math.BlockPos crossChunk = new net.minecraft.util.math.BlockPos(16, 96, 3);
        java.lang.reflect.Method put = net.minecraft.world.World.class.getMethod("func_180501_a",
            net.minecraft.util.math.BlockPos.class, net.minecraft.block.state.IBlockState.class, int.class);
        net.minecraft.block.Block air = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("minecraft", "air"));
        net.minecraft.block.Block rock = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("minecraft", "netherrack"));
        java.lang.reflect.Method defaultState = net.minecraft.block.Block.class.getMethod("func_176223_P");
        for (int z = 0; z < 3; z++) {
            put.invoke(world, new net.minecraft.util.math.BlockPos(15, 96, z), defaultState.invoke(air), 3);
        }
        for (net.minecraft.util.math.BlockPos pos : Arrays.asList(origin, protectedPosition, crossChunk)) {
            put.invoke(world, pos, defaultState.invoke(rock), 3);
        }

        net.minecraftforge.common.ForgeChunkManager.Ticket ticket = net.minecraftforge.common.ForgeChunkManager.requestTicket(
            this, world, net.minecraftforge.common.ForgeChunkManager.Type.NORMAL);
        if (ticket == null) {
            throw new IllegalStateException("Could not keep the fixture chunks loaded");
        }
        net.minecraftforge.common.ForgeChunkManager.forceChunk(ticket, new net.minecraft.util.math.ChunkPos(0, 0));
        net.minecraftforge.common.ForgeChunkManager.forceChunk(ticket, new net.minecraft.util.math.ChunkPos(1, 0));
        NetherProbe probe = new NetherProbe(world, origin, protectedPosition, crossChunk, ticket);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(probe);
        // TConstruct reads a missing SwitchedHand tag as 0 and compares it with the world time. A harvest on
        // tick 0 of a fresh test world therefore swaps the hammer into the offhand. Start the probe at tick 1.
        net.minecraft.world.WorldServer overworld = (net.minecraft.world.WorldServer) net.minecraft.server.MinecraftServer.class
            .getMethod("func_71218_a", int.class).invoke(server, 0);
        Object info = net.minecraft.world.World.class.getMethod("func_72912_H").invoke(overworld);
        if ((Long) info.getClass().getMethod("func_82573_f").invoke(info) == 0L) {
            info.getClass().getMethod("func_82572_b", long.class).invoke(info, 1L);
        }
        Class<?> bridge = Class.forName("overdrive.MinecraftRuntime");
        Object success = bridge.getMethod("harvest", net.minecraft.entity.player.EntityPlayerMP.class, net.minecraft.util.math.BlockPos.class)
            .invoke(null, miner, origin);
        if (!Boolean.TRUE.equals(success)) {
            throw new IllegalStateException("Origin could not be broken by the Nether test player");
        }
    }

    public static final class NetherProbe {
        final net.minecraft.world.WorldServer world;
        final net.minecraft.util.math.BlockPos origin;
        final net.minecraft.util.math.BlockPos protectedPosition;
        final net.minecraft.util.math.BlockPos crossChunk;
        final net.minecraftforge.common.ForgeChunkManager.Ticket ticket;
        int ticks;
        int denied;
        int crossChunkAttempts;

        NetherProbe(net.minecraft.world.WorldServer world, net.minecraft.util.math.BlockPos origin,
                    net.minecraft.util.math.BlockPos protectedPosition, net.minecraft.util.math.BlockPos crossChunk, net.minecraftforge.common.ForgeChunkManager.Ticket ticket) {
            this.world = world;
            this.ticket = ticket;
            this.origin = origin;
            this.protectedPosition = protectedPosition;
            this.crossChunk = crossChunk;
        }

        @net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void protect(net.minecraftforge.event.world.BlockEvent.BreakEvent event) {
            if (event.getWorld() == world && event.getPos().equals(protectedPosition)) {
                denied++;
                event.setCanceled(true);
            }
            if (event.getWorld() == world && event.getPos().equals(crossChunk)) {
                crossChunkAttempts++;
            }
        }

        @net.minecraftforge.fml.common.eventhandler.SubscribeEvent(priority = net.minecraftforge.fml.common.eventhandler.EventPriority.LOWEST)
        public void verify(net.minecraftforge.fml.common.gameevent.TickEvent.ServerTickEvent event) throws Exception {
            if (event.phase != net.minecraftforge.fml.common.gameevent.TickEvent.Phase.END || ++ticks < 40) {
                return;
            }

            net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(this);
            net.minecraftforge.common.ForgeChunkManager.releaseTicket(ticket);
            java.lang.reflect.Method isAir = net.minecraft.world.World.class.getMethod("func_175623_d",
                net.minecraft.util.math.BlockPos.class);
            if (!Boolean.TRUE.equals(isAir.invoke(world, origin)) || !Boolean.TRUE.equals(isAir.invoke(world, crossChunk))
                || Boolean.TRUE.equals(isAir.invoke(world, protectedPosition)) || denied != 1 || crossChunkAttempts != 1) {
                throw new IllegalStateException("Nether queue mismatch, denied=" + denied + ", cross=" + crossChunkAttempts);
            }
            System.out.println("OVERDRIVE_NETHER_OK queued adjacent netherrack across a chunk boundary, protected block restored, no repeat");
        }
    }

    private void checkExtendedLuck() throws Exception {
        slimeknights.tconstruct.tools.modifiers.ModLuck luck = slimeknights.tconstruct.tools.TinkerModifiers.modLuck;
        TinkersItem tool = (TinkersItem) ForgeRegistries.ITEMS.getValue(new ResourceLocation("tconstruct", "pickaxe"));
        net.minecraft.enchantment.Enchantment fortune = ForgeRegistries.ENCHANTMENTS.getValue(new ResourceLocation("minecraft", "fortune"));
        java.lang.reflect.Method getLevel = net.minecraft.enchantment.EnchantmentHelper.class.getMethod(
            "func_77506_a", net.minecraft.enchantment.Enchantment.class, ItemStack.class);
        java.lang.reflect.Method add = ItemStack.class.getMethod("func_77966_a", net.minecraft.enchantment.Enchantment.class, int.class);
        ItemStack ordinary = new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation("minecraft", "diamond_pickaxe")));
        add.invoke(ordinary, fortune, 3);
        if (!Integer.valueOf(3).equals(getLevel.invoke(null, fortune, ordinary))) {
            throw new IllegalStateException("Regular enchantment was altered");
        }
        for (int level : new int[] {1, 100, 1000, 10000, 100000}) {
            ItemStack pick = tool.buildItem(Arrays.asList(TinkerMaterials.iron, TinkerMaterials.wood, TinkerMaterials.stone));
            net.minecraft.nbt.NBTTagCompound modifierTag = new net.minecraft.nbt.NBTTagCompound();
            slimeknights.tconstruct.library.modifiers.ModifierNBT.IntegerNBT data =
                new slimeknights.tconstruct.library.modifiers.ModifierNBT.IntegerNBT(luck, 60, 0);
            data.level = level;
            data.current = luckCost(level);
            data.max = data.current;
            data.write(modifierTag);
            net.minecraft.nbt.NBTTagCompound root = TagUtil.getTagSafe(pick);
            net.minecraft.nbt.NBTTagList modifiers = TagUtil.getModifiersTagList(root);
            modifiers.getClass().getMethod("func_74742_a", net.minecraft.nbt.NBTBase.class).invoke(modifiers, modifierTag);
            luck.applyEffect(root, modifierTag);
            if (!Integer.valueOf(level).equals(getLevel.invoke(null, fortune, pick))) {
                throw new IllegalStateException("Fortune did not resolve level " + level
                    + "; actual " + getLevel.invoke(null, fortune, pick));
            }
        }
        System.out.println("OVERDRIVE_LUCK_OK Forge EnchantmentHelper Fortune at 1, 100, 1000, 10000, 100000");
        checkLuckWithLapisBlocks(tool, fortune, getLevel);
    }

    private void checkMaterialScaling(ItemStack pick, NonNullList<ItemStack> ingredients) throws Exception {
        int base = TagUtil.getToolStats(pick).durability;
        net.minecraft.item.Item diamond = ForgeRegistries.ITEMS.getValue(new ResourceLocation("minecraft", "diamond"));
        ingredients.set(0, new ItemStack(diamond));
        ItemStack first = ToolBuilder.tryModifyTool(ingredients, pick, true);
        int delta = TagUtil.getToolStats(first).durability - base;
        if (delta <= 0) {
            throw new IllegalStateException("Diamond did not extend durability");
        }
        ingredients.set(0, new ItemStack(diamond));
        ItemStack second = ToolBuilder.tryModifyTool(ingredients, first, true);
        if (TagUtil.getToolStats(second).durability != base + delta * 2
            || ToolHelper.getFreeModifiers(second) != ToolHelper.getFreeModifiers(first) - 1) {
            throw new IllegalStateException("Repeated diamond did not repeat the real durability benefit and slot cost");
        }
        System.out.println("OVERDRIVE_MATERIAL_OK each diamond added " + delta + " durability");
    }

    private void checkArmorScaling() throws Exception {
        slimeknights.tconstruct.library.modifiers.IModifier mending =
            slimeknights.tconstruct.library.TinkerRegistry.getModifier("mending_armor");
        if (mending == null) {
            return;
        }
        java.lang.reflect.Method capacity = mending.getClass().getDeclaredMethod("getMaxXp", int.class);
        capacity.setAccessible(true);
        if (!Integer.valueOf(270).equals(capacity.invoke(mending, 3)) ||
            !Integer.valueOf(26999460).equals(capacity.invoke(mending, 100000))) {
            throw new IllegalStateException("Armor mending capacity is incorrect");
        }

        net.minecraft.item.Item chestplate = ForgeRegistries.ITEMS.getValue(new ResourceLocation("conarm", "chestplate"));
        if (chestplate == null) {
            throw new IllegalStateException("Construct's Armory chestplate is missing");
        }
        ItemStack armor = new ItemStack(chestplate);
        checkArmorResistance(armor);
        System.out.println("OVERDRIVE_ARMOR_OK resistance reaches zero damage, typed protection ignores unrelated sources, mending stores 26999460 XP");
    }

    private void checkArmorResistance(ItemStack armor) throws Exception {
        net.minecraft.util.DamageSource generic = new net.minecraft.util.DamageSource("overdrive-test");
        Class<net.minecraft.util.DamageSource> sourceType = net.minecraft.util.DamageSource.class;
        net.minecraft.util.DamageSource fire = (net.minecraft.util.DamageSource) sourceType.getDeclaredMethod("func_76361_j")
            .invoke(new net.minecraft.util.DamageSource("overdrive-test-fire"));
        net.minecraft.util.DamageSource projectile = (net.minecraft.util.DamageSource) sourceType.getMethod("func_76349_b")
            .invoke(new net.minecraft.util.DamageSource("overdrive-test-projectile"));
        net.minecraft.util.DamageSource blast = (net.minecraft.util.DamageSource) sourceType.getMethod("func_94540_d")
            .invoke(new net.minecraft.util.DamageSource("overdrive-test-blast"));
        String[] ids = {"resistant_armor", "fire_resistant_armor", "projectile_resistant_armor", "blast_resistant_armor"};
        net.minecraft.util.DamageSource[] sources = {generic, fire, projectile, blast};
        for (int i = 0; i < ids.length; i++) {
            slimeknights.tconstruct.library.modifiers.IModifier mod =
                slimeknights.tconstruct.library.TinkerRegistry.getModifier(ids[i]);
            ItemStack piece = (ItemStack) ItemStack.class.getMethod("func_77946_l").invoke(armor);
            net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
            slimeknights.tconstruct.library.modifiers.ModifierNBT.IntegerNBT data =
                new slimeknights.tconstruct.library.modifiers.ModifierNBT.IntegerNBT(mod, 1, 0);
            data.level = data.current = data.max = 100000;
            data.write(tag);
            net.minecraft.nbt.NBTTagList modifiers = TagUtil.getModifiersTagList(piece);
            modifiers.getClass().getMethod("func_74742_a", net.minecraft.nbt.NBTBase.class).invoke(modifiers, tag);
            TagUtil.setModifiersTagList(piece, modifiers);
            java.lang.reflect.Method takeHit = mod.getClass().getMethod("onHurt", ItemStack.class,
                net.minecraft.entity.player.EntityPlayer.class, sourceType, float.class, float.class,
                net.minecraftforge.event.entity.living.LivingHurtEvent.class);
            float matchingDamage = (Float) takeHit.invoke(mod, piece, null, sources[i], 20f, 20f, null);
            float genericDamage = (Float) takeHit.invoke(mod, piece, null, generic, 20f, 20f, null);
            if (matchingDamage != 0f || i > 0 && genericDamage != 20f) {
                throw new IllegalStateException("Incorrect damage for " + ids[i] + ": matching = " + matchingDamage
                    + ", generic = " + genericDamage);
            }
        }
    }
    private void checkExperienceWhenAvailable() throws Exception {
        slimeknights.tconstruct.library.modifiers.IModifier modifier = slimeknights.tconstruct.library.TinkerRegistry.getModifier("experienced");
        if (modifier == null) {
            return;
        }
        TinkersItem tool = (TinkersItem) ForgeRegistries.ITEMS.getValue(new ResourceLocation("tconstruct", "pickaxe"));
        ItemStack pick = tool.buildItem(Arrays.asList(TinkerMaterials.iron, TinkerMaterials.wood, TinkerMaterials.stone));
        net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
        slimeknights.tconstruct.library.modifiers.ModifierNBT.IntegerNBT data =
            new slimeknights.tconstruct.library.modifiers.ModifierNBT.IntegerNBT(modifier, 3, 0);
        data.level = 100000;
        data.current = data.max = 300000;
        data.write(tag);
        net.minecraft.nbt.NBTTagList modifiers = TagUtil.getModifiersTagList(pick);
        modifiers.getClass().getMethod("func_74742_a", net.minecraft.nbt.NBTBase.class).invoke(modifiers, tag);
        net.minecraft.server.MinecraftServer server = net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance();
        net.minecraft.world.WorldServer world = (net.minecraft.world.WorldServer) net.minecraft.server.MinecraftServer.class
            .getMethod("func_71218_a", int.class).invoke(server, 0);
        net.minecraftforge.common.util.FakePlayer miner = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(world);
        net.minecraft.entity.EntityLivingBase.class.getMethod("func_184611_a", net.minecraft.util.EnumHand.class, ItemStack.class)
            .invoke(miner, net.minecraft.util.EnumHand.MAIN_HAND, pick);
        net.minecraft.entity.monster.EntityZombie victim = new net.minecraft.entity.monster.EntityZombie(world);
        net.minecraftforge.event.entity.living.LivingExperienceDropEvent event =
            new net.minecraftforge.event.entity.living.LivingExperienceDropEvent(victim, miner, 10);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        Class<?> storage = Class.forName("overdrive.DeferredLoot");
        Object queue = storage.getMethod("get", net.minecraft.world.WorldServer.class, int.class, boolean.class)
            .invoke(null, world, 0, false);
        net.minecraft.nbt.NBTTagCompound saved = (net.minecraft.nbt.NBTTagCompound) storage
            .getMethod("func_189551_b", net.minecraft.nbt.NBTTagCompound.class)
            .invoke(queue, new net.minecraft.nbt.NBTTagCompound());
        net.minecraft.nbt.NBTTagList entries = (net.minecraft.nbt.NBTTagList) net.minecraft.nbt.NBTTagCompound.class
            .getMethod("func_150295_c", String.class, int.class).invoke(saved, "Items", 10);
        int size = (Integer) net.minecraft.nbt.NBTTagList.class.getMethod("func_74745_c").invoke(entries);
        Object queued = net.minecraft.nbt.NBTTagList.class.getMethod("func_150305_b", int.class).invoke(entries, size - 1);
        boolean xp = (Boolean) net.minecraft.nbt.NBTTagCompound.class.getMethod("func_74767_n", String.class).invoke(queued, "Experience");
        long count = (Long) net.minecraft.nbt.NBTTagCompound.class.getMethod("func_74763_f", String.class).invoke(queued, "Amount");
        if (event.getDroppedExperience() != 0 || !xp || count != 500010) {
            throw new IllegalStateException("Experience budget did not preserve the full modified experience: " + count);
        }
        System.out.println("OVERDRIVE_EXPERIENCE_OK " + count + " experience queued from the Forge event");
    }

    private void checkDeferredFortune() throws Exception {
        slimeknights.tconstruct.tools.modifiers.ModLuck luck = slimeknights.tconstruct.tools.TinkerModifiers.modLuck;
        TinkersItem pickaxe = (TinkersItem) ForgeRegistries.ITEMS.getValue(new ResourceLocation("tconstruct", "pickaxe"));
        ItemStack pick = pickaxe.buildItem(Arrays.asList(TinkerMaterials.iron, TinkerMaterials.wood, TinkerMaterials.stone));
        seedLuck(luck, pick, 100000);
        TinkersItem sword = (TinkersItem) ForgeRegistries.ITEMS.getValue(new ResourceLocation("tconstruct", "broadsword"));
        ItemStack weapon = sword.buildItem(Arrays.asList(TinkerMaterials.iron, TinkerMaterials.wood, TinkerMaterials.stone));
        seedLuck(luck, weapon, 100000);
        net.minecraft.enchantment.Enchantment looting = ForgeRegistries.ENCHANTMENTS.getValue(new ResourceLocation("minecraft", "looting"));
        Object lootingLevel = net.minecraft.enchantment.EnchantmentHelper.class.getMethod(
            "func_77506_a", net.minecraft.enchantment.Enchantment.class, ItemStack.class).invoke(null, looting, weapon);
        if (!Integer.valueOf(100000).equals(lootingLevel)) {
            throw new IllegalStateException("Looting level mismatch: " + lootingLevel);
        }

        net.minecraft.server.MinecraftServer server = net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance();
        net.minecraft.world.WorldServer world = (net.minecraft.world.WorldServer) net.minecraft.server.MinecraftServer.class
            .getMethod("func_71218_a", int.class).invoke(server, 0);
        net.minecraftforge.common.util.FakePlayer miner = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(world);
        net.minecraft.util.math.BlockPos pos = new net.minecraft.util.math.BlockPos(5, 96, 5);
        Object provider = net.minecraft.world.WorldServer.class.getMethod("func_72863_F").invoke(world);
        provider.getClass().getMethod("func_186025_d", int.class, int.class).invoke(provider, 0, 0);
        net.minecraft.block.Block ore = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("minecraft", "diamond_ore"));
        Object state = net.minecraft.block.Block.class.getMethod("func_176223_P").invoke(ore);
        ((java.util.Random) net.minecraft.world.World.class.getField("field_73012_v").get(world)).setSeed(491491L);
        net.minecraft.block.Block.class.getMethod("func_180657_a", net.minecraft.world.World.class,
            net.minecraft.entity.player.EntityPlayer.class, net.minecraft.util.math.BlockPos.class,
            net.minecraft.block.state.IBlockState.class, net.minecraft.tileentity.TileEntity.class, ItemStack.class)
            .invoke(ore, world, miner, pos, state, null, pick);

        Class<?> data = Class.forName("overdrive.DeferredLoot");
        Object queue = data.getMethod("get", net.minecraft.world.WorldServer.class, int.class, boolean.class)
            .invoke(null, world, 0, false);
        if (queue == null) {
            throw new IllegalStateException("No queue created for high Fortune");
        }
        java.lang.reflect.Field dropField = data.getDeclaredField("drops");
        dropField.setAccessible(true);
        java.util.Deque<?> pending = (java.util.Deque<?>) dropField.get(queue);
        if (!pending.isEmpty()) {
            java.lang.reflect.Field count = pending.peek().getClass().getDeclaredField("count");
            count.setAccessible(true);
            System.out.println("OVERDRIVE_FORTUNE_DEBUG gathered=" + count.getLong(pending.peek()));
        }
        java.lang.reflect.Method save = data.getMethod("func_189551_b", net.minecraft.nbt.NBTTagCompound.class);
        net.minecraft.nbt.NBTTagCompound tag = (net.minecraft.nbt.NBTTagCompound) save.invoke(queue, new net.minecraft.nbt.NBTTagCompound());
        Object restored = data.getConstructor(String.class).newInstance("overdrive-test-roundtrip");
        data.getMethod("func_76184_a", net.minecraft.nbt.NBTTagCompound.class).invoke(restored, tag);
        net.minecraft.nbt.NBTTagCompound roundtrip = (net.minecraft.nbt.NBTTagCompound) save.invoke(restored, new net.minecraft.nbt.NBTTagCompound());
        Object list = net.minecraft.nbt.NBTTagCompound.class.getMethod("func_150295_c", String.class, int.class).invoke(roundtrip, "Items", 10);
        Object drop = net.minecraft.nbt.NBTTagList.class.getMethod("func_150305_b", int.class).invoke(list, 0);
        long amount = (Long) net.minecraft.nbt.NBTTagCompound.class.getMethod("func_74763_f", String.class).invoke(drop, "Amount");
        if (amount <= 100) {
            System.out.println("OVERDRIVE_FORTUNE_DEBUG saved=" + tag + "; restored=" + roundtrip);
            throw new IllegalStateException("Fortune output not preserved by bounded delivery: " + amount);
        }
        data.getMethod("drain", net.minecraft.world.WorldServer.class, int.class).invoke(queue, world, 3);
        net.minecraft.nbt.NBTTagCompound afterDrain = (net.minecraft.nbt.NBTTagCompound) save.invoke(queue, new net.minecraft.nbt.NBTTagCompound());
        Object remainder = net.minecraft.nbt.NBTTagCompound.class.getMethod("func_150295_c", String.class, int.class)
            .invoke(afterDrain, "Items", 10);
        Object queued = net.minecraft.nbt.NBTTagList.class.getMethod("func_150305_b", int.class).invoke(remainder, 0);
        long left = (Long) net.minecraft.nbt.NBTTagCompound.class.getMethod("func_74763_f", String.class).invoke(queued, "Amount");
        if (amount - left != 192) {
            throw new IllegalStateException("Output budget should emit exactly three stacks of 64 diamonds, emitted " + (amount - left));
        }
        checkMobLootAndCooldown(world, miner, weapon);
        System.out.println("OVERDRIVE_FORTUNE_DROP_OK " + amount + " vanilla diamonds retained across queued NBT roundtrip; Looting level " + lootingLevel);
    }

    private void checkMobLootAndCooldown(net.minecraft.world.WorldServer world, net.minecraftforge.common.util.FakePlayer miner,
                                         ItemStack weapon) throws Exception {
        java.lang.reflect.Method hold = net.minecraft.entity.EntityLivingBase.class.getMethod("func_184611_a",
            net.minecraft.util.EnumHand.class, ItemStack.class);
        hold.invoke(miner, net.minecraft.util.EnumHand.MAIN_HAND, weapon);
        net.minecraft.entity.monster.EntityZombie victim = new net.minecraft.entity.monster.EntityZombie(world);
        net.minecraft.util.DamageSource damage = (net.minecraft.util.DamageSource) net.minecraft.util.DamageSource.class
            .getMethod("func_76365_a", net.minecraft.entity.player.EntityPlayer.class).invoke(null, miner);
        int level = net.minecraftforge.common.ForgeHooks.getLootingLevel(victim, miner, damage);
        if (level != 100000) {
            throw new IllegalStateException("Forge mob Looting was not extended: " + level);
        }

        net.minecraft.item.Item rottenFlesh = ForgeRegistries.ITEMS.getValue(new ResourceLocation("minecraft", "rotten_flesh"));
        java.util.List<net.minecraft.entity.item.EntityItem> drops = new java.util.ArrayList<>();
        drops.add(new net.minecraft.entity.item.EntityItem(world, 6, 96, 7, new ItemStack(rottenFlesh, 1000)));
        net.minecraft.entity.item.EntityItem owned = new net.minecraft.entity.item.EntityItem(world, 6, 96, 7, new ItemStack(rottenFlesh, 1));
        net.minecraft.entity.item.EntityItem.class.getMethod("func_145797_a", String.class).invoke(owned, "TestOwner");
        drops.add(owned);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingDropsEvent(
            victim, damage, drops, level, true));
        if (drops.size() != 1 || drops.get(0) != owned) {
            throw new IllegalStateException("Only the ordinary mob drop should have been deferred");
        }

        Class<?> stats = net.minecraft.entity.SharedMonsterAttributes.class;
        Object speed = stats.getField("field_188790_f").get(null);
        Object attribute = net.minecraft.entity.EntityLivingBase.class.getMethod("func_110148_a",
            net.minecraft.entity.ai.attributes.IAttribute.class).invoke(miner, speed);
        net.minecraft.entity.ai.attributes.IAttributeInstance.class.getMethod("func_111128_a", double.class)
            .invoke(attribute, 4096d);
        java.lang.reflect.Method cooldown = net.minecraft.entity.player.EntityPlayer.class.getMethod("func_184818_cX");
        float tinkersCooldown = (Float) cooldown.invoke(miner);
        hold.invoke(miner, net.minecraft.util.EnumHand.MAIN_HAND,
            new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation("minecraft", "diamond_sword"))));
        float vanillaCooldown = (Float) cooldown.invoke(miner);
        if (Math.abs(tinkersCooldown - 20f / 4096) > 0.00001f || !(vanillaCooldown > tinkersCooldown)) {
            throw new IllegalStateException("Cooldown clamping mismatch, Tinkers " + tinkersCooldown + ", vanilla " + vanillaCooldown);
        }
        System.out.println("OVERDRIVE_MOB_AND_COOLDOWN_OK Forge Looting " + level
            + ", ordinary drop deferred, owned drop intact, Tinkers cooldown " + tinkersCooldown
            + ", vanilla cooldown " + vanillaCooldown);
    }

    private void seedLuck(slimeknights.tconstruct.tools.modifiers.ModLuck luck, ItemStack tool, int level) throws Exception {
        net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
        slimeknights.tconstruct.library.modifiers.ModifierNBT.IntegerNBT data =
            new slimeknights.tconstruct.library.modifiers.ModifierNBT.IntegerNBT(luck, 60, 0);
        data.level = level;
        data.current = luckCost(level);
        data.max = data.current;
        data.write(tag);
        net.minecraft.nbt.NBTTagCompound root = TagUtil.getTagSafe(tool);
        TagUtil.getModifiersTagList(root).getClass().getMethod("func_74742_a", net.minecraft.nbt.NBTBase.class)
            .invoke(TagUtil.getModifiersTagList(root), tag);
        luck.applyEffect(root, tag);
    }

    private ItemStack checkExpanders() throws Exception {
        TinkersItem hammer = (TinkersItem) ForgeRegistries.ITEMS.getValue(new ResourceLocation("tconstruct", "hammer"));
        net.minecraft.item.Item materials = ForgeRegistries.ITEMS.getValue(new ResourceLocation("tconstruct", "materials"));
        @SuppressWarnings("unchecked")
        NonNullList<ItemStack> components = (NonNullList<ItemStack>) NonNullList.class.getMethod("func_191196_a").invoke(null);
        ItemStack widthHammer = null;
        for (int meta : new int[] {12, 13}) {
            ItemStack initial = hammer.buildItem(Arrays.asList(TinkerMaterials.iron, TinkerMaterials.wood,
                TinkerMaterials.stone, TinkerMaterials.iron));
            String id = meta == 12 ? "harvestwidth" : "harvestheight";
            components.clear();
            components.add(new ItemStack(materials, 1, meta));
            ItemStack once = ToolBuilder.tryModifyTool(components, initial, true);
            setExpanderLevel(once, id, 0);
            ToolBuilder.rebuildTool(TagUtil.getTagSafe(once), hammer);
            components.set(0, new ItemStack(materials, 1, meta));
            ItemStack twice = ToolBuilder.tryModifyTool(components, once, true);
            if (levelOf(twice, id) != 2 || ToolHelper.getFreeModifiers(twice) != ToolHelper.getFreeModifiers(once) - 1) {
                throw new IllegalStateException(id + " did not preserve the legacy level or consume one slot: " + levelOf(twice, id));
            }

            if (meta == 12) {
                widthHammer = (ItemStack) ItemStack.class.getMethod("func_77946_l").invoke(twice);
            }
            setExpanderLevel(twice, id, 99999);
            ToolBuilder.rebuildTool(TagUtil.getTagSafe(twice), hammer);
            components.set(0, new ItemStack(materials, 1, meta));
            ItemStack limit = ToolBuilder.tryModifyTool(components, twice, true);
            if (meta == 12 && Boolean.getBoolean("tinkersoverdrive.networkProbeServer")) {
                widthHammer = (ItemStack) ItemStack.class.getMethod("func_77946_l").invoke(limit);
            }
            if (Boolean.getBoolean("tinkersoverdrive.dimensionProbe")) {
                GhostBlockProbe.verify(once, limit, id);
            }
            if (levelOf(limit, id) != 100000) {
                throw new IllegalStateException(id + " failed to reach 100000, got " + levelOf(limit, id));
            }
            components.set(0, new ItemStack(materials, 1, meta));
            try {
                ToolBuilder.tryModifyTool(components, limit, true);
                throw new IllegalStateException(id + " accepted a level above 100000");
            } catch (slimeknights.tconstruct.library.modifiers.TinkerGuiException expected) {
                System.out.println("OVERDRIVE_EXPANDER_OK " + id + " migration and cap");
            }
        }
        return widthHammer;
    }

    private int levelOf(ItemStack tool, String id) {
        return slimeknights.tconstruct.library.modifiers.ModifierNBT.readTag(TinkerUtil.getModifierTag(tool, id)).level;
    }

    private static NonNullList<ItemStack> ingredients(String id, int count) throws Exception {
        @SuppressWarnings("unchecked")
        NonNullList<ItemStack> list = (NonNullList<ItemStack>) NonNullList.class.getMethod("func_191196_a").invoke(null);
        list.add(new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation("minecraft", id)), count));
        return list;
    }

    private static int luckCost(int level) throws Exception {
        return (Integer) Class.forName("overdrive.ExtendedLuck").getMethod("ingredientLimit", int.class).invoke(null, level);
    }

    // Applies real lapis blocks in stacks of 64, the way a player fills the Tool Forge, and checks that every
    // block counts as 9 lapis and that the tier follows the extended price table.
    private void checkLuckWithLapisBlocks(TinkersItem tool, net.minecraft.enchantment.Enchantment fortune,
                                          java.lang.reflect.Method getLevel) throws Exception {
        ItemStack pick = tool.buildItem(Arrays.asList(TinkerMaterials.iron, TinkerMaterials.wood, TinkerMaterials.stone));
        net.minecraft.item.Item block = ForgeRegistries.ITEMS.getValue(new ResourceLocation("minecraft", "lapis_block"));
        java.lang.reflect.Method count = ItemStack.class.getMethod("func_190916_E");
        java.lang.reflect.Method tierOf = Class.forName("overdrive.ExtendedLuck").getMethod("completedTier", int.class);
        int blocks = 0;
        int crafts = 0;
        while (crafts < 400) {
            @SuppressWarnings("unchecked")
            NonNullList<ItemStack> input = (NonNullList<ItemStack>) NonNullList.class.getMethod("func_191196_a").invoke(null);
            for (int slot = 0; slot < 4; slot++) {
                input.add(new ItemStack(block, 64));
            }
            ItemStack next = ToolBuilder.tryModifyTool(input, pick, true);
            if (next == null) {
                break;
            }
            int left = 0;
            for (ItemStack stack : input) {
                left += (Integer) count.invoke(stack);
            }
            blocks += 256 - left;
            pick = next;
            crafts++;
            int level = slimeknights.tconstruct.library.modifiers.ModifierNBT.readTag(
                TinkerUtil.getModifierTag(pick, "luck")).level;
            int expected = (Integer) tierOf.invoke(null, blocks * 9);
            if (crafts <= 6 || Boolean.getBoolean("tinkersoverdrive.luckTrace")) {
                slimeknights.tconstruct.library.modifiers.ModifierNBT.IntegerNBT trace = slimeknights.tconstruct.library.modifiers.ModifierNBT
                    .readInteger(TinkerUtil.getModifierTag(pick, "luck"));
                System.out.println("OVERDRIVE_LUCK_TRACE craft=" + crafts + " blocks=" + blocks + " nbtLevel=" + trace.level
                    + " current=" + trace.current + " max=" + trace.max + " fortune=" + getLevel.invoke(null, fortune, pick)
                    + " free=" + slimeknights.tconstruct.library.utils.ToolHelper.getFreeModifiers(pick));
            }
            // Fortune counts completed tiers; the NBT level is the tier in progress.
            if (!Integer.valueOf(expected).equals(getLevel.invoke(null, fortune, pick))) {
                throw new IllegalStateException("Lapis blocks gave level " + level + ", expected Fortune " + expected
                    + " for " + blocks + " blocks, Fortune " + getLevel.invoke(null, fortune, pick));
            }
            if ((Integer) getLevel.invoke(null, fortune, pick) >= 1000) {
                break;
            }
        }
        int level = slimeknights.tconstruct.library.modifiers.ModifierNBT.readTag(TinkerUtil.getModifierTag(pick, "luck")).level;
        if ((Integer) getLevel.invoke(null, fortune, pick) < 1000) {
            throw new IllegalStateException("Lapis blocks stopped at Luck " + level + " after " + crafts + " crafts");
        }
        System.out.println("OVERDRIVE_LUCK_BLOCKS_OK Luck " + level + " from " + blocks + " lapis blocks in " + crafts
            + " Tool Forge crafts of 4 stacks; Fortune " + getLevel.invoke(null, fortune, pick));
    }

    private void setExpanderLevel(ItemStack tool, String id, int level) throws Exception {
        net.minecraft.nbt.NBTTagCompound display = TinkerUtil.getModifierTag(tool, id);
        net.minecraft.nbt.NBTTagList base = TagUtil.getBaseModifiersTagList(tool);
        Object stored = base.getClass().getMethod("func_150305_b", int.class).invoke(base, 0);
        java.lang.reflect.Method set = display.getClass().getMethod("func_74768_a", String.class, int.class);
        set.invoke(display, "level", level);
        set.invoke(stored, "level", level);
    }

    private void checkScaling() throws Exception {
        checkStat("haste", 50, ToolHelper::getActualMiningSpeed);
        checkStat("sharpness", 72, stack -> ToolHelper.getActualDamage(stack, null));
    }

    private void checkStat(String identifier, int perLevel, java.util.function.ToDoubleFunction<ItemStack> read) throws Exception {
        slimeknights.tconstruct.library.modifiers.IModifier modifier =
            slimeknights.tconstruct.library.TinkerRegistry.getModifier(identifier);
        TinkersItem tool = (TinkersItem) ForgeRegistries.ITEMS.getValue(new ResourceLocation("tconstruct", "pickaxe"));
        double previous = Double.NEGATIVE_INFINITY;
        for (int level : new int[] {1, 100, 1000, 10000, 100000}) {
            ItemStack pick = tool.buildItem(Arrays.asList(TinkerMaterials.iron, TinkerMaterials.wood, TinkerMaterials.stone));
            slimeknights.tconstruct.library.modifiers.ModifierNBT.IntegerNBT data =
                new slimeknights.tconstruct.library.modifiers.ModifierNBT.IntegerNBT(modifier, perLevel, 0);
            data.level = level;
            data.current = Math.multiplyExact(level, perLevel);
            data.max = data.current;
            net.minecraft.nbt.NBTTagCompound modifierTag = new net.minecraft.nbt.NBTTagCompound();
            data.write(modifierTag);
            net.minecraft.nbt.NBTTagCompound root = TagUtil.getTagSafe(pick);
            net.minecraft.nbt.NBTTagList modifiers = TagUtil.getModifiersTagList(root);
            modifiers.getClass().getMethod("func_74742_a", net.minecraft.nbt.NBTBase.class).invoke(modifiers, modifierTag);
            modifier.applyEffect(root, modifierTag);
            double stat = read.applyAsDouble(pick);
            if (!(Double.isFinite(stat) && stat > previous)) {
                throw new IllegalStateException(identifier + " did not increase at level " + level + ": " + stat);
            }
            previous = stat;
        }
        System.out.println("OVERDRIVE_STAT_OK " + identifier + " levels 1, 100, 1000, 10000, 100000; max actual stat: " + previous);
    }

    private void checkSmelting(ItemStack pick) throws Exception {
        net.minecraft.server.MinecraftServer server = net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance();
        net.minecraft.world.World world = (net.minecraft.world.World) net.minecraft.server.MinecraftServer.class
            .getMethod("func_71218_a", int.class).invoke(server, 0);
        ResourceLocation oreId = new ResourceLocation("minecraft", "iron_ore");
        net.minecraft.block.Block ore = ForgeRegistries.BLOCKS.getValue(oreId);
        net.minecraft.block.state.IBlockState state = (net.minecraft.block.state.IBlockState) net.minecraft.block.Block.class
            .getMethod("func_176223_P").invoke(ore);
        java.util.List<ItemStack> drops = new java.util.ArrayList<>();
        drops.add(new ItemStack(ForgeRegistries.ITEMS.getValue(oreId)));
        net.minecraftforge.event.world.BlockEvent.HarvestDropsEvent harvest = new net.minecraftforge.event.world.BlockEvent.HarvestDropsEvent(
            world, new net.minecraft.util.math.BlockPos(0, 64, 0), state, 0, 1, drops, null, false);
        for (slimeknights.tconstruct.library.traits.ITrait trait : slimeknights.tconstruct.library.utils.TinkerUtil.getTraitsOrdered(pick)) {
            trait.blockHarvestDrops(pick, harvest);
        }
        Object actual = ItemStack.class.getMethod("func_77973_b").invoke(drops.get(0));
        if (drops.size() != 1 || actual != ForgeRegistries.ITEMS.getValue(new ResourceLocation("minecraft", "iron_ingot"))) {
            throw new IllegalStateException("Autosmelt did not produce an iron ingot");
        }
        System.out.println("OVERDRIVE_SMELT_OK iron ore to iron ingot");
    }

    private void checkGrid(ResourceLocation recipeId, String[] pattern, ResourceLocation expected) throws Exception {
        net.minecraft.inventory.Container container = new net.minecraft.inventory.Container() {
            public boolean func_75145_c(net.minecraft.entity.player.EntityPlayer player) { return false; }
            public boolean canInteractWith(net.minecraft.entity.player.EntityPlayer player) { return false; }
        };
        net.minecraft.inventory.InventoryCrafting grid = new net.minecraft.inventory.InventoryCrafting(container, 3, 3);
        java.lang.reflect.Method put = grid.getClass().getMethod("func_70299_a", int.class, ItemStack.class);
        for (int i = 0; i < pattern.length; i++) {
            if (pattern[i] != null) {
                put.invoke(grid, i, new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation("minecraft", pattern[i]))));
            }
        }
        net.minecraft.item.crafting.IRecipe recipe = ForgeRegistries.RECIPES.getValue(recipeId);
        java.lang.reflect.Method matches = net.minecraft.item.crafting.IRecipe.class.getMethod("func_77569_a",
            net.minecraft.inventory.InventoryCrafting.class, net.minecraft.world.World.class);
        if (!Boolean.TRUE.equals(matches.invoke(recipe, grid, null))) {
            throw new IllegalStateException("Classic lava crystal grid was rejected");
        }
        ItemStack result = (ItemStack) net.minecraft.item.crafting.IRecipe.class
            .getMethod("func_77572_b", net.minecraft.inventory.InventoryCrafting.class).invoke(recipe, grid);
        if (ItemStack.class.getMethod("func_77973_b").invoke(result) != ForgeRegistries.ITEMS.getValue(expected)
            || (Integer) ItemStack.class.getMethod("func_77960_j").invoke(result) != 0) {
            throw new IllegalStateException("Unexpected output for " + recipeId);
        }
        java.lang.reflect.Method remaining = net.minecraft.item.crafting.IRecipe.class.getMethod("func_179532_b",
            net.minecraft.inventory.InventoryCrafting.class);
        ItemStack bucket = (ItemStack) ((java.util.List<?>) remaining.invoke(recipe, grid)).get(4);
        Object item = ItemStack.class.getMethod("func_77973_b").invoke(bucket);
        if (item != ForgeRegistries.ITEMS.getValue(new ResourceLocation("minecraft", "bucket"))) {
            throw new IllegalStateException("Crafting did not return an empty bucket");
        }
        System.out.println("OVERDRIVE_GRID_OK " + recipeId + " pattern, output and bucket return");
    }

    private void checkSlotKit(ItemStack pick, NonNullList<ItemStack> ingredients, int meta) throws Exception {
        String id = "bonus-modifier_" + meta;
        net.minecraft.item.Item kit = ForgeRegistries.ITEMS.getValue(new ResourceLocation("tinkersaddons", "modifier_item"));
        for (int initialLevel : new int[] {1, 100, 1000, 10000, 99999, 100000}) {
            ingredients.set(0, new ItemStack(kit, 1, meta));
            ItemStack seeded = ToolBuilder.tryModifyTool(ingredients, pick, true);
            net.minecraft.nbt.NBTTagCompound display = TinkerUtil.getModifierTag(seeded, id);
            net.minecraft.nbt.NBTTagList base = TagUtil.getBaseModifiersTagList(seeded);
            Object stored = base.getClass().getMethod("func_150305_b", int.class).invoke(base, 0);
            java.lang.reflect.Method setLevel = display.getClass().getMethod("func_74768_a", String.class, int.class);
            setLevel.invoke(display, "level", initialLevel);
            setLevel.invoke(stored, "level", initialLevel);
            ToolBuilder.rebuildTool(TagUtil.getTagSafe(seeded), (TinkersItem) ForgeRegistries.ITEMS.getValue(new ResourceLocation("tconstruct", "pickaxe")));
            ingredients.set(0, new ItemStack(kit, 1, meta));
            try {
                ItemStack updated = ToolBuilder.tryModifyTool(ingredients, seeded, true);
                if (initialLevel == 100000
                    || slimeknights.tconstruct.library.modifiers.ModifierNBT.readTag(TinkerUtil.getModifierTag(updated, id)).level != initialLevel + 1
                    || ToolHelper.getFreeModifiers(updated) != ToolHelper.getFreeModifiers(seeded) + Math.max(1, meta - 1)) {
                    throw new IllegalStateException("Incorrect result for slot kit at level " + initialLevel);
                }
            } catch (slimeknights.tconstruct.library.modifiers.TinkerGuiException expected) {
                if (initialLevel != 100000) {
                    throw expected;
                }
            }
        }
    }
}






















