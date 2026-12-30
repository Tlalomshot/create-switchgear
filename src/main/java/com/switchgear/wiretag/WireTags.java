package com.switchgear.wiretag;

import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.george_vi.electroenergetics.simulation.infrastructure.WireData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** All numbers on the wires of a dimension. They go with their wire. */
public class WireTags extends SavedData {
    private static final int INTERVAL = 10;
    private final Map<InWorldNodeConnection, WireTag> tags = new LinkedHashMap<>();
    private boolean changed;

    public static WireTags get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(WireTags::new, WireTags::load), "switchgear_wire_tags");
    }

    private static WireTags load(CompoundTag tag, HolderLookup.Provider registries) {
        WireTags data = new WireTags();
        WireTag.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("Tags")).result().ifPresent(list -> list.forEach(one -> data.tags.put(one.wire(), one)));
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put("Tags", WireTag.CODEC.listOf().encodeStart(NbtOps.INSTANCE, all()).getOrThrow());
        return tag;
    }

    public List<WireTag> all() {
        return List.copyOf(tags.values());
    }

    public WireTag at(InWorldNodeConnection wire) {
        return tags.get(wire);
    }

    private void change() {
        setDirty();
        changed = true;
    }

    private static List<InWorldNodeConnection> wires(ServerLevel level, InWorldNode node) {
        InfrastructureSavedData wires = InfrastructureSavedData.load(level);
        List<InWorldNodeConnection> found = new ArrayList<>();
        if (wires.hasNode(node))
            for (InWorldNodeConnection wire : wires.getConnections(node)) {
                WireData data = wires.getConnectionData(wire);
                if (data != null && !data.wireType().isDecorative())
                    found.add(wire);
            }
        found.sort(null);
        return found;
    }

    /** A wire at this terminal without a number gets it. If all of them have one, the first one is replaced. @return whether there is a wire */
    public boolean put(ServerLevel level, InWorldNode node, String text, boolean yellow) {
        List<InWorldNodeConnection> wires = wires(level, node);
        if (wires.isEmpty())
            return false;
        InWorldNodeConnection wire = wires.stream().filter(one -> !tags.containsKey(one)).findFirst().orElse(wires.getFirst());
        tags.put(wire, new WireTag(wire, text, yellow));
        change();
        return true;
    }

    /** @return how many there were at this terminal */
    public int remove(ServerLevel level, InWorldNode node) {
        int count = 0;
        for (InWorldNodeConnection wire : wires(level, node))
            if (tags.remove(wire) != null)
                count++;
        if (count > 0)
            change();
        return count;
    }

    public static void tick(ServerLevel level) {
        WireTags data = get(level);
        if (level.getGameTime() % INTERVAL == 0 && !data.tags.isEmpty()) {
            InfrastructureSavedData wires = InfrastructureSavedData.load(level);
            if (data.tags.keySet().removeIf(wire -> wires.getConnectionData(wire) == null))
                data.change();
        }
        if (data.changed) {
            data.changed = false;
            PacketDistributor.sendToPlayersInDimension(level, new WireTagsPayload(data.all()));
        }
    }

    public static void send(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new WireTagsPayload(get(player.serverLevel()).all()));
    }
}