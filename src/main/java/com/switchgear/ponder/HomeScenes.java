package com.switchgear.ponder;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot;
import com.switchgear.Switchgear;
import com.switchgear.cable.PanoWires;
import com.switchgear.home.HomePanelBlock;
import com.switchgear.home.HomePanelKind;
import com.switchgear.light.HomeStyle;
import com.switchgear.light.LampBlock;
import com.switchgear.light.LampKind;
import com.switchgear.light.LightSwitchBlock;
import com.switchgear.light.SwitchKind;
import com.switchgear.motor.MotorKind;
import com.switchgear.socket.GfciBlock;
import com.switchgear.socket.SocketBlock;
import com.switchgear.socket.SocketDevice;
import com.switchgear.socket.SocketKind;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Panels and outlets for homes. */
class HomeScenes {
    static void panel(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "home_panels", "Panels for homes", "Ev tipi panolar");
        BlockPos[] pos = {new BlockPos(4, 2, 3), new BlockPos(3, 2, 3)};
        for (BlockPos p : pos) {
            boolean left = p == pos[0];
            s.block(p.south(), Blocks.SMOOTH_STONE.defaultBlockState());
            s.block(p.south().below(), Blocks.SMOOTH_STONE.defaultBlockState());
            s.block(p, Switchgear.HOME_PANELS.get(HomePanelKind.CONSUMER_UNIT).get().defaultBlockState().setValue(HomePanelBlock.FACING, Direction.NORTH)
                    .setValue(HomePanelBlock.LEFT, left).setValue(HomePanelBlock.RIGHT, !left));
        }
        s.show(pos[1].below(), pos[0].south());
        s.say(Stage.front(pos[1]), "Put them next to or above each other, and they become one case", "Yan yana ya da üst üste koyarsan tek kasa olurlar");
        ItemStack breaker = Stage.item("mcb_1p");
        for (ElectricalPanelSlot slot : new ElectricalPanelSlot[]{ElectricalPanelSlot.THIRD_LEFT, ElectricalPanelSlot.THIRD_CENTERED, ElectricalPanelSlot.THIRD_RIGHT}) {
            s.click(Stage.front(pos[1]), breaker);
            s.device(pos[1], slot, breaker);
        }
        s.say(Stage.front(pos[1]), "The rail is already inside. Every block takes three single breakers, or anything else that fits an electrical panel",
                "Rayı içindedir. Her blok üç tane tekli sigorta ya da elektrik panosuna uyan her şeyi alır");
        s.say(Stage.front(pos[0]), "Sneak and use a wrench to take a breaker out", "Sigortayı sökmek için eğilip İngiliz anahtarıyla tıkla");
        s.click(Vec3.atLowerCornerOf(pos[1]).add(0.05, 0.5, 0.35));
        for (BlockPos p : pos)
            s.scene.world().modifyBlock(p, state -> state.setValue(HomePanelBlock.OPEN, false), false);
        s.idle(15);
        s.say(Vec3.atLowerCornerOf(pos[1]).add(1, 0.5, 0.3), "Click on the frame with an empty hand to close the door, and on the door to open it", "Boş elle çerçeveye tıklarsan kapak kapanır, kapağa tıklarsan açılır");
        s.end();
    }

    static void outlet(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "gfci", "Outlet with ground fault protection", "Kaçak akım korumalı priz (GFCI)");
        BlockPos pos = new BlockPos(3, 2, 3), motor = new BlockPos(3, 1, 1);
        s.block(pos.south(), Blocks.SMOOTH_STONE.defaultBlockState());
        s.block(pos.south().below(), Blocks.SMOOTH_STONE.defaultBlockState());
        s.block(pos, Switchgear.SOCKETS.get(SocketKind.GFCI).get().defaultBlockState().setValue(SocketBlock.FACING, Direction.NORTH).setValue(SocketBlock.PLUGGED, true));
        s.show(pos.below(), pos.south());
        s.motor(motor, MotorKind.SINGLE_1_5);
        s.wire(Stage.node(pos, SocketDevice.PLUG), Stage.node(motor, 1), PanoWires.CORD.get());
        s.turn(motor, 128);
        Vec3 front = Vec3.atLowerCornerOf(pos).add(0.5, 0.5, 0.85);
        s.say(front.add(0, 0.38, 0), "Feed it at the top. It takes the plug of the single phase socket", "Üstünden besle. Tek fazlı prizin fişi buna da uyar");
        s.scene.world().modifyBlock(pos, state -> state.setValue(GfciBlock.TRIPPED, true), false);
        s.turn(motor, 0);
        s.say(front, "It switches off when 5 mA flow to earth instead of coming back", "5 mA geri dönmeyip toprağa kaçarsa gücü keser");
        s.click(front);
        s.scene.world().modifyBlock(pos, state -> state.setValue(GfciBlock.TRIPPED, false), false);
        s.turn(motor, 128);
        s.say(front, "The red button switches it on again, the black one tests it", "Kırmızı düğme yeniden açar, siyah düğme dener");
        s.say(front.add(0, -0.38, 0), "Other outlets that are wired to the two terminals at the bottom are protected as well", "Alttaki iki uca bağladığın diğer prizleri de korur");
        s.end();
    }

    private static BlockState lamp(LampKind kind, HomeStyle style, Direction facing) {
        return Switchgear.LAMPS.get(kind).get().defaultBlockState().setValue(HomeStyle.PROPERTY, style).setValue(LampBlock.FACING, facing);
    }

    private static void shine(Stage s, BlockPos pos, int light) {
        s.scene.world().modifyBlock(pos, state -> state.setValue(LampBlock.LIGHT, light), false);
    }

    static void lamps(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "home_lamps", "Lamps for a house", "Ev lambaları");
        BlockState stone = Blocks.SMOOTH_STONE.defaultBlockState();
        BlockPos ceiling = new BlockPos(5, 3, 3), hanging = new BlockPos(4, 3, 3), wall = new BlockPos(2, 2, 3), floor = new BlockPos(1, 1, 3);
        for (int x = 1; x < 6; x++)
            for (int y = 1; y < 5; y++)
                s.block(new BlockPos(x, y, 4), stone);
        s.block(ceiling.above(), stone);
        s.block(hanging.above(), stone);
        s.block(ceiling, lamp(LampKind.CEILING, HomeStyle.WOOD, Direction.DOWN));
        s.block(hanging, lamp(LampKind.HANGING, HomeStyle.MODERN, Direction.DOWN));
        s.block(wall, lamp(LampKind.WALL, HomeStyle.BRASS, Direction.NORTH));
        s.block(floor, lamp(LampKind.FLOOR, HomeStyle.WOOD, Direction.UP));
        s.block(floor.above(), Switchgear.FLOOR_LAMP_TOP.get().defaultBlockState().setValue(HomeStyle.PROPERTY, HomeStyle.WOOD));
        s.show(new BlockPos(1, 1, 3), new BlockPos(5, 4, 4));
        BlockPos[] shining = {ceiling, hanging, wall, floor.above()};
        s.say(Vec3.atCenterOf(hanging), "There are lamps for the ceiling, the wall and the floor. Hold Left Alt with one in your hand to choose its look", "Tavana, duvara ve yere konan lambalar var. Elindeyken sol Alt'a basılı tutup görünüşünü seç");
        for (BlockPos pos : shining)
            shine(s, pos, 15);
        s.say(Vec3.atLowerCornerOf(wall).add(11.4 / 16, 0.5, 0.95), "Each has two terminals, L and N, and takes 230 V", "Hepsinin L ve N olmak üzere iki ucu vardır, 230 V ister");
        for (BlockPos pos : shining)
            shine(s, pos, 5);
        s.say(Vec3.atCenterOf(floor.above()), "With less voltage they get darker", "Voltaj düşükse daha az yanarlar");
        s.end();
    }

    static void switches(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "home_switches", "Light switches", "Işık anahtarları");
        BlockPos left = new BlockPos(5, 2, 3), lamp = new BlockPos(3, 3, 3), right = new BlockPos(1, 2, 3);
        for (int x = 1; x < 6; x++)
            for (int y = 1; y < 4; y++)
                s.block(new BlockPos(x, y, 4), Blocks.SMOOTH_STONE.defaultBlockState());
        BlockState single = Switchgear.LIGHT_SWITCHES.get(SwitchKind.SINGLE).get().defaultBlockState();
        s.block(left, single);
        s.block(lamp, lamp(LampKind.WALL, HomeStyle.MODERN, Direction.NORTH));
        s.show(new BlockPos(1, 1, 3), new BlockPos(5, 3, 4));
        Vec3 front = new Vec3(0.5, 0.5, 0.9);
        var direct = s.wire(Stage.node(left, 1), Stage.node(lamp, 0));
        s.say(Vec3.atLowerCornerOf(left).add(0.5, 0.72, 0.95), "Feed the switch at the top, and wire the lamp to terminal 1", "Anahtarı üstünden besle, lambayı 1 numaralı uca bağla");
        s.click(Vec3.atLowerCornerOf(left).add(front));
        s.scene.world().modifyBlock(left, state -> state.setValue(LightSwitchBlock.ON, true), false);
        shine(s, lamp, 15);
        s.idle(25);
        s.cut(direct);
        s.scene.world().modifyBlock(left, state -> state.setValue(LightSwitchBlock.ON, false), false);
        shine(s, lamp, 0);
        s.block(right, single.setValue(LightSwitchBlock.ON, true));
        s.wire(Stage.node(left, 1), Stage.node(right, 1));
        s.wire(Stage.node(left, 2), Stage.node(right, 2));
        s.wire(Stage.node(right, 0), Stage.node(lamp, 0));
        s.say(Vec3.atLowerCornerOf(right).add(0.5, 0.3, 0.95), "To switch it from two places, connect 1 with 1 and 2 with 2. The lamp goes to the top of the other switch", "İki yerden yakmak için 1'i 1'e, 2'yi 2'ye bağla. Lamba öbür anahtarın üst ucuna gider");
        s.click(Vec3.atLowerCornerOf(right).add(front));
        s.scene.world().modifyBlock(right, state -> state.setValue(LightSwitchBlock.ON, false), false);
        shine(s, lamp, 15);
        s.idle(15);
        s.click(Vec3.atLowerCornerOf(left).add(front));
        s.scene.world().modifyBlock(left, state -> state.setValue(LightSwitchBlock.ON, true), false);
        shine(s, lamp, 0);
        s.say(Vec3.atLowerCornerOf(lamp).add(0.5, 0.5, 0.7), "Now each of them switches the lamp", "Artık ikisi de lambayı yakıp söndürür");
        BlockPos dimmer = new BlockPos(3, 1, 3);
        s.block(dimmer, Switchgear.LIGHT_SWITCHES.get(SwitchKind.DIMMER).get().defaultBlockState().setValue(HomeStyle.PROPERTY, HomeStyle.BRASS).setValue(LightSwitchBlock.ON, true).setValue(LightSwitchBlock.LEVEL, 4));
        s.click(Vec3.atLowerCornerOf(dimmer).add(front));
        s.say(Vec3.atLowerCornerOf(dimmer).add(front), "A dimmer needs N as well. Hold right-click on it to set the brightness", "Dimmer N ucunu da ister. Parlaklık için üstüne sağ tıklayıp basılı tut");
        s.end();
    }
}
