package com.switchgear.ponder;

import com.switchgear.Switchgear;
import com.switchgear.cabinet.CabinetBaseBlock;
import com.switchgear.door.DoorBlock;
import com.switchgear.drive.ElectricClutchBlock;
import com.switchgear.drive.ElectricValveBlock;
import com.switchgear.drive.MotorPumpBlock;
import com.switchgear.motor.MotorKind;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.simpleRelays.ShaftBlock;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.Vec3;

import static com.switchgear.ponder.Stage.*;

/** Clutch, valve, pump, standing cabinet and phase colors. */
class DriveScenes {
    private static BlockPos servo(Stage s, com.switchgear.servo.ServoKind kind) {
        BlockPos servo = new BlockPos(3, 1, 3);
        s.block(servo, Switchgear.SERVOS.get(kind).get().defaultBlockState().setValue(com.switchgear.servo.ServoBlock.FACING, Direction.NORTH));
        s.block(servo.north(), AllBlocks.SHAFT.getDefaultState().setValue(ShaftBlock.AXIS, Direction.Axis.Z));
        s.show(servo.north(), servo);
        return servo;
    }

    static void servoDrive(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "servo_drive", "Steering a servo with a voltage", "Servoyu voltajla yönetmek");
        BlockPos[] p = s.panels(1, 3);
        s.device(p[0], "servo_drive");
        BlockPos servo = new BlockPos(3, 1, 2);
        s.block(servo, Switchgear.SERVOS.get(com.switchgear.servo.ServoKind.POSITION).get().defaultBlockState().setValue(com.switchgear.servo.ServoBlock.FACING, Direction.NORTH));
        s.show(servo);
        s.say(terminal(p[0], TOP[0]), "The drive gets 230 V at L and N", "Sürücü L ve N uçlarından 230 V alır");
        for (int i = 0; i < 3; i++)
            s.wire(node(p[0], BOTTOM[i]), node(servo, 7 + i));
        s.idle(10);
        s.say(Vec3.atLowerCornerOf(servo).add(0.5, 1, 0.7), "U, V and W go to the plug on the servo, which then needs nothing else", "U, V ve W servonun üstündeki uçlara gider. Servoya başka kablo gerekmez");
        s.change(p[0], tag -> { tag.putDouble("Shown4", 1); tag.putDouble("Shown2", 90); });
        s.turn(servo, 32);
        s.idle(10);
        s.turn(servo, 0);
        s.say(terminal(p[0], TOP[2]), "The voltage between the control input and COM decides: 5 of 10 V are 90 of 180 degrees. A PWM signal counts with its mean",
                "Kontrol ucu ile COM arasındaki voltaj belirler: 10 V'un 5'i, 180 derecenin 90'ıdır. PWM sinyalinin ortalaması alınır");
        s.click(at(p[0], 11, 6.8));
        s.say(at(p[0], 8, 6.8), "The gray button switches from angle to speed for continuous servos, the blue one sets the full scale, the yellow one the voltage for it. Hold right-click for a slider",
                "Gri düğme sonsuz servo için açıdan hıza geçirir. Mavi düğme en büyük değeri, sarı düğme bunun voltajını seçer. Sağ tıkı basılı tutunca kaydırma çubuğu açılır");
        s.say(terminal(p[0], BOTTOM[3]), "5 V or more at DIR, or a negative control voltage, turn it the other way", "DIR ucuna 5 V ve üstü ya da eksi kontrol voltajı verince ters yöne döner");
        s.end();
    }

    static void servo(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "servo_motor", "Turning to an angle", "Açıya dönen servo");
        BlockPos servo = servo(s, com.switchgear.servo.ServoKind.POSITION);
        Vec3 terminals = Vec3.atLowerCornerOf(servo).add(0.5, 0.15, 0.9);
        Vec3 side = Vec3.atLowerCornerOf(servo).add(0, 0.5, 0.5);
        s.say(terminals, "It needs 230 V between L and N", "L ile N arasına 230 V ister");
        s.click(side);
        s.say(side, "Set two angles on its side: one for no signal and one for a signal", "Yanındaki iki kutudan iki açı ayarla: biri sinyal yokken, biri varken");
        s.turn(servo, 32);
        s.turn(servo.north(), 32);
        s.idle(10);
        s.turn(servo, 0);
        s.turn(servo.north(), 0);
        s.say(terminals, "10 V or more between S1 and S2 make it turn to the second angle, and stop exactly there", "S1 ile S2 arasına 10 V ve üstü gelince ikinci açıya döner ve tam orada durur");
        s.turn(servo, -32);
        s.turn(servo.north(), -32);
        s.idle(10);
        s.turn(servo, 0);
        s.turn(servo.north(), 0);
        s.say(terminals, "Without the signal it turns back. 11-14 is closed while it stands where it should", "Sinyal kesilince geri döner. Olması gereken yerdeyken 11-14 kapalıdır");
        s.end();
    }

    static void continuousServo(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "continuous_servo_motor", "Turning without an end", "Sonsuz dönen servo");
        BlockPos servo = servo(s, com.switchgear.servo.ServoKind.CONTINUOUS);
        Vec3 terminals = Vec3.atLowerCornerOf(servo).add(0.5, 0.15, 0.9);
        Vec3 side = Vec3.atLowerCornerOf(servo).add(0, 0.5, 0.5);
        s.say(terminals, "It needs 230 V between L and N", "L ile N arasına 230 V ister");
        s.click(side);
        s.say(side, "Set two speeds on its side, up to 256 RPM in both directions. 0 means that it holds the shaft", "Yanındaki iki kutudan iki hız ayarla, iki yöne de 256 RPM olur. 0 seçersen şaftı tutar");
        s.turn(servo, 32);
        s.turn(servo.north(), 32);
        s.say(terminals, "A signal between S1 and S2 switches from the first speed to the second one", "S1 ile S2 arasındaki sinyal, birinci hızdan ikinciye geçirir");
        s.turn(servo, -32);
        s.turn(servo.north(), -32);
        s.say(side, "The speed does not depend on frequency or load, and it gives the same power at every speed", "Hızı frekansa veya yüke bağlı değildir, her hızda aynı gücü verir");
        s.end();
    }

    static void clutch(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "electric_clutch", "Coupling shafts with electricity", "Elektrikle şaft kavramak");
        BlockPos motor = new BlockPos(3, 1, 4);
        BlockPos clutch = motor.north();
        BlockPos shaft = clutch.north();
        s.motor(motor, MotorKind.KW_5);
        s.block(clutch, Switchgear.CLUTCH.get().defaultBlockState().setValue(ElectricClutchBlock.FACING, Direction.NORTH));
        for (int i = 0; i < 2; i++)
            s.block(shaft.north(i), AllBlocks.SHAFT.getDefaultState().setValue(ShaftBlock.AXIS, Direction.Axis.Z));
        s.show(shaft.north(), clutch);
        s.turn(motor, 128);
        Vec3 middle = Vec3.atCenterOf(clutch);
        s.say(middle, "Without voltage the clutch lets go. The motor turns, but the shaft behind it does not", "Voltaj yokken kavrama ayrıktır. Motor döner ama arkasındaki şaft dönmez");
        s.scene.world().modifyBlock(clutch, state -> state.setValue(ElectricClutchBlock.POWERED, true), false);
        s.turn(clutch, 128);
        s.turn(shaft, 128);
        s.turn(shaft.north(), 128);
        s.say(middle.add(0, 0.45, 0), "24 V between A1 and A2 join the two shafts", "A1 ile A2 arasına 24 V gelince iki şaft birleşir");
        s.say(middle, "So one motor can drive several machines, one after the other", "Böylece tek motorla birkaç makineyi sırayla çalıştırabilirsin");
        s.end();
    }

    static void valve(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "electric_valve", "Solenoid valves", "Elektrikli vana");
        BlockPos valve = new BlockPos(3, 1, 3);
        for (int x : new int[]{1, 2, 4, 5})
            s.block(new BlockPos(x, 1, 3), AllBlocks.GLASS_FLUID_PIPE.getDefaultState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, Direction.Axis.X));
        s.block(valve, Switchgear.VALVE.get().defaultBlockState().setValue(ElectricValveBlock.AXIS, Direction.Axis.X));
        s.show(new BlockPos(1, 1, 3), new BlockPos(5, 1, 3));
        Vec3 coil = Vec3.atCenterOf(valve).add(0, 0.35, 0);
        s.say(coil, "The valve is placed into a pipe and holds the fluid back", "Vana borunun arasına konur ve sıvıyı tutar");
        s.scene.world().modifyBlock(valve, state -> state.setValue(ElectricValveBlock.OPEN, true), false);
        s.say(coil, "24 V between A1 and A2 open it, and the lamp turns green", "A1 ile A2 arasına 24 V gelince açılır, lambası yeşil yanar");
        s.click(coil, com.simibubi.create.AllItems.WRENCH.asStack());
        s.say(coil, "A wrench turns it around: then it is open, and voltage closes it", "Anahtarla tıklayınca tersine döner: normalde açık olur, voltaj gelince kapanır");
        s.say(coil, "With a float switch it fills a tank by itself", "Şamandırayla birlikte tankı kendiliğinden doldurur");
        s.end();
    }

    static void reducer(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "gear_reducer", "Slower, with a reducer", "Redüktör ile yavaşlatmak");
        BlockPos motor = new BlockPos(3, 1, 4), reducer = motor.north(), shaft = reducer.north();
        s.motor(motor, MotorKind.KW_5);
        s.block(reducer, Switchgear.REDUCER.get().defaultBlockState().setValue(com.switchgear.drive.ReducerBlock.FACING, Direction.NORTH));
        s.show(reducer);
        s.say(Vec3.atCenterOf(reducer), "Place it at the shaft of a motor. Its fast side turns to the motor by itself", "Motorun miline koy. Hızlı tarafı kendiliğinden motora döner");
        for (int i = 0; i < 2; i++)
            s.block(shaft.north(i), AllBlocks.SHAFT.getDefaultState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, Direction.Axis.Z));
        s.show(shaft, shaft.north());
        s.turn(motor, 256);
        s.scene.world().setKineticSpeed(util.select().position(reducer), 256);
        s.scene.world().setKineticSpeed(util.select().fromTo(shaft.north(), shaft), 64);
        s.say(Vec3.atCenterOf(shaft), "At first it makes 64 RPM of 256. The power in SU stays the same, so it moves four times as much weight", "Başta 256 RPM'i 64'e indirir. SU gücü aynı kalır, yani dört kat ağır işi çevirir");
        s.click(Vec3.atCenterOf(reducer).add(-0.5, 0, 0));
        s.scene.world().setKineticSpeed(util.select().fromTo(shaft.north(), shaft), 16);
        s.say(Vec3.atCenterOf(reducer).add(-0.5, 0, 0), "Hold right click on one of its sides to set the ratio, from 1:2 to 1:32", "Oranı yan yüzlerinden birine sağ tıklayıp basılı tutarak ayarla: 1:2 ile 1:32 arası");
        s.say(Vec3.atCenterOf(reducer), "Turned from the slow side it speeds up instead, up to 256 RPM", "Yavaş tarafından çevirirsen tersine hızlandırır, en fazla 256 RPM'e kadar");
        s.end();
    }

    static void pulley(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "electric_elevator_pulley", "A pulley for heavy elevators", "Ağır asansörler için makara");
        BlockPos motor = new BlockPos(2, 3, 3), pulley = motor.north();
        s.motor(motor, MotorKind.KW_15);
        s.block(pulley, Switchgear.PULLEY.get().defaultBlockState().setValue(com.switchgear.drive.HeavyPulleyBlock.HORIZONTAL_FACING, Direction.WEST));
        s.show(pulley);
        s.say(Vec3.atCenterOf(pulley), "Build the elevator as with the pulley of Create: a car, a redstone contact, and an elevator contact at every floor", "Asansörü Create makarasındaki gibi kur: kabin, kızıltaş kontağı ve her katta bir asansör kontağı");
        s.turn(motor, 128);
        s.scene.world().setKineticSpeed(util.select().position(pulley), 128);
        s.say(Vec3.atCenterOf(pulley), "Every block of the car takes 12 SU per RPM, so a bigger car needs a stronger motor", "Kabinin her bloğu RPM başına 12 SU ister, yani büyük kabine güçlü motor gerekir");
        s.scene.world().modifyBlock(pulley, state -> state.setValue(com.switchgear.drive.HeavyPulleyBlock.LIT, true), false);
        s.say(Vec3.atCenterOf(pulley).add(-0.4, 0.4, 0), "It only moves while an elevator controller in a panel drives it. Then the lamp is green", "Sadece panodaki asansör kumanda kartı yönetirken hareket eder. O zaman ışığı yeşil yanar");
        s.scene.world().modifyBlock(pulley, state -> state.setValue(com.switchgear.drive.HeavyPulleyBlock.LIT, false), false);
        s.say(Vec3.atCenterOf(pulley).add(-0.4, 0.4, 0), "If the controller loses its 24 V, the car stops gently and waits", "Kartın 24 V'u kesilirse kabin yumuşakça durur ve bekler");
        s.end();
    }

    static void highVoltage(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "motor_690v", "Motors for 690 V", "690 V motorlar");
        BlockPos motor = new BlockPos(3, 1, 1), huge = new BlockPos(1, 1, 1);
        Vec3 box = Vec3.atLowerCornerOf(motor).add(0.5, 0.95, 0.4);
        s.motor(motor, MotorKind.HV_75);
        s.say(Vec3.atCenterOf(motor), "The red motors are made for 690 V. A 400/690 V transformer feeds them", "Kırmızı motorlar 690 V için yapılmıştır. 400/690 V trafo ile beslenir");
        s.click(box);
        s.box(motor, true, 7);
        s.turn(motor, 256);
        s.say(box, "At 690 V they run in delta. Wire only U, V and W, and they are joined that way already", "690 V'ta üçgen çalışır. Sadece U, V, W'yi bağlarsan zaten öyle bağlıdır");
        s.box(motor, true, 127);
        s.say(box, "With all six terminals they can start in star, with a third of the current, and change to delta after that", "Altı ucu bağlarsan yıldızda üçte bir akımla kalkar, sonra üçgene geçer");
        s.say(Vec3.atCenterOf(motor), "At 690 V they draw less current than at 400 V, so thinner devices are enough", "690 V'ta 400 V'a göre daha az akım çeker, daha küçük kontaktör yeter");
        s.motor(huge, MotorKind.HV_315);
        s.say(Vec3.atCenterOf(huge.south()), "Those with 132, 200 and 315 kW are three blocks long. They need the main breaker and the thick copper bus",
                "132, 200 ve 315 kW olanlar 3 blok uzunluğundadır. Yaylı ana şalter ve kalın bakır bara ister");
        s.end();
    }

    static void bigMotors(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "big_motors", "Motors from 75 to 160 kW", "75-160 kW motorlar");
        BlockPos[] p = s.panels(1);
        s.device(p[0], "spring_breaker");
        BlockPos motor = new BlockPos(1, 1, 1);
        s.motor(motor, MotorKind.BIG_160);
        s.say(Vec3.atCenterOf(motor), "At 400 V they draw 128, 187 and 272 A, and about six times that while they start", "400 V ile 128, 187 ve 272 A çekerler, kalkarken bunun yaklaşık altı katını");
        s.say(at(p[0], 8, 8), "A copper wire melts at 170 A. They need the main breaker, and a contactor for 185, 300 or 500 A to switch them from afar", "Bakır tel 170 A'da erir. Yaylı ana şalter ister, uzaktan kumanda için de 185, 300 ya da 500 A kontaktör");
        s.click(Vec3.atLowerCornerOf(motor).add(0.5, 0.95, 0.4));
        s.box(motor, true, 7);
        s.change(p[0], tag -> tag.putBoolean("Closed", true));
        s.turn(motor, 256);
        s.say(Vec3.atLowerCornerOf(motor).add(0.5, 0.95, 0.4), "Use the thick copper bus on both sides of it. Three of them, at U, V and W, are enough", "Şalterin iki tarafında da kalın bakır bara kullan. U, V, W'ye üç tane yeter");
        s.say(Vec3.atCenterOf(motor), "The big thermal relay protects them from an overload. It can be set from 80 to 500 A", "Büyük termik röle bunları aşırı yükten korur. 80 ile 500 A arasına ayarlanır");
        s.say(Vec3.atCenterOf(motor), "All six terminals can be wired too. Star-delta starting then needs a third of the current", "Altı ucu da bağlanabilir. Yıldız-üçgenle kalkışta akım üçte bire düşer");
        s.end();
    }

    static void pump(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "motor_pump", "Pumps for the motors", "Motora takılan pompa");
        BlockPos motor = new BlockPos(3, 1, 3);
        BlockPos pump = motor.north();
        s.motor(motor, MotorKind.KW_10);
        s.block(pump, Switchgear.PUMP.get().defaultBlockState().setValue(MotorPumpBlock.MOTOR, MotorKind.KW_10.ordinal() + 1));
        s.show(pump);
        s.say(Vec3.atCenterOf(pump), "Place the pump in front of the shaft. It takes the size and the color of the motor and becomes one machine with it",
                "Pompayı şaftın önüne koy. Motorun boyunu ve rengini alır, ikisi tek makine olur");
        s.say(Vec3.atCenterOf(pump), "The motor pump fits all motors, even the smallest single phase one. It is as fast as the pump of Create",
                "Motor pompası bütün motorlara uyar, en küçük monofazeye bile. Create pompasıyla aynı hızdadır");
        s.block(pump.above(), AllBlocks.GLASS_FLUID_PIPE.getDefaultState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, Direction.Axis.Y));
        s.block(pump.north(), AllBlocks.GLASS_FLUID_PIPE.getDefaultState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, Direction.Axis.Z));
        s.show(pump.above());
        s.show(pump.north());
        s.turn(motor, 256);
        s.say(Vec3.atLowerCornerOf(pump).add(0.5, 0.5, 0), "It sucks at the front", "Sıvıyı önden emer");
        s.say(Vec3.atLowerCornerOf(pump).add(0.5, 1, 0.5), "And delivers at the top. The faster the motor turns, the more it moves", "Yukarıdan basar. Motor ne kadar hızlı dönerse o kadar çok taşır");
        s.block(pump, Switchgear.PUMPS.get(com.switchgear.drive.PumpKind.POOL).get().defaultBlockState().setValue(MotorPumpBlock.MOTOR, MotorKind.KW_10.ordinal() + 1));
        s.say(Vec3.atCenterOf(pump), "The pool pump moves one and a half times as much. It needs a blue motor, from 7.5 kW, or a green one",
                "Havuz pompası bir buçuk kat fazla basar. 7,5 kW ve üstü mavi motor ister, yeşile de takılır");
        s.block(motor, Switchgear.MOTORS.get(MotorKind.KW_20).get().defaultBlockState().setValue(com.switchgear.motor.MotorBlock.FACING, Direction.NORTH));
        s.block(pump, Switchgear.PUMPS.get(com.switchgear.drive.PumpKind.INDUSTRIAL).get().defaultBlockState().setValue(MotorPumpBlock.MOTOR, MotorKind.KW_20.ordinal() + 1));
        s.say(Vec3.atCenterOf(pump), "The industrial pump moves three times as much, but only green motors from 20 kW fit it",
                "Endüstriyel pompa üç kat fazla basar ama sadece 20 kW ve üstü yeşil motorlara takılır");
        s.end();
    }

    static void cabinet(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "standing_cabinet", "Standing cabinets", "Dikili pano");
        s.scene.scaleSceneView(0.85f);
        var base = Switchgear.CABINET_BASE.get().defaultBlockState().setValue(CabinetBaseBlock.FACING, Direction.NORTH);
        var panel = CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH);
        var door = Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
        BlockPos first = new BlockPos(4, 1, 3);
        s.click(Vec3.atBottomCenterOf(first), Switchgear.CABINET_MODULE.toStack());
        column(s, base, panel, door, first, 2, true, true);
        s.show(first.north(), first.above(2));
        s.say(Vec3.atCenterOf(first.above()), "Three modules make a cabinet: a base and two panels with doors", "Üç modülle bir pano kurulur: baza ve kapaklı iki panel");
        s.click(new Vec3(4.2, 2.5, 2.8), Switchgear.CABINET_MODULE.toStack());
        BlockPos second = first.west();
        column(s, base, panel, door, first, 2, true, false);
        column(s, base, panel, door, second, 2, false, true);
        s.show(second.north(), second.above(2));
        s.say(new Vec3(4, 2.5, 2.8), "Click on its right or left half to make it wider. The doors then open from the middle", "Sağ veya sol yarısına tıklayınca o yana büyür. Kapaklar artık ortadan açılır");
        s.sneakClick(new Vec3(4, 3.5, 2.8), Switchgear.CABINET_MODULE.toStack());
        column(s, base, panel, door, first, 3, true, false);
        column(s, base, panel, door, second, 3, false, true);
        s.show(second.above(3).north(), first.above(3));
        s.say(new Vec3(4, 4, 2.8), "Sneak and click to make it higher. What is inside stays there", "Eğilerek tıklayınca yükselir. İçindekiler yerinde kalır");
        s.end();
    }

    private static void column(Stage s, net.minecraft.world.level.block.state.BlockState base, net.minecraft.world.level.block.state.BlockState panel,
                               net.minecraft.world.level.block.state.BlockState door, BlockPos pos, int height, boolean left, boolean right) {
        s.block(pos, base.setValue(CabinetBaseBlock.LEFT, left).setValue(CabinetBaseBlock.RIGHT, right));
        for (int y = 1; y <= height; y++) {
            s.block(pos.above(y), panel);
            s.block(pos.above(y).north(), door.setValue(DoorBlock.LEFT, left).setValue(DoorBlock.RIGHT, right).setValue(DoorBlock.TOP, y == height).setValue(DoorBlock.BOTTOM, y == 1));
        }
    }

    static void phaseMarker(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "phase_marker", "Colors for the phases", "Kablolara faz rengi");
        BlockPos[] p = s.panels(1, 3);
        s.device(p[0], "terminal_block");
        BlockPos motor = new BlockPos(3, 1, 2);
        s.motor(motor, MotorKind.THREE_PHASE);
        var wires = new java.util.ArrayList<net.createmod.ponder.api.element.ElementLink<com.george_vi.electroenergetics.ponder.WirePonderElement>>();
        for (int i = 0; i < 4; i++)
            wires.add(s.wire(node(p[0], BOTTOM[i]), node(motor, i), CEEWireTypes.STANDARD.get()));
        s.say(front(p[0]), "Insulated wires can be painted. The marker does it by the names of the terminals", "Yalıtımlı kablolar boyanabilir. İşaretleyici bunu uç adlarına göre yapar");
        s.click(Vec3.atCenterOf(motor), Switchgear.PHASE_MARKER.toStack());
        DyeColor[] colors = {DyeColor.BROWN, DyeColor.BLACK, DyeColor.GRAY, DyeColor.LIME};
        for (int i = 0; i < 4; i++) {
            s.cut(wires.get(i));
            s.wire(node(p[0], BOTTOM[i]), node(motor, i), CEEWireTypes.COLORED_WIRES[colors[i].ordinal()].get());
        }
        s.say(Vec3.atCenterOf(motor), "L1 gets brown, L2 black, L3 gray, N blue and earth green", "L1 kahverengi, L2 siyah, L3 gri, N mavi, toprak yeşil olur");
        s.say(Vec3.atCenterOf(motor), "A click on a panel paints the wires of everything in it", "Panoya tıklayınca içindeki bütün bileşenlerin kabloları boyanır");
        s.end();
    }
}