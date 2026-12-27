package com.switchgear.ponder;

import com.switchgear.Switchgear;
import com.switchgear.contactor.ContactorSize;
import com.switchgear.motor.MotorKind;
import com.switchgear.rcd.RcdType;
import com.simibubi.create.AllItems;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

import static com.switchgear.ponder.Stage.BOTTOM;
import static com.switchgear.ponder.Stage.BOTTOM3;
import static com.switchgear.ponder.Stage.LEFT;
import static com.switchgear.ponder.Stage.RIGHT;
import static com.switchgear.ponder.Stage.TOP;
import static com.switchgear.ponder.Stage.TOP3;
import static com.switchgear.ponder.Stage.at;
import static com.switchgear.ponder.Stage.front;
import static com.switchgear.ponder.Stage.item;
import static com.switchgear.ponder.Stage.node;
import static com.switchgear.ponder.Stage.terminal;

/** The devices inside of a panel. */
class PanelScenes {
    private static final BlockPos MOTOR = new BlockPos(1, 1, 1);

    static void rail(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "din_rail", "Mounting devices on a DIN rail", "Cihazları DIN rayına takmak").close();
        BlockPos[] p = s.panels(2);
        s.say(front(p[0]), "Panel devices are clipped onto a DIN rail", "Pano cihazları DIN rayına takılır");
        for (BlockPos panel : p) {
            s.click(front(panel), Switchgear.DIN_RAIL_ITEM.toStack());
            s.rail(panel);
        }
        s.say(front(p[0]), "Right-click a panel with a rail to mount it", "Rayı takmak için panoya sağ tıkla");
        s.click(front(p[0]), item("breaker_3p"));
        s.device(p[0], "breaker_3p");
        s.say(front(p[0]), "Then clip a device onto the rail", "Sonra cihazı raya tak");
        s.click(at(p[1], 11, 8), item("transformer_380_24"));
        s.device(p[1], LEFT, item("transformer_380_24"));
        s.click(at(p[1], 5, 8), item("smps_24v"));
        s.device(p[1], RIGHT, item("smps_24v"));
        s.say(front(p[1]), "Panel transformers and power supplies are half as wide, two of them share a rail",
                "Pano trafoları ve güç kaynakları yarım genişliktedir, bir raya ikisi sığar");
        s.sneakClick(front(p[0]), AllItems.WRENCH.asStack());
        s.say(front(p[0]), "Sneak and use a wrench to take off a device, and then the empty rail",
                "Cihazı, ardından boş rayı eğilip anahtarla sök");
        s.end();
    }

    static void comb(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "comb_busbar", "Feeding neighbours with a comb busbar", "Tarak busbar ile yan yana besleme").close();
        BlockPos[] p = s.panels(3);
        s.device(p[0], "phase_lamps");
        s.device(p[1], "breaker_3p");
        s.device(p[2], "breaker_3p");
        s.idle(15);
        s.say(terminal(p[0], TOP[0]), "Usually every device needs its own wires for L1, L2, L3 and N",
                "Normalde her cihaza L1, L2, L3 ve N için ayrı kablo gerekir");
        for (BlockPos panel : p) {
            s.click(at(panel, 8, 12), Switchgear.COMB_BUSBAR.toStack());
            s.change(panel, tag -> tag.putBoolean("Comb", true));
        }
        s.say(terminal(p[1], TOP3[1]), "A comb busbar on each device joins their upper terminals", "Her cihaza takılan tarak busbar üst uçları birleştirir");
        s.change(p[0], tag -> { for (int i = 0; i < 3; i++) tag.putDouble("Shown" + i, 230); });
        for (int i = 1; i < 3; i++)
            s.change(p[i], tag -> tag.putBoolean("Closed", true));
        s.say(terminal(p[0], TOP[0]), "Now it is enough to feed one of them", "Artık yalnızca birini beslemek yeter");
        s.say(front(p[1]), "A device without a comb interrupts the chain", "Aradaki tarak takılmamış cihaz zinciri keser");
        s.say(terminal(p[2], TOP3[2]), "It carries up to 100 A and melts when it is overloaded. A wrench takes it off",
                "En fazla 100 A taşır, aşırı yüklenirse yanar. Anahtarla tıklayınca sökülür");
        s.end();
    }

    static void contactor(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "contactor", "Switching a motor with a contactor", "Kontaktör ile motor çalıştırmak");
        BlockPos[] p = s.panels(1);
        s.device(p[0], Stage.FULL, Switchgear.CONTACTORS.get(ContactorSize.A25).toStack());
        s.motor(MOTOR, MotorKind.KW_5);
        s.say(front(p[0]), "A contactor switches a big load with a small voltage", "Kontaktör büyük bir yükü küçük bir gerilimle açıp kapatır");
        s.wireMotor(p[0], BOTTOM, MOTOR);
        s.say(terminal(p[0], TOP[0]), "The supply goes to L1, L2 and L3 at the top, the motor to T1, T2 and T3 at the bottom",
                "Besleme üstteki L1, L2, L3 uçlarına, motor alttaki T1, T2, T3 uçlarına bağlanır");
        s.say(terminal(p[0], TOP[3]), "A1 and A2 on the right belong to the coil. It needs 230 V", "Sağdaki A1 ve A2 bobinin uçlarıdır, 230 V ister");
        s.change(p[0], tag -> { tag.putBoolean("Closed", true); tag.putDouble("ShownVoltage", 230); });
        s.idle(8);
        s.turn(MOTOR, 128);
        s.say(at(p[0], 8, 9.5), "With voltage on the coil the contacts close and the motor runs", "Bobine gerilim gelince kontaklar kapanır ve motor çalışır");
        s.change(p[0], tag -> { tag.putBoolean("Closed", false); tag.putDouble("ShownVoltage", 0); });
        s.turn(MOTOR, 0);
        s.say(at(p[0], 8, 9.5), "Without it they open again, so the motor does not restart by itself after a power cut",
                "Gerilim kesilince açılır, yani elektrik gidip gelince motor kendiliğinden çalışmaz");
        s.click(front(p[0]), AllItems.WRENCH.asStack());
        s.say(front(p[0]), "A short circuit can weld the contacts. A wrench separates them", "Kısa devre kontakları yapıştırabilir. Anahtarla ayırabilirsin");
        s.end();
    }

    static void thermalRelay(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "thermal_relay", "Protecting a motor with a thermal relay", "Motoru termik röleyle korumak");
        BlockPos[] p = s.panels(2);
        s.device(p[0], Stage.FULL, Switchgear.CONTACTORS.get(ContactorSize.A25).toStack());
        s.device(p[1], Stage.FULL, Switchgear.THERMAL_RELAY.toStack());
        s.motor(MOTOR, MotorKind.KW_5);
        for (int i = 0; i < 3; i++)
            s.wire(node(p[0], BOTTOM[i]), node(p[1], TOP[i]));
        s.wireMotor(p[1], BOTTOM, MOTOR);
        s.change(p[0], tag -> tag.putBoolean("Closed", true));
        s.turn(MOTOR, 128);
        s.say(front(p[1]), "A thermal relay sits between the contactor and the motor", "Termik röle, kontaktör ile motorun arasına girer");
        s.click(at(p[1], 9.7, 7));
        s.change(p[1], tag -> tag.putInt("Setting", 2));
        s.say(at(p[1], 9.7, 7), "Set the dial to the rated current of the motor. Hold right-click on it for a slider", "Ayar düğmesini motorun anma akımına getir. Sağ tıkı basılı tutunca kaydırma çubuğu açılır");
        s.wire(node(p[1], TOP[3]), node(p[0], TOP[3]));
        s.say(terminal(p[1], TOP[3]), "Its contact 95-96 goes in series with the coil of the contactor", "95-96 kontağı, kontaktör bobinine seri bağlanır");
        s.change(p[1], tag -> { tag.putInt("Trip", 1); tag.putFloat("ShownHeat", 1); });
        s.change(p[0], tag -> tag.putBoolean("Closed", false));
        s.turn(MOTOR, 0);
        s.say(at(p[1], 5, 7), "An overload or a missing phase trips it, and the contactor switches the motor off",
                "Aşırı yükte veya faz eksilince atar, kontaktör de motoru durdurur");
        s.click(at(p[1], 5, 7));
        s.change(p[1], tag -> tag.putInt("Trip", 0));
        s.say(at(p[1], 5, 7), "Press the button to reset it after it has cooled down", "Soğuduktan sonra düğmeye basıp yeniden kur");
        s.end();
    }

    static void rcd(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "rcd", "Finding leaks with a residual current device", "Kaçak akım rölesi nasıl korur").close();
        BlockPos[] p = s.panels(2);
        s.device(p[0], Stage.FULL, Switchgear.RCDS.get(RcdType.LIFE).toStack());
        s.device(p[1], Stage.FULL, Switchgear.RCDS.get(RcdType.FIRE).toStack());
        s.click(at(p[0], 9.8, 7));
        s.change(p[0], tag -> tag.putBoolean("Closed", true));
        s.change(p[1], tag -> tag.putBoolean("Closed", true));
        s.say(at(p[0], 9.8, 7), "Click on the lever to switch it on", "Açmak için kola tıkla");
        s.say(terminal(p[0], TOP[3]), "It compares what flows out through L1, L2 and L3 with what comes back through N",
                "L1, L2 ve L3'ten giden akımı N'den dönenle karşılaştırır");
        s.change(p[0], tag -> { tag.putBoolean("Closed", false); tag.putBoolean("Tripped", true); tag.putDouble("ShownResidual", 0.04); });
        s.say(front(p[0]), "If some of it is missing, it flows through earth or a player, and the device trips",
                "Bir kısmı eksikse toprağa ya da birinin üstünden kaçıyordur ve röle atar");
        s.say(at(p[0], 9.4, 10), "30 mA protects lives", "30 mA hayat korur");
        s.say(at(p[1], 9.4, 10), "300 mA protects against fire, and belongs in front of the whole cabinet", "300 mA yangına karşıdır, panonun girişine takılır");
        s.click(at(p[1], 5, 7));
        s.change(p[1], tag -> { tag.putBoolean("Closed", false); tag.putBoolean("Tripped", true); });
        s.say(at(p[1], 5, 7), "The TEST button checks whether it still works. It needs power for that", "TEST düğmesi çalışıp çalışmadığını dener, bunun için enerji gerekir");
        s.end();
    }

    static void breaker(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "breaker", "Three phase circuit breakers", "Üç fazlı sigorta ve şalter").close();
        BlockPos[] p = s.panels(2);
        s.device(p[0], "breaker_3p");
        s.device(p[1], "mccb");
        s.click(at(p[0], 10, 7));
        s.change(p[0], tag -> tag.putBoolean("Closed", true));
        s.say(at(p[0], 10, 7), "Click on the lever to switch all three phases", "Üç fazı birden açıp kapatmak için kola tıkla");
        s.click(at(p[0], 5.2, 8.4));
        s.change(p[0], tag -> tag.putIntArray("Settings", new int[]{4, 1}));
        s.say(at(p[0], 5.2, 8.4), "The gray button sets the rated current. Hold right-click on it for a slider",
                "Gri düğme anma akımını ayarlar. Sağ tıkı basılı tutunca kaydırma çubuğu açılır");
        s.click(at(p[0], 5.2, 6.4));
        s.change(p[0], tag -> tag.putIntArray("Settings", new int[]{4, 2}));
        s.say(at(p[0], 5.2, 6.4), "The yellow one sets how much it tolerates for a moment. Motors need C or D",
                "Sarı düğme kısa süreli akıma toleransı ayarlar. Motorlar C veya D ister");
        s.change(p[0], tag -> { tag.putBoolean("Closed", false); tag.putBoolean("Tripped", true); });
        s.say(front(p[0]), "An overload trips it after a while, a short circuit at once", "Aşırı yükte bir süre sonra, kısa devrede anında atar");
        s.say(front(p[1]), "The compact breaker does the same from 63 to 250 A", "Kompakt şalter aynı işi 63-250 A arasında yapar");
        s.end();
    }

    static void springBreaker(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "spring_breaker", "Main breaker with a spring", "Yaylı ana şalter").close();
        BlockPos[] p = s.panels(2);
        s.device(p[0], "spring_breaker");
        s.device(p[1], "spring_breaker_motor");
        s.say(front(p[0]), "It carries 200 to 1600 A. A spring closes its heavy contacts, so charge that first", "200-1600 A taşır. Ağır kontaklarını yay kapatır, önce yayı kur");
        for (int i = 1; i <= 3; i++) {
            float spring = i / 3f;
            s.click(at(p[0], 8, 10));
            s.change(p[0], tag -> { tag.putInt("Stroke", 7); tag.putFloat("Spring", spring); tag.putDouble("Shown3", spring * 100); });
            s.idle(8);
            s.change(p[0], tag -> tag.putInt("Stroke", 0));
        }
        s.say(at(p[0], 8, 10), "Hold right-click on the handle until the window shows OK", "Pencerede OK yazana kadar kola sağ tıkı basılı tut");
        s.click(at(p[0], 12.5, 7.7));
        s.change(p[0], tag -> { tag.putBoolean("Closed", true); tag.putFloat("Spring", 0); tag.putDouble("Shown3", 0); });
        s.say(at(p[0], 12.5, 7.7), "The green button releases the spring and closes it, the red one opens it", "Yeşil düğme yayı bırakıp kapatır, kırmızı düğme açar");
        s.say(at(p[0], 3.75, 6.8), "Three sliders set the current, the short circuit release, and how long that waits", "Üç slider vardır: akım, ani atma ve atmadan önceki bekleme");
        s.say(at(p[0], 3.75, 4.9), "While it waits, the small breaker at the fault trips first, and everything else stays on", "Beklerken arızalı hattın küçük sigortası önce atar, gerisi çalışmaya devam eder");
        s.change(p[1], tag -> { tag.putFloat("Spring", 1); tag.putDouble("Shown3", 100); });
        s.say(terminal(p[1], TOP[3]), "The second type also has a motor. Give it 24 V, + at the red terminal and - at the blue one below, and it charges itself",
                "İkinci çeşitte motor da vardır. Kırmızı uca +, alttaki mavi uca - olmak üzere 24 V ver, yayı kendisi kurar");
        s.say(terminal(p[0], TOP3[0]), "Wires melt at such currents. Connect it with the thick copper bus, which carries 1600 A over 16 blocks", "Bu akımlarda teller erir. 1600 A taşıyan kalın bakır barayla bağla, 16 bloğa kadar uzanır");
        s.end();
    }

    static void mcb(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "mcb", "Circuit breakers for homes and factories", "Ev ve fabrika tipi otomatik sigortalar").close();
        BlockPos[] p = s.panels(3);
        com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot[] thirds = {com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot.THIRD_LEFT,
                com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot.THIRD_CENTERED, com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot.THIRD_RIGHT};
        for (var slot : thirds)
            s.device(p[0], slot, item("mcb_1p"));
        s.device(p[1], LEFT, item("mcb_2p"));
        s.device(p[1], RIGHT, item("mcb_2p"));
        s.device(p[2], "mcb_4p");
        s.say(front(p[0]), "One pole protects one phase. Three of them fit into a panel", "1 kutuplu tek fazı korur. Bir panoya üç tane sığar");
        s.say(at(p[1], 11, 8), "Two poles switch L and N together, for single phase loads", "2 kutuplu L ve N'yi birlikte keser, monofaze yükler içindir");
        s.say(front(p[2]), "Four poles take three phases and N. If one pole trips, all of them open", "4 kutuplu üç faz ve N içindir. Bir kutup atınca hepsi açılır");
        s.click(at(p[2], 8, 10.4));
        s.change(p[2], tag -> tag.putIntArray("Settings", new int[]{4, 1}));
        s.say(at(p[2], 8, 10.4), "The gray button sets the current, 6 to 63 A. Hold right-click on it for a slider", "Gri düğme akımı ayarlar, 6-63 A. Sağ tıkı basılı tutunca kaydırma çubuğu açılır");
        s.click(at(p[2], 8, 5.6));
        s.change(p[2], tag -> tag.putIntArray("Settings", new int[]{4, 2}));
        s.say(at(p[2], 8, 5.6), "The yellow button changes the curve. B is for homes, C for sockets and small motors, D for motors with a heavy start",
                "Sarı düğme eğriyi değiştirir. B ev için, C priz ve küçük motorlar için, D zor kalkan motorlar içindir");
        s.say(at(p[2], 8, 5.6), "K bears the start of a motor like C does, but trips sooner when it is overloaded", "K, motor kalkışına C gibi dayanır ama aşırı yükte daha erken atar");
        s.end();
    }

    static void fuses(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "fuses", "Blade fuses", "Bıçaklı sigortalar").close();
        BlockPos[] p = s.panels(1);
        s.device(p[0], "fuse_base");
        s.say(front(p[0]), "The base has room for three fuse links, one per phase", "Altlıkta her faz için bir tane, üç sigorta yeri vardır");
        int[] links = new int[3];
        double[] x = {11.2, 8, 4.8};
        for (int i = 0; i < 3; i++) {
            s.click(at(p[0], x[i], 8), Switchgear.FUSE_LINKS.get(100).toStack());
            links[i] = 100;
            int[] now = links.clone();
            s.change(p[0], tag -> tag.putIntArray("Links", now));
        }
        s.say(front(p[0]), "Right-click to insert them. They are made for 63, 100 and 160 A", "Takmak için sağ tıkla. 63, 100 ve 160 A'lik olanları var");
        s.change(p[0], tag -> tag.putBoolean("Blown1", true));
        s.say(at(p[0], 8, 8), "A short circuit melts a link. The red mark shows which one", "Kısa devre sigortayı eritir. Kırmızı işaret hangisi olduğunu gösterir");
        s.click(at(p[0], 8, 8), Switchgear.FUSE_LINKS.get(100).toStack());
        s.change(p[0], tag -> tag.putBoolean("Blown1", false));
        s.say(at(p[0], 8, 8), "It cannot be repaired, only replaced. An empty hand takes good ones out", "Tamir olmaz, yenisi takılır. Sağlam olanı boş elle çıkarabilirsin");
        s.end();
    }

    static void panelTransformer(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "panel_transformer", "Voltage for the control circuit", "Kumanda devresi için gerilim").close();
        BlockPos[] p = s.panels(1);
        s.device(p[0], LEFT, item("transformer_380_220"));
        s.device(p[0], RIGHT, item("transformer_220_24"));
        s.say(at(p[0], 11, 8), "These transformers make smaller AC voltages for coils, relays and lamps",
                "Bu trafolar bobin, röle ve lambalar için daha düşük AC gerilim üretir");
        s.say(terminal(p[0], 6), "The primary is at the top. 400 V goes between two phases, 230 V between a phase and N",
                "Primer üsttedir. 400 V iki faz arasına, 230 V faz ile N arasına bağlanır");
        s.change(p[0], LEFT, tag -> { tag.putDouble("Shown0", 400); tag.putDouble("Shown1", 230); });
        s.say(terminal(p[0], 19), "The secondary is at the bottom", "Sekonder alttadır");
        s.say(at(p[0], 5, 8), "They only work with AC", "Yalnızca AC ile çalışırlar");
        s.change(p[0], LEFT, tag -> { tag.putBoolean("Overheated", true); tag.putDouble("Shown1", 0); });
        s.say(at(p[0], 9, 7), "When overloaded they switch themselves off until they have cooled down. A hot cabinet makes that worse",
                "Aşırı yüklenince soğuyana kadar kendini kapatır. Sıcak pano bunu hızlandırır");
        s.end();
    }

    static void powerSupply(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "power_supply", "Steady DC from a power supply", "Güç kaynağından sabit DC").close();
        BlockPos[] p = s.panels(1);
        s.device(p[0], LEFT, item("smps_24v"));
        s.device(p[0], RIGHT, item("smps_48v"));
        s.say(terminal(p[0], 6), "The mains go to L and N at the top, AC or DC from 85 to 280 V", "Şebeke üstteki L ve N uçlarına girer, 85-280 V AC ya da DC olabilir");
        s.change(p[0], LEFT, tag -> tag.putInt("State", 1));
        s.change(p[0], RIGHT, tag -> tag.putInt("State", 1));
        s.say(terminal(p[0], 19), "V+ and V- at the bottom give 12, 24, 36 or 48 V DC, however much the input varies",
                "Alttaki V+ ve V- uçları, giriş oynasa bile 12, 24, 36 veya 48 V DC verir");
        s.change(p[0], LEFT, tag -> tag.putInt("State", 2));
        s.say(at(p[0], 8.9, 7), "Red means overloaded or too hot. It tries again by itself", "Kırmızı, aşırı yük veya ısınma demektir. Kendiliğinden yeniden dener");
        s.end();
    }

    static void bigTransformer(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "big_transformer", "Between 400 and 690 V", "400 V ile 690 V arasında").close();
        BlockPos[] p = s.panels(3);
        s.device(p[0], "transformer_3p_400_690_dry");
        s.device(p[1], "transformer_3p_400_690_radiator");
        s.device(p[2], "transformer_3p_400_690_oil");
        s.say(terminal(p[1], TOP[0]), "All three have 400 V at the top and 690 V at the bottom. Feed the side you like", "Üçünde de 400 V üstte, 690 V alttadır. İstediğin taraftan besleyebilirsin");
        s.say(front(p[0]), "The dry type carries 15 kVA. All of its heat stays in the cabinet", "Kuru tip 15 kVA taşır. Isısının hepsi panonun içinde kalır");
        s.say(front(p[1]), "With a radiator and without oil it is 25 kVA, and less heat stays inside", "Yağsız radyatörlü 25 kVA taşır, içeride daha az ısı bırakır");
        s.say(front(p[2]), "Under oil it is 40 kVA. The oil heats slowly, so it bears an overload for longer", "Yağlı radyatörlü 40 kVA taşır. Yağ yavaş ısındığı için aşırı yüke daha uzun dayanır");
        s.say(front(p[1]), "None of them needs a rail, but a loaded one behind a closed door needs a fan", "Hiçbiri ray istemez, ama yüklüyken kapalı kapağın arkasında fan ister");
        s.end();
    }

    static void auxRelay(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "aux_relay", "Auxiliary relays", "Yardımcı röleler").close();
        BlockPos[] p = s.panels(2);
        s.device(p[0], "aux_relay_24v");
        s.device(p[1], "aux_relay_220v");
        s.say(terminal(p[0], TOP[3]), "A voltage between A1 and A2 pulls the relay in. There is one for 24 V and one for 230 V",
                "A1 ve A2 arasına gerilim gelince röle çeker. 24 V ve 230 V olanı var");
        s.change(p[0], tag -> tag.putBoolean("Pulled", true));
        s.say(terminal(p[0], TOP[0]), "Then 13-14 and 23-24 close", "O zaman 13-14 ve 23-24 kapanır");
        s.say(terminal(p[0], TOP[2]), "And 31-32 opens. It is closed while the relay is at rest", "31-32 ise açılır. Röle boştayken kapalıdır");
        s.say(front(p[0]), "That way a small signal can switch several circuits, or lock two contactors against each other",
                "Böylece küçük bir sinyalle birden çok devreyi anahtarlar, iki kontaktörü birbirine kilitlersin");
        s.end();
    }

    static void timeRelay(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "time_relay", "Time relays", "Zaman rölesi").close();
        BlockPos[] p = s.panels(1);
        s.device(p[0], "time_relay");
        s.click(at(p[0], 9.7, 7));
        s.change(p[0], tag -> tag.putIntArray("Settings", new int[]{3, 0}));
        s.say(at(p[0], 9.7, 7), "The dial sets the time. Hold right-click on it for a slider",
                "Yuvarlak düğme süreyi ayarlar. Sağ tıkı basılı tutunca kaydırma çubuğu açılır");
        s.say(at(p[0], 5, 7), "The blue button changes the mode: ON delays, OFF holds, 1x is a pulse, and ~ blinks",
                "Mavi düğme çalışma şeklini seçer: ON geciktirir, OFF tutar, 1x tek darbe, ~ yanıp söner");
        s.change(p[0], tag -> tag.putBoolean("Powered", true));
        s.say(terminal(p[0], TOP[3]), "It starts to count when 24 to 240 V appear between A1 and A2", "A1 ve A2 arasına 24-240 V gelince saymaya başlar");
        s.change(p[0], tag -> tag.putBoolean("Output", true));
        s.say(terminal(p[0], TOP[0]), "When the time is up, 15-18 closes and 25-26 opens", "Süre dolunca 15-18 kapanır, 25-26 açılır");
        s.end();
    }

    static void phaseRelay(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "phase_relay", "Watching the supply with a phase relay", "Faz koruma rölesi ile beslemeyi izlemek").close();
        BlockPos[] p = s.panels(1);
        s.device(p[0], "phase_relay");
        s.say(terminal(p[0], TOP[0]), "Connect L1, L2 and L3 to the top", "L1, L2 ve L3'ü üste bağla");
        s.say(at(p[0], 8, 6), "Set it to the voltage of the net, 400 or 690 V. With the wrong one the contact never closes", "Şebekenin voltajına ayarla, 400 ya da 690 V. Yanlış ayarda kontak hiç kapanmaz");
        s.change(p[0], tag -> { tag.putInt("Fault", com.switchgear.device.PhaseRelayDevice.Fault.OK.ordinal()); for (int i = 0; i < 3; i++) tag.putDouble("Shown" + i, 230); });
        s.say(at(p[0], 4.2, 8.3), "If everything is fine, the window turns green and 11-14 closes", "Her şey yolundaysa pencere yeşil olur ve 11-14 kapanır");
        s.change(p[0], tag -> { tag.putInt("Fault", com.switchgear.device.PhaseRelayDevice.Fault.PHASE_LOSS.ordinal()); tag.putDouble("Shown1", 0); });
        s.say(at(p[0], 9.2, 8.3), "It opens if a phase is missing, the order is wrong, or the voltage is too high or too low",
                "Faz eksikse, sıra yanlışsa ya da gerilim çok yüksek veya düşükse açılır");
        s.say(terminal(p[0], TOP[3]), "In series with the coil of a contactor it keeps motors from burning or turning backwards",
                "Kontaktör bobinine seri bağlanırsa motorların yanmasını veya ters dönmesini önler");
        s.end();
    }

    static void surgeArrester(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "surge_arrester", "Surge arresters", "Parafudr").close();
        BlockPos[] p = s.panels(1);
        s.device(p[0], "surge_arrester");
        s.say(terminal(p[0], TOP[0]), "Connect L1, L2, L3 and N to the top, next to the devices it protects", "L1, L2, L3 ve N'yi üste, koruduğu cihazlara paralel bağla");
        s.say(terminal(p[0], BOTTOM[1]), "The bottom goes to a ground rod. Without it nothing is protected", "Altı topraklama çubuğuna gider. Toprak yoksa koruma da yoktur");
        s.say(at(p[0], 8, 9.7), "Choose the voltage of the net with the button, 400 or 690 V", "Şebeke voltajını düğmeyle seç, 400 ya da 690 V");
        s.say(front(p[0]), "When the voltage gets higher than that, it leads the surge to earth. A breaker in front of it switches a lasting one off",
                "Voltaj bunun üstüne çıkınca fazlasını toprağa akıtır. Uzun sürerse önündeki sigorta atar");
        s.change(p[0], tag -> tag.putFloat("Wear", 1));
        s.say(at(p[0], 7.9, 7.4), "Every surge wears it out. When the windows turn red, replace it", "Her darbe onu yıpratır. Pencereler kırmızı olunca yenisini tak");
        s.end();
    }

    static void connectors(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "connectors", "Busbars and terminal blocks", "Dağıtım barası ve klemens").close();
        BlockPos[] p = s.panels(2);
        s.device(p[0], "busbar");
        s.device(p[1], "terminal_block");
        s.say(front(p[0]), "All eight terminals of a distribution busbar are connected. Use one for N or for earth",
                "Dağıtım barasının sekiz ucu da birbirine bağlıdır. N veya toprak için kullan");
        s.say(terminal(p[1], TOP[0]), "In a terminal block each upper terminal only belongs to the one below it",
                "Klemens bloğunda her üst uç yalnızca altındaki uca bağlıdır");
        s.say(front(p[1]), "It keeps the wires tidy where they enter the cabinet", "Panoya giren kabloları düzenli tutar");
        s.end();
    }

    static void phaseLamps(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "phase_lamps", "Phase lamps", "Faz sinyal lambaları").close();
        BlockPos[] p = s.panels(1);
        s.device(p[0], "phase_lamps");
        s.say(terminal(p[0], TOP[3]), "Connect the phases and N to the top", "Fazları ve N'yi üste bağla");
        for (int i = 0; i < 3; i++) {
            int phase = i;
            s.change(p[0], tag -> tag.putDouble("Shown" + phase, 230));
            s.idle(8);
        }
        s.say(front(p[0]), "Each lamp shows whether its phase is there", "Her lamba kendi fazının gelip gelmediğini gösterir");
        s.say(terminal(p[0], BOTTOM[1]), "The phases also come out at the bottom, so it can sit in the line", "Fazlar alttan da çıkar, yani hattın arasına girebilir");
        s.end();
    }

    static void softStarter(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "soft_starter", "Starting gently with a soft starter", "Yumuşak yol vericiyle kalkış");
        BlockPos[] p = s.panels(1);
        s.device(p[0], "soft_starter");
        s.motor(MOTOR, MotorKind.KW_15);
        s.wireMotor(p[0], BOTTOM, MOTOR);
        s.say(front(p[0]), "A motor that starts directly draws more than six times its rated current", "Doğrudan kalkan motor, anma akımının altı katından fazlasını çeker");
        s.click(at(p[0], 9.7, 7));
        s.change(p[0], tag -> tag.putIntArray("Settings", new int[]{3, 1}));
        s.say(at(p[0], 9.7, 7), "The dial sets how long the start takes, the blue button the voltage it begins with. Hold right-click for a slider",
                "Yuvarlak düğme kalkış süresini, mavi düğme başlangıç gerilimini ayarlar. Sağ tıkı basılı tutunca kaydırma çubuğu açılır");
        s.change(p[0], tag -> tag.putDouble("Progress", 0.4));
        s.turn(MOTOR, 48);
        s.say(terminal(p[0], TOP[3]), "A voltage between S1 and S2 starts it. The voltage of the motor rises slowly", "S1 ve S2'ye gerilim gelince başlar, motorun gerilimi yavaşça yükselir");
        s.change(p[0], tag -> tag.putDouble("Progress", 1));
        s.turn(MOTOR, 128);
        s.say(at(p[0], 4.8, 9.8), "Green means full speed. Without the signal the motor stops just as gently", "Yeşil, tam hız demektir. Sinyal kesilince motor aynı yumuşaklıkla durur");
        s.say(front(p[0]), "The small one is made for 100 A, up to 50 kW. The big one carries 500 A, also with 690 V, over the thick copper bus",
                "Küçüğü 100 A, yani 50 kW içindir. Büyüğü 500 A taşır, 690 V ile de çalışır, kalın bakır bara ister");
        s.end();
    }

    static void inverter(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "inverter", "Changing the speed with a frequency converter", "Frekans konvertörüyle hız ayarı");
        BlockPos[] p = s.panels(1);
        s.device(p[0], "inverter");
        s.motor(MOTOR, MotorKind.KW_5);
        s.wireMotor(p[0], BOTTOM, MOTOR);
        s.say(terminal(p[0], TOP[0]), "Feed it with three phases, one phase and N, or DC", "Üç fazla, tek faz ve N ile ya da DC ile besle");
        s.click(at(p[0], 6.5, 6.8));
        s.change(p[0], tag -> { tag.putBoolean("Started", true); tag.putDouble("Shown0", 128); });
        s.turn(MOTOR, 128);
        s.say(at(p[0], 6.5, 6.8), "The green button starts the motor, the red one stops it and clears faults", "Yeşil düğme motoru başlatır, kırmızı durdurur ve arızayı siler");
        s.click(at(p[0], 10.2, 6.8));
        s.change(p[0], tag -> tag.putDouble("Shown0", 256));
        s.turn(MOTOR, 256);
        s.say(at(p[0], 10.2, 6.8), "The gray button changes the frequency, and with it the speed. Hold right-click on it for a slider", "Gri düğme frekansı, dolayısıyla hızı değiştirir. Sağ tıkı basılı tutunca kaydırma çubuğu açılır");
        s.click(at(p[0], 8, 9.8));
        s.change(p[0], tag -> { tag.putDouble("Shown0", 128); tag.putIntArray("Settings", new int[]{3, 1}); });
        s.turn(MOTOR, -128);
        s.say(at(p[0], 8, 9.8), "A click on the display reverses the direction", "Ekrana tıklayınca yön değişir");
        s.say(terminal(p[0], TOP[3]), "A voltage between RUN and COM starts it from a distance, for example from a PLC", "RUN ve COM arasına gerilim vererek uzaktan, örneğin PLC'den başlatabilirsin");
        s.say(front(p[0]), "The big one drives motors up to 160 kW with 400 V, and up to 315 kW with 690 V. The yellow button chooses the output",
                "Büyüğü 400 V ile 160 kW, 690 V ile 315 kW motora kadar sürer. Çıkış voltajını sarı düğme seçer");
        s.end();
    }

    static void plc(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "plc", "Programming a PLC", "PLC programlamak").close();
        BlockPos[] p = s.panels(2);
        s.device(p[0], "plc");
        s.device(p[1], Stage.FULL, Switchgear.CONTACTORS.get(ContactorSize.A25).toStack());
        s.say(terminal(p[0], TOP[3]), "L+ and M are its supply", "L+ ve M beslemesidir");
        s.change(p[0], tag -> tag.putBoolean("Powered", true));
        s.say(terminal(p[0], TOP[0]), "I1 to I3 are inputs for switches and contacts", "I1-I3, anahtar ve kontaklar için girişlerdir");
        s.wire(node(p[0], BOTTOM[0]), node(p[1], TOP[3]));
        s.say(terminal(p[0], BOTTOM[0]), "Q1 to Q3 are outputs. They switch L+ to coils and lamps", "Q1-Q3 çıkıştır, L+ gerilimini bobin ve lambalara verir");
        s.click(front(p[0]));
        s.say(front(p[0]), "Right-click to write a program, for example: Q1 = I1 AND NOT I2", "Program yazmak için sağ tıkla, örneğin: Q1 = I1 VE DEĞİL I2");
        s.say(front(p[0]), "Or choose a ready-made one: start-stop, star-delta, a water tank and more. It also says how to wire it",
                "Ya da hazır bir program seç: start/stop, yıldız-üçgen, su deposu ve daha fazlası. Bağlantısını da yazar");
        s.change(p[0], tag -> tag.putBoolean("Input0", true));
        s.change(p[1], tag -> tag.putBoolean("Closed", true));
        s.say(at(p[0], 8, 6.9), "The lamps show the inputs in green and the outputs in red", "Lambalar girişleri yeşil, çıkışları kırmızı gösterir");
        s.say(at(p[0], 8, 9.7), "Timers and counters are explained in its window. A mistake shows HATA and the line", "Zamanlayıcı ve sayaçlar penceresinde anlatılır. Hatada HATA ve satır numarası çıkar");
        s.end();
    }

    static void plcExpansion(SceneBuilder builder, SceneBuildingUtil util) {
        Stage s = new Stage(builder, util, "plc_expansion", "More inputs and outputs for a PLC", "PLC'ye giriş ve çıkış eklemek").close();
        BlockPos[] p = s.panels(3);
        s.device(p[0], "plc");
        s.change(p[0], tag -> tag.putBoolean("Powered", true));
        s.device(p[1], "plc_expansion");
        s.change(p[1], tag -> { tag.putBoolean("Powered", true); tag.putInt("Number", 1); });
        s.say(front(p[1]), "Mount it to the right of a PLC, or below it. It adds I4 to I6 and Q4 to Q6", "PLC'nin sağına veya altına tak. I4-I6 girişlerini ve Q4-Q6 çıkışlarını ekler");
        s.device(p[2], "plc_expansion");
        s.change(p[2], tag -> { tag.putBoolean("Powered", true); tag.putInt("Number", 2); });
        s.say(front(p[2]), "A second one makes it nine of each. The display shows which ones they are", "İkincisiyle dokuzar tane olur. Hangileri olduğunu ekranı gösterir");
        s.say(terminal(p[1], TOP[3]), "It needs L+ and M too. A comb busbar can bring L+ from the PLC", "L+ ve M'yi ona da bağla. L+'yı PLC'den tarak bara ile de alabilirsin");
        s.change(p[1], tag -> { tag.putBoolean("Input0", true); tag.putBoolean("Command0", true); });
        s.say(at(p[1], 8, 6.9), "The program is still written in the PLC, for example: Q4 = I4 AND NOT I5", "Program yine PLC'de yazılır, örneğin: Q4 = I4 VE DEĞİL I5");
        s.end();
    }

    static ItemStack none() {
        return ItemStack.EMPTY;
    }
}
