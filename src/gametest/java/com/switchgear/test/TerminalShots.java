package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.contactor.ContactorSize;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorBlockEntity;
import com.switchgear.motor.MotorKind;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import net.createmod.catnip.outliner.Outliner;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.List;

/** Marks the terminals of devices whose housings were drawn too high, and those of motors on walls, floors and ceilings. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class TerminalShots {
    private static final List<BlockPos> MARKED = new ArrayList<>();
    private static int ticks = -1;

    private static List<ItemStack> devices() {
        List<ItemStack> all = new ArrayList<>(List.of(Switchgear.CONTACTORS.get(ContactorSize.A95).toStack(), Switchgear.CONTACTORS.get(ContactorSize.A185).toStack(),
                Switchgear.CONTACTORS.get(ContactorSize.A500).toStack(), Switchgear.THERMAL_RELAY_BIG.toStack()));
        for (String id : new String[]{"soft_starter_big", "inverter_big", "shunt_reactor_5kvar", "line_reactor_120a", "harmonic_filter", "rotor_resistor", "speed_relay", "spring_breaker_motor"})
            all.add(Switchgear.DEVICES.get(id).toStack());
        return all;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"terminals".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        ticks++;
        if (ticks == 20)
            Shots.server(level -> {
                level.setDayTime(6000);
                var player = level.players().getFirst();
                List<ItemStack> all = devices();
                for (int i = 0; i < all.size(); i++) {
                    BlockPos pos = new BlockPos(5 - i % 6, -58 - i / 6, 0);
                    level.setBlockAndUpdate(pos.south(), Blocks.SMOOTH_STONE.defaultBlockState());
                    level.setBlockAndUpdate(pos, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
                    Shots.insert(level, player, pos, all.get(i), 8);
                    MARKED.add(pos);
                }
                MotorKind[] kinds = {MotorKind.KW_10, MotorKind.KW_50, MotorKind.SINGLE_1_5};
                Direction[] sides = {Direction.UP, Direction.DOWN, Direction.NORTH};
                for (int i = 0; i < 9; i++) {
                    BlockPos pos = new BlockPos(20 + 3 * (i % 3), -58, 4 * (i / 3));
                    level.setBlockAndUpdate(pos, Switchgear.MOTORS.get(kinds[i % 3]).get().defaultBlockState().setValue(MotorBlock.FACING, sides[i / 3]).setValue(MotorBlock.ENCODER, true));
                    var be = (MotorBlockEntity) level.getBlockEntity(pos);
                    be.boxOpen = true;
                    be.sendData();
                    MARKED.add(pos);
                }
            });
        if (ticks > 40)
            for (BlockPos pos : MARKED) {
                var state = mc.level.getBlockState(pos);
                if (state.getBlock() instanceof ElectricalDeviceBlock<?> block)
                    block.getNodePositions(mc.level, pos, state).forEach((id, at) -> {
                        double size = block.getNodeSize(mc.level, pos, state, id);
                        Outliner.getInstance().showAABB(pos + "n" + id, AABB.ofSize(at.add(Vec3.atLowerCornerOf(pos)), size, size, size)).colored(0xffff30).lineWidth(1 / 128f);
                    });
            }
        switch (ticks) {
            case 30 -> { mc.options.hideGui = true; mc.options.fov().set(50); }
            case 45 -> Shots.look(3, -59.3, -3.4, 0, 6);
            case 70 -> Shots.shot("u1_pano");
            // Up, and down
            case 71 -> Shots.look(23.5, -58.6, 5.6, 180, 14);
            case 71 + 18 -> Shots.shot("u2_dikey_arka");
            case 90 -> Shots.look(23.5, -57.9, -4.6, 0, 18);
            case 108 -> Shots.shot("u3_dikey_on");
            case 109 -> { mc.options.fov().set(70); mc.stop(); }
            default -> { }
        }
    }
}
