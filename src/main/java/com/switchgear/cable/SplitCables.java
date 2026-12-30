package com.switchgear.cable;

import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Cables whose cores end at single terminals. For Electro Energetics every core is a wire of its own, but only one
 * of them can be seen, as thick as the whole cable. This keeps them together: when one goes, all of them do.
 */
public class SplitCables extends SavedData {
    private static final int INTERVAL = 5;

    /** @param shown is one of the cores, or leads to the cable terminal of an entry */
    public record Cable(List<InWorldNodeConnection> cores, InWorldNodeConnection shown) {
        static final Codec<Cable> CODEC = RecordCodecBuilder.create(i -> i.group(
                InWorldNodeConnection.CODEC.listOf().fieldOf("cores").forGetter(Cable::cores),
                InWorldNodeConnection.CODEC.fieldOf("shown").forGetter(Cable::shown)).apply(i, Cable::new));
    }

    private final List<Cable> cables = new ArrayList<>();

    public static SplitCables get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(SplitCables::new, SplitCables::load), "switchgear_split_cables");
    }

    private static SplitCables load(CompoundTag tag, HolderLookup.Provider registries) {
        SplitCables data = new SplitCables();
        Cable.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("Cables")).result().ifPresent(data.cables::addAll);
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        Tag list = Cable.CODEC.listOf().encodeStart(NbtOps.INSTANCE, cables).getOrThrow();
        tag.put("Cables", list);
        return tag;
    }

    public List<Cable> all() {
        return List.copyOf(cables);
    }

    private static void ensure(ServerLevel level, InWorldNode node) {
        BlockState state = level.getBlockState(node.sourcePos());
        if (state.getBlock() instanceof ElectricalDeviceBlock<?> block)
            block.ensureNodesExist(level, node.sourcePos(), state);
    }

    /**
     * @param cores  what the cores are, in the order of the terminals
     * @param glandA the cable terminal at this end, if it has one
     * @return whether it could be connected
     */
    public static boolean connect(ServerLevel level, CableKind kind, List<Integer> cores, List<InWorldNode> a, List<InWorldNode> b, Optional<InWorldNode> glandA, Optional<InWorldNode> glandB) {
        InfrastructureSavedData wires = InfrastructureSavedData.load(level);
        int middle = a.size() / 2;
        InWorldNode from = glandA.orElse(a.get(middle)), to = glandB.orElse(b.get(middle));
        boolean own = glandA.isPresent() || glandB.isPresent();
        List<InWorldNode> nodes = new ArrayList<>(a);
        nodes.addAll(b);
        nodes.add(from);
        nodes.add(to);
        nodes.forEach(node -> ensure(level, node));
        if (!nodes.stream().allMatch(wires::hasNode) || wires.isConnected(from, to))
            return false;
        for (int i = 0; i < a.size(); i++)
            if (a.get(i).equals(b.get(i)) || wires.isConnected(a.get(i), b.get(i)))
                return false;
        List<InWorldNodeConnection> made = new ArrayList<>();
        for (int i = 0; i < a.size(); i++) {
            wires.connect(a.get(i), b.get(i), (!own && i == middle ? PanoWires.SHOWN_CORES.get(kind) : PanoWires.CORES).get(cores.get(i)).get());
            made.add(new InWorldNodeConnection(a.get(i), b.get(i)));
        }
        if (own)
            wires.connect(from, to, PanoWires.SHOWN_CABLE.get(kind).get());
        SplitCables data = get(level);
        data.cables.add(new Cable(List.copyOf(made), new InWorldNodeConnection(from, to)));
        data.setDirty();
        return true;
    }

    public static void tick(ServerLevel level) {
        if (level.getGameTime() % INTERVAL != 0)
            return;
        SplitCables data = get(level);
        if (data.cables.isEmpty())
            return;
        InfrastructureSavedData wires = InfrastructureSavedData.load(level);
        boolean gone = data.cables.removeIf(cable -> {
            boolean whole = wires.getConnectionData(cable.shown) != null && cable.cores.stream().allMatch(core -> wires.getConnectionData(core) != null);
            if (whole)
                return false;
            if (wires.getConnectionData(cable.shown) != null)
                wires.removeAndDropConnection(cable.shown);
            for (InWorldNodeConnection core : cable.cores)
                if (wires.getConnectionData(core) != null)
                    wires.removeConnection(core);
            return true;
        });
        if (gone)
            data.setDirty();
    }
}