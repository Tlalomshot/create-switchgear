package com.switchgear.compat;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot;
import com.george_vi.electroenergetics.content.electrical_panel.PanelAttachmentMode;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.foundation.nodes.Node;
import com.george_vi.electroenergetics.simulation.CircuitBuilder;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.core.BlockPos;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** What differs between Electro Energetics 1.1 and 1.2, so that the same file of this mod works with both. */
public final class Cee {
    private static final MethodHandle NODES_FOR;
    private static final MethodHandle GET_NODE;
    private static final MethodHandle ORDINAL;
    private static final MethodHandle NODE;
    private static final MethodHandle ADJACENCY;

    static {
        try {
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            // An enum in 1.1 and an interface in 1.2, which are called in different ways.
            NODES_FOR = lookup.unreflect(PanelAttachmentMode.class.getMethod("getNodesFor", BlockPos.class, ElectricalPanelSlot.class));
            Class<?> node = Class.forName("com.george_vi.electroenergetics.simulation." + (CeeVersion.NEW ? "SimulationNode" : "WrappedIndexedNode"),
                    false, CircuitBuilder.class.getClassLoader());
            GET_NODE = lookup.unreflect(CircuitBuilder.class.getMethod("getNode", Node.class))
                    .asType(MethodType.methodType(Object.class, CircuitBuilder.class, Node.class));
            ORDINAL = lookup.unreflectGetter(node.getField("ordinal")).asType(MethodType.methodType(int.class, Object.class));
            NODE = lookup.unreflectGetter(node.getField("node")).asType(MethodType.methodType(Node.class, Object.class));
            ADJACENCY = lookup.unreflectGetter(node.getField("adjacency")).asType(MethodType.methodType(Int2ObjectMap.class, Object.class));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("This version of Create: Electro Energetics is not supported", e);
        }
    }

    private Cee() {
    }

    /** @param amps that raise the second node of a bridge over the first one. That is a positive source in 1.1 and a negative one in 1.2. */
    public static double source(double amps) {
        return CeeVersion.NEW ? -amps : amps;
    }

    /** @return the mode for devices of which two fit above or next to each other */
    public static PanelAttachmentMode half(boolean aboveEachOther) {
        String name = (CeeVersion.NEW ? "HALF_" : "HALF_ONLY_") + (aboveEachOther ? "HORIZONTAL" : "VERTICAL");
        try {
            return (PanelAttachmentMode) PanelAttachmentMode.class.getField(name).get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("This version of Create: Electro Energetics is not supported", e);
        }
    }

    public static InWorldNode[] nodesFor(PanelAttachmentMode mode, BlockPos pos, ElectricalPanelSlot slot) {
        try {
            return (InWorldNode[]) NODES_FOR.invoke(mode, pos, slot);
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- nodes of a circuit, whose class has another name in 1.2

    /** @return the place of a node in {@link CircuitBuilder#allNodes}, or -1 */
    public static int ordinal(CircuitBuilder circuit, Node node) {
        try {
            Object found = (Object) GET_NODE.invokeExact(circuit, node);
            return found == null ? -1 : (int) ORDINAL.invokeExact(found);
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    public static Node node(Object circuitNode) {
        try {
            return (Node) NODE.invokeExact(circuitNode);
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    /** @return what joins it to others, by their place */
    @SuppressWarnings("unchecked")
    public static Int2ObjectMap<ElectricalProperties> adjacency(Object circuitNode) {
        try {
            return (Int2ObjectMap<ElectricalProperties>) (Int2ObjectMap<?>) (Int2ObjectMap) ADJACENCY.invokeExact(circuitNode);
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    /** @return whether it is a plain resistance, and not a source, a winding or a load */
    public static boolean isResistor(ElectricalProperties properties) {
        String name = properties.getClass().getSimpleName();
        return (name.equals("ElectricalProperties") || name.equals("ResistorProperties")) && properties.isSimpleResistor();
    }
}