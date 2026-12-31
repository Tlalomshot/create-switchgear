package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorKind;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.simibubi.create.AllItems;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** The three phase source next to the battery it is modelled on. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class SourceShots {
    private static final BlockPos SOURCE = new BlockPos(0, -60, 0);
    private static int ticks = -1;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"source".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 40 -> Shots.server(level -> {
                level.setDayTime(6000);
                for (int x = -5; x <= 4; x++)
                    for (int z = -4; z <= 4; z++)
                        level.setBlockAndUpdate(new BlockPos(x, -61, z), Blocks.SMOOTH_STONE.defaultBlockState());
                level.players().getFirst().setItemSlot(EquipmentSlot.HEAD, AllItems.GOGGLES.asStack());
                level.setBlockAndUpdate(SOURCE, Switchgear.SOURCE.get().defaultBlockState());
                level.setBlockAndUpdate(SOURCE.east(2), CEEBlocks.CREATIVE_BATTERY.getDefaultState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.UP));
                level.setBlockAndUpdate(SOURCE.offset(-3, 0, 2), Switchgear.MOTORS.get(MotorKind.KW_10).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH));
            });
            case 50 -> Shots.server(level -> {
                for (int i = 0; i < 4; i++)
                    Shots.connect(level, new InWorldNode(i == 3 ? 4 : i, SOURCE), new InWorldNode(i, SOURCE.offset(-3, 0, 2)));
            });
            case 60 -> { mc.options.hideGui = true; Shots.look(0.6, -59.4, -2.6, 5, 38); }
            case 80 -> Shots.shot("y1_kaynak");
            case 81 -> { mc.options.hideGui = false; Shots.look(0.5, -60.9, -1.6, 0, 0); }
            case 100 -> Shots.shot("y2_voltaj");
            case 101 -> Shots.look(0.5, -61.3, -1.6, 0, 0);
            case 120 -> Shots.shot("y3_frekans");
            // What one reads at a terminal with a wire in the hand
            case 121 -> { Shots.server(level -> level.players().getFirst().getInventory().setItem(0, com.george_vi.electroenergetics.CEEWireTypes.COPPER.get().getSpooledItem().getDefaultInstance())); mc.player.getInventory().selected = 0; Shots.look(0.75, -59.6, -0.7, 0, 45); }
            case 160 -> Shots.shot("y4_uc_50hz");
            case 161 -> hertz(45);
            case 215 -> Shots.shot("y5_uc_45hz");
            case 216 -> hertz(60);
            case 270 -> Shots.shot("y6_uc_60hz");
            case 275 -> mc.stop();
            default -> { }
        }
        if (ticks >= 135 && ticks <= 160 || ticks >= 190 && ticks <= 215 || ticks >= 245 && ticks <= 270)
            read();
    }

    private static void hertz(int hertz) {
        Shots.server(level -> ((com.switchgear.source.ThreePhaseSourceBlockEntity) level.getBlockEntity(SOURCE)).frequency.setValue(hertz));
    }

    /** The voltage has another name in each version of Electro Energetics. */
    private static void read() {
        var entry = com.george_vi.electroenergetics.client.NodeVoltageHolder.getVoltageEntryOrNull(new InWorldNode(0, SOURCE));
        String volts = "none";
        if (entry != null)
            try {
                volts = String.valueOf(entry.getClass().getField("rmsPeakClamped").getDouble(entry));
            } catch (ReflectiveOperationException e) {
                volts = String.valueOf(entry.rmsVoltage);
            }
        com.mojang.logging.LogUtils.getLogger().info("[wave] {} {} {}", ticks, volts, entry == null ? 0 : entry.frequency);
    }
}
