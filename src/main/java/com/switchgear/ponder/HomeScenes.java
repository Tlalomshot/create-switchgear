package com.switchgear.ponder;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot;
import com.switchgear.Switchgear;
import com.switchgear.cable.PanoWires;
import com.switchgear.home.HomePanelBlock;
import com.switchgear.home.HomePanelKind;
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
}