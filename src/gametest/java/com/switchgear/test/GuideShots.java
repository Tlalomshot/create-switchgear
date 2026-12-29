package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.client.GuideClient;
import com.switchgear.contactor.ContactorSize;
import com.switchgear.guide.GuideScheme;
import com.switchgear.guide.GuideState;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorKind;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.List;

/** The wiring guide as a player sees it: the list, a wire that comes next, and one in the wrong place. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class GuideShots {
    private static final BlockPos SOURCE = new BlockPos(-3, -60, 0), MOTOR = new BlockPos(4, -60, 0);
    private static final GuideScheme SCHEME = GuideScheme.DIRECT;
    private static int ticks = -1;

    private static BlockPos panel(int i) {
        return new BlockPos(2 - i, -59, 0);
    }

    private static List<GuideState.Target> targets(ServerLevel level) {
        List<GuideState.Target> targets = new ArrayList<>();
        targets.add(new GuideState.Target(SOURCE, -1));
        for (int i = 0; i < 3; i++)
            for (var attachment : ((ElectricalPanelBlockEntity) level.getBlockEntity(panel(i))).getAttachments())
                if (attachment != null)
                    targets.add(new GuideState.Target(panel(i), attachment.slot.ordinal()));
        targets.add(new GuideState.Target(MOTOR, -1));
        return targets;
    }

    private static void hold(ServerLevel level, int parts) {
        ItemStack guide = Switchgear.WIRING_GUIDE.toStack();
        guide.set(Switchgear.GUIDE_STATE.get(), new GuideState(SCHEME.ordinal(), List.copyOf(targets(level).subList(0, parts))));
        level.players().getFirst().setItemInHand(InteractionHand.OFF_HAND, guide);
    }

    private static void log(String what) {
        LogUtils.getLogger().info("[guide] {}: {}", what, GuideClient.shown());
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"guide".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        ticks++;
        switch (ticks) {
            case 20 -> Shots.server(level -> {
                level.setDayTime(6000);
                var player = level.players().getFirst();
                ItemStack[] devices = {Switchgear.DEVICES.get("mccb").toStack(), Switchgear.CONTACTORS.get(ContactorSize.A95).toStack(), Switchgear.THERMAL_RELAY.toStack()};
                level.setBlockAndUpdate(SOURCE, Switchgear.SOURCE.get().defaultBlockState());
                level.setBlockAndUpdate(MOTOR, Switchgear.MOTORS.get(MotorKind.KW_10).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH));
                for (int i = 0; i < 3; i++) {
                    level.setBlockAndUpdate(panel(i).south(), Blocks.SMOOTH_STONE.defaultBlockState());
                    level.setBlockAndUpdate(panel(i), CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
                    Shots.insert(level, player, panel(i), devices[i], 8);
                }
            });
            case 30 -> Shots.look(1.4, -60.1, -3.4, 0, 8);
            case 40 -> Shots.server(level -> hold(level, 2));
            case 60 -> { log("pick"); Shots.shot("r1_sec"); }
            case 61 -> Shots.server(level -> hold(level, 5));
            case 80 -> { log("wire"); Shots.shot("r2_kablo"); }
            // The first wire as it belongs, then the earth of the motor on a phase
            case 81 -> Shots.server(level -> Shots.connect(level, new InWorldNode(0, SOURCE), new InWorldNode(5, panel(0))));
            case 105 -> { log("next"); Shots.shot("r3_sonraki"); }
            case 106 -> Shots.server(level -> Shots.connect(level, new InWorldNode(3, MOTOR), new InWorldNode(19, panel(1))));
            case 130 -> { log("wrong"); Shots.shot("r4_yanlis"); }
            case 131 -> GuideClient.open(mc.player.getOffhandItem());
            case 145 -> Shots.shot("r5_liste");
            case 146 -> mc.stop();
            default -> { }
        }
    }
}
