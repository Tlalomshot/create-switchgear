package com.switchgear.motor;

import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.simibubi.create.AllSoundEvents;
import com.switchgear.Switchgear;
import com.switchgear.Turned;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.List;
import java.util.Map;

/** What a motor can get besides its {@link Encoder}. Each one has two terminals, and is kept by the block entity. */
public enum MotorAddon {
    /** Behind the motor, with a supply of its own. */
    FAN(10, "motor_fan"),
    /** In the winding. Its resistance grows with the heat. */
    SENSOR(12, "motor_sensor");

    /** The first of its two terminals */
    public final int node;
    public final String id;

    MotorAddon(int node, String id) {
        this.node = node;
        this.id = id;
    }

    private DeferredItem<MotorAddonItem> item() {
        return this == FAN ? Switchgear.MOTOR_FAN : Switchgear.MOTOR_SENSOR;
    }

    public static MotorAddon of(ItemStack stack) {
        return stack.getItem() instanceof MotorAddonItem item ? item.addon : null;
    }

    static MotorAddon at(int node) {
        for (MotorAddon addon : values())
            if (node == addon.node || node == addon.node + 1)
                return addon;
        return null;
    }

    public boolean isOn(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof MotorBlockEntity motor && isOn(motor);
    }

    public boolean isOn(MotorBlockEntity motor) {
        return this == FAN ? motor.fan : motor.sensor;
    }

    static List<ItemStack> items(MotorBlockEntity motor) {
        return java.util.Arrays.stream(values()).filter(addon -> addon.isOn(motor)).map(addon -> addon.item().toStack()).toList();
    }

    // ---- terminals

    Vec3 position(MotorKind kind, Direction facing, int node) {
        return Turned.node(this == FAN ? kind.fan : kind.sensor, facing, node - this.node);
    }

    static void addNodes(BlockGetter level, BlockPos pos, MotorKind kind, Direction facing, Map<Integer, Vec3> nodes) {
        for (MotorAddon addon : values())
            if (addon.isOn(level, pos))
                for (int i = 0; i < 2; i++)
                    nodes.put(addon.node + i, addon.position(kind, facing, addon.node + i));
    }

    static boolean isNear(BlockGetter level, MotorKind kind, BlockPos pos, BlockState state, BlockHitResult hit) {
        for (MotorAddon addon : values())
            for (int i = 0; i < 2; i++)
                if (addon.isOn(level, pos) && hit.getLocation().subtract(Vec3.atLowerCornerOf(pos)).distanceTo(addon.position(kind, state.getValue(MotorBlock.FACING), addon.node + i)) < 1.6 / 16)
                    return true;
        return false;
    }

    // ---- on and off

    private void set(ServerLevel level, BlockPos pos, BlockState state, MotorBlockEntity motor, boolean on) {
        if (this == FAN)
            motor.fan = on;
        else
            motor.sensor = on;
        motor.setChanged();
        motor.sendData();
        ((MotorBlock) state.getBlock()).ensureNodesExist(level, pos, state);
    }

    void putOn(ServerLevel level, BlockPos pos, BlockState state, Player player, ItemStack stack) {
        if (!(level.getBlockEntity(pos) instanceof MotorBlockEntity motor))
            return;
        set(level, pos, state, motor, true);
        if (!player.isCreative())
            stack.shrink(1);
        AllSoundEvents.WRENCH_ROTATE.playOnServer(level, pos, 0.7f, 1.4f);
        player.displayClientMessage(Component.translatable("switchgear." + id + ".on"), true);
    }

    /** Takes off what sits outermost. @return whether there was something */
    static boolean takeOff(net.minecraft.world.level.Level level, BlockPos pos, BlockState state, Player player) {
        if (Encoder.isOn(state)) {
            if (level instanceof ServerLevel server)
                Encoder.takeOff(server, pos, state, player);
            return true;
        }
        for (MotorAddon addon : values()) {
            if (!addon.isOn(level, pos))
                continue;
            if (!(level instanceof ServerLevel server) || !(level.getBlockEntity(pos) instanceof MotorBlockEntity motor))
                return true;
            InfrastructureSavedData wires = InfrastructureSavedData.load(server);
            for (int i = 0; i < 2; i++) {
                InWorldNode node = new InWorldNode(addon.node + i, pos);
                if (!wires.hasNode(node))
                    continue;
                for (var connection : List.copyOf(wires.getConnections(node)))
                    wires.removeAndDropConnection(connection);
                wires.removeNode(node);
            }
            addon.set(server, pos, state, motor, false);
            if (player != null && !player.isCreative())
                player.getInventory().placeItemBackInInventory(addon.item().toStack());
            AllSoundEvents.WRENCH_REMOVE.playOnServer(level, pos, 0.7f, 1.4f);
            return true;
        }
        return false;
    }
}