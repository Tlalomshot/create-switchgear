package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.switchgear.Switchgear;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Two bridge rectifiers next to a transformer and a power supply, as in a real lift cabinet. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class RectifierShots {
    private static int ticks = -1;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"diode".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 20 -> Shots.server(level -> {
                level.setDayTime(6000);
                var player = level.players().getFirst();
                String[] ids = {"transformer_380_24", "bridge_rectifier", "bridge_rectifier", "smps_24v"};
                for (int i = 0; i < 2; i++) {
                    BlockPos pos = new BlockPos(-i, -59, 0);
                    level.setBlockAndUpdate(pos.south(), Blocks.SMOOTH_STONE.defaultBlockState());
                    level.setBlockAndUpdate(pos, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
                    for (int k = 0; k < 2; k++) {
                        String id = ids[2 * i + k];
                        var item = Switchgear.DEVICES.entrySet().stream().filter(e -> e.getKey().startsWith(id)).findFirst().orElseThrow().getValue();
                        Shots.insert(level, player, pos, item.toStack(), k == 0 ? 12 : 4);
                    }
                }
                player.getInventory().setItem(0, Switchgear.DEVICES.get("bridge_rectifier").toStack());
                player.getInventory().selected = 0;
            });
            case 25 -> Shots.look(0.0, -60.1, -1.5, 0, 0);
            case 50 -> Shots.shot("diyot_1");
            case 51 -> { mc.options.hideGui = true; Shots.look(0.6, -59.9, -0.6, 25, 5); }
            case 70 -> Shots.shot("diyot_2");
            case 75 -> mc.stop();
            default -> { }
        }
    }
}