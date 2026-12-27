package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.rcd.RcdAttachment;
import com.switchgear.rcd.RcdType;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.content.electronic_components.resistor.ResistorDevice;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;

/** Three phases and an earthed neutral, the RCD, three loads, and a resistor from L1 behind the RCD to earth. */
class RcdRig extends Bench {
    static final BlockPos PANEL = new BlockPos(4, 2, 4);
    static final BlockPos LEAK = new BlockPos(7, 1, 5);
    static final BlockPos LEAK_ROD = new BlockPos(7, 1, 3);
    static final BlockPos NEUTRAL_ROD = new BlockPos(7, 1, 1);

    final RcdAttachment rcd;

    RcdRig(GameTestHelper helper, RcdType type) {
        super(helper);
        for (int i = 0; i < 3; i++) {
            helper.setBlock(Rig.source(i), CEEBlocks.CREATIVE_BATTERY.getDefaultState());
            helper.setBlock(Rig.load(i), CEEBlocks.CREATIVE_RESISTOR.getDefaultState());
        }
        helper.setBlock(LEAK, CEEBlocks.CREATIVE_RESISTOR.getDefaultState());
        helper.setBlock(LEAK_ROD, CEEBlocks.GROUND_ROD.getDefaultState());
        helper.setBlock(NEUTRAL_ROD, CEEBlocks.GROUND_ROD.getDefaultState());
        placePanel(PANEL);
        helper.assertTrue(use(PANEL, Switchgear.RCDS.get(type).toStack()).consumesAction(), "RCD was not inserted");
        rcd = (RcdAttachment) attachment(PANEL);
    }

    void wireAll(double... ohms) {
        InWorldNode neutral = node(Rig.source(0), 0);
        wire(neutral, node(NEUTRAL_ROD, 0));
        wire(neutral, rcd.node(RcdAttachment.N_IN));
        for (int i = 0; i < 3; i++) {
            if (i > 0)
                wire(node(Rig.source(i), 0), neutral);
            wire(node(Rig.source(i), 1), rcd.node(RcdAttachment.LINE[i]));
            wire(rcd.node(RcdAttachment.LOAD[i]), node(Rig.load(i), 0));
            wire(node(Rig.load(i), 1), rcd.node(RcdAttachment.N_OUT));
            ohms(Rig.load(i), ohms[i]);
        }
        supply(230);
    }

    void connectLeak(double milliamps) {
        leak(milliamps);
        wire(rcd.node(RcdAttachment.LOAD[0]), node(LEAK, 0));
        wire(node(LEAK, 1), node(LEAK_ROD, 0));
    }

    void leak(double milliamps) {
        ohms(LEAK, 230 / (milliamps / 1000));
    }

    void ohms(BlockPos pos, double ohms) {
        device(pos, ResistorDevice.class).properties = ElectricalProperties.resistor(ohms);
    }

    void supply(double volts) {
        for (int i = 0; i < 3; i++)
            device(Rig.source(i), CreativeBatteryDevice.class).voltage = volts;
    }

    void ac() {
        for (int i = 0; i < 3; i++) {
            CreativeBatteryDevice battery = device(Rig.source(i), CreativeBatteryDevice.class);
            battery.voltage = 325;
            battery.acFrequency = 1;
            battery.phaseOffset = i * 120;
        }
    }

    void lever() {
        click(PANEL, 9.8, 7.5);
    }

    void test() {
        click(PANEL, 5, 6.8);
    }
}