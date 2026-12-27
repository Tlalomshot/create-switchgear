package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.contactor.ContactorAttachment;
import com.switchgear.contactor.ContactorSize;
import com.switchgear.thermal.ThermalRelayAttachment;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachment;
import com.george_vi.electroenergetics.content.electronic_components.resistor.ResistorDevice;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Objects;

/** Three supplies, a panel, three loads and a separate coil supply, all wired with real wires. */
class Rig extends Bench {
    static final BlockPos PANEL = new BlockPos(4, 2, 4);
    static final BlockPos RELAY = new BlockPos(4, 1, 4);
    static final BlockPos COIL = new BlockPos(7, 2, 4);

    ContactorAttachment contactor;
    /** Optional, sits between the contactor and the loads, with 95-96 in the coil circuit. */
    ThermalRelayAttachment relay;

    Rig(GameTestHelper helper, ContactorSize size) {
        super(helper);
        for (int i = 0; i < 3; i++) {
            helper.setBlock(source(i), CEEBlocks.CREATIVE_BATTERY.getDefaultState());
            helper.setBlock(load(i), CEEBlocks.CREATIVE_RESISTOR.getDefaultState());
        }
        helper.setBlock(COIL, CEEBlocks.CREATIVE_BATTERY.getDefaultState());
        placePanel(PANEL);
        helper.assertTrue(use(PANEL, Switchgear.CONTACTORS.get(size).toStack()).consumesAction(), "contactor was not inserted");
        contactor = (ContactorAttachment) attachment(PANEL);
    }

    Rig withRelay(int amps) {
        placePanel(RELAY);
        helper.assertTrue(use(RELAY, Switchgear.THERMAL_RELAY.toStack()).consumesAction(), "relay was not inserted");
        relay = (ThermalRelayAttachment) attachment(RELAY);
        relay.setting = java.util.Arrays.binarySearch(ThermalRelayAttachment.SETTINGS, amps);
        return this;
    }

    Rig withBigRelay(int amps) {
        placePanel(RELAY);
        helper.assertTrue(use(RELAY, Switchgear.THERMAL_RELAY_BIG.toStack()).consumesAction(), "big relay was not inserted");
        relay = (ThermalRelayAttachment) attachment(RELAY);
        relay.setting = java.util.Arrays.binarySearch(ThermalRelayAttachment.BIG_SETTINGS, amps);
        return this;
    }

    void clickRelay(double x, double y) {
        click(RELAY, x, y);
    }

    void pressReset() {
        clickRelay(4.9, 6.9);
    }

    static BlockPos source(int i) {
        return new BlockPos(1 + i * 2, 1, 1);
    }

    static BlockPos load(int i) {
        return new BlockPos(1 + i * 2, 1, 7);
    }

    /** Every supply and load shares the neutral. */
    void wireAll(double ohms) {
        wirePoles(ohms, true);
    }

    void wirePoles(double ohms, boolean direct) {
        InWorldNode neutral = node(source(0), 0);
        for (int i = 0; i < 3; i++) {
            if (i > 0)
                wire(node(source(i), 0), neutral);
            if (direct || i > 0)
                wire(node(source(i), 1), contactor.node(ContactorAttachment.LINE[i]));
            if (relay == null) {
                wire(contactor.node(ContactorAttachment.LOAD[i]), node(load(i), 0));
            } else {
                wire(contactor.node(ContactorAttachment.LOAD[i]), relay.node(ThermalRelayAttachment.LINE[i]));
                wire(relay.node(ThermalRelayAttachment.LOAD[i]), node(load(i), 0));
            }
            wire(node(load(i), 1), neutral);
            loadOhms(i, ohms);
        }
        wire(node(COIL, 1), contactor.node(ContactorAttachment.A1));
        if (relay == null) {
            wire(node(COIL, 0), contactor.node(ContactorAttachment.A2));
        } else {
            wire(contactor.node(ContactorAttachment.A2), relay.node(ThermalRelayAttachment.C95));
            wire(relay.node(ThermalRelayAttachment.C96), node(COIL, 0));
        }
        coil(0);
    }

    void loadOhms(int i, double ohms) {
        device(load(i), ResistorDevice.class).properties = ElectricalProperties.resistor(ohms);
    }

    void supply(double... volts) {
        for (int i = 0; i < 3; i++)
            device(source(i), CreativeBatteryDevice.class).voltage = volts[i];
    }

    void coil(double volts) {
        device(COIL, CreativeBatteryDevice.class).voltage = volts;
    }

}