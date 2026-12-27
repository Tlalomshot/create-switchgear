package com.switchgear.door;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.switchgear.device.Cabinets;
import com.switchgear.device.RmsMeter;
import com.switchgear.plc.PlcDevice;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** A touch screen on a door. It finds the PLC of its cabinet by itself, shows what that does, and has four keys for its program. */
public class OperatorPanel {
    public static final int KEYS = 4;
    public static final int PAGES = 3;
    /** What it shows besides the states of {@link PlcDevice#panel}. */
    public static final int NO_PLC = 0;
    private static final double MIN_SUPPLY = 18;
    /** [ticks] between two searches */
    private static final int SEARCH = 20;

    final RmsMeter supply = new RmsMeter();
    private PlcDevice plc;
    private int cooldown;
    /** How many PLCs there are to choose from. */
    int found;

    // ---- where things are on the screen, in pixels of the model

    /** @return the center of a key. Seen from the front, x grows to the left. */
    public static double keyX(int key) {
        return key % 2 == 0 ? 10.2 : 5.8;
    }

    public static double keyY(int key) {
        return key < 2 ? 8.1 : 5.4;
    }

    static boolean hits(double x, double y) {
        return Math.abs(x - 8) < 5 && Math.abs(y - 8.3) < 5;
    }

    /** @return the key at this place, or -1 for the upper part of the screen */
    static int keyAt(double x, double y) {
        return y > 9.7 ? -1 : (y > 6.75 ? 0 : 2) + (x > 8 ? 0 : 1);
    }

    // ----

    private static PlcDevice at(DevicesSavedData devices, BlockPos pos) {
        ElectricalPanelDevice panel = devices.getDevice(pos, ElectricalPanelDevice.class);
        return panel != null && panel.attachments[ElectricalPanelSlot.FULL_SLOT.ordinal()] instanceof PlcDevice plc ? plc : null;
    }

    private void search(ServerLevel level, BlockPos panel, int choice) {
        DevicesSavedData devices = DevicesSavedData.load(level);
        List<PlcDevice> all = devices.getDevice(panel, ElectricalPanelDevice.class) == null ? List.of() : Cabinets.connected(devices, panel).stream()
                .sorted(Comparator.<BlockPos>comparingDouble(pos -> pos.distSqr(panel)).thenComparing(Comparator.naturalOrder()))
                .map(pos -> at(devices, pos)).filter(Objects::nonNull).toList();
        found = all.size();
        plc = all.isEmpty() ? null : all.get(Math.floorMod(choice, all.size()));
        cooldown = SEARCH;
    }

    void searchAgain() {
        cooldown = 0;
    }

    boolean isOn() {
        return supply.get() >= MIN_SUPPLY;
    }

    /** @return what the screen shows now */
    CompoundTag look(ServerLevel level, BlockPos panel, int choice) {
        if (--cooldown <= 0 || plc != null && at(DevicesSavedData.load(level), plc.pos) != plc)
            search(level, panel, choice);
        if (!isOn())
            return new CompoundTag();
        CompoundTag tag = plc == null ? new CompoundTag() : plc.panel();
        tag.putBoolean("On", true);
        return tag;
    }

    /** @return whether the program knows this key */
    boolean press(int key) {
        return plc != null && plc.press(key);
    }
}
