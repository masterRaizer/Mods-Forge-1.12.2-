package overdrivecheck;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ContainerPlayer;
import net.minecraft.inventory.ContainerWorkbench;
import net.minecraft.inventory.InventoryCraftResult;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.inventory.Slot;
import net.minecraft.inventory.SlotCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

@Mod.EventBusSubscriber(modid = "overdrivecheck")
public final class CraftingProbe {
    public static final ResourceLocation FIRST = new ResourceLocation("overdrivecheck", "choice_a");
    public static final ResourceLocation SECOND = new ResourceLocation("overdrivecheck", "choice_b");

    @SubscribeEvent
    public static void register(RegistryEvent.Register<IRecipe> event) throws Exception {
        event.getRegistry().register(recipe(FIRST, "obsidian", "bucket"));
        event.getRegistry().register(recipe(SECOND, "magma", "iron_ingot"));
    }

    private static IRecipe recipe(ResourceLocation id, String output, String remainder) throws Exception {
        NonNullList<Ingredient> ingredients = list();
        Ingredient input = (Ingredient) Ingredient.class.getMethod("func_193369_a", ItemStack[].class)
            .invoke(null, (Object) new ItemStack[] {stack("lava_bucket")});
        ingredients.add(input);
        return new ProbeRecipe(stack(output), ingredients, remainder).setRegistryName(id);
    }

    @SuppressWarnings("unchecked")
    private static <T> NonNullList<T> list() throws Exception {
        return (NonNullList<T>) NonNullList.class.getMethod("func_191196_a").invoke(null);
    }

    private static ItemStack stack(String name) {
        return new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation("minecraft", name)));
    }

    private static class ProbeRecipe extends ShapelessRecipes {
        private final String remaining;

        ProbeRecipe(ItemStack output, NonNullList<Ingredient> ingredients, String remaining) {
            super("overdrivecheck", output, ingredients);
            this.remaining = remaining;
        }

        public boolean func_192399_d() { return true; }
        public boolean isDynamic() { return true; }

        public NonNullList<ItemStack> func_179532_b(InventoryCrafting grid) {
            return remainder(grid);
        }

        public NonNullList<ItemStack> getRemainingItems(InventoryCrafting grid) {
            return remainder(grid);
        }

        @SuppressWarnings("unchecked")
        private NonNullList<ItemStack> remainder(InventoryCrafting grid) {
            try {
                int size = (Integer) InventoryCrafting.class.getMethod("func_70302_i_").invoke(grid);
                ItemStack empty = (ItemStack) ItemStack.class.getField("field_190927_a").get(null);
                NonNullList<ItemStack> result = (NonNullList<ItemStack>) NonNullList.class
                    .getMethod("func_191197_a", int.class, Object.class).invoke(null, size, empty);
                Method ingredient = InventoryCrafting.class.getMethod("func_70301_a", int.class);
                Method emptyPredicate = ItemStack.class.getMethod("func_190926_b");
                for (int i = 0; i < size; i++) {
                    if (!Boolean.TRUE.equals(emptyPredicate.invoke(ingredient.invoke(grid, i)))) {
                        result.set(i, stack(remaining));
                    }
                }
                return result;
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
        }
    }

    private static EntityPlayerMP livePlayer;
    private static InventoryCrafting liveGrid;
    private static EntityPlayerMP waitingPlayer;
    private static int delay;
    private static boolean useStation;

    @SubscribeEvent
    public static void playerLoggedIn(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent event) throws Exception {
        if (!Boolean.getBoolean("tinkersoverdrive.recipeProbeServer") || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP user = (EntityPlayerMP) event.player;
        GameProfile profile = (GameProfile) EntityPlayer.class.getMethod("func_146103_bH").invoke(user);
        if (!"OverdriveProbe".equals(profile.getName())) {
            return;
        }

        useStation = Boolean.getBoolean("tinkersoverdrive.recipeProbeStation");
        prepareLiveFixture(user, useStation);
    }

    private static void prepareLiveFixture(EntityPlayerMP user, boolean station) throws Exception {
        int dimension = net.minecraft.entity.Entity.class.getField("field_71093_bK").getInt(user);
        if (dimension != 0) {
            user.changeDimension(0, (destination, entity, yaw) -> {});
        }
        WorldServer world = (WorldServer) EntityPlayerMP.class.getMethod("func_71121_q").invoke(user);
        Object connection = EntityPlayerMP.class.getField("field_71135_a").get(user);
        connection.getClass().getMethod("func_147364_a", double.class, double.class, double.class, float.class, float.class)
            .invoke(connection, 8.5, 96.0, 7.5, 0f, 0f);
        Block floor = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("minecraft", "stone"));
        Method defaultState = Block.class.getMethod("func_176223_P");
        Method place = World.class.getMethod("func_180501_a", BlockPos.class, IBlockState.class, int.class);
        place.invoke(world, new BlockPos(8, 95, 7), defaultState.invoke(floor), 3);
        BlockPos table = station ? new BlockPos(9, 96, 8) : new BlockPos(8, 96, 8);
        Block block = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(station ? "tconstruct:tooltables" : "minecraft:crafting_table"));
        IBlockState state = station ? findStationState(world, block) : (IBlockState) defaultState.invoke(block);
        place.invoke(world, table, state, 3);
        waitingPlayer = user;
        delay = 100;
    }

    private static void openLiveFixture(EntityPlayerMP user, boolean station) throws Exception {
        WorldServer world = (WorldServer) EntityPlayerMP.class.getMethod("func_71121_q").invoke(user);
        BlockPos table = station ? new BlockPos(9, 96, 8) : new BlockPos(8, 96, 8);
        IBlockState state = (IBlockState) World.class.getMethod("func_180495_p", BlockPos.class).invoke(world, table);
        Block block = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(station ? "tconstruct:tooltables" : "minecraft:crafting_table"));
        Block.class.getMethod("func_180639_a", World.class, BlockPos.class, IBlockState.class, EntityPlayer.class,
            net.minecraft.util.EnumHand.class, net.minecraft.util.EnumFacing.class, float.class, float.class, float.class)
            .invoke(block, world, table, state, user, net.minecraft.util.EnumHand.MAIN_HAND, net.minecraft.util.EnumFacing.NORTH,
                0.5f, 0.5f, 0.5f);

        Container container = (Container) EntityPlayer.class.getField("field_71070_bA").get(user);
        Class<?> choices = Class.forName("overdrive.crafting.RecipeChoices");
        Object grid = choices.getMethod("grid", Container.class).invoke(null, container);
        liveGrid = (InventoryCrafting) grid.getClass().getField("matrix").get(grid);
        livePlayer = user;
        InventoryCrafting.class.getMethod("func_70299_a", int.class, ItemStack.class).invoke(liveGrid, 0, stack("lava_bucket"));
        int window = Container.class.getField("field_75152_c").getInt(container);
        if (!Boolean.TRUE.equals(choices.getMethod("select", EntityPlayerMP.class, int.class, ResourceLocation.class)
            .invoke(null, user, window, FIRST))) {
            throw new IllegalStateException("Could not establish the first recipe before opening the selection menu");
        }
        System.out.println("OVERDRIVE_RECIPE_FIXTURE_READY " + container.getClass().getName());
    }

    @SubscribeEvent
    public static void validateLiveReceipt(net.minecraftforge.fml.common.gameevent.TickEvent.ServerTickEvent event) throws Exception {
        if (event.phase != net.minecraftforge.fml.common.gameevent.TickEvent.Phase.END) {
            return;
        }
        if (waitingPlayer != null && --delay == 0) {
            EntityPlayerMP player = waitingPlayer;
            waitingPlayer = null;
            openLiveFixture(player, useStation);
        }
        if (livePlayer == null) {
            return;
        }
        ItemStack remainder = (ItemStack) InventoryCrafting.class.getMethod("func_70301_a", int.class).invoke(liveGrid, 0);
        Method item = ItemStack.class.getMethod("func_77973_b");
        if (item.invoke(remainder) != item.invoke(stack("iron_ingot"))) {
            return;
        }
        InventoryPlayer inventory = (InventoryPlayer) EntityPlayer.class.getField("field_71071_by").get(livePlayer);
        Object carried = InventoryPlayer.class.getMethod("func_70445_o").invoke(inventory);
        if (item.invoke(carried) != item.invoke(stack("magma"))) {
            throw new IllegalStateException("Server did not return the result belonging to the selected recipe");
        }
        boolean craftedAtStation = useStation;
        if (craftedAtStation && Boolean.getBoolean("tinkersoverdrive.recipeProbeBoth")) {
            EntityPlayerMP.class.getMethod("func_71128_l").invoke(livePlayer);
            InventoryPlayer.class.getMethod("func_70437_b", ItemStack.class)
                .invoke(inventory, ItemStack.class.getField("field_190927_a").get(null));
            useStation = false;
            prepareLiveFixture(livePlayer, false);
        }
        livePlayer = null;
        liveGrid = null;
        System.out.println("OVERDRIVE_RECIPE_" + (craftedAtStation ? "STATION_" : "") + "SERVER_OK native click delivered magma and the selected recipe's remainder");
    }


    public static void verify() throws Exception {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        WorldServer world = (WorldServer) MinecraftServer.class.getMethod("func_71218_a", int.class).invoke(server, 0);
        FakePlayer user = FakePlayerFactory.get(world, new GameProfile(UUID.fromString("accfb298-15d7-460b-9dba-c1eb28c27254"), "[RecipeCheck]"));
        new NetHandlerPlayServer(server, new NetworkManager(EnumPacketDirection.SERVERBOUND), user);
        EntityPlayer.class.getMethod("func_70080_a", double.class, double.class, double.class, float.class, float.class)
            .invoke(user, 8.5, 96.0, 7.5, 0f, 0f);
        BlockPos table = new BlockPos(8, 96, 8);
        Block workbench = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("minecraft", "crafting_table"));
        World.class.getMethod("func_180501_a", BlockPos.class, IBlockState.class, int.class)
            .invoke(world, table, Block.class.getMethod("func_176223_P").invoke(workbench), 3);
        InventoryPlayer inventory = (InventoryPlayer) EntityPlayer.class.getField("field_71071_by").get(user);

        checkContainer(user, world, new ContainerWorkbench(inventory, world, table), 44);
        checkPackOverlap(user, world, new ContainerWorkbench(inventory, world, table));
        checkContainer(user, world, new ContainerPlayer(inventory, true, user), 0);
        checkContainer(user, world, makeTinkersStation(world, inventory), 47);
        System.out.println("OVERDRIVE_RECIPES_OK workbench, inventory and Tinkers station selected the second recipe, gave its remainder and reset when input changed");
    }

    private static Container makeTinkersStation(World world, InventoryPlayer inventory) throws Exception {
        Block block = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("tconstruct", "tooltables"));
        if (block == null) {
            throw new IllegalStateException("Tool tables block is missing");
        }
        BlockPos pos = new BlockPos(9, 96, 8);
        IBlockState state = findStationState(world, block);
        World.class.getMethod("func_180501_a", BlockPos.class, IBlockState.class, int.class).invoke(world, pos, state, 3);
        slimeknights.tconstruct.tools.common.tileentity.TileCraftingStation tile =
            (slimeknights.tconstruct.tools.common.tileentity.TileCraftingStation) World.class
                .getMethod("func_175625_s", BlockPos.class).invoke(world, pos);
        return tile.createContainer(inventory, world, pos);
    }

    private static IBlockState findStationState(World world, Block block) throws Exception {
        Object stateContainer = Block.class.getMethod("func_176194_O").invoke(block);
        List<?> states = (List<?>) stateContainer.getClass().getMethod("func_177619_a").invoke(stateContainer);
        for (Object state : states) {
            if (block.createTileEntity(world, (IBlockState) state)
                instanceof slimeknights.tconstruct.tools.common.tileentity.TileCraftingStation) {
                return (IBlockState) state;
            }
        }
        throw new IllegalStateException("No block state for the Tinkers crafting station");
    }
    private static void checkPackOverlap(EntityPlayerMP user, World world, Container container) throws Exception {
        if (!Boolean.getBoolean("tinkersoverdrive.recipeProbePack")) {
            return;
        }

        int window = 72;
        Container.class.getField("field_75152_c").setInt(container, window);
        EntityPlayer.class.getField("field_71070_bA").set(user, container);
        Class<?> choices = Class.forName("overdrive.crafting.RecipeChoices");
        Object found = choices.getMethod("grid", Container.class).invoke(null, container);
        InventoryCrafting grid = (InventoryCrafting) found.getClass().getField("matrix").get(found);
        Slot slot = (Slot) found.getClass().getField("result").get(found);
        Method put = InventoryCrafting.class.getMethod("func_70299_a", int.class, ItemStack.class);
        Method copy = ItemStack.class.getMethod("func_77946_l");
        Method equal = ItemStack.class.getMethod("func_77989_b", ItemStack.class, ItemStack.class);
        Method allChoices = choices.getMethod("choices", InventoryCrafting.class, World.class);
        Method select = choices.getMethod("select", EntityPlayerMP.class, int.class, ResourceLocation.class);
        ItemStack empty = (ItemStack) ItemStack.class.getField("field_190927_a").get(null);
        int[] ring = {1, 3, 5, 7};
        int[] full = {0, 1, 2, 3, 4, 5, 6, 7, 8};
        for (String material : new String[] {"stickWood", "gemPeridot", "gemRuby", "gemSapphire", "ingotCopper", "ingotTin"}) {
            List<ItemStack> ores = net.minecraftforge.oredict.OreDictionary.getOres(material);
            if (ores.isEmpty()) {
                continue;
            }
            for (int position : full) {
                put.invoke(grid, position, empty);
            }
            for (int position : "stickWood".equals(material) ? ring : full) {
                put.invoke(grid, position, copy.invoke(ores.get(0)));
            }
            List<?> entries = (List<?>) allChoices.invoke(null, grid, world);
            for (Object first : entries) {
                ResourceLocation a = (ResourceLocation) first.getClass().getField("recipe").get(first);
                ItemStack firstOutput = (ItemStack) first.getClass().getField("output").get(first);
                for (Object second : entries) {
                    ResourceLocation b = (ResourceLocation) second.getClass().getField("recipe").get(second);
                    ItemStack secondOutput = (ItemStack) second.getClass().getField("output").get(second);
                    if (a.toString().split(":", 2)[0].equals(b.toString().split(":", 2)[0]) ||
                        Boolean.TRUE.equals(equal.invoke(null, firstOutput, secondOutput))) {
                        continue;
                    }
                    for (Object entry : new Object[] {first, second}) {
                        ResourceLocation id = (ResourceLocation) entry.getClass().getField("recipe").get(entry);
                        ItemStack expected = (ItemStack) entry.getClass().getField("output").get(entry);
                        if (!Boolean.TRUE.equals(select.invoke(null, user, window, id)) ||
                            !Boolean.TRUE.equals(equal.invoke(null, expected, Slot.class.getMethod("func_75211_c").invoke(slot)))) {
                            throw new IllegalStateException("Output mismatch in the pack's own recipe " + id);
                        }
                    }
                    System.out.println("OVERDRIVE_PACK_RECIPES_OK " + material + " switches between " + a + " and " + b);
                    return;
                }
            }
        }
        throw new IllegalStateException("No live pack conflict among the known patterns");
    }
    private static void checkContainer(EntityPlayerMP user, World world, Container container, int window) throws Exception {
        Container.class.getField("field_75152_c").setInt(container, window);
        EntityPlayer.class.getField("field_71070_bA").set(user, container);
        Class<?> choices = Class.forName("overdrive.crafting.RecipeChoices");
        Object found = choices.getMethod("grid", Container.class).invoke(null, container);
        if (found == null) {
            throw new IllegalStateException("No result slot detected");
        }
        InventoryCrafting grid = (InventoryCrafting) found.getClass().getField("matrix").get(found);
        Slot slot = (Slot) found.getClass().getField("result").get(found);
        Method put = InventoryCrafting.class.getMethod("func_70299_a", int.class, ItemStack.class);
        put.invoke(grid, 0, stack("lava_bucket"));

        List<?> options = (List<?>) choices.getMethod("choices", InventoryCrafting.class, World.class).invoke(null, grid, world);
        if (options.size() < 2) {
            throw new IllegalStateException("Both matching recipes must be listed");
        }
        Method select = choices.getMethod("select", EntityPlayerMP.class, int.class, ResourceLocation.class);
        if (!Boolean.TRUE.equals(select.invoke(null, user, window, SECOND))
            || Boolean.TRUE.equals(select.invoke(null, user, window + 1, FIRST))) {
            throw new IllegalStateException("Server accepted the wrong window or rejected the requested current result");
        }

        InventoryCraftResult result = (InventoryCraftResult) Slot.class.getField("field_75224_c").get(slot);
        IRecipe chosen = (IRecipe) InventoryCraftResult.class.getMethod("func_193055_i").invoke(result);
        ItemStack output = (ItemStack) Slot.class.getMethod("func_75211_c").invoke(slot);
        Method item = ItemStack.class.getMethod("func_77973_b");
        if (chosen == null || !SECOND.equals(chosen.getRegistryName()) || item.invoke(output) != item.invoke(stack("magma"))) {
            throw new IllegalStateException("Output does not match the selected recipe");
        }
        List<?> remaining = (List<?>) CraftingManager.class.getMethod("func_180303_b", InventoryCrafting.class, World.class)
            .invoke(null, grid, world);
        if (item.invoke(remaining.get(0)) != item.invoke(stack("iron_ingot"))) {
            throw new IllegalStateException("The selected recipe's remainder was replaced by the first recipe's remainder");
        }

        SlotCrafting.class.getMethod("func_190901_a", EntityPlayer.class, ItemStack.class).invoke(slot, user, output);
        Object actualRemainder = InventoryCrafting.class.getMethod("func_70301_a", int.class).invoke(grid, 0);
        if (item.invoke(actualRemainder) != item.invoke(stack("iron_ingot"))) {
            throw new IllegalStateException("Taking the result did not leave the selected recipe's remainder");
        }
        if (choices.getMethod("matchingChoice", InventoryCrafting.class, World.class).invoke(null, grid, world) != null) {
            throw new IllegalStateException("An incompatible choice remained after the input changed");
        }
    }
}




