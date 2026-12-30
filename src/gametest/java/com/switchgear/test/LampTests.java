package com.switchgear.test;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import com.switchgear.Switchgear;
import com.switchgear.light.HomeStyle;
import com.switchgear.light.LampBlock;
import com.switchgear.light.LampKind;
import com.switchgear.light.LightSwitchBlock;
import com.switchgear.light.SwitchKind;
import com.switchgear.slider.SliderPayload;
import com.switchgear.slider.SliderTarget;
import com.switchgear.socket.SocketBlock;
import com.switchgear.socket.SocketKind;
import com.switchgear.variant.StylePayload;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Lamps and light switches for a house. */
@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class LampTests {
    private static final BlockPos SOURCE = new BlockPos(1, 2, 1), FIRST = new BlockPos(3, 2, 4), SECOND = new BlockPos(5, 2, 4), LAMP = new BlockPos(3, 2, 6), OTHER = new BlockPos(5, 2, 6);

    private static BlockState lamp(LampKind kind) {
        return Switchgear.LAMPS.get(kind).get().defaultBlockState();
    }

    private static BlockState light(SwitchKind kind) {
        return Switchgear.LIGHT_SWITCHES.get(kind).get().defaultBlockState();
    }

    private static int light(GameTestHelper helper, BlockPos pos) {
        return helper.getBlockState(pos).getValue(LampBlock.LIGHT);
    }

    /** Clicks on the front of a switch that faces north. @param x in pixels of the model, which grow to the left */
    private static void press(Kit kit, BlockPos pos, double x) {
        BlockPos abs = kit.helper.absolutePos(pos);
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        kit.helper.getLevel().getBlockState(abs).useItemOn(ItemStack.EMPTY, kit.helper.getLevel(), kit.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atLowerCornerOf(abs).add(x / 16, 0.5, 0.9), Direction.NORTH, abs, false));
    }

    private static List<Block> all() {
        List<Block> all = new ArrayList<>();
        Switchgear.LAMPS.values().forEach(lamp -> all.add(lamp.get()));
        Switchgear.LIGHT_SWITCHES.values().forEach(one -> all.add(one.get()));
        return all;
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 200)
    public static void lightFollowsTheVoltage(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(SOURCE);
        helper.setBlock(LAMP, lamp(LampKind.CEILING));
        helper.setBlock(OTHER, lamp(LampKind.FLOOR));
        helper.setBlock(OTHER.above(), Switchgear.FLOOR_LAMP_TOP.get());
        helper.startSequence().thenIdle(3).thenExecute(() -> {
            for (BlockPos lamp : new BlockPos[]{LAMP, OTHER}) {
                kit.wire(kit.plus(SOURCE), kit.node(lamp, 0));
                kit.wire(kit.minus(SOURCE), kit.node(lamp, 1));
            }
            kit.ac(SOURCE, 230, 0);
        }).thenIdle(30).thenExecute(() -> {
            helper.assertTrue(light(helper, LAMP) == 15, "230 V AC make " + light(helper, LAMP));
            helper.assertTrue(light(helper, OTHER.above()) == 15 && helper.getBlockState(OTHER.above()).getLightEmission(helper.getLevel(), helper.absolutePos(OTHER.above())) == 15, "the shade is dark");
        }).thenExecuteFor(40, () -> helper.assertTrue(light(helper, LAMP) == 15, "it flickers: " + light(helper, LAMP)))
                .thenExecute(() -> kit.ac(SOURCE, 115, 0)).thenIdle(30).thenExecute(() -> helper.assertTrue(light(helper, LAMP) == 7 || light(helper, LAMP) == 8, "115 V make " + light(helper, LAMP)))
                .thenExecute(() -> kit.ac(SOURCE, 0, 0)).thenIdle(20).thenExecute(() -> helper.assertTrue(light(helper, LAMP) == 0 && light(helper, OTHER.above()) == 0, "shines without voltage")).thenSucceed();
    }

    /** Two switches for one lamp: each of them changes it, whatever the other one does. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void switchedFromTwoPlaces(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(SOURCE);
        helper.setBlock(FIRST, light(SwitchKind.SINGLE));
        helper.setBlock(SECOND, light(SwitchKind.SINGLE));
        helper.setBlock(LAMP, lamp(LampKind.WALL));
        var sequence = helper.startSequence().thenIdle(3).thenExecute(() -> {
            kit.volts(SOURCE, 230);
            kit.wire(kit.plus(SOURCE), kit.node(FIRST, 0));
            kit.wire(kit.node(FIRST, 1), kit.node(SECOND, 1));
            kit.wire(kit.node(FIRST, 2), kit.node(SECOND, 2));
            kit.wire(kit.node(SECOND, 0), kit.node(LAMP, 0));
            kit.wire(kit.minus(SOURCE), kit.node(LAMP, 1));
        });
        boolean on = true;
        for (BlockPos pressed : new BlockPos[]{null, FIRST, SECOND, SECOND, FIRST, SECOND}) {
            boolean expected = pressed == null ? on : (on = !on);
            sequence = sequence.thenExecute(() -> {
                if (pressed != null)
                    press(kit, pressed, 8);
            }).thenIdle(15).thenExecute(() -> helper.assertTrue(light(helper, LAMP) == (expected ? 15 : 0), "after " + pressed + " it is " + light(helper, LAMP)));
        }
        sequence.thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void eachKeyHasItsLamp(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(SOURCE);
        helper.setBlock(FIRST, light(SwitchKind.DOUBLE));
        helper.setBlock(LAMP, lamp(LampKind.WALL));
        helper.setBlock(OTHER, lamp(LampKind.HANGING));
        helper.startSequence().thenIdle(3).thenExecute(() -> {
            kit.volts(SOURCE, 230);
            kit.wire(kit.plus(SOURCE), kit.node(FIRST, 0));
            kit.wire(kit.node(FIRST, 1), kit.node(LAMP, 0));
            kit.wire(kit.node(FIRST, 2), kit.node(OTHER, 0));
            kit.wire(kit.minus(SOURCE), kit.node(LAMP, 1));
            kit.wire(kit.minus(SOURCE), kit.node(OTHER, 1));
            press(kit, FIRST, 9.5);
        }).thenIdle(15).thenExecute(() -> {
            helper.assertTrue(light(helper, LAMP) == 15 && light(helper, OTHER) == 0, "left: " + light(helper, LAMP) + ", " + light(helper, OTHER));
            press(kit, FIRST, 6.5);
        }).thenIdle(15).thenExecute(() -> {
            helper.assertTrue(light(helper, LAMP) == 15 && light(helper, OTHER) == 15, "both: " + light(helper, LAMP) + ", " + light(helper, OTHER));
            press(kit, FIRST, 9.5);
        }).thenIdle(15).thenExecute(() -> helper.assertTrue(light(helper, LAMP) == 0 && light(helper, OTHER) == 15, "right: " + light(helper, LAMP) + ", " + light(helper, OTHER))).thenSucceed();
    }

    /** The same share of the voltage for one lamp and for two, with AC. */
    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 300)
    public static void dimmerSetsTheBrightness(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(SOURCE);
        helper.setBlock(FIRST, light(SwitchKind.DIMMER));
        helper.setBlock(LAMP, lamp(LampKind.CEILING));
        helper.setBlock(OTHER, lamp(LampKind.WALL));
        BlockPos abs = helper.absolutePos(FIRST);
        kit.player.setPos(abs.getX() + 0.5, abs.getY(), abs.getZ() - 1.5);
        helper.startSequence().thenIdle(3).thenExecute(() -> {
            kit.ac(SOURCE, 230, 0);
            kit.wire(kit.plus(SOURCE), kit.node(FIRST, 0));
            kit.wire(kit.minus(SOURCE), kit.node(FIRST, 2));
            kit.wire(kit.node(FIRST, 1), kit.node(LAMP, 0));
            kit.wire(kit.minus(SOURCE), kit.node(LAMP, 1));
            kit.wire(kit.minus(SOURCE), kit.node(OTHER, 1));
            var target = SliderTarget.find(helper.getLevel(), kit.player, ItemStack.EMPTY, new BlockHitResult(Vec3.atCenterOf(abs), Direction.NORTH, abs, false));
            helper.assertTrue(target != null && target.slider().count() == 10 && target.slider().value() == 9, "slider " + target);
            press(kit, FIRST, 8);
        }).thenIdle(40).thenExecute(() -> {
            helper.assertTrue(light(helper, LAMP) == 15, "full: " + light(helper, LAMP));
            helper.assertFalse(new SliderPayload(abs, 0, 0, 10).apply(kit.player) || new SliderPayload(abs, 0, 0, -1).apply(kit.player) || new SliderPayload(abs, 0, 1, 3).apply(kit.player), "accepts anything");
            helper.assertTrue(new SliderPayload(abs, 0, 0, 3).apply(kit.player), "refused");
        }).thenIdle(50).thenExecute(() -> {
            helper.assertTrue(light(helper, LAMP) == 6, "40%: " + light(helper, LAMP));
            kit.wire(kit.node(FIRST, 1), kit.node(OTHER, 0));
        }).thenIdle(50).thenExecuteFor(30, () -> helper.assertTrue(light(helper, LAMP) == 6 && light(helper, OTHER) == 6, "two at 40%: " + light(helper, LAMP) + ", " + light(helper, OTHER)))
                .thenExecute(() -> press(kit, FIRST, 8)).thenIdle(20).thenExecute(() -> {
                    helper.assertTrue(light(helper, LAMP) == 0, "off: " + light(helper, LAMP));
                    helper.assertTrue(helper.getBlockState(FIRST).getValue(LightSwitchBlock.LEVEL) == 4, "forgot its setting");
                    press(kit, FIRST, 8);
                }).thenIdle(30).thenExecute(() -> helper.assertTrue(light(helper, LAMP) == 6, "on again: " + light(helper, LAMP))).thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void tooMuchCurrentOpensTheSwitch(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(SOURCE);
        helper.setBlock(FIRST, light(SwitchKind.DOUBLE).setValue(LightSwitchBlock.ON, true));
        kit.resistor(LAMP);
        helper.startSequence().thenIdle(3).thenExecute(() -> {
            kit.volts(SOURCE, 230);
            kit.ohms(LAMP, 230 / 50d);
            kit.wire(kit.plus(SOURCE), kit.node(FIRST, 0));
            kit.wire(kit.node(FIRST, 1), kit.node(LAMP, 0));
            kit.wire(kit.minus(SOURCE), kit.node(LAMP, 1));
        }).thenWaitUntil(() -> helper.assertFalse(helper.getBlockState(FIRST).getValue(LightSwitchBlock.ON), "still on")).thenSucceed();
    }

    /** From the hand into the world and back, and a click with another look. */
    @GameTest(template = "empty")
    public static void looksAreKept(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos wall = LAMP.south(), abs = helper.absolutePos(LAMP), behind = helper.absolutePos(wall);
        helper.setBlock(wall, Blocks.STONE);
        for (Block block : all())
            for (HomeStyle style : HomeStyle.values()) {
                ItemStack stack = new ItemStack(block, 3);
                kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                helper.assertTrue(new StylePayload(style.ordinal()).apply(kit.player) && HomeStyle.of(stack) == style, "not chosen: " + style);
                helper.assertFalse(new StylePayload(HomeStyle.values().length).apply(kit.player) || new StylePayload(-1).apply(kit.player), "accepts anything");
                ((BlockItem) stack.getItem()).place(new BlockPlaceContext(kit.player, InteractionHand.MAIN_HAND, stack, new BlockHitResult(Vec3.atCenterOf(behind).add(0, 0, -0.5), Direction.NORTH, behind, false)));
                BlockState state = helper.getBlockState(LAMP);
                helper.assertTrue(state.is(block) && state.getValue(HomeStyle.PROPERTY) == style, style + " was placed as " + state);
                helper.assertTrue(HomeStyle.of(block.getCloneItemStack(state, null, helper.getLevel(), abs, kit.player)) == style, "picked another look");
                var drops = Block.getDrops(state, helper.getLevel(), abs, null);
                helper.assertTrue(drops.size() == 1 && drops.getFirst().is(block.asItem()) && HomeStyle.of(drops.getFirst()) == style, style + " drops " + drops);
                HomeStyle next = HomeStyle.values()[(style.ordinal() + 1) % 3];
                ItemStack other = next.set(new ItemStack(block));
                state.useItemOn(other, helper.getLevel(), kit.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(abs), Direction.NORTH, abs, false));
                helper.assertTrue(helper.getBlockState(LAMP).getValue(HomeStyle.PROPERTY) == next && other.getCount() == 1, "did not change to " + next);
                helper.setBlock(LAMP, Blocks.AIR);
            }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void floorLampIsOneThing(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos ground = helper.absolutePos(LAMP.below());
        helper.setBlock(LAMP.below(), Blocks.STONE);
        ItemStack stack = HomeStyle.WOOD.set(Switchgear.LAMPS.get(LampKind.FLOOR).toStack(3));
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var place = new BlockHitResult(Vec3.atCenterOf(ground).add(0, 0.5, 0), Direction.UP, ground, false);
        helper.setBlock(LAMP.above(), Blocks.STONE);
        ((BlockItem) stack.getItem()).place(new BlockPlaceContext(kit.player, InteractionHand.MAIN_HAND, stack, place));
        helper.assertTrue(helper.getBlockState(LAMP).isAir() && stack.getCount() == 3, "placed without room for it");
        helper.setBlock(LAMP.above(), Blocks.AIR);
        ((BlockItem) stack.getItem()).place(new BlockPlaceContext(kit.player, InteractionHand.MAIN_HAND, stack, place));
        BlockState top = helper.getBlockState(LAMP.above());
        helper.assertTrue(top.is(Switchgear.FLOOR_LAMP_TOP.get()) && top.getValue(HomeStyle.PROPERTY) == HomeStyle.WOOD, "above it is " + top);
        helper.assertTrue(ItemRequirement.of(top, null).isEmpty(), "a schematic wants something for the upper half");
        // Taking away either half takes away both, and drops one lamp.
        helper.getLevel().destroyBlock(helper.absolutePos(LAMP.above()), true);
        helper.assertTrue(helper.getBlockState(LAMP).isAir() && helper.getBlockState(LAMP.above()).isAir(), "a half is left");
        helper.assertItemEntityCountIs(stack.getItem(), LAMP, 2, 1);
        ((BlockItem) stack.getItem()).place(new BlockPlaceContext(kit.player, InteractionHand.MAIN_HAND, stack, place));
        helper.getLevel().destroyBlock(helper.absolutePos(LAMP), true);
        helper.assertTrue(helper.getBlockState(LAMP).isAir() && helper.getBlockState(LAMP.above()).isAir(), "the upper half is left");
        helper.assertItemEntityCountIs(stack.getItem(), LAMP, 2, 2);
        helper.succeed();
    }

    /** A lamp takes the plug of the single phase socket. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void floorLampHasAPlug(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(SOURCE);
        helper.setBlock(FIRST, Switchgear.SOCKETS.get(SocketKind.SINGLE_PHASE).get().defaultBlockState().setValue(SocketBlock.FACING, Direction.NORTH));
        helper.setBlock(LAMP, lamp(LampKind.FLOOR));
        helper.setBlock(LAMP.above(), Switchgear.FLOOR_LAMP_TOP.get());
        helper.startSequence().thenIdle(3).thenExecute(() -> {
            kit.volts(SOURCE, 230);
            kit.wire(kit.plus(SOURCE), kit.node(FIRST, 0));
            kit.wire(kit.minus(SOURCE), kit.node(FIRST, 3));
            ItemStack plug = Switchgear.PLUGS.get(SocketKind.SINGLE_PHASE).toStack();
            plug.set(Switchgear.PLUG_MACHINE.get(), helper.absolutePos(LAMP));
            BlockPos abs = helper.absolutePos(FIRST);
            helper.getLevel().getBlockState(abs).useItemOn(plug, helper.getLevel(), kit.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(abs), Direction.NORTH, abs, false));
        }).thenIdle(20).thenExecute(() -> helper.assertTrue(light(helper, LAMP.above()) == 15, "plugged in it is " + light(helper, LAMP.above()))).thenSucceed();
    }

    /** Every terminal is on something that one can see and click on, in every look and direction. */
    @GameTest(template = "empty")
    public static void terminalsAreOnTheModel(GameTestHelper helper) {
        for (Block block : all()) {
            String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getPath();
            JsonObject variants = json("blockstates/" + id + ".json").getAsJsonObject("variants");
            for (HomeStyle style : HomeStyle.values())
                for (Direction facing : Direction.values()) {
                    BlockState state = block.defaultBlockState().setValue(HomeStyle.PROPERTY, style);
                    var property = block instanceof LampBlock ? BlockStateProperties.FACING : BlockStateProperties.HORIZONTAL_FACING;
                    boolean turns = !(block instanceof LampBlock lamp) || lamp.kind.turns();
                    if (!property.getPossibleValues().contains(facing) || !turns && state.getValue(property) != facing)
                        continue;
                    BlockState turned = state.setValue(property, facing);
                    JsonObject variant = variants.entrySet().stream().filter(entry -> matches(turned, entry.getKey())).findFirst().orElseThrow(() -> new IllegalStateException("no model for " + turned)).getValue().getAsJsonObject();
                    var parts = json("models/" + variant.get("model").getAsString().substring("switchgear:".length()) + ".json").getAsJsonArray("elements");
                    var shape = turned.getShape(helper.getLevel(), BlockPos.ZERO);
                    ((ElectricalDeviceBlock<?>) block).getNodePositions(helper.getLevel(), BlockPos.ZERO, turned).forEach((node, at) -> {
                        Vec3 back = unturn(at, variant.has("x") ? variant.get("x").getAsInt() : 0, variant.has("y") ? variant.get("y").getAsInt() : 0).scale(16);
                        double closest = Double.MAX_VALUE;
                        for (JsonElement part : parts)
                            closest = Math.min(closest, distance(part.getAsJsonObject(), back));
                        helper.assertTrue(closest < 0.3, turned + " terminal " + node + " is " + closest + " pixels away");
                        helper.assertTrue(shape.toAabbs().stream().anyMatch(box -> box.inflate(0.001).contains(at)), turned + " terminal " + node + " cannot be clicked");
                    });
                }
        }
        helper.succeed();
    }

    private static boolean matches(BlockState state, String key) {
        for (String pair : key.split(",")) {
            String[] parts = pair.split("=");
            var property = state.getBlock().getStateDefinition().getProperty(parts[0]);
            if (property == null)
                throw new IllegalStateException(key + " of " + state);
            if (!name(state, property).equals(parts[1]))
                return false;
        }
        return true;
    }

    private static <T extends Comparable<T>> String name(BlockState state, net.minecraft.world.level.block.state.properties.Property<T> property) {
        return property.getName(state.getValue(property));
    }

    /** The other way round than a blockstate turns its model: first x, then y. */
    private static Vec3 unturn(Vec3 at, int x, int y) {
        Vec3 v = at.subtract(0.5, 0.5, 0.5);
        for (int i = 0; i < y / 90; i++)
            v = new Vec3(v.z, v.y, -v.x);
        for (int i = 0; i < x / 90; i++)
            v = new Vec3(v.x, -v.z, v.y);
        return v.add(0.5, 0.5, 0.5);
    }

    private static double distance(JsonObject part, Vec3 at) {
        double[] point = {at.x, at.y, at.z};
        double sum = 0;
        for (int i = 0; i < 3; i++) {
            double low = part.getAsJsonArray("from").get(i).getAsDouble() - point[i], high = point[i] - part.getAsJsonArray("to").get(i).getAsDouble();
            sum += Math.pow(Math.max(0, Math.max(low, high)), 2);
        }
        return Math.sqrt(sum);
    }

    private static JsonObject json(String path) {
        try (var in = Switchgear.class.getResourceAsStream("/assets/switchgear/" + path)) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            throw new IllegalStateException(path, e);
        }
    }

    @GameTest(template = "empty")
    public static void everythingCanBeCrafted(GameTestHelper helper) {
        for (Block block : all()) {
            String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getPath();
            helper.assertTrue(Kit.craftable(helper, id), "no recipe for " + id);
        }
        helper.succeed();
    }
}
