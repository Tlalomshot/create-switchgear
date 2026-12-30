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

    private static final PartialModel CORD_MODEL = PartialModel.of(Switchgear.rl("block/cord_segment"));

    /** From one cable terminal to another. See CableCores for the electrical side. */
    public static final java.util.Map<CableKind, DeferredHolder<WireType, WireType>> WHOLE = each(kind -> {
        PartialModel model = PartialModel.of(Switchgear.rl("block/" + kind.id + "_cable_segment"));
        return TYPES.register(kind.id, () -> decorative(model, kind).build());
    });
    public static final DeferredHolder<WireType, WireType> FIVE_CORE = WHOLE.get(CableKind.FIVE);

    private static <T> java.util.Map<CableKind, T> each(java.util.function.Function<CableKind, T> make) {
        java.util.Map<CableKind, T> all = new java.util.EnumMap<>(CableKind.class);
        for (CableKind kind : CableKind.values())
            all.put(kind, make.apply(kind));
        return all;
    }

    private static WireType.Builder decorative(PartialModel model, CableKind kind) {
        return new WireType.Builder(model)
                .resistance(() -> 1e+11d)
                .droppedItem(() -> Switchgear.CABLE_PIECES.get(kind).get())
                .spoolItem(() -> Switchgear.CABLE_SPOOLS.get(kind).get())
                .maxLength(() -> 48)
                .maxInsulationVoltage(() -> 1500)
                .decorative()
                .sag(0.7f)
                .thickness(kind.thickness);
    }

    /** @return null for everything that does not go from one cable terminal to another */
    public static CableKind whole(WireType type) {
        for (CableKind kind : CableKind.values())
            if (WHOLE.get(kind).get() == type)
                return kind;
        return null;
    }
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

    private static WireType.Builder core(float thickness) {
        return new WireType.Builder(NOTHING)
                .resistance(() -> CableCores.RESISTANCE)
                .maxLength(() -> 48)
                .maxTemperature(() -> 34d * CableCores.RATED_CURRENT)
                .insulationResistance(660_000)
                .maxInsulationVoltage(() -> 1500)
                .sag(0.7f)
                .thickness(thickness);
    }

    /** In the order of {@link CableDraft#NAMES} */
    public static final java.util.List<DeferredHolder<WireType, WireType>> CORES = java.util.stream.Stream.of("l1", "l2", "l3", "n", "pe")
            .map(name -> TYPES.<WireType>register("cable_core_" + name, () -> core(1 / 16f).droppedItem(() -> Items.AIR).spoolItem(() -> Items.AIR).build())).toList();
    /** The one in the middle is the cable that can be cut, and as thick. The client draws them all, because the sheath ends before the terminals. */
    public static final java.util.Map<CableKind, java.util.List<DeferredHolder<WireType, WireType>>> SHOWN_CORES = each(kind -> java.util.stream.Stream.of("l1", "l2", "l3", "n", "pe")
            .map(name -> TYPES.<WireType>register((kind == CableKind.FIVE ? "cable_middle_" : kind.id + "_middle_") + name, () -> core(kind.thickness)
                    .droppedItem(() -> Switchgear.CABLE_PIECES.get(kind).get()).spoolItem(() -> Switchgear.CABLE_SPOOLS.get(kind).get()).build())).toList());
    /** To the cable terminal of an entry, where no current flows. */
    public static final java.util.Map<CableKind, DeferredHolder<WireType, WireType>> SHOWN_CABLE = each(kind ->
            TYPES.register(kind == CableKind.FIVE ? "split_cable" : kind.id + "_split_cable", () -> decorative(NOTHING, kind).build()));

    /** @return the kind of a cable that ends at single terminals, if this is the wire that stands for it, or null */
    public static CableKind shown(WireType type) {
        for (CableKind kind : CableKind.values())
            if (SHOWN_CABLE.get(kind).get() == type || SHOWN_CORES.get(kind).stream().anyMatch(core -> core.get() == type))
                return kind;
        return null;
    }
    public static void init() {
    }
}