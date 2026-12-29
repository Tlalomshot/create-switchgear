package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.google.gson.JsonParser;
import com.switchgear.Switchgear;
import com.switchgear.door.DoorBlock;
import com.switchgear.door.DoorBlockEntity;
import com.switchgear.door.DoorDevice;
import com.switchgear.door.DoorState;
import com.switchgear.door.DoorStyle;
import com.switchgear.variant.StylePayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** The looks of the doors: chosen on the item, kept in the world, and given to a whole cabinet at once. */
@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class DoorStyleTests {
    private static final BlockPos DOOR = new BlockPos(4, 2, 3);

    private static ItemStack item(DoorStyle style) {
        return style.set(new ItemStack(Switchgear.DOOR.get(), 8));
    }

    private static void place(Kit kit, BlockPos door, ItemStack stack) {
        kit.helper.setBlock(door.south(), CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
        BlockPos panel = kit.helper.absolutePos(door.south());
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        ((net.minecraft.world.item.BlockItem) stack.getItem()).place(new BlockPlaceContext(kit.player, InteractionHand.MAIN_HAND, stack,
                new BlockHitResult(Vec3.atCenterOf(panel).add(0, 0, -0.5), Direction.NORTH, panel, false)));
        kit.helper.assertTrue(kit.helper.getBlockState(door).is(Switchgear.DOOR.get()), "not placed at " + door);
    }

    private static DoorState state(Kit kit, BlockPos door) {
        return kit.device(door, DoorDevice.class).state;
    }

    private static void use(Kit kit, BlockPos door, ItemStack stack) {
        BlockPos abs = kit.helper.absolutePos(door);
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        kit.helper.getLevel().getBlockState(abs).useItemOn(stack, kit.helper.getLevel(), kit.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atLowerCornerOf(abs).add(0.5, 0.95, 13 / 16d), Direction.NORTH, abs, false));
    }

    @GameTest(template = "empty")
    public static void looksAreKept(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        for (DoorStyle style : DoorStyle.values()) {
            place(kit, DOOR, item(style));
            helper.assertTrue(state(kit, DOOR).style == style, style + " was placed as " + state(kit, DOOR).style);
            BlockPos abs = helper.absolutePos(DOOR);
            var be = (DoorBlockEntity) helper.getLevel().getBlockEntity(abs);
            helper.assertTrue(be.state.style == style, "the players see " + be.state.style);
            DoorState loaded = new DoorState();
            loaded.read(state(kit, DOOR).write());
            helper.assertTrue(loaded.style == style, style + " is loaded as " + loaded.style);
            var drops = Block.getDrops(helper.getLevel().getBlockState(abs), helper.getLevel(), abs, be);
            helper.assertTrue(drops.size() == 1 && DoorStyle.of(drops.getFirst()) == style, style + " drops " + drops);
            helper.assertTrue(ItemStack.isSameItemSameComponents(drops.getFirst(), item(style)), "does not stack with a new one");
            helper.setBlock(DOOR, net.minecraft.world.level.block.Blocks.AIR);
        }
        // An unknown number, for example from a newer version
        var tag = new DoorState().write();
        tag.putInt("Style", 99);
        DoorState loaded = new DoorState();
        loaded.read(tag);
        helper.assertTrue(loaded.style == DoorStyle.ORIGINAL, "unknown look " + loaded.style);
        helper.succeed();
    }

    /** A plain door looks like its neighbours. Another look in the hand changes all of them, a dye only some looks. */
    @GameTest(template = "empty")
    public static void cabinetsChangeTogether(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos[] doors = {DOOR, DOOR.above(), DOOR.east(), DOOR.east().above()};
        place(kit, doors[0], item(DoorStyle.GLASS));
        for (int i = 1; i < doors.length; i++)
            place(kit, doors[i], item(DoorStyle.ORIGINAL));
        for (BlockPos door : doors)
            helper.assertTrue(state(kit, door).style == DoorStyle.GLASS, "a plain one next to glass is " + state(kit, door).style);
        ItemStack hazard = item(DoorStyle.HAZARD);
        use(kit, doors[3], hazard);
        for (BlockPos door : doors)
            helper.assertTrue(state(kit, door).style == DoorStyle.HAZARD && !helper.getBlockState(door).getValue(DoorBlock.OPEN), "is " + state(kit, door).style);
        helper.assertTrue(hazard.getCount() == 8, "uses up doors");
        use(kit, doors[0], new ItemStack(Items.RED_DYE));
        helper.assertTrue(state(kit, doors[0]).color == null, "paints over the stripes");
        use(kit, doors[0], item(DoorStyle.STEEL));
        use(kit, doors[0], new ItemStack(Items.RED_DYE));
        helper.assertTrue(state(kit, doors[2]).color == DyeColor.RED, "steel cannot be painted");
        // The same look as before opens it, as any other item does.
        use(kit, doors[0], item(DoorStyle.STEEL));
        helper.assertTrue(helper.getBlockState(doors[1]).getValue(DoorBlock.OPEN), "does not open");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void packetsAndModels(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        for (ItemStack stack : new ItemStack[]{new ItemStack(Switchgear.DOOR.get(), 3), Switchgear.CABINET_MODULE.toStack(3)}) {
            kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            for (int i = DoorStyle.values().length - 1; i >= 0; i--)
                helper.assertTrue(new StylePayload(i).apply(kit.player) && DoorStyle.of(kit.player.getMainHandItem()).ordinal() == i && kit.player.getMainHandItem().getCount() == 3, "look " + i);
            for (int wrong : new int[]{-1, DoorStyle.values().length, Integer.MAX_VALUE})
                helper.assertFalse(new StylePayload(wrong).apply(kit.player), "accepts " + wrong);
        }
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE));
        helper.assertFalse(new StylePayload(1).apply(kit.player), "changes a stone");

        for (DoorStyle style : DoorStyle.values()) {
            if (style == DoorStyle.ORIGINAL)
                continue;
            for (int ends = 0; ends < 16; ends++)
                exists(helper, "models/block/part/door_" + style.id() + "_" + ends + ".json");
            exists(helper, "models/block/part/door_" + style.id() + "_handle.json");
            exists(helper, "models/item/door_" + style.id() + ".json");
        }
        for (int ends = 0; ends < 16; ends++)
            exists(helper, "models/block/part/door_glass_pane_" + ends + ".json");
        for (int ends : new int[]{5, 7, 13, 15})
            for (DoorStyle style : new DoorStyle[]{DoorStyle.LOUVRED, DoorStyle.BLUE})
                exists(helper, "models/block/part/door_" + style.id() + "_sign_" + ends + ".json");
        try (var in = Switchgear.class.getResourceAsStream("/assets/switchgear/models/item/panel_door.json")) {
            int looks = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("overrides").size();
            helper.assertTrue(looks == DoorStyle.values().length - 1, looks + " looks of the item");
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        helper.succeed();
    }

    private static void exists(GameTestHelper helper, String path) {
        helper.assertTrue(Switchgear.class.getResource("/assets/switchgear/" + path) != null, "no " + path);
    }
}