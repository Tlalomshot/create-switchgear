package com.switchgear.test;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.switchgear.Switchgear;
import com.switchgear.heater.HeaterBlock;
import com.switchgear.heater.HeaterKind;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Both heaters cold, warm and hot, below a basin, with goggles, and as a family. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class HeaterShots {
    private static final BlockPos SINGLE = new BlockPos(0, -60, 0);
    private static final BlockPos THREE = new BlockPos(-2, -60, 0);
    private static final BlockPos SOURCE = new BlockPos(3, -60, -1);
    private static int ticks = -1;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"heater".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 20 -> Shots.server(level -> {
                level.setDayTime(6000);
                var player = level.players().getFirst();
                player.setItemSlot(EquipmentSlot.HEAD, AllItems.GOGGLES.asStack());
                player.getInventory().setItem(8, Switchgear.HEATERS.get(HeaterKind.SINGLE).toStack());
                player.getInventory().setItem(7, Switchgear.HEATERS.get(HeaterKind.THREE).toStack());
                for (int x = -5; x <= 5; x++)
                    for (int z = -4; z <= 4; z++)
                        level.setBlockAndUpdate(new BlockPos(x, -61, z), Blocks.SMOOTH_STONE.defaultBlockState());
                level.setBlockAndUpdate(SINGLE, Switchgear.HEATERS.get(HeaterKind.SINGLE).get().defaultBlockState().setValue(HeaterBlock.FACING, Direction.NORTH));
                level.setBlockAndUpdate(THREE, Switchgear.HEATERS.get(HeaterKind.THREE).get().defaultBlockState().setValue(HeaterBlock.FACING, Direction.NORTH));
                level.setBlockAndUpdate(SOURCE, Switchgear.SOURCE.get().defaultBlockState());
            });
            case 35 -> { mc.options.hideGui = true; Shots.look(-1.9, -59.75, -1.7, -24, 36); }
            case 50 -> Shots.shot("h1_soguk");
            case 51 -> Shots.server(level -> {
                Shots.connect(level, new InWorldNode(0, SOURCE), new InWorldNode(0, SINGLE));
                Shots.connect(level, new InWorldNode(3, SOURCE), new InWorldNode(1, SINGLE));
                for (int i = 0; i < 3; i++)
                    Shots.connect(level, new InWorldNode(i, SOURCE), new InWorldNode(i, THREE));
            });
            case 100 -> Shots.shot("h2_ilik");
            case 400 -> Shots.shot("h3_sicak");
            case 401 -> Shots.server(level -> { for (BlockPos pos : new BlockPos[]{SINGLE, THREE}) level.setBlockAndUpdate(pos.above(), AllBlocks.BASIN.getDefaultState()); });
            case 402 -> Shots.look(-1.9, -60.6, -2.2, -22, 10);
            case 415 -> Shots.shot("h4_kap");
            case 416 -> { mc.options.hideGui = false; mc.player.getInventory().selected = 8; Shots.look(-1.5, -60.9, -2.0, 0, 8); }
            case 430 -> Shots.shot("h5_gozluk");
            case 431 -> com.switchgear.client.SliderClient.chooseVariant(mc, () -> true);
            case 440 -> Shots.shot("h6_secim");
            case 444 -> mc.stop();
            default -> { }
        }
    }
}
