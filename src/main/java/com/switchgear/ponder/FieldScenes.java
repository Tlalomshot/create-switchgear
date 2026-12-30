package com.switchgear.ponder;

import com.switchgear.Switchgear;
import com.switchgear.door.DoorBlock;
import com.switchgear.door.DoorBlockEntity;
import com.switchgear.door.DoorButton;
import com.switchgear.door.DoorState;
import com.switchgear.field.FieldBlock;
import com.switchgear.field.FieldKind;
import com.switchgear.motor.MotorKind;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

import static com.switchgear.ponder.Stage.*;

/** Buttons, the energy meter, sensors, signals, the transfer switch and reactive power. */
class FieldScenes {
    private static BlockPos door(Stage s, BlockPos panel) {
        BlockPos door = panel.north();
        s.block(door, Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH));
        s.show(door);
        return door;
    }

    private static void change(Stage s, BlockPos door, Consumer<DoorState> change) {
        s.scene.world().modifyBlockEntity(door, DoorBlockEntity.class, be -> change.accept(be.state));
    }

    private static void open(Stage s, BlockPos door, boolean open, boolean lit) {
        s.scene.world().modifyBlock(door, state -> state.setValue(DoorBlock.OPEN, open).setValue(DoorBlock.LIT, lit), false);
        s.idle(12);
    }

    private static Vec3 on(BlockPos door, double x, double y) {
        return Vec3.atLowerCornerOf(door).add(x / 16, y / 16, 12.5 / 16);
    }

    private static void place(Stage s, BlockPos pos, FieldKind kind, Direction facing) {
        s.block(pos, Switchgear.FIELD.get(kind).get().defaultBlockState().setValue(FieldBlock.FACING, facing));
        s.show(pos);
    }

    private static void signal(Stage s, BlockPos pos, int signal) {
        s.scene.world().modifyBlock(pos, state -> state.setValue(FieldBlock.SIGNAL, signal), false);
        s.idle(5);
    }

    static void buttons(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "door_buttons", "Start, stop and emergency stop", "Start, stop ve acil stop butonları").close();
        BlockPos[] p = s.panels(2);
        s.device(p[1], FULL, Switchgear.CONTACTORS.values().iterator().next().toStack());
        BlockPos door = door(s, p[0]);
        s.click(on(door, 8, 11), Switchgear.DOOR_BUTTONS.get(DoorButton.START).toStack());
        change(s, door, d -> d.upper = DoorButton.START);
        s.click(on(door, 8, 5), Switchgear.DOOR_BUTTONS.get(DoorButton.STOP).toStack());
        change(s, door, d -> d.lower = DoorButton.STOP);
        s.say(on(door, 8, 8), "A door has room for two buttons, one above the other", "Bir kapakta üst üste iki butonluk yer vardır");
        s.click(on(door, 8, 11));
        change(s, door, d -> d.upperPressed = true);
        s.say(on(door, 8, 11), "START closes its contact for one second", "START, kontağını bir saniyeliğine kapatır");
        change(s, door, d -> d.upperPressed = false);
        s.say(front(p[1]), "Wire START to the coil, and an auxiliary contact of a relay parallel to it. That keeps the coil on",
                "START'ı bobine, bir yardımcı röle kontağını da START'a paralel bağla. Böylece bobin çekili kalır");
        s.click(on(door, 8, 5));
        change(s, door, d -> d.lowerPressed = true);
        s.say(on(door, 8, 5), "STOP is closed and opens when pressed. Put it in series, so that it cuts the coil",
                "STOP normalde kapalıdır, basınca açılır. Seri bağlanınca bobini bırakır");
        change(s, door, d -> { d.lower = DoorButton.EMERGENCY; d.lowerPressed = true; });
        s.say(on(door, 8, 5), "An emergency stop stays pressed until the next click", "Acil stop, bir daha tıklanana kadar basılı kalır");
        change(s, door, d -> { d.upper = DoorButton.MUSHROOM; d.lowerPressed = false; });
        s.say(on(door, 8, 11), "The mushroom button works like START, with a bigger head", "Mantar buton START gibi çalışır, kafası daha büyüktür");
        rail(s, p[1], new DoorButton[]{DoorButton.START, DoorButton.STOP, DoorButton.EMERGENCY});
        s.say(front(p[1]), "Without a door they go right onto the rail of a panel, three next to each other",
                "Kapak yoksa doğrudan panonun rayına takılır, yan yana üç tane sığar");
        s.end();
    }

    private static void rail(Stage s, BlockPos panel, DoorButton[] buttons) {
        s.scene.world().modifyBlockEntity(panel, com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity.class,
                be -> java.util.Arrays.fill(be.getAttachments(), null));
        var third = com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot.THIRD_LEFT;
        var slots = new com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot[]{third,
                com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot.THIRD_CENTERED, com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot.THIRD_RIGHT};
        for (int i = 0; i < buttons.length; i++)
            s.device(panel, slots[i], Switchgear.DOOR_BUTTONS.get(buttons[i]).toStack());
    }

    static void knobs(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "door_knobs", "Selector switch and potentiometer", "Seçici anahtar ve potansiyometre").close();
        BlockPos[] p = s.panels(2);
        s.device(p[1], "servo_drive");
        BlockPos door = door(s, p[0]);
        s.click(on(door, 8, 11), Switchgear.DOOR_BUTTONS.get(DoorButton.SELECTOR).toStack());
        change(s, door, d -> { d.upper = DoorButton.SELECTOR; d.upperPosition = 1; });
        s.click(on(door, 8, 5), Switchgear.DOOR_BUTTONS.get(DoorButton.POTENTIOMETER).toStack());
        change(s, door, d -> d.lower = DoorButton.POTENTIOMETER);
        s.click(on(door, 9, 11));
        change(s, door, d -> d.upperPosition = 0);
        s.say(on(door, 8, 11), "Click on its left side for position 1. The common terminal is joined with terminal 1", "Sol yanına tıklayınca 1 konumuna geçer. Ortak uç, 1 ucuna bağlanır");
        s.click(on(door, 7, 11));
        change(s, door, d -> d.upperPosition = 1);
        s.click(on(door, 7, 11));
        change(s, door, d -> d.upperPosition = 2);
        s.say(on(door, 8, 11), "In the middle everything is off. Use 1 for manual and 2 for automatic with a PLC", "Ortada hepsi kapalıdır. 1'i elle, 2'yi PLC ile otomatik çalışma için kullan");
        s.click(on(door, 7, 5));
        change(s, door, d -> d.lowerPosition = 50);
        s.say(on(door, 8, 5), "The potentiometer divides the voltage between + and -. Hold right-click on it for a slider",
                "Potansiyometre + ve - arasındaki voltajı böler. Sağ tıkı basılı tutunca kaydırma çubuğu açılır");
        open(s, door, true, false);
        s.say(Vec3.atLowerCornerOf(door).add(0.6, 0.1, 0.96), "Give it 24 V DC and wire its output to the control input of a servo drive, and - to COM",
                "24 V DC ver, çıkışını servo sürücünün kontrol ucuna, - ucunu COM'a bağla");
        change(s, p[1]);
        s.say(front(p[1]), "Set the drive to 24 V. Now the knob turns the servo", "Sürücüyü 24 V'a ayarla. Artık düğme servoyu çevirir");
        s.end();
    }

    private static void change(Stage s, BlockPos drive) {
        s.change(drive, tag -> tag.putIntArray("Settings", new int[]{0, 3, 2}));
    }

    static void meter(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "door_meter", "Measuring with an energy meter", "Enerji analizörü ile ölçüm").close();
        BlockPos[] p = s.panels(1);
        s.device(p[0], "breaker_3p");
        BlockPos door = door(s, p[0]);
        s.click(on(door, 8, 8), Switchgear.DOOR_METER.toStack());
        change(s, door, d -> d.hasMeter = true);
        s.say(on(door, 8, 9), "The energy meter needs a whole door", "Enerji analizörü kapağın tamamını kaplar");
        open(s, door, true, false);
        s.say(Vec3.atLowerCornerOf(door).add(0.6, 0.1, 0.96), "On the sill, L1, L2, L3 and N are on the left. The load goes to T1, T2 and T3",
                "Alt eşikte solda L1, L2, L3 ve N vardır. Yük T1, T2 ve T3'e bağlanır");
        open(s, door, false, false);
        double[] values = {231, 230, 231, 14.2, 14.1, 14.2, 8900, 4300, 50, 1.284};
        change(s, door, d -> System.arraycopy(values, 0, d.meter, 0, 10));
        s.click(on(door, 8, 9));
        change(s, door, d -> d.meterPage = 1);
        s.say(on(door, 8, 9), "A click shows the next page: voltages, currents, power, and frequency with energy",
                "Tıkladıkça sayfa değişir: voltajlar, akımlar, güç, frekans ve enerji");
        change(s, door, d -> d.meterPage = 3);
        s.say(on(door, 8, 9), "Sneak and click to reset the energy counter", "Eğilerek tıklarsan enerji sayacı sıfırlanır");
        s.end();
    }

    static void cabinet(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "cabinet_extras", "Label, lock and light", "Etiket, kilit ve aydınlatma").close();
        BlockPos[] p = s.panels(1);
        s.device(p[0], "breaker_3p");
        BlockPos door = door(s, p[0]);
        ItemStack tag = new ItemStack(Items.NAME_TAG);
        tag.set(DataComponents.CUSTOM_NAME, Component.literal("MOTOR 1"));
        s.click(on(door, 8, 14), tag);
        change(s, door, d -> d.label = "MOTOR 1");
        s.say(on(door, 8, 14.5), "A name tag that was named on an anvil becomes a label", "Örste adlandırılmış isim etiketi, kapağa etiket olur");
        s.click(on(door, 3, 6), Switchgear.CABINET_KEY.toStack());
        change(s, door, d -> d.lock = 1);
        s.say(on(door, 1.5, 9), "The key locks the cabinet. Only the same key opens it again", "Anahtar panoyu kilitler. Yalnızca aynı anahtar geri açar");
        s.click(on(door, 3, 6), Switchgear.CABINET_KEY.toStack());
        change(s, door, d -> d.lock = 0);
        s.click(on(door, 8, 8), Switchgear.CABINET_LAMP.toStack());
        change(s, door, d -> { d.hasLamp = true; d.lampOn = true; });
        open(s, door, true, true);
        s.say(Vec3.atLowerCornerOf(door).add(0.5, 0.88, 0.9), "The lamp hangs at the top and runs on 24 to 230 V. It shines while the door is open",
                "Lamba üstte asılıdır, 24-230 V ile çalışır. Kapak açıkken yanar");
        s.end();
    }

    static void sensors(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "sensors", "Sensors", "Sensörler");
        BlockPos tank = new BlockPos(4, 1, 3);
        BlockPos wall = new BlockPos(2, 1, 3);
        BlockPos post = new BlockPos(0 + 1, 1, 1);
        s.block(tank, com.simibubi.create.AllBlocks.FLUID_TANK.getDefaultState());
        s.block(wall, Blocks.SMOOTH_STONE.defaultBlockState());
        s.show(wall, tank);
        BlockPos liquid = tank.north();
        place(s, liquid, FieldKind.FLOAT_SWITCH, Direction.NORTH);
        s.say(Vec3.atCenterOf(liquid), "All sensors have a contact COM-NO that closes, and COM-NC that opens", "Bütün sensörlerde kapanan COM-NO ve açılan COM-NC kontağı vardır");
        signal(s, liquid, 1);
        s.say(Vec3.atCenterOf(liquid), "The float switch reacts when the tank behind it is full enough, and lets go 20 % below that. A pump on NC stops by itself",
                "Şamandıra, arkasındaki tank yeterince dolunca çeker, %20 altında bırakır. NC'ye bağlı pompa kendiliğinden durur");
        s.click(Vec3.atCenterOf(liquid));
        s.say(Vec3.atCenterOf(liquid), "Hold right-click with an empty hand to change the level", "Seviyeyi değiştirmek için boş elle sağ tıkı basılı tut");
        BlockPos limit = wall.north();
        place(s, limit, FieldKind.LIMIT_SWITCH, Direction.NORTH);
        s.block(limit.north(), Blocks.GOLD_BLOCK.defaultBlockState());
        s.show(limit.north());
        signal(s, limit, 1);
        s.say(Vec3.atCenterOf(limit), "The limit switch feels blocks, entities and contraptions in front of it", "Limit switch önündeki blokları, canlıları ve hareketli yapıları algılar");
        place(s, post.east(4).south(0), FieldKind.LIGHT_SENSOR, Direction.UP);
        signal(s, post.east(4), 1);
        s.say(Vec3.atCenterOf(post.east(4)), "The light sensor closes when it gets dark", "Fotosel hava kararınca kapanır");
        s.end();
    }

    static void objectSensors(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "object_sensors", "Sensors for items and heat", "Eşya ve sıcaklık sensörleri");
        BlockPos depot = new BlockPos(3, 1, 1), photo = new BlockPos(3, 2, 3), wall = new BlockPos(1, 1, 3);
        s.block(depot, com.simibubi.create.AllBlocks.DEPOT.getDefaultState());
        s.block(photo.south(), Blocks.SMOOTH_STONE.defaultBlockState());
        s.block(photo.south().below(), Blocks.SMOOTH_STONE.defaultBlockState());
        s.show(depot, photo.south());
        place(s, photo, FieldKind.PHOTO_SENSOR, Direction.NORTH);
        s.say(Vec3.atCenterOf(photo), "The photoelectric sensor sees everything that passes in front of it: items, animals, players and contraptions",
                "Fotoelektrik sensör önünden geçen her şeyi görür: eşya, canlı, oyuncu ve hareketli yapı");
        s.scene.world().modifyBlockEntity(depot, com.simibubi.create.content.logistics.depot.DepotBlockEntity.class, be -> be.setHeldItem(new ItemStack(Items.OAK_LOG)));
        signal(s, photo, 1);
        s.say(Vec3.atCenterOf(depot), "It also sees what lies on belts and depots, beside it or one block lower", "Bant ve depo üstündekileri de görür, yanında veya bir blok altında olabilir");
        s.click(Vec3.atCenterOf(photo));
        s.say(Vec3.atCenterOf(photo), "Hold right-click with an empty hand to set its range, from 1 to 16 blocks. Blocks only end the beam", "Boş elle sağ tıkı basılı tutarak menzilini ayarla, 1 ile 16 blok arası. Bloklar ışını sadece keser");
        s.block(wall, Switchgear.MOTORS.get(MotorKind.KW_1_5).get().defaultBlockState().setValue(com.switchgear.motor.MotorBlock.FACING, Direction.SOUTH));
        s.show(wall);
        place(s, wall.north(), FieldKind.TEMPERATURE_SENSOR, Direction.NORTH);
        signal(s, wall.north(), 1);
        s.say(Vec3.atCenterOf(wall.north()), "The temperature sensor measures what it is mounted on: motors, cabinets, tanks or blaze burners. Set the temperature with a click",
                "Sıcaklık sensörü takıldığı şeyi ölçer: motor, pano, tank veya blaze burner. Dereceyi tıklayarak ayarla");
        s.say(Vec3.atCenterOf(photo), "The inductive sensor looks the same way, but only feels metal right in front of it. With both you can sort", "Endüktif sensör de aynı takılır ama sadece hemen önündeki metali algılar. İkisiyle ayırma yapabilirsin");
        s.say(Vec3.atCenterOf(photo), "Wire COM to L+ and NO to an input of a PLC", "COM ucunu L+'ya, NO ucunu PLC'nin girişine bağla");
        s.end();
    }

    static void operatorPanel(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "operator_panel", "Running a PLC from an operator panel", "PLC'yi operatör panelinden kullanmak").close();
        BlockPos[] p = s.panels(2);
        s.device(p[1], "plc");
        BlockPos door = door(s, p[0]);
        s.click(on(door, 8, 8), Switchgear.DOOR_HMI.toStack());
        change(s, door, d -> d.hasHmi = true);
        s.say(on(door, 8, 9), "The operator panel needs a whole door. It finds the PLC of its cabinet by itself, without a data cable",
                "Operatör paneli kapağın tamamını kaplar. Aynı panodaki PLC'yi kendi bulur, veri kablosu istemez");
        open(s, door, true, false);
        s.say(Vec3.atLowerCornerOf(door).add(0.5, 0.1, 0.96), "Only give it 24 V, at + and - on the sill", "Sadece alt eşikteki + ve - uçlarına 24 V ver");
        open(s, door, false, false);
        change(s, door, d -> d.hmi = screen(0, 0));
        s.say(on(door, 8, 9), "Its four keys are H1 to H4 in the program. A comment like # H1: START gives a key its name", "Dört tuşu programda H1-H4'tür. # H1: BAŞLAT gibi bir açıklama tuşa ad verir");
        s.click(on(door, 10.2, 8.1));
        change(s, door, d -> d.hmi = screen(1, 1));
        s.idle(8);
        change(s, door, d -> d.hmi = screen(1, 0));
        s.say(on(door, 11, 10.4), "Choose the ready-made program Operator panel or Count and stop to begin with", "Başlangıç için hazır programlardan Operatör paneli veya Say ve dur'u seç");
        s.click(on(door, 8, 12));
        change(s, door, d -> d.hmiPage = 1);
        s.say(on(door, 8, 9), "Touch the title for the next page: inputs and outputs, then counters and timers", "Başlığa dokununca sayfa değişir: girişler ve çıkışlar, sonra sayaçlar ve zamanlayıcılar");
        change(s, door, d -> d.hmiPage = 2);
        s.idle(30);
        s.end();
    }

    private static net.minecraft.nbt.CompoundTag screen(int outputs, int pressed) {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.putBoolean("On", true);
        tag.putInt("Status", com.switchgear.plc.PlcDevice.PANEL_RUN);
        tag.putInt("Keys", 3);
        tag.putInt("Pressed", pressed);
        tag.putInt("Outputs", outputs);
        tag.putInt("Inputs", 1);
        tag.putString("Key0", "START");
        tag.putString("Key1", "STOP");
        tag.putInt("Lines", 1);
        tag.putString("Line0", "C1 7/10");
        return tag;
    }

    static void signals(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "signals", "Signal tower and siren", "İkaz kulesi ve siren");
        BlockPos tower = new BlockPos(3, 1, 2);
        BlockPos wall = new BlockPos(1, 1, 3);
        place(s, tower, FieldKind.SIGNAL_TOWER, Direction.UP);
        s.say(Vec3.atCenterOf(tower), "Each lamp of the tower has its own terminal, and COM is shared", "Kulenin her lambasının ayrı ucu vardır, COM ortaktır");
        for (int i = 2; i >= 0; i--) {
            signal(s, tower, 1 << i);
            s.idle(12);
        }
        s.say(Vec3.atCenterOf(tower), "24 V light a lamp, AC or DC", "Lambalar 24 V ile yanar, AC de olur DC de");
        s.block(wall, Blocks.SMOOTH_STONE.defaultBlockState());
        s.show(wall);
        BlockPos siren = wall.north();
        place(s, siren, FieldKind.SIREN, Direction.NORTH);
        signal(s, siren, 1);
        s.say(Vec3.atCenterOf(siren), "The siren wails as long as it gets the same voltage", "Siren de aynı voltajı aldığı sürece çalar");
        s.end();
    }

    static void guide(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "guide", "Wiring with the guide", "Rehberle bağlantı yapmak");
        BlockPos[] p = s.panels(3, 3);
        ItemStack guide = Switchgear.WIRING_GUIDE.toStack();
        s.device(p[0], "mccb");
        s.device(p[1], FULL, Switchgear.CONTACTORS.values().iterator().next().toStack());
        s.device(p[2], FULL, Switchgear.THERMAL_RELAY.toStack());
        BlockPos motor = new BlockPos(3, 1, 1);
        s.motor(motor, MotorKind.KW_10);
        Vec3 box = Vec3.atLowerCornerOf(motor).add(0.5, 0.95, 0.5);
        s.say(front(p[1]), "Right-click into the air with the guide, and choose a circuit. It lists what you need", "Rehberle havaya sağ tıkla ve bir şema seç. Hangi cihazların gerektiğini de yazar");
        s.click(front(p[0]), guide);
        s.click(front(p[1]), guide);
        s.click(front(p[2]), guide);
        s.click(box, guide);
        s.say(front(p[1]), "Then click on the devices in the order that it asks for. Sneak and right-click to go back", "Sonra istediği sırayla cihazlara tıkla. Eğilip sağ tıklarsan bir adım geri alır");
        s.say(front(p[0]), "Put it into the other hand and take wire. The two terminals that come next are blinking", "Rehberi öbür eline, kabloyu ana eline al. Sıradaki iki uç yanıp söner");
        s.box(motor, true, 7);
        s.say(box, "Wires where they do not belong are marked in red", "Yanlış yere bağlanan kabloları kırmızıyla gösterir");
        s.turn(motor, 256);
        s.end();
    }

    static void encoder(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "encoder", "Watching the speed of a motor", "Motorun devrini izlemek");
        BlockPos[] p = s.panels(1);
        s.device(p[0], "speed_relay");
        s.change(p[0], tag -> tag.putDouble("Shown1", 1));
        BlockPos motor = new BlockPos(1, 1, 1);
        s.motor(motor, MotorKind.KW_15);
        Vec3 top = Vec3.atLowerCornerOf(motor).add(0.5, 0.95, 0.5);
        s.click(top, Switchgear.ENCODER.toStack());
        s.scene.world().modifyBlock(motor, state -> state.setValue(com.switchgear.motor.MotorBlock.ENCODER, true), false);
        s.say(top, "Right-click a motor with the encoder. It sits behind the fan, and has two terminals next to the terminal box", "Enkoderle motora sağ tıkla. Pervanenin arkasına takılır, klemens kutusunun yanında iki ucu olur");
        s.say(front(p[0]), "Connect them to S1 and S2 of the speed relay, and 24 V to A1 and A2", "Bunları devir rölesinin S1 ve S2 uçlarına bağla, A1 ve A2'ye 24 V ver");
        s.say(at(p[0], 8, 7), "Hold right-click to choose the speed", "Sağ tıkı basılı tutup devri seç");
        s.turn(motor, 256);
        s.change(p[0], tag -> { tag.putDouble("Shown0", 256); tag.putDouble("Shown2", 1); });
        s.say(front(p[0]), "When the motor gets there, 15-18 and 15-28 close and 15-16 opens", "Motor o devre ulaşınca 15-18 ve 15-28 kapanır, 15-16 açılır");
        s.say(front(p[0]), "With a slip ring motor, this joins the rings exactly when it is fast enough. A broken wire counts as a standing motor", "Bilezikli motorda dirençleri tam hızlandığı anda devreden çıkarır. Kablo koparsa motoru duruyor sayar");
        s.end();
    }

    static void motorCooling(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "motor_cooling", "Keeping a motor cool", "Motoru serin tutmak");
        BlockPos[] p = s.panels(1);
        s.device(p[0], "thermistor_relay");
        s.change(p[0], tag -> { tag.putDouble("Shown0", 34); tag.putDouble("Shown1", 1); });
        BlockPos motor = new BlockPos(1, 1, 1);
        s.motor(motor, MotorKind.KW_15);
        // Its rear end is what matters here.
        s.scene.world().modifyBlock(motor, state -> state.setValue(com.switchgear.motor.MotorBlock.FACING, net.minecraft.core.Direction.SOUTH), false);
        Vec3 top = Vec3.atLowerCornerOf(motor).add(0.5, 0.95, 0.5);
        s.click(top, Switchgear.MOTOR_FAN.toStack());
        s.scene.world().modifyBlockEntityNBT(util.select().position(motor), com.switchgear.motor.MotorBlockEntity.class, tag -> { tag.putBoolean("Fan", true); tag.putFloat("FanSpeed", 1); });
        s.say(top, "Right-click a motor with the cooling fan. It looks like its motor, and needs 230 V at its two terminals", "Soğutma fanıyla motora sağ tıkla. Görünüşü motora uyar, iki ucuna 230 V ister");
        s.turn(motor, 256);
        s.say(top, "With it, a motor stands more load and cools down sooner", "Fanlı motor daha çok yüke dayanır ve daha çabuk soğur");
        s.click(top, Switchgear.MOTOR_SENSOR.toStack());
        s.scene.world().modifyBlockEntityNBT(util.select().position(motor), com.switchgear.motor.MotorBlockEntity.class, tag -> tag.putBoolean("Sensor", true));
        s.say(front(p[0]), "The temperature sensor goes into the winding the same way. Connect it to T1 and T2 of the thermistor relay, and 24 V to A1 and A2", "Sıcaklık sensörü de böyle takılır. Uçlarını PTC rölesinin T1 ve T2'sine bağla, A1 ve A2'ye 24 V ver");
        s.change(p[0], tag -> { tag.putDouble("Shown0", 82); tag.putDouble("Shown2", 1); });
        s.turn(motor, 0);
        s.say(front(p[0]), "Put 11-14 in front of the coil of the contactor. It opens before the winding burns, and also if a wire breaks", "11-14 kontağını kontaktörün bobininden önce bağla. Sargı yanmadan ve kablo kopunca açılır");
        s.change(p[0], tag -> { tag.putDouble("Shown0", 48); tag.putDouble("Shown2", 0); });
        s.say(at(p[0], 5.5, 7), "When the motor is cooler, push the red button. Hold right-click on the display to choose the limit", "Motor soğuyunca kırmızı düğmeye bas. Sınırı seçmek için ekranda sağ tıkı basılı tut");
        s.end();
    }

    static void heater(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "heater", "Heating with electricity", "Elektrikle ısıtmak");
        var levels = com.switchgear.heater.HeaterBlock.HEAT_LEVEL;
        BlockPos single = new BlockPos(3, 1, 2), three = new BlockPos(1, 1, 2);
        for (var kind : com.switchgear.heater.HeaterKind.values()) {
            BlockPos pos = kind.threePhase() ? three : single;
            s.block(pos, Switchgear.HEATERS.get(kind).get().defaultBlockState());
            s.show(pos);
        }
        s.say(Vec3.atCenterOf(single), "The induction heater for one phase takes 230 V at L and N, and needs 3 kW", "Monofaze indüksiyon ısıtıcısı L ve N uçlarından 230 V alır, 3 kW çeker");
        s.scene.world().modifyBlock(single, state -> state.setValue(levels, com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.KINDLED), false);
        s.say(Vec3.atCenterOf(single), "After a few seconds it is as hot as a blaze burner", "Birkaç saniyede blaze ocağı kadar ısınır");
        s.scene.world().modifyBlock(three, state -> state.setValue(levels, com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.SEETHING), false);
        s.say(Vec3.atCenterOf(three), "The one for three phases takes 12 kW at U, V and W, and superheats", "Trifaze olan U, V, W uçlarından 12 kW çeker ve süper ısıtır");
        for (BlockPos pos : new BlockPos[]{single, three}) {
            s.block(pos.above(), com.simibubi.create.AllBlocks.BASIN.getDefaultState());
            s.show(pos.above());
        }
        s.say(Vec3.atCenterOf(three.above()), "Put a basin or the tank of a boiler on it", "Üstüne karıştırma kabı ya da buhar kazanının tankını koy");
        s.say(Vec3.atCenterOf(three), "With one phase missing it only gets half of its power, and does not superheat any more", "Bir faz eksikse gücü yarıya iner, süper ısıtamaz");
        s.end();
    }

    static void groundBag(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "ground_bag", "Earthing with a bag of soil", "Poşetle topraklama").close();
        BlockPos[] p = s.panels(1);
        s.device(p[0], "inverter");
        BlockPos bag = p[0].west();
        place(s, bag, FieldKind.GROUND_BAG, Direction.WEST);
        s.say(Vec3.atCenterOf(bag), "No soil near the panel? Hang some of it on its side, and connect PE", "Panonun yanında toprak mı yok? Poşetle yanına as, PE'yi bağla");
        s.say(Vec3.atCenterOf(bag), "It has 2000 Ω, a real ground rod has 1 Ω. An RCD of 30 mA trips with it, a fuse does not notice anything", "Direnci 2000 Ω, gerçek toprak çubuğu ise 1 Ω. 30 mA'lik kaçak akım rölesi atar, sigortanın haberi bile olmaz");
        s.say(Vec3.atCenterOf(bag), "The electrician was here, and it looked like this when they left", "Usta geldi, baktı, \"bu iş görür\" dedi");
        s.end();
    }

    static void elevator(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "elevator", "Controlling the elevator of Create", "Create asansörünün kumandası");
        BlockPos panel = new BlockPos(4, 2, 3), low = new BlockPos(1, 1, 3), high = new BlockPos(1, 3, 3), car = new BlockPos(0, 1, 3);
        for (int y = 1; y <= 3; y++)
            for (int x = 1; x <= 2; x++)
                s.block(new BlockPos(x, y, 4), Blocks.SMOOTH_STONE.defaultBlockState());
        for (BlockPos contact : new BlockPos[]{low, high}) {
            s.block(contact, com.simibubi.create.AllBlocks.ELEVATOR_CONTACT.getDefaultState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.WEST));
            s.block(contact.east(), Switchgear.FIELD.get(FieldKind.ELEVATOR_STATION).get().defaultBlockState().setValue(com.switchgear.field.FieldBlock.FACING, Direction.NORTH));
        }
        s.block(car, com.simibubi.create.AllBlocks.REDSTONE_CONTACT.getDefaultState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.EAST));
        s.show(car, new BlockPos(2, 3, 4));
        s.say(Vec3.atCenterOf(low), "It works with the elevator of Create: the pulley, the car and the contacts of the floors stay as they are",
                "Create'in asansörüyle çalışır: makara, kabin ve kat kontakları aynı kalır");
        s.block(panel.below(), Blocks.SMOOTH_STONE.defaultBlockState());
        s.block(panel.south(), Blocks.SMOOTH_STONE.defaultBlockState());
        s.block(panel, com.george_vi.electroenergetics.CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock.FACING, Direction.NORTH));
        s.show(panel.below(), panel.south());
        s.device(panel, "elevator_controller");
        s.change(panel, tag -> { tag.putInt("State", 6); tag.putString("Floor", "1"); });
        s.say(at(panel, 8, 8), "The controller needs 24 V at L+ and M. It finds the closest elevator, or click on a contact with it first to choose one",
                "Kart L+ ve M'ye 24 V ister. En yakın asansörü kendisi bulur, başkası için önce kartla onun kontağına tıkla");
        s.say(Vec3.atCenterOf(low.east()), "Put a call station next to the contact of every floor, and give it 24 V", "Her katın kontağının yanına bir çağrı paneli koy ve 24 V ver");
        s.click(Vec3.atCenterOf(high.east()));
        signal(s, high.east(), 2);
        s.change(panel, tag -> { tag.putInt("State", 5); tag.putInt("Arrow", 1); });
        s.say(Vec3.atCenterOf(high.east()), "No call is lost. The car stops on its way for everybody who wants to go in the same direction", "Hiçbir çağrı kaybolmaz. Kabin, aynı yöne gidenler için yol üstünde durur");
        s.say(terminal(panel, TOP[2]), "13-14 is closed while the car moves. Switch the contactor of the motor with it to save power", "Kabin hareket ederken 13-14 kapanır. Motorun kontaktörünü bununla çalıştır, boşa dönmez");
        s.say(terminal(panel, TOP[1]), "A voltage at STOP holds the car, one at RECALL below it sends the car to the lowest floor", "STOP'a voltaj gelince kabin bekler, altındaki RECALL'a gelince en alt kata iner");
        s.end();
    }

    static void transferSwitch(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "transfer_switch", "Emergency power", "Yedek güce geçiş");
        BlockPos wall = new BlockPos(2, 2, 3);
        s.block(wall.below(), Blocks.SMOOTH_STONE.defaultBlockState());
        s.block(wall, Blocks.SMOOTH_STONE.defaultBlockState());
        s.show(wall.below(), wall);
        BlockPos ats = wall.north();
        place(s, ats, FieldKind.TRANSFER_SWITCH, Direction.NORTH);
        signal(s, ats, 1);
        Vec3 corner = Vec3.atLowerCornerOf(ats);
        s.say(corner.add(11.8 / 16, 14.2 / 16, 0.6), "The mains go to the upper left, the generator to the upper right", "Şebeke sol üste, jeneratör sağ üste bağlanır");
        s.say(corner.add(11.8 / 16, 1.8 / 16, 0.6), "The load is at the lower left", "Yük sol alttadır");
        signal(s, ats, 0);
        s.say(corner.add(3.6 / 16, 1.8 / 16, 0.6), "When the mains fail, the start contact at the lower right closes. Start the generator with it",
                "Şebeke kesilince sağ alttaki start kontağı kapanır. Jeneratörü bununla çalıştır");
        signal(s, ats, 2);
        s.say(corner.add(5.2 / 16, 8.7 / 16, 0.6), "It takes over as soon as the voltage of the generator is fine", "Jeneratörün voltajı düzelince yükü devralır");
        signal(s, ats, 1);
        s.say(corner.add(10.8 / 16, 8.7 / 16, 0.6), "Five seconds after the mains are back it returns. Both are never connected at once",
                "Şebeke geldikten beş saniye sonra geri döner. İkisi hiçbir zaman aynı anda bağlanmaz");
        s.end();
    }

    static void thermostat(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "thermostat", "Cabinet thermostat", "Pano termostatı").close();
        BlockPos[] p = s.panels(1);
        s.device(p[0], LEFT, item("thermostat"));
        s.say(at(p[0], 11, 8), "It measures the air inside of the cabinet", "Panonun içindeki havayı ölçer");
        s.click(at(p[0], 9.5, 7));
        s.say(at(p[0], 11, 7), "The dial sets the temperature. Hold right-click on it for a slider", "Yuvarlak düğme sıcaklığı ayarlar. Sağ tıkı basılı tutunca kaydırma çubuğu açılır");
        s.change(p[0], LEFT, tag -> tag.putBoolean("Hot", true));
        s.say(at(p[0], 11, 3), "Above it 11-14 closes. In series with a door fan it only cools when needed",
                "Üstüne çıkınca 11-14 kapanır. Kapak fanına seri bağlarsan yalnızca gerekince soğutur");
        s.end();
    }

    static void rectifier(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "bridge_rectifier", "Bridge rectifier", "Köprü diyot").close();
        BlockPos[] p = s.panels(1);
        s.device(p[0], LEFT, item("bridge_rectifier"));
        s.say(at(p[0], 11, 13), "Alternating voltage goes in at the top, for example from a transformer. The two sides are alike", "AC voltaj üstteki iki uçtan girer, mesela trafodan. Hangisinin hangisi olduğu fark etmez");
        s.say(at(p[0], 11, 3), "Direct voltage comes out at the bottom, plus at the red side", "DC alttan çıkar, artı kırmızı taraftadır");
        s.say(at(p[0], 11, 8), "It carries 25 A. When it gets too hot it stops until it has cooled down", "25 A taşır. Çok ısınırsa durur, soğuyunca devam eder");
        s.end();
    }

    static void compensation(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "compensation", "Compensating reactive power", "Kompanzasyon").close();
        BlockPos[] p = s.panels(3);
        s.device(p[0], "power_factor_relay");
        s.device(p[1], FULL, Switchgear.CONTACTORS.values().iterator().next().toStack());
        s.device(p[2], LEFT, item("capacitor_5kvar"));
        s.change(p[0], tag -> { tag.putDouble("Shown0", 4000); tag.putDouble("Shown1", 5500); });
        s.say(at(p[0], 8, 9.4), "Motors also draw reactive power. It does no work, but loads the wires. A cos φ far below 1 shows it",
                "Motorlar reaktif güç de çeker. İş yapmaz ama kabloları yükler. cos φ'nin 1'den düşük olması bunu gösterir");
        s.say(terminal(p[0], TOP[0]), "L1 of the whole cabinet runs through the relay, from L1 to T1. It also needs L2 and L3",
                "Panonun L1 fazı röleden geçer: L1'den girer, T1'den çıkar. L2 ve L3 de bağlanır");
        s.change(p[0], tag -> tag.putBoolean("On0", true));
        s.say(terminal(p[0], BOTTOM[1]), "Between C and the steps 1, 2 and 3 it closes contacts for up to three contactors",
                "C ile 1, 2 ve 3. kademe arasındaki kontaklar en fazla üç kontaktörü çeker");
        s.change(p[2], LEFT, tag -> { tag.putDouble("Shown0", 231); tag.putDouble("Shown1", 7.2); });
        s.say(at(p[2], 11, 7), "The contactors switch the capacitor banks. L1 and L2 are at the top, L3 is at the lower left",
                "Kontaktörler kondansatörleri devreye alır. L1 ve L2 üstte, L3 sol alttadır");
        s.change(p[0], tag -> { tag.putDouble("Shown0", 4000); tag.putDouble("Shown1", 500); });
        s.say(at(p[0], 8, 9.4), "The current in the line falls. A click changes the target", "Hattaki akım düşer. Tıklayarak hedefi değiştirebilirsin");
        s.device(p[1], "shunt_reactor_5kvar");
        s.say(front(p[1]), "Too many capacitors are not good either. A shunt reactor on the same line takes what is left over", "Kondansatör fazla gelirse o da iyi değildir. Aynı hatta takılan şönt reaktör fazlasını çeker");
        s.end();
    }

    static void harmonics(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "harmonics", "Harmonics of frequency converters", "Sürücülerin harmonikleri").close();
        BlockPos[] p = s.panels(3);
        s.device(p[2], "inverter_big");
        s.device(p[0], LEFT, item("capacitor_5kvar"));
        s.change(p[2], tag -> tag.putDouble("Shown0", 256));
        s.change(p[0], LEFT, tag -> { tag.putDouble("Shown0", 231); tag.putDouble("Shown1", 7.2); });
        s.say(front(p[2]), "A converter does not draw a clean wave. The bigger its load, the more it distorts the voltage of its line", "Sürücü düzgün bir dalga çekmez. Yükü büyüdükçe hattın voltajını daha çok bozar");
        s.say(at(p[0], 11, 7), "Everything on the same line gets it. Above 3 % a plain capacitor overheats, smokes and bursts, and transformers get hotter", "Bu, aynı hattaki her şeye gelir. %3'ün üstünde düz kondansatör ısınır, duman çıkarır ve patlar, trafolar da daha çok ısınır");
        s.change(p[0], LEFT, tag -> tag.putBoolean("Burst", true));
        s.say(at(p[0], 11, 7), "A copper sheet repairs it. Capacitors with a reactor of their own do not mind harmonics", "Bakır levhayla onarılır. Filtreli kondansatör ise harmonikten etkilenmez");
        s.device(p[1], "line_reactor_500a");
        s.say(front(p[1]), "A line reactor between the supply and the converter lets only half of it through", "Besleme ile sürücü arasına konan hat reaktörü harmoniğin yarısını geçirir");
        s.device(p[1], "harmonic_filter");
        s.change(p[1], tag -> { tag.putDouble("Shown0", 0.6); tag.putDouble("Shown1", 11.3); tag.putDouble("Shown2", 75); tag.putDouble("Shown3", 400); });
        s.say(front(p[1]), "The harmonic filter cleans the whole line, up to 150 A of harmonics. The line goes on from its lower terminals", "Harmonik filtre bütün hattı temizler, 150 A harmoniğe kadar yeter. Hat alt uçlarından devam eder");
        s.say(at(p[1], 10, 9), "The bars show what is left. The energy meter has a page for it too, called THD", "Çubuklar kalan kirliliği gösterir. Enerji analizöründe de THD sayfası vardır");
        s.end();
    }

    static void duct(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "cable_duct", "Wiring duct", "Pano içi kablo kanalı").close();
        BlockPos[] p = s.panels(3);
        for (BlockPos panel : p)
            s.device(panel, "cable_duct");
        s.say(front(p[1]), "Ducts in neighbouring panels join by themselves, with four wires inside", "Yan yana panolardaki kanallar kendiliğinden birleşir, içlerinden dört kablo geçer");
        s.say(terminal(p[0], TOP[0]), "What goes in at 1 comes out at 1 of every other duct, at the top and at the bottom",
                "1. uçtan giren, diğer bütün kanalların 1. ucundan çıkar, hem üstten hem alttan");
        s.click(front(p[1]));
        s.change(p[1], tag -> tag.putBoolean("Open", true));
        s.say(front(p[1]), "An empty hand takes the cover off and puts it back", "Boş elle kapağını açıp kapatabilirsin");
        s.end();
    }

    static void wireDuct(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "wire_duct", "Hiding wires in a duct", "Kabloları kanala gizlemek").close();
        BlockPos[][] p = s.grid(3, 2);
        String[][] devices = {{"mcb_4p", "aux_relay_24v", "time_relay"}, {"soft_starter", "aux_relay_24v", "terminal_block"}};
        for (int row = 0; row < 2; row++)
            for (int i = 0; i < 3; i++)
                s.device(p[row][i], devices[row][i]);
        net.minecraft.world.item.DyeColor[] colors = {net.minecraft.world.item.DyeColor.BROWN, net.minecraft.world.item.DyeColor.BLACK, net.minecraft.world.item.DyeColor.LIGHT_GRAY, net.minecraft.world.item.DyeColor.BLUE, net.minecraft.world.item.DyeColor.RED};
        int[][] wires = {{0, 0, 2, 0}, {0, 1, 2, 1}, {0, 2, 1, 0}, {1, 0, 0, 1}, {1, 2, 2, 3}, {2, 1, 0, 3}, {2, 2, 1, 2}};
        for (int i = 0; i < wires.length; i++)
            s.wire(Stage.node(p[0][wires[i][0]], BOTTOM[wires[i][1]]), Stage.node(p[1][wires[i][2]], TOP[wires[i][3]]), com.george_vi.electroenergetics.CEEWireTypes.COLORED_WIRES[colors[i % colors.length].ordinal()].get());
        s.idle(10);
        s.say(at(p[0][1], 8, 0), "Wires that cross each other soon hide everything", "Birbirini kesen kablolar kısa sürede her şeyi kapatır");
        int top = com.switchgear.duct.Edge.TOP.bit(), bottom = com.switchgear.duct.Edge.BOTTOM.bit();
        for (int i = 0; i < 3; i++) {
            s.click(at(p[0][i], 8, 0), Switchgear.WIRE_DUCT.toStack());
            s.ducts(p[0][i], bottom);
            s.ducts(p[1][i], top);
        }
        s.say(at(p[0][1], 8, 0), "A duct goes to the edge of a panel that is closest to the click. It lies between the devices and takes no place from them", "Kanal, panonun tıkladığın yere en yakın kenarına takılır. Cihazların arasına oturur, yer kaplamaz");
        s.say(at(p[0][2], 8, 0), "Wires with both ends near it go through it by themselves, also those that were there before", "İki ucu da yakında olan kablolar kendiliğinden içinden geçer, önceden bağladıkların da");
        s.click(at(p[0][1], 8, 0));
        int off = com.switchgear.duct.Edge.BOTTOM.openBit(), offTop = com.switchgear.duct.Edge.TOP.openBit();
        for (int i = 0; i < 3; i++) {
            s.ducts(p[0][i], bottom | off);
            s.ducts(p[1][i], top | offTop);
        }
        s.say(at(p[0][1], 8, 0), "An empty hand takes the cover off. Sneak to open all that are joined. A wrench removes a duct", "Boş el kapağını açar, eğilerek birleşik olanların hepsini açarsın. Anahtar kanalı söker");
        s.end();
    }

    static void slim(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "slim_devices", "Two rows in one panel", "Bir panoda iki sıra").close();
        BlockPos[] p = s.panels(3);
        var upper = com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot.HALF_UPPER;
        var lower = com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot.HALF_LOWER;
        for (BlockPos panel : p)
            s.rail(panel);
        s.click(at(p[0], 8, 11.5), Stage.item("terminal_block_slim"));
        s.device(p[0], upper, Stage.item("terminal_block_slim"));
        s.idle(5);
        s.device(p[0], lower, Stage.item("terminal_block_slim"));
        s.say(at(p[0], 8, 11.5), "Slim devices are half as high. Click on the upper or the lower half of a panel, and each gets a rail of its own", "Yarım boy cihazlar yarım yükseklikte. Panonun üst ya da alt yarısına tıkla, her biri kendi rayına oturur");
        s.say(at(p[0], 8, 4.5), "Each of the six upper terminals is connected to the one below it", "Üstteki altı ucun her biri altındaki uca bağlıdır");
        s.device(p[1], upper, Stage.item("busbar_slim"));
        s.device(p[1], lower, Stage.item("busbar_slim"));
        s.change(p[1], lower, tag -> tag.putIntArray("Settings", new int[]{1}));
        s.say(at(p[1], 8, 11.5), "All twelve terminals of the slim busbar are one. Hold right-click to make it blue for N or green for PE", "Yarım boy baranın on iki ucu birdir. Sağ tıkı basılı tut, N için mavi ya da PE için yeşil yap");
        s.device(p[2], upper, Stage.item("cable_entry_slim"));
        s.device(p[2], lower, Stage.item("terminal_block_slim"));
        s.say(at(p[2], 8, 9), "The slim entry takes a five core cable at the bottom, and has its cores at the top", "Yarım boy giriş 5 damarlı kabloyu alttan alır, damarları üsttedir");
        s.end();
    }

    static void pendant(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "pendant", "A pendant and its card", "Asılı kumanda ve kartı");
        BlockPos[] p = s.panels(1);
        s.device(p[0], "pendant_card");
        s.say(front(p[0]), "The card in the panel takes 24 V at L+ and M. It has a relay for each of the four buttons", "Panodaki kart L+ ve M'den 24 V alır. Dört düğmenin her biri için bir rölesi vardır");
        s.change(p[0], tag -> tag.putBoolean("Powered", true));
        s.click(front(p[0]), new net.minecraft.world.item.ItemStack(Switchgear.PENDANT_ITEM.get()));
        s.say(front(p[0]), "Click the card with a pendant to link them", "İkisini bağlamak için kumandayla karta tıkla");
        BlockPos ceiling = new BlockPos(1, 4, 2);
        for (int x = 0; x < 2; x++)
            s.block(ceiling.east(x), Blocks.SMOOTH_STONE.defaultBlockState());
        s.show(ceiling, ceiling.east());
        var cable = Switchgear.PENDANT_CABLE.get().defaultBlockState();
        var body = Switchgear.PENDANT.get().defaultBlockState();
        s.block(ceiling.below(), cable.setValue(com.switchgear.pendant.PendantCableBlock.TOP, true));
        s.block(ceiling.below(2), body);
        s.show(ceiling.below(2), ceiling.below());
        Vec3 control = Vec3.atCenterOf(ceiling.below(2));
        s.say(control, "Hang it below a block. The cable gets as long as it has to be", "Bir bloğun altına as. Kablosu gerektiği kadar uzar");
        s.click(control);
        s.block(ceiling.below(2), body.setValue(com.switchgear.pendant.PendantBlock.TAKEN, true));
        s.say(control, "A click takes it into the hand. Use the arrow keys, or right-click to see it large and use the mouse", "Tıklayınca eline geçer. Yön tuşlarıyla ya da sağ tıklayıp büyüterek fareyle kullan");
        s.change(p[0], tag -> tag.putInt("Closed", 1));
        s.say(at(p[0], 12.3, 7), "A relay is closed between COM and its terminal as long as its button is held", "Düğmeye bastığın sürece o düğmenin rölesi COM ile kendi ucunu birleştirir");
        s.change(p[0], tag -> { tag.putInt("Closed", 0); tag.putBoolean("Stopped", true); });
        s.say(at(p[0], 3.6, 9), "The red button opens all relays, and the contact at OK, until it is pushed again", "Kırmızı düğme bütün röleleri ve OK kontağını açar, bir daha basana kadar öyle kalır");
        s.change(p[0], tag -> tag.putBoolean("Stopped", false));
        s.click(control);
        s.block(ceiling.below(2), body);
        s.say(control, "Click the hook to hang it up again. It goes back by itself if you walk too far away", "Geri asmak için askısına tıkla. Fazla uzaklaşırsan kendiliğinden yerine döner");
        s.end();
    }

    static void wireTags(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "wire_tags", "Numbers on wires", "Kablolara numara takmak").close();
        BlockPos[][] p = s.grid(2, 2);
        s.device(p[0][0], "mcb_4p");
        s.device(p[0][1], "aux_relay_24v");
        s.device(p[1][0], "terminal_block");
        s.device(p[1][1], "aux_relay_24v");
        int[][] ends = {{0, 0, 0}, {0, 1, 1}, {1, 1, 1}, {1, 2, 2}};
        net.minecraft.world.item.DyeColor[] colors = {net.minecraft.world.item.DyeColor.BROWN, net.minecraft.world.item.DyeColor.BLUE, net.minecraft.world.item.DyeColor.RED, net.minecraft.world.item.DyeColor.BLACK};
        for (int i = 0; i < 4; i++)
            s.wire(Stage.node(p[0][ends[i][0]], BOTTOM[ends[i][1]]), Stage.node(p[1][ends[i][0]], TOP[ends[i][2]]), com.george_vi.electroenergetics.CEEWireTypes.COLORED_WIRES[colors[i].ordinal()].get());
        s.idle(10);
        Vec3 first = terminal(p[0][0], BOTTOM[0]);
        s.click(first, Switchgear.WIRE_TAG_WHITE.toStack());
        s.tag(Stage.node(p[0][0], BOTTOM[0]), Stage.node(p[1][0], TOP[0]), "11", false);
        s.say(first, "Click the terminal of a wire. Both of its ends get the same number", "Kablonun bağlı olduğu uca tıkla. İki ucuna da aynı numara takılır");
        s.tag(Stage.node(p[0][0], BOTTOM[1]), Stage.node(p[1][0], TOP[1]), "12", false);
        s.say(terminal(p[0][0], BOTTOM[1]), "The next one gets the next number. Click into the air to choose another, or letters like L1", "Sıradaki kablo sıradaki numarayı alır. Başka numara ya da L1 gibi harf için havaya tıkla");
        s.tag(Stage.node(p[0][1], BOTTOM[1]), Stage.node(p[1][1], TOP[1]), "24+", true);
        s.tag(Stage.node(p[0][1], BOTTOM[2]), Stage.node(p[1][1], TOP[2]), "24-", true);
        s.say(terminal(p[0][1], BOTTOM[1]), "There are white and yellow ones, for example to tell 24 V from the mains. Sneak and click to take one off", "Beyazı ve sarısı vardır, örneğin 24 V'u şebekeden ayırırsın. Eğilerek tıklayınca sökülür");
        s.end();
    }

    static void namePlate(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "name_plate", "The plate of a motor", "Motorun etiketi");
        BlockPos motor = new BlockPos(2, 1, 2);
        s.motor(motor, MotorKind.KW_15);
        double[] place = com.switchgear.motor.NamePlate.place(MotorKind.KW_15, com.switchgear.motor.MotorStyle.ORIGINAL);
        Vec3 plate = Vec3.atLowerCornerOf(motor).add((8 - com.switchgear.motor.NamePlate.side(MotorKind.KW_15, com.switchgear.motor.MotorStyle.ORIGINAL)) / 16, 0.5, place[0] / 16);
        s.say(plate, "The plate on the side of a motor tells its power and its voltage", "Motorun yanındaki plaka gücünü ve voltajını yazar");
        s.click(plate);
        s.say(plate, "Click it with an empty hand to see all of it: current, speed, and a picture of how to wire it for each voltage", "Boş elle tıklayınca hepsi açılır: akım, devir ve her voltaj için bağlantı şeması");
        s.say(Vec3.atCenterOf(motor), "Set the thermal relay to the current on the plate", "Termik röleyi plakadaki akıma ayarla");
        s.end();
    }

    static void tray(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "cable_tray", "Cable trays", "Metal kablo tavası");
        var state = Switchgear.TRAY.get().defaultBlockState().setValue(com.switchgear.tray.CableTrayBlock.FACING, Direction.NORTH);
        var arms = com.switchgear.tray.CableTrayBlock.ARMS;
        for (int x = 1; x <= 5; x++)
            for (int y = 1; y <= 2; y++)
                s.block(new BlockPos(x, y, 4), Blocks.SMOOTH_STONE.defaultBlockState());
        s.show(new BlockPos(1, 1, 4), new BlockPos(5, 2, 4));
        for (int x = 5; x >= 1; x--) {
            BlockPos pos = new BlockPos(x, 2, 3);
            s.block(pos, state.setValue(arms.get(Direction.EAST), x < 5).setValue(arms.get(Direction.WEST), x > 1));
            s.scene.world().showSection(util.select().position(pos), Direction.SOUTH);
            s.idle(4);
        }
        Vec3 middle = new Vec3(3.5, 2.5, 3.8);
        s.say(middle, "Trays go on walls, floors and ceilings and join by themselves, also around corners", "Tava duvara, zemine ve tavana konur, köşelerde de kendiliğinden birleşir");
        s.say(middle, "A five core cable already lies in them: L1, L2, L3, N and PE", "İçinde 5 damarlı kablo hazır gelir: L1, L2, L3, N ve PE");
        BlockPos socket = new BlockPos(1, 1, 3);
        s.block(socket, Switchgear.SOCKETS.values().iterator().next().get().defaultBlockState());
        s.show(socket);
        s.click(new Vec3(1.5, 2.5, 3.8), Switchgear.CABLE_SPOOL.toStack());
        s.wire(node(new BlockPos(1, 2, 3), 5), node(socket, com.switchgear.socket.SocketDevice.CABLE), com.switchgear.cable.PanoWires.FIVE_CORE.get());
        s.say(new Vec3(1.5, 2.2, 3.8), "Connect any piece to cable entries and sockets with the five core cable spool",
                "Herhangi bir parçasını 5 damarlı kablo makarasıyla kablo giriş klemensine ya da prize bağla");
        s.end();
    }

    static void brakeMotor(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "brake_motor", "Brake motors", "Frenli motor");
        BlockPos[] p = s.panels(1, 3);
        s.device(p[0], FULL, Switchgear.CONTACTORS.values().iterator().next().toStack());
        BlockPos motor = new BlockPos(3, 1, 1);
        s.motor(motor, MotorKind.BRAKE_5);
        s.wireMotor(p[0], new int[]{BOTTOM[0], BOTTOM[1], BOTTOM[2]}, motor);
        s.turn(motor, 256);
        Vec3 middle = Vec3.atCenterOf(motor);
        s.say(middle, "It is wired like any other three phase motor. The voltage opens the brake by itself", "Diğer trifaze motorlar gibi bağlanır. Voltaj gelince fren kendiliğinden açılır");
        s.turn(motor, 0);
        s.say(middle, "Without voltage it stops at once instead of running down", "Voltaj kesilince yavaşlayarak değil, anında durur");
        s.say(middle, "The brake then holds the shaft against others, up to twice the power of the motor", "Fren şaftı başka kaynaklara karşı da tutar, motorun gücünün iki katına kadar");
        s.say(middle, "It also works on a frequency converter", "Frekans konvertörüyle de çalışır");
        s.end();
    }

    static void ups(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "ups", "Power without a break", "Kesintisiz güç kaynağı (UPS)").close();
        BlockPos[] p = s.panels(1);
        s.device(p[0], "ups");
        s.change(p[0], tag -> { tag.putInt("State", 2); tag.putDouble("Shown4", 60); });
        s.click(at(p[0], 12, 6.8));
        s.say(at(p[0], 12, 6.8), "Choose the voltage that charges it with the gray button: 12 to 230 V, or three phases with 400 V",
                "Şarj voltajını gri düğmeyle seç: 12-230 V ya da trifaze 400 V");
        s.click(at(p[0], 9.3, 6.8));
        s.change(p[0], tag -> tag.putIntArray("Settings", new int[]{5, 1, 60, 5}));
        s.say(at(p[0], 9.3, 6.8), "The blue button chooses the output: 12 to 48 V DC, 120 or 230 V AC, or three phases with 400 V. Hold right-click on both for a slider",
                "Mavi düğme çıkışı seçer: 12-48 V DC, 120 ya da 230 V AC veya trifaze 400 V. İkisinde de sağ tıkı basılı tutunca kaydırma çubuğu açılır");
        s.say(at(p[0], 9.3, 6.8), "After a change the output stays off for two seconds. Check the voltage before you connect a load",
                "Değişince çıkış iki saniye kapalı kalır. Yük bağlamadan önce voltajı kontrol et");
        s.say(terminal(p[0], TOP[0]), "The input goes to L1 and N, DC to the same two. Three phases use L1, L2 and L3", "Giriş L1 ve N uçlarına bağlanır, DC de aynı uçlara. Trifazede L1, L2, L3 kullanılır");
        s.say(terminal(p[0], BOTTOM[0]), "The output is at the bottom: + on the left, - on the right. With AC these are L and N",
                "Çıkış alttadır: solda +, sağda -. AC seçiliyse bunlar L ve N olur");
        s.change(p[0], tag -> { tag.putInt("State", 3); tag.putDouble("Shown4", 55); });
        s.say(at(p[0], 8, 9.4), "When the input fails, the load does not notice it. The battery lasts two minutes at full load",
                "Giriş kesilince yük bunu fark etmez. Batarya tam yükte iki dakika dayanır");
        s.say(terminal(p[0], BOTTOM[1]), "11-14 closes while it runs from the battery, for an alarm. With 400 V these are T2 and T3 instead",
                "Bataryadan çalışırken 11-14 kapanır, alarm için kullan. 400 V seçiliyse bu uçlar T2 ve T3 olur");
        s.end();
    }

    static void slipRing(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "slip_ring", "Starting a slip ring motor", "Bilezikli motora yol vermek");
        BlockPos[] p = s.panels(3, 3);
        ItemStack contactor = Switchgear.CONTACTORS.values().iterator().next().toStack();
        s.device(p[0], "rotor_resistor");
        s.device(p[1], "rotor_resistor");
        s.device(p[2], FULL, contactor);
        BlockPos motor = new BlockPos(3, 1, 1);
        s.motor(motor, MotorKind.SLIP_RING_20);
        Vec3 box = Vec3.atLowerCornerOf(motor).add(0.5, 0.95, 0.5);
        s.click(box);
        s.box(motor, true, 7);
        s.say(box, "U, V and W get the supply. The rotor has terminals too: K, L and M. As long as they are open, the motor does not turn", "U, V, W şebekeye bağlanır. Rotorun da uçları vardır: K, L, M. Bunlar açıkken motor dönmez");
        s.box(motor, true, 127);
        s.say(front(p[0]), "Connect them to the rotor resistors, from K, L, M at the top. Join the three lower terminals of the last one", "Bunları direnç bankasının üstteki K, L, M uçlarına bağla. Son bankanın alttaki üç ucunu birleştir");
        s.turn(motor, 128);
        s.say(at(p[0], 8, 4.2), "With resistors it pulls hard with little current. Hold right-click on the button to choose them, the tooltip of the motor says how many ohms", "Dirençliyken az akımla güçlü kalkar. Değeri düğmeden seç, kaç ohm gerektiği motorun açıklamasında yazar");
        s.say(front(p[2]), "Then contactors take the resistors out one after the other. The last one joins K, L and M", "Sonra kontaktörler dirençleri sırayla devreden çıkarır. Sonuncusu K, L, M'yi birleştirir");
        s.turn(motor, 256);
        s.change(p[0], tag -> tag.putDouble("Shown3", 480));
        s.say(front(p[0]), "Do not leave the resistors in. They glow, and melt at 600 °C. An iron sheet repairs them", "Dirençleri devrede unutma. Kızarır, 600 °C'de erir. Demir levhayla onarılır");
        s.end();
    }

    static void synchronous(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "synchronous", "The synchronous motor", "Senkron motor");
        BlockPos[] p = s.panels(1);
        s.device(p[0], LEFT, item("smps_24v"));
        BlockPos motor = new BlockPos(1, 1, 1);
        s.motor(motor, MotorKind.SYNCHRONOUS_50);
        Vec3 box = Vec3.atLowerCornerOf(motor).add(0.5, 0.95, 0.5);
        s.click(box);
        s.box(motor, true, 7);
        s.turn(motor, 243);
        s.say(box, "Start it with U, V and W only, and with little load. It gets almost to full speed", "Önce yalnız U, V, W ile ve az yükle çalıştır. Tam hıza yaklaşır ama ulaşamaz");
        s.box(motor, true, 63);
        s.turn(motor, 256);
        s.say(at(p[0], 11, 8), "Then give 24 V DC to F+ and F-. It is pulled into step, and does not slow down any more, whatever the load", "Sonra F+ ve F- uçlarına 24 V DC ver. Şebekeyle kilitlenir, yük artsa da artık yavaşlamaz");
        s.say(box, "With the DC on from the beginning it cannot start", "DC baştan verilirse kalkamaz");
        s.say(at(p[0], 11, 8), "The excitation chooses the power factor: 12 V takes reactive power, 36 or 48 V gives it to the line, like a capacitor bank", "Uyartım cos φ'yi belirler: 12 V'ta reaktif güç çeker, 36 ya da 48 V'ta kondansatör gibi hatta verir");
        s.say(box, "Too much load or too little excitation, and it falls out of step", "Fazla yükte ya da az uyartımda kilidi kopar");
        s.end();
    }

    static void dahlander(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "dahlander", "A motor with two speeds", "Çift devirli (Dahlander) motor");
        BlockPos[] p = s.panels(3, 3);
        ItemStack contactor = Switchgear.CONTACTORS.values().iterator().next().toStack();
        for (BlockPos panel : p)
            s.device(panel, FULL, contactor);
        BlockPos motor = new BlockPos(3, 1, 1);
        s.motor(motor, MotorKind.DAHLANDER_10);
        Vec3 box = Vec3.atLowerCornerOf(motor).add(0.5, 0.95, 0.5);
        s.click(box);
        s.box(motor, true, 7);
        s.say(box, "The Dahlander motor has two speeds in one winding. Three contactors choose between them", "Dahlander motorda tek sargıda iki devir vardır. Hangisi olacağını üç kontaktör seçer");
        s.turn(motor, 128);
        s.say(front(p[0]), "Slow: the first contactor K1 feeds 1U, 1V and 1W. 128 RPM, with half of the power", "Yavaş: birinci kontaktör K1, 1U, 1V, 1W'yi besler. 128 RPM, gücün yarısı");
        s.box(motor, true, 127);
        s.turn(motor, 256);
        s.say(front(p[1]), "Fast: K2 feeds 2U, 2V and 2W", "Hızlı: K2, 2U, 2V, 2W'yi besler");
        s.say(front(p[2]), "K3 closes together with K2 and joins 1U, 1V and 1W. Without it the motor only hums", "K3, K2 ile birlikte çeker ve 1U, 1V, 1W'yi birleştirir. O olmazsa motor sadece uğuldar");
        s.say(front(p[0]), "K1 and K3 together are a short circuit. Lock them with the auxiliary contacts of each other", "K1 ile K3 birlikte çekerse kısa devre olur. İkisini birbirinin yardımcı kontağıyla kilitle");
        s.say(box, "Both speeds turn the same way if the phases have the same order", "Fazlar aynı sıradaysa iki devirde de aynı yöne döner");
        s.end();
    }

    static void starDelta(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "star_delta", "Star-delta starting", "Yıldız-üçgen yol verme");
        BlockPos[] p = s.panels(3, 3);
        ItemStack contactor = Switchgear.CONTACTORS.values().iterator().next().toStack();
        for (BlockPos panel : p)
            s.device(panel, FULL, contactor);
        BlockPos motor = new BlockPos(3, 1, 1);
        s.motor(motor, MotorKind.KW_15);
        Vec3 box = Vec3.atLowerCornerOf(motor).add(0.5, 0.95, 0.5);
        s.click(box);
        s.box(motor, true, 0);
        s.say(box, "Three phase motors have six terminals. If only U, V and W are wired, nothing changes",
                "Trifaze motorların altı ucu vardır. Yalnızca U, V ve W bağlıysa bir şey değişmez");
        s.box(motor, true, 127);
        s.say(front(p[0]), "The main contactor connects L1, L2, L3 to U, V, W", "Ana kontaktör L1, L2, L3'ü U, V, W'ye bağlar");
        s.say(front(p[1]), "The star contactor joins U2, V2 and W2. The motor starts with a third of the current",
                "Yıldız kontaktörü U2, V2 ve W2'yi birleştirir. Motor akımın üçte biriyle kalkar");
        s.turn(motor, 128);
        s.say(front(p[2]), "A few seconds later the delta contactor connects L1 to W2, L2 to U2 and L3 to V2, for full power",
                "Birkaç saniye sonra üçgen kontaktörü L1'i W2'ye, L2'yi U2'ye, L3'ü V2'ye bağlar, motor tam güce çıkar");
        s.turn(motor, 256);
        s.say(front(p[1]), "A time relay switches them: star on 25-26, delta on 15-18. Star and delta together are a short circuit",
                "Geçişi zaman rölesi yapar: yıldız 25-26'da, üçgen 15-18'de. İkisi aynı anda çekerse kısa devre olur");
        s.say(box, "More than 3 kW: star for 690 V, delta for 400 V. Smaller ones: star for 400 V, delta for 230 V. The red ones: delta for 690 V",
                "3 kW üstü: 690 V için yıldız, 400 V için üçgen. Küçükler: 400 V için yıldız, 230 V için üçgen. Kırmızılar: 690 V için üçgen");
        s.end();
    }
}