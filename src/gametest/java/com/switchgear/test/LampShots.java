package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.client.SliderClient;
import com.switchgear.light.HomeStyle;
import com.switchgear.light.LampBlock;
import com.switchgear.light.LampKind;
import com.switchgear.light.LightSwitchBlock;
import com.switchgear.light.SwitchKind;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Three rooms next to each other, one in every look, wired to one source. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class LampShots {
    private static final int GROUND = -60;
    private static final BlockPos SOURCE = new BlockPos(0, GROUND, 8);
    private static int ticks = -1;

    /** The rooms are 6 wide. North is open, their back wall is at z = 4. */
    private static BlockPos in(int room, int x, int y, int z) {
        return new BlockPos(6 - room * 7 - x, GROUND + y, z);
    }

    private static BlockState look(BlockState state, int room) {
        return state.setValue(HomeStyle.PROPERTY, HomeStyle.values()[room]);
    }

    private static BlockState lamp(LampKind kind, int room, Direction facing) {
        return look(Switchgear.LAMPS.get(kind).get().defaultBlockState(), room).setValue(LampBlock.FACING, facing);
    }

    private static BlockState light(SwitchKind kind, int room) {
        return look(Switchgear.LIGHT_SWITCHES.get(kind).get().defaultBlockState(), room).setValue(LightSwitchBlock.FACING, Direction.NORTH);
    }

    private static BlockPos[] lamps(int room) {
        return new BlockPos[]{in(room, 1, 2, 2), in(room, 4, 2, 2), in(room, 1, 1, 3), in(room, 5, 0, 3)};
    }

    private static BlockPos[] switches(int room) {
        return new BlockPos[]{in(room, 2, 1, 3), in(room, 3, 1, 3), in(room, 4, 1, 3)};
    }

    private static void build(ServerLevel level) {
        for (int room = 0; room < 3; room++) {
            for (int x = -1; x < 7; x++)
                for (int y = -1; y < 4; y++)
                    for (int z = 0; z < 5; z++) {
                        boolean solid = x < 0 || x > 5 || y < 0 || y > 2 || z == 4;
                        if (solid)
                            level.setBlock(in(room, x, y, z), (y < 0 ? Blocks.SPRUCE_PLANKS : y > 2 ? Blocks.WHITE_CONCRETE : Blocks.LIGHT_GRAY_TERRACOTTA).defaultBlockState(), 2);
                    }
            BlockPos[] lamps = lamps(room), switches = switches(room);
            level.setBlockAndUpdate(lamps[0], lamp(LampKind.CEILING, room, Direction.DOWN));
            level.setBlockAndUpdate(lamps[1], lamp(LampKind.HANGING, room, Direction.DOWN));
            level.setBlockAndUpdate(lamps[2], lamp(LampKind.WALL, room, Direction.NORTH));
            level.setBlockAndUpdate(lamps[3], lamp(LampKind.FLOOR, room, Direction.UP));
            level.setBlockAndUpdate(lamps[3].above(), look(Switchgear.FLOOR_LAMP_TOP.get().defaultBlockState(), room));
            level.setBlockAndUpdate(switches[0], light(SwitchKind.SINGLE, room).setValue(LightSwitchBlock.ON, true));
            level.setBlockAndUpdate(switches[1], light(SwitchKind.DOUBLE, room).setValue(LightSwitchBlock.ON, true));
            level.setBlockAndUpdate(switches[2], light(SwitchKind.DIMMER, room).setValue(LightSwitchBlock.ON, true).setValue(LightSwitchBlock.LEVEL, 7));
        }
        level.setBlockAndUpdate(SOURCE, CEEBlocks.CREATIVE_BATTERY.getDefaultState());
    }

    private static void volts(ServerLevel level, double rms) {
        CreativeBatteryDevice source = DevicesSavedData.load(level).getDevice(SOURCE, CreativeBatteryDevice.class);
        source.voltage = rms * Math.sqrt(2);
        source.acFrequency = 1;
    }

    private static void wire(ServerLevel level) {
        InfrastructureSavedData wires = InfrastructureSavedData.load(level);
        for (int room = 0; room < 3; room++)
            for (BlockPos lamp : lamps(room))
                for (int i = 0; i < 2; i++)
                    wires.connect(new InWorldNode(1 - i, SOURCE), new InWorldNode(i, lamp), CEEWireTypes.CREATIVE.get());
        volts(level, 230);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"lamps".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 20 -> Shots.server(level -> {
                level.setDayTime(18000);
                build(level);
                var inventory = level.players().getFirst().getInventory();
                int slot = 0;
                for (var lamp : Switchgear.LAMPS.values())
                    inventory.setItem(slot++, lamp.toStack());
                for (var one : Switchgear.LIGHT_SWITCHES.values())
                    inventory.setItem(slot++, one.toStack());
                for (HomeStyle style : new HomeStyle[]{HomeStyle.BRASS, HomeStyle.WOOD})
                    inventory.setItem(slot++, style.set(Switchgear.LAMPS.get(LampKind.CEILING).toStack()));
                inventory.selected = 0;
            });
            case 30 -> { mc.options.hideGui = true; Shots.server(LampShots::wire); }
            case 31 -> look(mc, 0);
            case 75 -> Shots.shot("lamba_1_modern");
            case 76 -> look(mc, 1);
            case 95 -> Shots.shot("lamba_2_pirinc");
            case 96 -> look(mc, 2);
            case 115 -> Shots.shot("lamba_3_ahsap");
            case 116 -> Shots.server(level -> volts(level, 100));
            case 150 -> Shots.shot("lamba_4_kisik");
            case 151 -> Shots.server(level -> { volts(level, 0); level.setDayTime(6000); });
            case 180 -> Shots.shot("lamba_5_sonuk");
            case 181 -> close(0);
            case 195 -> Shots.shot("lamba_6_anahtar_modern");
            case 196 -> close(1);
            case 210 -> Shots.shot("lamba_7_anahtar_pirinc");
            case 211 -> close(2);
            case 225 -> Shots.shot("lamba_8_anahtar_ahsap");
            case 226 -> mc.options.hideGui = false;
            case 235 -> Shots.shot("lamba_9_elde");
            case 236 -> SliderClient.chooseVariant(mc, () -> ticks < 252);
            case 247 -> Shots.shot("lamba_a_secim");
            // Close enough to see every pixel, for faces that flicker
            case 258 -> { mc.options.hideGui = true; near(mc, switches(0)[0], 0.75, -0.3, 0.45); }
            case 272 -> Shots.shot("lamba_b_yakin_anahtar");
            case 273 -> near(mc, switches(1)[2], 0.75, -0.3, 0.45);
            case 285 -> Shots.shot("lamba_c_yakin_dimmer");
            case 286 -> near(mc, lamps(0)[1], 0.7, 0.2, -0.6);
            case 300 -> Shots.shot("lamba_d_yakin_sarkit");
            case 301 -> near(mc, lamps(2)[2], 0.8, -0.2, -0.2);
            case 315 -> Shots.shot("lamba_e_yakin_aplik");
            case 316 -> near(mc, lamps(1)[3].above(), 0.9, 0.1, -0.6);
            case 330 -> Shots.shot("lamba_f_yakin_lambader");
            case 340 -> mc.stop();
            default -> { }
        }
    }

    private static void look(Minecraft mc, int room) {
        BlockPos middle = in(room, 3, 0, 0);
        Shots.look(middle.getX() + 1, GROUND + 0.1, -2.3, 0, -4);
    }

    /** Looks at the middle of a block from this far beside, above and in front of it. */
    private static void near(Minecraft mc, BlockPos pos, double x, double y, double z) {
        double eye = 1.62, dx = -x, dz = 0.5 - z + (z > 0 ? 0.4 : 0);
        Shots.look(pos.getX() + 0.5 + x, pos.getY() + 0.5 + y - eye, pos.getZ() + z, (float) Math.toDegrees(Math.atan2(-dx, dz)), (float) Math.toDegrees(Math.atan2(y, Math.hypot(dx, dz))));
    }

    private static void close(int room) {
        BlockPos middle = in(room, 3, 1, 3);
        Shots.look(middle.getX() + 1.1, GROUND - 0.05, middle.getZ() - 1.2, 12, 5);
    }
}
