package com.switchgear.test;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot;
import com.switchgear.Switchgear;
import com.switchgear.device.ControlDevice;
import com.switchgear.device.PanelVisuals;
import com.switchgear.device.ServoDriveDevice;
import com.switchgear.door.DoorBlock;
import com.switchgear.door.DoorButton;
import com.switchgear.door.DoorDevice;
import com.switchgear.door.DoorState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Selector, potentiometer and buttons, on a door and on a rail. */
@GameTestHolder(TestMod.FIRST)
@PrefixGameTestTemplate(false)
public class ControlTests {
    private static final BlockPos S1 = Rig.source(0);
    private static final BlockPos S2 = Rig.source(1);
    private static final BlockPos R1 = Rig.load(0);
    private static final BlockPos R2 = Rig.load(1);
    private static final BlockPos PANEL = new BlockPos(2, 2, 5);
    private static final BlockPos DOOR = PANEL.north();

    private static void touch(Kit kit, BlockPos pos, ItemStack stack, double x, double y) {
        BlockPos abs = kit.helper.absolutePos(pos);
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        kit.helper.getLevel().getBlockState(abs).useItemOn(stack, kit.helper.getLevel(), kit.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atLowerCornerOf(abs).add(x / 16, y / 16, (pos == DOOR ? 13 : 11) / 16d), Direction.NORTH, abs, false));
    }

    private static DoorState door(Kit kit) {
        kit.placePanel(PANEL);
        kit.helper.setBlock(DOOR, Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH));
        return kit.device(DOOR, DoorDevice.class).state;
    }

    private static ControlDevice insert(Kit kit, DoorButton button, double x, ElectricalPanelSlot slot) {
        touch(kit, PANEL, Switchgear.DOOR_BUTTONS.get(button).toStack(), x, 8);
        var attachment = kit.device(PANEL, ElectricalPanelDevice.class).attachments[slot.ordinal()];
        kit.helper.assertTrue(attachment instanceof ControlDevice c && c.button == button, button + " is not in " + slot + " but " + attachment);
        return (ControlDevice) attachment;
    }

    @GameTest(template = "empty")
    public static void controlsAreComplete(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        for (DoorButton button : DoorButton.values()) {
            helper.assertTrue(helper.getLevel().getRecipeManager().byKey(Switchgear.rl(button.id)).isPresent(), button + " has no recipe");
            for (String path : new String[]{"item/" + button.id, "block/" + button.id, "block/part/base_" + button.id, "block/part/head_" + button.id,
                    "block/rail_control", "block/rail_control_wide"})
                helper.assertTrue(Switchgear.class.getResource("/assets/switchgear/models/" + path + ".json") != null, "no model " + path);
            Kit kit = new Kit(helper);
            kit.placePanel(PANEL);
            ControlDevice device = insert(kit, button, button.turns() ? 5 : 4, button.turns() ? ElectricalPanelSlot.HALF_RIGHT : ElectricalPanelSlot.THIRD_RIGHT);
            device.draw(new PanelVisuals() {
                @Override
                public void part(String name, double x, double y, double push, double degrees) {
                    helper.assertTrue(Switchgear.class.getResource("/assets/switchgear/models/block/part/" + name + ".json") != null, "no part " + name);
                }

                @Override
                public void text(String text, double x, double top, double height, int color, double raised) {
                }

                @Override
                public double animation() {
                    return 0;
                }
            });
            touch(kit, PANEL, ItemStack.EMPTY, 2.5, 8);
            CompoundTag saved = new CompoundTag();
            device.write(saved, false, registries);
            ControlDevice copy = (ControlDevice) device.type.createNew(device.pos, device.nodes, device.level, device.slot, device.panelFacing, registries);
            copy.read(saved, false, registries);
            CompoundTag again = new CompoundTag();
            copy.write(again, false, registries);
            helper.assertTrue(saved.equals(again), button + " changes when it is loaded");
            helper.assertTrue(device.getDrops().size() == 1 && device.getDrops().getFirst().is(Switchgear.DOOR_BUTTONS.get(button).get()), button + " drops " + device.getDrops());
            helper.setBlock(PANEL, net.minecraft.world.level.block.Blocks.AIR);
        }
        helper.succeed();
    }

    /** 0 = nothing, 1 = the first load, 2 = the second one. In the upper place, whose third terminal lies apart. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void selectorOnADoorChoosesOne(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.resistor(R1);
        kit.resistor(R2);
        DoorState door = door(kit);
        touch(kit, DOOR, Switchgear.DOOR_BUTTONS.get(DoorButton.SELECTOR).toStack(), 8, 11);
        helper.assertTrue(door.upper == DoorButton.SELECTOR && door.upperPosition == 1, "not mounted in the middle position");
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(S1, 100);
                    kit.ohms(R1, 100);
                    kit.ohms(R2, 100);
                    kit.wire(kit.plus(S1), kit.node(DOOR, 2));
                    kit.wire(kit.node(DOOR, 3), kit.node(R1, 0));
                    kit.wire(kit.node(DOOR, 16), kit.node(R2, 0));
                    kit.wire(kit.node(R1, 1), kit.minus(S1));
                    kit.wire(kit.node(R2, 1), kit.minus(S1));
                })
                .thenExecuteAfter(15, () -> loads(kit, 0, 0, "position 0"))
                // Seen from the front, x grows to the left.
                .thenExecute(() -> touch(kit, DOOR, ItemStack.EMPTY, 9, 11))
                .thenExecuteAfter(15, () -> loads(kit, 100, 0, "position 1"))
                .thenExecute(() -> { touch(kit, DOOR, ItemStack.EMPTY, 9, 11); helper.assertTrue(door.upperPosition == 0, "turns past its end"); })
                .thenExecute(() -> { touch(kit, DOOR, ItemStack.EMPTY, 7, 11); touch(kit, DOOR, ItemStack.EMPTY, 7, 11); })
                .thenExecuteAfter(25, () -> loads(kit, 0, 100, "position 2"))
                .thenExecute(() -> {
                    DoorState copy = new DoorState();
                    copy.read(door.write());
                    helper.assertTrue(copy.upperPosition == 2 && copy.write().equals(door.write()), "saved data differs");
                })
                .thenSucceed();
    }

    private static void loads(Kit kit, double first, double second, String when) {
        kit.near(first, kit.voltage(R1), 1, "first load in " + when);
        kit.near(second, kit.voltage(R2), 1, "second load in " + when);
    }

    /** 24 V, a potentiometer on the door and a drive: the knob sets the angle. */
    @GameTest(template = "empty", timeoutTicks = 500)
    public static void potentiometerSetsTheDrive(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.battery(S2);
        DoorState door = door(kit);
        ServoDriveDevice drive = kit.panel(new BlockPos(5, 2, 5), "servo_drive");
        drive.settings[2] = 2;
        door.upper = DoorButton.START;
        touch(kit, DOOR, Switchgear.DOOR_BUTTONS.get(DoorButton.POTENTIOMETER).toStack(), 8, 5);
        helper.assertTrue(door.lower == DoorButton.POTENTIOMETER, "not mounted");
        for (int i = 0; i < 10; i++)
            touch(kit, DOOR, ItemStack.EMPTY, 7, 5);
        kit.player.setShiftKeyDown(true);
        touch(kit, DOOR, ItemStack.EMPTY, 7, 5);
        touch(kit, DOOR, ItemStack.EMPTY, 9, 5);
        kit.player.setShiftKeyDown(false);
        helper.assertTrue(door.lowerPosition == 50, "position " + door.lowerPosition);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(S1, 230);
                    kit.volts(S2, 24);
                    kit.wire(kit.plus(S1), drive.node(ServoDriveDevice.L));
                    kit.wire(kit.minus(S1), drive.node(ServoDriveDevice.N));
                    kit.wire(kit.plus(S2), kit.node(DOOR, 0));
                    kit.wire(kit.node(DOOR, 1), drive.node(ServoDriveDevice.IN));
                    kit.wire(kit.node(DOOR, 15), drive.node(ServoDriveDevice.COM));
                    kit.wire(kit.minus(S2), drive.node(ServoDriveDevice.COM));
                })
                .thenExecuteAfter(40, () -> {
                    kit.near(90, drive.setpoint, 1, "angle at 50 %");
                    door.lowerPosition = 100;
                })
                .thenExecuteAfter(30, () -> {
                    kit.near(180, drive.setpoint, 1, "angle at 100 %");
                    door.lowerPosition = 0;
                })
                .thenExecuteAfter(30, () -> kit.near(0, drive.setpoint, 0.5, "angle at 0 %"))
                .thenSucceed();
    }

    /** Three buttons next to each other: every click reaches its own, and the emergency stop stays pressed. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void buttonsWorkOnARail(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.resistor(R1);
        kit.placePanel(PANEL);
        ControlDevice emergency = insert(kit, DoorButton.EMERGENCY, 12, ElectricalPanelSlot.THIRD_LEFT);
        ControlDevice mushroom = insert(kit, DoorButton.MUSHROOM, 8, ElectricalPanelSlot.THIRD_CENTERED);
        ControlDevice stop = insert(kit, DoorButton.STOP, 4, ElectricalPanelSlot.THIRD_RIGHT);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(S1, 100);
                    kit.ohms(R1, 100);
                    kit.wire(kit.plus(S1), emergency.node(0));
                    kit.wire(emergency.node(1), mushroom.node(0));
                    kit.wire(mushroom.node(1), stop.node(0));
                    kit.wire(stop.node(1), kit.node(R1, 0));
                    kit.wire(kit.node(R1, 1), kit.minus(S1));
                })
                .thenExecuteAfter(10, () -> { kit.near(0, kit.voltage(R1), 1, "without a click"); kit.click(PANEL, 8, 8); })
                .thenExecuteAfter(10, () -> {
                    helper.assertTrue(mushroom.pressed && !stop.pressed && !emergency.pressed, "another button was pressed");
                    kit.near(100, kit.voltage(R1), 1, "mushroom button pressed");
                })
                .thenExecuteAfter(25, () -> {
                    helper.assertFalse(mushroom.pressed, "the mushroom button stays pressed");
                    kit.click(PANEL, 12, 8);
                    kit.click(PANEL, 8, 8);
                })
                .thenExecuteAfter(12, () -> {
                    helper.assertTrue(emergency.pressed, "the emergency stop is not pressed");
                    kit.near(0, kit.voltage(R1), 1, "with the emergency stop");
                })
                .thenExecuteAfter(30, () -> { helper.assertTrue(emergency.pressed, "the emergency stop came back"); kit.click(PANEL, 12, 8); kit.click(PANEL, 8, 8); })
                .thenExecuteAfter(12, () -> kit.near(100, kit.voltage(R1), 1, "after the emergency stop was released"))
                .thenSucceed();
    }

    /** Selector and potentiometer share one panel. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void knobsWorkOnARail(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.resistor(R1);
        kit.resistor(R2);
        kit.placePanel(PANEL);
        ControlDevice selector = insert(kit, DoorButton.SELECTOR, 11, ElectricalPanelSlot.HALF_LEFT);
        ControlDevice knob = insert(kit, DoorButton.POTENTIOMETER, 5, ElectricalPanelSlot.HALF_RIGHT);
        for (int i = 0; i < 5; i++)
            kit.click(PANEL, 4, 8);
        kit.click(PANEL, 10, 8);
        helper.assertTrue(knob.settings[0] == 25 && selector.settings[0] == 2, "turned to " + knob.settings[0] + " and " + selector.settings[0]);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(S1, 24);
                    kit.ohms(R1, 1_000_000);
                    kit.ohms(R2, 1_000);
                    kit.wire(kit.plus(S1), knob.node(1));
                    kit.wire(kit.minus(S1), knob.node(0));
                    kit.wire(knob.node(2), kit.node(R1, 0));
                    kit.wire(kit.node(R1, 1), kit.minus(S1));
                    kit.wire(kit.plus(S1), selector.node(0));
                    kit.wire(selector.node(2), kit.node(R2, 0));
                    kit.wire(kit.node(R2, 1), kit.minus(S1));
                })
                .thenExecuteAfter(15, () -> {
                    kit.near(6, kit.voltage(R1), 0.1, "slider at 25 %");
                    kit.near(24, kit.voltage(R2), 0.2, "position 2");
                    kit.click(PANEL, 12, 8);
                })
                .thenExecuteAfter(15, () -> kit.near(0, kit.voltage(R2), 0.1, "position 0"))
                .thenSucceed();
    }
}
