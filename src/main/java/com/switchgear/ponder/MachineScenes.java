package com.switchgear.ponder;

import com.switchgear.Switchgear;
import com.switchgear.cable.PanoWires;
import com.switchgear.door.DoorBlock;
import com.switchgear.door.DoorBlockEntity;
import com.switchgear.door.DoorState;
import com.switchgear.door.FanKind;
import com.switchgear.motor.MotorKind;
import com.switchgear.socket.SocketBlock;
import com.switchgear.socket.SocketDevice;
import com.switchgear.socket.SocketKind;
import com.george_vi.electroenergetics.CEEItems;
import com.simibubi.create.AllItems;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

import static com.switchgear.ponder.Stage.front;
import static com.switchgear.ponder.Stage.node;
import static com.switchgear.ponder.Stage.terminal;

/** Doors, cables, sockets and motors. */
class MachineScenes {
    private static final BlockPos MOTOR = new BlockPos(3, 1, 2);

    // ---- doors

    /** Two doors in front of two panels. */
    private static BlockPos[] doors(Stage s) {
        BlockPos[] p = s.panels(2);
        s.device(p[0], "breaker_3p");
        s.device(p[1], "plc");
        BlockPos[] doors = {p[0].north(), p[1].north()};
        for (int i = 0; i < 2; i++)
            s.block(doors[i], Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH)
                    .setValue(DoorBlock.LEFT, i == 0).setValue(DoorBlock.RIGHT, i == 1));
        return doors;
    }

    private static void open(Stage s, BlockPos[] doors, boolean open) {
        for (BlockPos door : doors)
            s.scene.world().modifyBlock(door, state -> state.setValue(DoorBlock.OPEN, open), false);
        s.idle(12);
    }

    private static void state(Stage s, BlockPos door, Consumer<DoorState> change) {
        s.scene.world().modifyBlockEntity(door, DoorBlockEntity.class, be -> change.accept(be.state));
    }

    /** A point on a closed door, in pixels. */
    private static Vec3 at(BlockPos door, double x, double y) {
        return Vec3.atLowerCornerOf(door).add(x / 16, y / 16, 12.5 / 16);
    }

    static void door(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "panel_door", "Doors, switches and lamps", "Pano kapağı, anahtar ve LED");
        BlockPos[] d = doors(s);
        s.show(d[1], d[0]);
        s.say(at(d[0], 8, 8), "Doors go in front of the panels. Neighbours join to one big door with two leaves", "Kapaklar panoların önüne konur, yan yana olanlar iki kanatlı büyük bir kapak olur");
        s.click(at(d[0], 8, 8));
        open(s, d, true);
        s.say(front(d[0].south()), "An empty hand opens and closes it", "Boş elle açılıp kapanır");
        open(s, d, false);
        s.click(at(d[0], 8, 5), Switchgear.DOOR_SWITCH.toStack());
        state(s, d[0], door -> door.hasSwitch = true);
        s.click(at(d[0], 8, 11), Switchgear.DOOR_LED.toStack());
        state(s, d[0], door -> door.hasLed = true);
        s.say(at(d[0], 8, 8), "A switch and a lamp can be mounted on the closed door", "Kapalı kapağa bir anahtar ve bir LED takılabilir");
        open(s, d, true);
        s.say(Vec3.atLowerCornerOf(d[0]).add(0.8, 0.1, 0.96), "Their terminals are on the sill inside", "Bağlantı uçları içerideki alt eşiktedir");
        open(s, d, false);
        s.click(at(d[0], 8, 5));
        state(s, d[0], door -> { door.switchOn = true; door.ledBrightness = 1; });
        s.say(at(d[0], 8, 5), "So the cabinet can be operated without opening it", "Böylece panoyu açmadan kumanda edersin");
        s.click(at(d[0], 8, 11), new ItemStack(Items.RED_DYE));
        state(s, d[0], door -> door.ledColor = DyeColor.RED);
        s.say(at(d[0], 8, 11), "Dye changes the color of the lamp, a click its voltage. It stays dark with too little and burns with too much",
                "Boya LED'in rengini, tıklamak gerilimini değiştirir. Az gerilimde yanmaz, fazlasında bozulur");
        s.end();
    }

    static void fan(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "door_fan", "Cooling a cabinet", "Panoyu soğutmak");
        BlockPos[] d = doors(s);
        s.show(d[1], d[0]);
        s.say(at(d[0], 8, 8), "Transformers, power supplies and converters heat the cabinet, and a closed door keeps the heat in",
                "Trafo, güç kaynağı ve sürücüler panoyu ısıtır, kapalı kapak da ısıyı içeride tutar");
        s.say(at(d[0], 8, 8), "At 80 °C it starts to smoke. After ten seconds above 90 °C it explodes",
                "80 °C olunca duman çıkarır. 90 °C üstünde on saniye kalırsa patlar");
        s.click(at(d[1], 8, 8), Switchgear.FANS.get(FanKind.DC_24).toStack());
        state(s, d[1], door -> door.fan = FanKind.DC_24);
        s.say(at(d[1], 8, 8), "A fan is mounted on the closed door and needs all of its space", "Fan kapalı kapağa takılır ve kapağın tamamını kaplar");
        open(s, d, true);
        s.say(Vec3.atLowerCornerOf(d[1]).add(0.6, 0.1, 0.96), "Connect + and - on the sill to the voltage on its label", "Alt eşikteki + ve - uçlarını etiketindeki gerilime bağla");
        open(s, d, false);
        state(s, d[1], door -> { door.fanSpeed = 1; door.fanInput = 24; });
        s.say(at(d[1], 8, 8), "Bigger fans cool more. It only works while the door is closed", "Büyük fan daha çok soğutur. Yalnızca kapak kapalıyken işe yarar");
        s.say(at(d[1], 8, 4), "DC fans do not run with swapped terminals, and too much voltage burns any fan",
                "DC fan ters bağlanırsa dönmez, fazla gerilim ise her fanı yakar");
        s.end();
    }

    // ---- cables

    static void cable(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "five_core_cable", "One cable for three phases, neutral and earth", "Üç faz, nötr ve toprak tek kabloda");
        BlockPos a = new BlockPos(5, 2, 3);
        BlockPos b = new BlockPos(1, 2, 3);
        for (BlockPos pos : new BlockPos[]{a, b}) {
            s.block(pos.south(), Blocks.SMOOTH_STONE.defaultBlockState());
            s.block(pos.south().below(), Blocks.SMOOTH_STONE.defaultBlockState());
            s.block(pos, com.george_vi.electroenergetics.CEEBlocks.ELECTRICAL_PANEL.getDefaultState()
                    .setValue(com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock.FACING, Direction.NORTH));
            s.show(pos.below(), pos.south());
            s.device(pos, "cable_entry");
        }
        s.say(front(a), "Every cabinet needs a cable entry", "Her panoya bir kablo giriş klemensi gerekir");
        s.click(terminal(a, 16), Switchgear.CABLE_SPOOL.toStack());
        s.click(terminal(b, 16), Switchgear.CABLE_SPOOL.toStack());
        s.wire(node(a, 16), node(b, 16), PanoWires.FIVE_CORE.get());
        s.say(terminal(a, 16), "Use the spool on the lower middle terminal of both. The cable reaches 48 blocks",
                "Makarayla ikisinin de alttaki orta ucuna tıkla. Kablo 48 bloğa kadar uzanır");
        s.say(terminal(a, 5), "L1, L2 and L3 are at the top, N and PE at the bottom. They arrive at the same terminals on the other side",
                "L1, L2, L3 üstte, N ve PE alttadır. Karşı tarafta aynı uçlardan çıkar");
        s.say(terminal(b, 16), "It fits any other terminals too: click on L1, L2, L3, N and PE at one end, then in the same order at the other",
                "Başka uçlara da bağlanır: bir tarafta L1, L2, L3, N, PE uçlarına sırayla tıkla, sonra öbür tarafta aynı sırayla");
        s.say(new Vec3(3.5, 2, 3.8), "Every core carries up to 125 A. A longer overload melts the cable", "Her damar en fazla 125 A taşır. Uzun süren aşırı yük kabloyu eritir");
        s.say(terminal(b, 16), "Thinner ones have 2, 3 or 4 cores: L1 and N, the same with PE, or L1, L2, L3 and PE for motors", "İncelerinin 2, 3 ya da 4 damarı var: L1 ve N, bir de PE, ya da motorlar için L1, L2, L3 ve PE");
        s.end();
    }

    static void socket(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "sockets", "Sockets and plugs", "Priz ve fiş");
        BlockPos big = new BlockPos(5, 2, 3);
        BlockPos small = new BlockPos(2, 2, 3);
        BlockPos bigMotor = new BlockPos(5, 1, 1);
        BlockPos smallMotor = new BlockPos(2, 1, 1);
        for (BlockPos pos : new BlockPos[]{big, small}) {
            s.block(pos.south(), Blocks.SMOOTH_STONE.defaultBlockState());
            s.block(pos.south().below(), Blocks.SMOOTH_STONE.defaultBlockState());
            s.block(pos, Switchgear.SOCKETS.get(pos == big ? SocketKind.THREE_PHASE : SocketKind.SINGLE_PHASE).get().defaultBlockState()
                    .setValue(SocketBlock.FACING, Direction.NORTH));
            s.show(pos.below(), pos.south());
        }
        s.motor(bigMotor, MotorKind.KW_5);
        s.motor(smallMotor, MotorKind.SINGLE_1_5);
        s.say(Vec3.atLowerCornerOf(big).add(0.5, 0.88, 0.81), "Wire the socket at the top, or use a five core cable at the bottom", "Prizi üstünden tek tek kabloyla ya da altından 5 damarlı kabloyla besle");
        ItemStack plug = Switchgear.PLUGS.get(SocketKind.THREE_PHASE).toStack();
        s.click(Vec3.atCenterOf(bigMotor).add(0, 0.4, 0), plug);
        s.click(Vec3.atLowerCornerOf(big).add(0.5, 0.45, 0.6), plug);
        s.scene.world().modifyBlock(big, state -> state.setValue(SocketBlock.PLUGGED, true), false);
        s.wire(node(big, SocketDevice.PLUG), node(bigMotor, 1), PanoWires.CORD.get());
        s.turn(bigMotor, 128);
        s.say(Vec3.atCenterOf(bigMotor).add(0, 0.4, 0), "Click with the plug on the terminals of the machine, L1, L2 and L3, and then on the socket. It reaches 12 blocks",
                "Fişle makinenin uçlarına sırayla tıkla: L1, L2, L3. Sonra prize tıkla. Arada en fazla 12 blok olabilir");
        s.say(Vec3.atLowerCornerOf(big).add(0.5, 0.45, 0.4), "The big one has three phases and 63 A", "Büyük olan üç fazlı ve 63 A'liktir");
        s.scene.world().modifyBlock(small, state -> state.setValue(SocketBlock.PLUGGED, true), false);
        s.wire(node(small, SocketDevice.PLUG), node(smallMotor, 1), PanoWires.CORD.get());
        s.turn(smallMotor, 128);
        s.say(Vec3.atLowerCornerOf(small).add(0.5, 0.5, 0.7), "The small one has one phase and 16 A. It also fits other machines with two terminals",
                "Küçük olan tek fazlı ve 16 A'liktir. İki uçlu diğer makinelere de uyar");
        s.click(Vec3.atLowerCornerOf(big).add(0.5, 0.45, 0.4));
        s.say(Vec3.atLowerCornerOf(big).add(0.5, 0.45, 0.4), "An empty hand pulls the plug. When overloaded it falls out by itself", "Boş elle tıklayınca fiş çıkar. Aşırı yükte kendiliğinden düşer");
        s.end();
    }

    static void source(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "creative_three_phase_source", "Endless three phase power", "Sınırsız trifaze güç");
        BlockPos source = new BlockPos(4, 1, 3);
        BlockPos motor = new BlockPos(2, 1, 1);
        s.block(source, Switchgear.SOURCE.get().defaultBlockState());
        s.show(source);
        s.motor(motor, MotorKind.KW_5);
        Vec3 top = Vec3.atLowerCornerOf(source).add(0.5, 1, 0.3);
        s.say(top, "This source is made for testing. L1, L2, L3, N and PE are on top", "Bu kaynak deneme yapmak içindir. L1, L2, L3, N ve PE üstündedir");
        for (int i = 0; i < 3; i++)
            s.wire(node(source, i), node(motor, i));
        s.wire(node(source, 4), node(motor, 3));
        s.turn(motor, 256);
        s.say(Vec3.atCenterOf(motor), "It can feed any load directly", "Her yükü doğrudan besler");
        Vec3 volts = Vec3.atLowerCornerOf(source).add(0.5, 11.5 / 16, 0);
        s.click(volts);
        s.say(volts, "Hold right-click on the upper half of a side to set the voltage between the phases. 400 V make 230 V to N",
                "Faz arası voltaj için yan yüzün üst yarısına sağ tıklayıp basılı tut. 400 V, N ile arada 230 V yapar");
        Vec3 hertz = Vec3.atLowerCornerOf(source).add(0.5, 4.5 / 16, 0);
        s.click(hertz);
        s.turn(motor, 128);
        s.say(hertz, "The lower half sets the frequency. Motors turn at 128 RPM with 20 Hz and at 256 RPM from 40 Hz on",
                "Alt yarısı frekansı ayarlar. Motorlar 20 Hz ile 128, 40 Hz ve üstünde 256 RPM döner");
        s.click(Vec3.atCenterOf(source), AllItems.WRENCH.asStack());
        s.turn(motor, -128);
        s.say(Vec3.atCenterOf(source), "A wrench swaps two phases, which reverses motors and trips phase relays",
                "Anahtar iki fazın yerini değiştirir, motorlar ters döner ve faz rölesi atar");
        s.end();
    }

    // ---- motors

    static void threePhaseMotor(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "three_phase_motor", "Connecting a three phase motor", "Trifaze motoru bağlamak");
        BlockPos[] p = s.panels(1, 3);
        s.device(p[0], "terminal_block");
        s.motor(MOTOR, MotorKind.THREE_PHASE);
        Vec3 box = Vec3.atLowerCornerOf(MOTOR).add(0.5, 0.95, 0.5);
        s.click(box);
        s.box(MOTOR, true, 0);
        s.say(box, "The terminals are in the box on top. Open it with an empty hand", "Uçlar üstteki klemens kutusundadır. Boş elle aç");
        for (int i = 0; i < 4; i++) {
            s.wire(node(p[0], Stage.BOTTOM[i]), node(MOTOR, i));
            s.box(MOTOR, true, (2 << i) - 1);
            s.idle(5);
        }
        s.say(box, "The phases go to U, V and W, earth to PE. The wires leave through the back", "Fazlar U, V, W'ye, toprak PE'ye bağlanır. Kablolar arkadan çıkar");
        s.click(box);
        s.box(MOTOR, false, 15);
        s.turn(MOTOR, 256);
        Vec3 shaft = Vec3.atLowerCornerOf(MOTOR).add(0.5, 0.5, 0.05);
        s.say(shaft, "The frequency sets the speed: 40 Hz make 256 RPM", "Hızı frekans belirler: 40 Hz, 256 RPM yapar");
        s.turn(MOTOR, -256);
        s.say(shaft, "Swap two phases to reverse it", "İki fazın yerini değiştirince ters döner");
        s.say(Vec3.atCenterOf(MOTOR), "With only two phases it hums, heats up and burns. A copper wire spool rewinds it",
                "İki fazla kalırsa uğuldar, ısınır ve yanar. Bakır tel makarasıyla yeniden sarılır");
        s.click(Vec3.atCenterOf(MOTOR), CEEItems.COPPER_WIRE_SPOOL.asStack());
        s.say(Vec3.atCenterOf(MOTOR), "There are ten of them, from 1.5 to 50 kW. The big ones are two blocks long", "1,5 ile 50 kW arasında on çeşidi vardır. Büyükleri iki blok uzunluğundadır");
        s.end();
    }

    static void singlePhaseMotor(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "single_phase_motor", "Connecting a single phase motor", "Monofaze motoru bağlamak");
        BlockPos[] p = s.panels(1, 3);
        s.device(p[0], "terminal_block");
        s.motor(MOTOR, MotorKind.SINGLE_PHASE);
        Vec3 box = Vec3.atLowerCornerOf(MOTOR).add(0.5, 0.92, 0.5);
        s.click(box);
        s.box(MOTOR, true, 0);
        s.say(box, "Open the terminal box on top with an empty hand", "Üstteki klemens kutusunu boş elle aç");
        for (int i = 0; i < 3; i++) {
            s.wire(node(p[0], Stage.BOTTOM[i]), node(MOTOR, i));
            s.box(MOTOR, true, (2 << i) - 1);
            s.idle(5);
        }
        s.say(box, "It only needs L and N with 230 V, and PE for earth", "Yalnızca 230 V için L ve N, toprak için de PE gerekir");
        s.click(box);
        s.box(MOTOR, false, 7);
        s.turn(MOTOR, 128);
        s.say(Vec3.atLowerCornerOf(MOTOR).add(0.5, 0.5, 0.05), "It turns at up to 128 RPM. Less voltage makes it slower and weaker", "En fazla 128 RPM döner. Gerilim düşerse yavaşlar ve gücü azalır");
        s.click(Vec3.atLowerCornerOf(MOTOR).add(0.8, 0.5, 0.5));
        s.turn(MOTOR, -128);
        s.say(Vec3.atLowerCornerOf(MOTOR).add(0.8, 0.5, 0.5), "Click on its body with an empty hand to reverse it", "Yönünü değiştirmek için gövdesine boş elle tıkla");
        s.say(Vec3.atCenterOf(MOTOR), "If the winding burns and PE is connected, a residual current device switches it off",
                "Sargısı yanarsa ve PE bağlıysa kaçak akım rölesi atar");
        s.end();
    }

    static ItemStack wrench() {
        return AllItems.WRENCH.asStack();
    }
}
