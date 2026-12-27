package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.device.PanelDevice;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorDevice;
import com.switchgear.motor.MotorKind;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.content.electronic_components.resistor.ResistorDevice;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;

/** Places single parts and wires them freely. */
class Kit extends Bench {
    static final BlockPos A = new BlockPos(4, 2, 4);
    static final BlockPos B = new BlockPos(6, 2, 4);

    Kit(GameTestHelper helper) {
        super(helper);
    }

    @SuppressWarnings("unchecked")
    <T extends PanelDevice> T panel(BlockPos pos, String id) {
        placePanel(pos);
        helper.assertTrue(use(pos, Switchgear.DEVICES.get(id).toStack()).consumesAction(), id + " was not inserted");
        return (T) attachment(pos);
    }

    void battery(BlockPos pos) {
        helper.setBlock(pos, CEEBlocks.CREATIVE_BATTERY.getDefaultState());
    }

    void volts(BlockPos pos, double volts) {
        device(pos, CreativeBatteryDevice.class).voltage = volts;
    }

    void ac(BlockPos pos, double rms, double phase) {
        CreativeBatteryDevice battery = device(pos, CreativeBatteryDevice.class);
        battery.voltage = rms * Math.sqrt(2);
        battery.acFrequency = 1;
        battery.phaseOffset = (float) phase;
    }

    void resistor(BlockPos pos) {
        helper.setBlock(pos, CEEBlocks.CREATIVE_RESISTOR.getDefaultState());
    }

    void ohms(BlockPos pos, double ohms) {
        device(pos, ResistorDevice.class).properties = ElectricalProperties.resistor(ohms);
    }

    /** Across a resistor, in the last tick. */
    double voltage(BlockPos pos) {
        var results = com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData.load(helper.getLevel()).ticker.lastResults;
        return Math.abs(results.getVoltageAt(node(pos, 0), node(pos, 1)));
    }

    void motor(BlockPos pos, MotorKind kind) {
        helper.setBlock(pos, Switchgear.MOTORS.get(kind).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH));
    }

    MotorDevice motor(BlockPos pos) {
        return device(pos, MotorDevice.class);
    }

    InWorldNode plus(BlockPos battery) {
        return node(battery, 1);
    }

    InWorldNode minus(BlockPos battery) {
        return node(battery, 0);
    }

    /** Three batteries with a common neutral. */
    void supply() {
        for (int i = 0; i < 3; i++)
            battery(Rig.source(i));
    }

    void wireSupply() {
        wire(minus(Rig.source(0)), minus(Rig.source(1)));
        wire(minus(Rig.source(0)), minus(Rig.source(2)));
    }

    void supplyVolts(double volts) {
        for (int i = 0; i < 3; i++)
            volts(Rig.source(i), volts);
    }

    /** @param direction -1 swaps two phases */
    void supplyAc(double rms, int direction) {
        // The battery makes a cosine whose offset leads, so the following phases need negative offsets.
        for (int i = 0; i < 3; i++)
            ac(Rig.source(i), rms, -120 * i * direction);
    }

    /** Whether it has a recipe, or is chosen from the variants of something that has one. */
    static boolean craftable(net.minecraft.gametest.framework.GameTestHelper helper, String id) {
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(com.switchgear.Switchgear.rl(id));
        return com.switchgear.variant.Variants.isHidden(item) || helper.getLevel().getRecipeManager().byKey(com.switchgear.Switchgear.rl(id)).isPresent();
    }
}