package com.switchgear.compat;

import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.devices.device.SimulatedDevice;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Block entities that get their data while they already stand in the world, from a schematic for example. Their device was made
 * before that and knows nothing of it, but the block entity follows the device. So the data has to go there.
 */
public final class Placed {
    private Placed() {
    }

    /** @return the device of a block entity that is in a world already, or null. It is null while a chunk loads, too: then the device has its own data. */
    public static <T extends SimulatedDevice> T device(BlockEntity be, Class<T> type) {
        return be.getLevel() instanceof ServerLevel level && level.getBlockEntity(be.getBlockPos()) == be ? DevicesSavedData.load(level).getDevice(be.getBlockPos(), type) : null;
    }
}