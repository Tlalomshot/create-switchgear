package com.switchgear.cable;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachment;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import net.minecraft.server.level.ServerLevel;

/** Something a five core cable can be connected to. */
public interface CableEnd {
    /** L1, L2, L3, N, PE */
    int CORES = 5;

    /** Where the cable is attached. No current flows through this node itself. */
    InWorldNode cableNode();

    /** Terminals of the cores. Null where a core ends blind. */
    InWorldNode[] cores();

    /** @return null if the node is not the end of a cable */
    static CableEnd find(ServerLevel level, InWorldNode node) {
        return switch (DevicesSavedData.load(level).getDevice(node.sourcePos())) {
            case CableEnd end when end.cableNode().equals(node) -> end;
            case ElectricalPanelDevice panel -> {
                for (PanelAttachment attachment : panel.attachments)
                    if (attachment instanceof CableEnd end && end.cableNode().equals(node))
                        yield end;
                yield null;
            }
            case null, default -> null;
        };
    }
}