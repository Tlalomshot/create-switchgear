package com.switchgear.cable;

import com.switchgear.Switchgear;
import com.george_vi.electroenergetics.CEERegistries;
import com.george_vi.electroenergetics.simulation.WireType;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class PanoWires {
    public static final DeferredRegister<WireType> TYPES = DeferredRegister.create(CEERegistries.WIRE_TYPE, Switchgear.ID);

    private static final PartialModel CABLE_MODEL = PartialModel.of(Switchgear.rl("block/five_core_cable_segment"));
    private static final PartialModel CORD_MODEL = PartialModel.of(Switchgear.rl("block/cord_segment"));

    /** Between cabinets. See CableCores for the electrical side. */
    public static final DeferredHolder<WireType, WireType> FIVE_CORE = TYPES.register("five_core", () -> new WireType.Builder(CABLE_MODEL)
            .resistance(() -> 1e+11d)
            .droppedItem(Switchgear.CABLE_PIECE::get)
            .spoolItem(Switchgear.CABLE_SPOOL::get)
            .maxLength(() -> 48)
            .maxInsulationVoltage(() -> 1500)
            .decorative()
            .sag(0.7f)
            .thickness(3 / 16f)
            .build());

    /** From a socket to a machine. The plug is given back by the socket. */
    public static final DeferredHolder<WireType, WireType> CORD = TYPES.register("cord", () -> new WireType.Builder(CORD_MODEL)
            .resistance(() -> 1e+11d)
            .droppedItem(() -> Items.AIR)
            .spoolItem(() -> Items.AIR)
            .maxLength(() -> 16)
            .maxInsulationVoltage(() -> 1500)
            .decorative()
            .sag(1.3f)
            .thickness(2 / 16f)
            .build());

    public static void init() {
    }
}