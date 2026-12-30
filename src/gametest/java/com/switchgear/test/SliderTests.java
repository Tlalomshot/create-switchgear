package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.ThreePoleAttachment;
import com.switchgear.device.PanelDevice;
import com.switchgear.device.UpsDevice;
import com.switchgear.door.DoorBlock;
import com.switchgear.door.DoorButton;
import com.switchgear.door.DoorDevice;
import com.switchgear.field.FieldBlock;
import com.switchgear.field.FieldDevice;
import com.switchgear.field.FieldKind;
import com.switchgear.slider.Adjustable;
import com.switchgear.slider.Slider;
import com.switchgear.slider.SliderPayload;
import com.switchgear.slider.SliderTarget;
import com.switchgear.thermal.ThermalRelayAttachment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

@GameTestHolder(TestMod.FIRST)
@PrefixGameTestTemplate(false)
public class SliderTests {
    private static final BlockPos PANEL = new BlockPos(4, 2, 4);

    /** All buttons on the front with a slider, by the number of the setting. */
    private static Map<Integer, Slider> sliders(Adjustable device) {
        Map<Integer, Slider> found = new LinkedHashMap<>();
        for (double x = 2; x <= 14; x += 0.25)
            for (double y = 4; y <= 12; y += 0.25) {
                Slider slider = device.sliderAt(x, y);
                if (slider != null)
                    found.putIfAbsent(slider.id(), slider);
            }
        return found;
    }

    private static void near(Kit kit, BlockPos pos) {
        BlockPos abs = kit.helper.absolutePos(pos);
        kit.player.setPos(abs.getX() + 0.5, abs.getY(), abs.getZ() - 1.5);
    }

    /** Every choice of every device in a panel, and what nobody can choose. */
    @GameTest(template = "empty")
    public static void everySettingHasASlider(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        near(kit, PANEL);
        BlockPos abs = helper.absolutePos(PANEL);
        List<ItemStack> items = new ArrayList<>();
        Switchgear.DEVICES.values().forEach(item -> items.add(item.toStack()));
        items.add(Switchgear.THERMAL_RELAY.toStack());
        for (DoorButton button : new DoorButton[]{DoorButton.SELECTOR, DoorButton.POTENTIOMETER, DoorButton.START})
            items.add(Switchgear.DOOR_BUTTONS.get(button).toStack());
        TreeSet<String> adjustable = new TreeSet<>();
        for (ItemStack item : items) {
            String name = item.getItem().toString().replace("switchgear:", "");
            kit.placePanel(PANEL);
            helper.assertTrue(kit.use(PANEL, item).consumesAction(), name + " was not inserted");
            if (kit.attachment(PANEL) instanceof Adjustable device) {
                int part = ((ThreePoleAttachment) device).slot.ordinal();
                Map<Integer, Slider> sliders = sliders(device);
                for (Slider slider : sliders.values()) {
                    adjustable.add(name);
                    helper.assertTrue(slider.count() > 1, name + " has nothing to choose from");
                    for (int value = 0; value < slider.count(); value++) {
                        helper.assertTrue(new SliderPayload(abs, part, slider.id(), value).apply(kit.player), name + " refuses " + value);
                        helper.assertTrue(value(device, slider.id()) == value, name + " has " + value(device, slider.id()) + " instead of " + value);
                        helper.assertFalse(slider.text().apply(value).getString().isEmpty(), name + " without a text");
                    }
                    int last = slider.count() - 1;
                    for (int wrong : new int[]{-1, slider.count(), Integer.MAX_VALUE, Integer.MIN_VALUE})
                        helper.assertFalse(new SliderPayload(abs, part, slider.id(), wrong).apply(kit.player), name + " accepts " + wrong);
                    kit.player.setPos(abs.getX() + 40, abs.getY(), abs.getZ());
                    helper.assertFalse(new SliderPayload(abs, part, slider.id(), 0).apply(kit.player), name + " can be adjusted from far away");
                    near(kit, PANEL);
                    helper.assertTrue(value(device, slider.id()) == last, name + " was changed by a refused packet");
                }
                for (int id : new int[]{-1, 0, 1, 2, 3, 9})
                    if (!sliders.containsKey(id))
                        helper.assertFalse(new SliderPayload(abs, part, id, 0).apply(kit.player), name + " accepts the hidden setting " + id);
                for (int wrong : new int[]{-1, 99})
                    helper.assertFalse(new SliderPayload(abs, wrong, 0, 0).apply(kit.player), "accepts slot " + wrong);
            }
            helper.setBlock(PANEL, Blocks.AIR);
        }
        TreeSet<String> expected = new TreeSet<>(List.of("busbar_slim", "breaker_3p", "mccb", "spring_breaker", "spring_breaker_motor", "mcb_1p", "mcb_2p", "mcb_4p", "inverter", "inverter_big", "servo_drive", "soft_starter", "soft_starter_big", "speed_relay", "thermistor_relay", "rotor_resistor",
                "time_relay", "thermostat", "power_factor_relay", "ups", "thermal_relay", "surge_arrester", "elevator_controller", "phase_relay", "door_selector", "door_potentiometer"));
        helper.assertTrue(adjustable.equals(expected), "adjustable are " + adjustable);
        helper.succeed();
    }

    private static int value(Adjustable device, int id) {
        return device instanceof ThermalRelayAttachment relay ? relay.setting : ((PanelDevice) device).settings[id];
    }

    /** The slider goes straight to the voltage, but the output still has to pause. */
    @GameTest(template = "empty")
    public static void upsPausesAfterTheSlider(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        near(kit, PANEL);
        UpsDevice ups = kit.panel(PANEL, "ups");
        ups.charge = 1000;
        helper.assertTrue(new SliderPayload(helper.absolutePos(PANEL), ups.slot.ordinal(), UpsDevice.OUTPUT, 5).apply(kit.player), "refused");
        helper.assertTrue(ups.kind() == UpsDevice.Kind.V230, "output " + ups.kind());
        ups.state = UpsDevice.State.BATTERY;
        helper.startSequence()
                .thenExecuteAfter(20, () -> kit.near(0, ups.shown[1], 1, "output during the pause"))
                .thenExecuteAfter(60, () -> kit.near(230, ups.shown[1], 40, "output after the pause"))
                .thenSucceed();
    }

    /** What the player looks at decides which slider opens, and tools must not open one. */
    @GameTest(template = "empty")
    public static void sliderBelongsToTheButton(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.panel(PANEL, "ups");
        BlockPos abs = helper.absolutePos(PANEL);
        kit.player.setPos(abs.getX() + 1.4, abs.getY() + 1.5 - kit.player.getEyeHeight(), abs.getZ() - 1.5);
        SliderTarget input = at(kit, abs, 12, ItemStack.EMPTY), output = at(kit, abs, 9.3, ItemStack.EMPTY);
        helper.assertTrue(input != null && input.slider().id() == 0 && input.slider().value() == 5, "gray button " + input);
        helper.assertTrue(output != null && output.slider().id() == UpsDevice.OUTPUT && output.slider().count() == 7, "blue button " + output);
        helper.assertTrue(!input.sameButton(output) && input.sameButton(at(kit, abs, 12.2, ItemStack.EMPTY)), "buttons are mixed up");
        helper.assertTrue(at(kit, abs, 4.6, ItemStack.EMPTY) == null, "the switch has a slider");
        helper.assertTrue(at(kit, abs, 12, com.simibubi.create.AllItems.WRENCH.asStack()) == null, "a wrench opens a slider");
        helper.succeed();
    }

    private static SliderTarget at(Kit kit, BlockPos abs, double x, ItemStack stack) {
        Vec3 eye = kit.player.getEyePosition();
        Vec3 front = Vec3.atLowerCornerOf(abs).add(x / 16, 6.8 / 16, ThreePoleAttachment.BUTTONS);
        Vec3 hit = eye.add(front.subtract(eye).scale((abs.getZ() + 11 / 16d - eye.z) / (front.z - eye.z)));
        return SliderTarget.find(kit.helper.getLevel(), kit.player, stack, new BlockHitResult(hit, Direction.NORTH, abs, false));
    }

    @GameTest(template = "empty")
    public static void sensorsAndDoorsHaveSliders(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        near(kit, PANEL);
        BlockPos abs = helper.absolutePos(PANEL);
        for (FieldKind kind : FieldKind.values()) {
            helper.setBlock(PANEL, Switchgear.FIELD.get(kind).get().defaultBlockState().setValue(FieldBlock.FACING, Direction.NORTH));
            FieldDevice sensor = kit.device(PANEL, FieldDevice.class);
            int count = kind.settings() == null ? 0 : kind.settings().length;
            for (int value = 0; value < count; value++)
                helper.assertTrue(new SliderPayload(abs, 0, 0, value).apply(kit.player) && sensor.setting == value, kind + " refuses " + value);
            helper.assertFalse(new SliderPayload(abs, 0, 0, count).apply(kit.player), kind + " accepts too much");
            helper.assertFalse(new SliderPayload(abs, 0, 1, 0).apply(kit.player), kind + " has a second setting");
            helper.setBlock(PANEL, Blocks.AIR);
        }

        helper.setBlock(PANEL, Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH));
        DoorDevice door = kit.device(PANEL, DoorDevice.class);
        helper.assertTrue(onDoor(kit, abs, 11, ItemStack.EMPTY) == null, "an empty door has a slider");
        door.state.hasLed = true;
        door.state.lower = DoorButton.POTENTIOMETER;
        SliderTarget led = onDoor(kit, abs, 11, ItemStack.EMPTY), knob = onDoor(kit, abs, 5, ItemStack.EMPTY);
        helper.assertTrue(led != null && led.slider().count() == 7 && knob != null && knob.slider().count() == 101, "LED " + led + ", knob " + knob);
        helper.assertTrue(onDoor(kit, abs, 5, new ItemStack(Items.RED_DYE)) == null, "dye opens a slider");
        helper.assertTrue(new SliderPayload(abs, 0, led.slider().id(), 1).apply(kit.player) && door.state.ledVolts() == 24, "LED for " + door.state.ledVolts());
        helper.assertTrue(new SliderPayload(abs, 0, knob.slider().id(), 73).apply(kit.player) && door.state.lowerPosition == 73, "knob at " + door.state.lowerPosition);
        helper.assertFalse(new SliderPayload(abs, 0, knob.slider().id(), 101).apply(kit.player), "knob beyond its end");
        helper.assertFalse(new SliderPayload(abs, 0, 0, 1).apply(kit.player), "there is no upper button");
        door.state.upper = DoorButton.START;
        door.state.hasLed = false;
        helper.assertTrue(onDoor(kit, abs, 11, ItemStack.EMPTY) == null, "START has a slider");
        helper.setBlock(PANEL, helper.getBlockState(PANEL).setValue(DoorBlock.OPEN, true));
        helper.assertTrue(onDoor(kit, abs, 5, ItemStack.EMPTY) == null, "an open door has a slider");
        helper.assertFalse(new SliderPayload(abs, 0, knob.slider().id(), 5).apply(kit.player), "an open door can be adjusted");
        helper.succeed();
    }

    private static SliderTarget onDoor(Kit kit, BlockPos abs, double y, ItemStack stack) {
        return SliderTarget.find(kit.helper.getLevel(), kit.player, stack,
                new BlockHitResult(Vec3.atLowerCornerOf(abs).add(0.5, y / 16, 13 / 16d), Direction.NORTH, abs, false));
    }
}
