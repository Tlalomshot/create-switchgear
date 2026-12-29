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

    /** [A] that the bus can stand for good, and [blocks] */
    public static final int BUS_AMPS = 1600;
    public static final int BUS_LENGTH = 16;
    private static final PartialModel BUS_MODEL = PartialModel.of(Switchgear.rl("block/copper_bus_segment"));

    /** For the breakers with a spring. The wires settle at 30 degrees for every ampere. */
    public static final DeferredHolder<WireType, WireType> COPPER_BUS = TYPES.register("copper_bus", () -> new WireType.Builder(BUS_MODEL)
            .resistance(() -> 0.0005)
            .droppedItem(com.simibubi.create.AllItems.COPPER_SHEET::get)
            .spoolItem(Switchgear.COPPER_BUS_SPOOL::get)
            .maxLength(() -> BUS_LENGTH)
            .maxTemperature(() -> 34d * BUS_AMPS)
            .maxInsulationVoltage(() -> 1500)
            .sag(0)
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

    // ---- cables that end at single terminals, see SplitCables

    private static final PartialModel NOTHING = PartialModel.of(Switchgear.rl("block/hidden_core"));

    /** @param shown as thick as the whole cable. The client draws them all, because the sheath ends before the terminals. */
    private static WireType.Builder core(boolean shown) {
        return new WireType.Builder(NOTHING)
                .resistance(() -> CableCores.RESISTANCE)
                .maxLength(() -> 48)
                .maxTemperature(() -> 34d * CableCores.RATED_CURRENT)
                .insulationResistance(660_000)
                .maxInsulationVoltage(() -> 1500)
                .sag(0.7f)
                .thickness(shown ? 3 / 16f : 1 / 16f);
    }

    /** In the order of {@link CableDraft#NAMES} */
    public static final java.util.List<DeferredHolder<WireType, WireType>> CORES = java.util.stream.Stream.of("l1", "l2", "l3", "n", "pe")
            .map(name -> TYPES.<WireType>register("cable_core_" + name, () -> core(false).droppedItem(() -> Items.AIR).spoolItem(() -> Items.AIR).build())).toList();
    /** The one in the middle is the cable that can be cut. */
    public static final java.util.List<DeferredHolder<WireType, WireType>> SHOWN_CORES = java.util.stream.Stream.of("l1", "l2", "l3", "n", "pe")
            .map(name -> TYPES.<WireType>register("cable_middle_" + name, () -> core(true).droppedItem(Switchgear.CABLE_PIECE::get).spoolItem(Switchgear.CABLE_SPOOL::get).build())).toList();
    /** To the cable terminal of an entry, where no current flows. */
    public static final DeferredHolder<WireType, WireType> SHOWN_CABLE = TYPES.register("split_cable", () -> new WireType.Builder(NOTHING)
            .resistance(() -> 1e+11d)
            .droppedItem(Switchgear.CABLE_PIECE::get)
            .spoolItem(Switchgear.CABLE_SPOOL::get)
            .maxLength(() -> 48)
            .maxInsulationVoltage(() -> 1500)
            .decorative()
            .sag(0.7f)
            .thickness(3 / 16f)
            .build());

    public static void init() {
    }
}