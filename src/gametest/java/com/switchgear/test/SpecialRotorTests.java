package com.switchgear.test;

import com.mojang.logging.LogUtils;
import com.switchgear.Switchgear;
import com.switchgear.device.PanelDevice;
import com.switchgear.device.PowerFactorRelayDevice;
import com.switchgear.device.RotorResistorDevice;
import com.switchgear.device.SpringBreakerDevice;
import com.switchgear.motor.MotorBlockEntity;
import com.switchgear.motor.MotorDevice;
import com.switchgear.motor.MotorKind;
import com.simibubi.create.AllItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Slip ring and synchronous motors. */
@GameTestHolder(TestMod.MICRO)
@PrefixGameTestTemplate(false)
public class SpecialRotorTests {
    private static final BlockPos SOURCE = new BlockPos(1, 1, 1);
    private static final BlockPos MOTOR = new BlockPos(6, 1, 6);
    private static final BlockPos BANK = new BlockPos(2, 2, 4);
    private static final BlockPos SWITCH = new BlockPos(4, 2, 4);
    private static final BlockPos SUPPLY = new BlockPos(1, 1, 6);

    /** @return the highest current since it was set to 0 */
    private static double[] peak(GameTestHelper helper, Kit kit) {
        double[] peak = {0};
        helper.onEachTick(() -> peak[0] = Math.max(peak[0], kit.motor(MOTOR).current));
        return peak;
    }

    private static void load(GameTestHelper helper, float share) {
        ((MotorBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(MOTOR))).updateFromNetwork(100, 100 * share, 2);
    }

    private static void feed(Kit kit) {
        for (int i = 0; i < 3; i++)
            kit.wire(kit.node(SOURCE, i), kit.node(MOTOR, i));
    }

    private static void close(SpringBreakerDevice breaker, boolean closed) {
        breaker.closed = closed;
        breaker.trip = SpringBreakerDevice.Trip.NONE;
    }

    /** Open rings, then with resistors, which are joined at the end. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 1500)
    public static void resistorsStartTheSlipRingMotor(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        MotorKind kind = MotorKind.SLIP_RING_50;
        kit.motor(MOTOR, kind);
        RotorResistorDevice bank = kit.panel(BANK, "rotor_resistor");
        SpringBreakerDevice bypass = kit.panel(SWITCH, "spring_breaker");
        double[] peak = peak(helper, kit);
        helper.startSequence()
                .thenExecuteAfter(8, () -> { bank.settings[0] = 7; feed(kit); })
                .thenExecuteAfter(60, () -> {
                    kit.near(0, kit.motor(MOTOR).rpm, 2, "speed with open rings");
                    helper.assertTrue(kit.motor(MOTOR).rotorOhms() > 50, "rings are not open: " + kit.motor(MOTOR).rotorOhms());
                    for (int i = 0; i < 3; i++) {
                        kit.wire(kit.node(MOTOR, 4 + i), bank.node(PanelDevice.LINE[i]));
                        kit.wire(bank.node(PanelDevice.LINE[i]), bypass.node(2 - i));
                    }
                    // Star behind the resistors, and behind the breaker that joins the rings
                    for (int i = 0; i < 2; i++) {
                        kit.wire(bank.node(PanelDevice.LOAD[i]), bank.node(PanelDevice.LOAD[i + 1]));
                        kit.wire(bypass.node(5 - i), bypass.node(4 - i));
                    }
                    peak[0] = 0;
                })
                .thenExecuteAfter(30, () -> kit.near(2, kit.motor(MOTOR).rotorOhms(), 0.3, "resistance at the rings"))
                .thenExecuteAfter(200, () -> {
                    MotorDevice motor = kit.motor(MOTOR);
                    LogUtils.getLogger().info("[rotor] with resistors: {} rpm, peak {} A of {} A, bank {} C", motor.rpm, peak[0], kind.amps, bank.heat);
                    helper.assertTrue(motor.rpm > 235, "speed with resistors " + motor.rpm);
                    helper.assertTrue(peak[0] < 1.6 * kind.amps, "starting current " + peak[0]);
                    helper.assertTrue(bank.heat > 40 && !bank.melted, "bank " + bank.heat);
                })
                // Loaded, it slows down as long as the resistors are in the way.
                .thenExecuteAfter(1, () -> helper.onEachTick(() -> load(helper, 0.8f)))
                .thenExecuteAfter(200, () -> {
                    MotorDevice motor = kit.motor(MOTOR);
                    LogUtils.getLogger().info("[rotor] loaded with resistors: {} rpm, {} A", motor.rpm, motor.current);
                    helper.assertTrue(motor.rpm > 60 && motor.rpm < 200, "loaded with resistors " + motor.rpm);
                    close(bypass, true);
                })
                .thenExecuteAfter(100, () -> {
                    MotorDevice motor = kit.motor(MOTOR);
                    LogUtils.getLogger().info("[rotor] rings joined: {} rpm, {} A, heat {}", motor.rpm, motor.current, motor.heat());
                    helper.assertTrue(motor.rpm > 246 && motor.rpm < 256, "loaded with joined rings " + motor.rpm);
                    helper.assertTrue(motor.rotorOhms() < 0.05, "rings are not joined: " + motor.rotorOhms());
                    helper.assertTrue(!motor.burnt && motor.current < 1.2 * kind.amps, "current " + motor.current);
                })
                .thenSucceed();
    }

    /** All sizes in both directions with joined rings, which needs a lot of current. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 500)
    public static void joinedRingsStartWithALotOfCurrent(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        MotorKind[] kinds = {MotorKind.SLIP_RING_20, MotorKind.SLIP_RING_50, MotorKind.SLIP_RING_110};
        BlockPos[] motors = {new BlockPos(2, 1, 5), new BlockPos(4, 1, 5), new BlockPos(6, 1, 5)};
        double[] peak = new double[3];
        for (int m = 0; m < 3; m++)
            kit.motor(motors[m], kinds[m]);
        helper.onEachTick(() -> {
            for (int m = 0; m < 3; m++)
                peak[m] = Math.max(peak[m], kit.motor(motors[m]).current);
        });
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    for (int m = 0; m < 3; m++) {
                        for (int i = 0; i < 2; i++)
                            kit.wire(kit.node(motors[m], 4 + i), kit.node(motors[m], 5 + i));
                        for (int i = 0; i < 3; i++)
                            kit.wire(kit.node(SOURCE, m == 1 ? 2 - i : i), kit.node(motors[m], i));
                    }
                })
                .thenExecuteAfter(200, () -> {
                    for (int m = 0; m < 3; m++) {
                        kit.near(m == 1 ? -255 : 255, kit.motor(motors[m]).rpm, 3, kinds[m] + " speed");
                        helper.assertTrue(peak[m] > 3 * kinds[m].amps && peak[m] < 8 * kinds[m].amps, kinds[m] + " starts with " + peak[m]);
                    }
                })
                .thenSucceed();
    }

    /** Left in the circuit of a loaded motor, the grids melt. An iron sheet repairs them. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 2500)
    public static void resistorsMeltWhenTheyStay(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        kit.motor(MOTOR, MotorKind.SLIP_RING_110);
        RotorResistorDevice bank = kit.panel(BANK, "rotor_resistor");
        helper.onEachTick(() -> load(helper, 0.9f));
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    bank.settings[0] = 4;
                    feed(kit);
                    for (int i = 0; i < 3; i++)
                        kit.wire(kit.node(MOTOR, 4 + i), bank.node(PanelDevice.LINE[i]));
                    for (int i = 0; i < 2; i++)
                        kit.wire(bank.node(PanelDevice.LOAD[i]), bank.node(PanelDevice.LOAD[i + 1]));
                })
                .thenWaitUntil(() -> helper.assertTrue(bank.melted, "waiting for the grids: " + bank.heat))
                .thenExecuteAfter(100, () -> {
                    kit.near(0, kit.motor(MOTOR).rpm, 1, "runs on with melted grids");
                    kit.use(BANK, AllItems.IRON_SHEET.asStack());
                    helper.assertFalse(bank.melted, "iron does not repair it");
                })
                .thenSucceed();
    }

    /** Started without DC, then pulled into step. More excitation turns it into a capacitor, and without it falls out again. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 1500)
    public static void excitationPullsIntoStep(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        MotorKind kind = MotorKind.SYNCHRONOUS_20;
        kit.motor(MOTOR, kind);
        kit.battery(SUPPLY);
        PowerFactorRelayDevice meter = kit.panel(BANK, "power_factor_relay");
        float[] share = {0};
        helper.onEachTick(() -> load(helper, share[0]));
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(SUPPLY, 0);
                    kit.wire(kit.plus(SUPPLY), kit.node(MOTOR, 4));
                    kit.wire(kit.minus(SUPPLY), kit.node(MOTOR, 5));
                    kit.wire(kit.node(SOURCE, 0), meter.node(PowerFactorRelayDevice.L1));
                    kit.wire(kit.node(SOURCE, 1), meter.node(2));
                    kit.wire(kit.node(SOURCE, 2), meter.node(1));
                    kit.wire(meter.node(PowerFactorRelayDevice.T1), kit.node(MOTOR, 0));
                    for (int i = 1; i < 3; i++)
                        kit.wire(kit.node(SOURCE, i), kit.node(MOTOR, i));
                })
                .thenExecuteAfter(200, () -> {
                    kit.near(243, kit.motor(MOTOR).rpm, 3, "speed with the cage");
                    helper.assertFalse(kit.motor(MOTOR).inStep(), "in step without excitation");
                    kit.volts(SUPPLY, 24);
                })
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(kit.motor(MOTOR).inStep(), "not pulled into step");
                    share[0] = 0.9f;
                })
                .thenExecuteAfter(80, () -> {
                    MotorDevice motor = kit.motor(MOTOR);
                    LogUtils.getLogger().info("[rotor] synchronous at 24 V: {} rpm, {} A, {} W, {} var", motor.rpm, motor.current, meter.shown[0], meter.shown[1]);
                    kit.near(256, motor.rpm, 0.5, "speed under load");
                    helper.assertTrue(meter.shown[1] > 3000, "reactive power at 24 V " + meter.shown[1]);
                    kit.volts(SUPPLY, 48);
                    share[0] = 0.2f;
                })
                .thenExecuteAfter(100, () -> {
                    MotorDevice motor = kit.motor(MOTOR);
                    LogUtils.getLogger().info("[rotor] synchronous at 48 V: {} rpm, {} A, {} W, {} var, heat {}", motor.rpm, motor.current, meter.shown[0], meter.shown[1], motor.heat());
                    helper.assertTrue(meter.shown[1] < -8000, "gives no reactive power: " + meter.shown[1]);
                    kit.near(256, motor.rpm, 0.5, "speed with a lot of excitation");
                    helper.assertTrue(motor.heat() < 0.6, "heat " + motor.heat());
                    kit.volts(SUPPLY, 0);
                })
                .thenExecuteAfter(100, () -> {
                    helper.assertFalse(kit.motor(MOTOR).inStep(), "in step without excitation");
                    helper.assertTrue(kit.motor(MOTOR).rpm < 250, "speed " + kit.motor(MOTOR).rpm);
                })
                .thenSucceed();
    }

    /** Behind a frequency converter, with a power supply for the excitation. @param from the speed at which the DC comes, 0 for from the beginning */
    private static void synchronousOnAConverter(GameTestHelper helper, double from, float start, float share, boolean works) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        kit.motor(MOTOR, MotorKind.SYNCHRONOUS_20);
        com.switchgear.device.InverterDevice drive = kit.panel(BANK, "inverter");
        com.switchgear.device.PowerSupplyDevice supply = kit.panel(SWITCH, "smps_24v");
        drive.settings[0] = com.switchgear.device.InverterDevice.SPEEDS.length - 1;
        boolean[] dc = {false};
        double[] peak = {0};
        helper.onEachTick(() -> {
            MotorDevice motor = kit.motor(MOTOR);
            load(helper, motor.inStep() && motor.rpm > 250 ? share : start);
            peak[0] = Math.max(peak[0], motor.current);
            if (!dc[0] && drive.started && motor.rpm >= from) {
                dc[0] = true;
                kit.wire(supply.node(com.switchgear.device.PowerSupplyDevice.PLUS), kit.node(MOTOR, 4));
                kit.wire(supply.node(com.switchgear.device.PowerSupplyDevice.MINUS), kit.node(MOTOR, 5));
            }
        });
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    for (int i = 0; i < 3; i++) {
                        kit.wire(kit.node(SOURCE, i), drive.node(PanelDevice.LINE[i]));
                        kit.wire(drive.node(PanelDevice.LOAD[i]), kit.node(MOTOR, i));
                    }
                    kit.wire(kit.node(SOURCE, 0), supply.node(com.switchgear.device.PowerSupplyDevice.L));
                    kit.wire(kit.node(SOURCE, 3), supply.node(com.switchgear.device.PowerSupplyDevice.N));
                })
                .thenExecuteAfter(80, () -> drive.started = true)
                .thenExecuteAfter(500, () -> {
                    MotorDevice motor = kit.motor(MOTOR);
                    LogUtils.getLogger().info("[surucu] DC from {} rpm, start load {}, load {}: {} rpm, in step {}, {} A of {} A, peak {} A, heat {}, SMPS {} V {} A {}", from, start, share, motor.rpm, motor.inStep(), motor.current, motor.kind.amps, peak[0], motor.heat(), supply.shown[1], supply.shown[2], supply.state);
                    if (!works) {
                        // The current of a rotor that cannot follow makes the converter give up. The motor is not harmed.
                        helper.assertTrue(!motor.inStep() && !motor.burnt && motor.rpm < 5, "starts although it should not: " + motor.rpm);
                        return;
                    }
                    helper.assertTrue(motor.inStep() && Math.abs(motor.rpm - 256) < 1 && !motor.burnt, "DC from " + from + ": " + motor.rpm + " rpm, " + motor.current + " A, in step " + motor.inStep());
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 1000)
    public static void converterThenExcitation(GameTestHelper helper) {
        synchronousOnAConverter(helper, 236, 0.3f, 0.9f, true);
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 1000)
    public static void converterWithExcitationFromTheBeginning(GameTestHelper helper) {
        synchronousOnAConverter(helper, 0, 0.3f, 0.9f, false);
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 1000)
    public static void converterWithAHeavyStart(GameTestHelper helper) {
        synchronousOnAConverter(helper, 236, 0.9f, 0.9f, false);
    }
    /** A speed relay gives the DC a bit early, and takes it away when the motor gets slower. It has to end in step, not in a loop at the current of a start. */
    private static void excitedEarly(GameTestHelper helper, double threshold, float load) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        MotorKind kind = MotorKind.SYNCHRONOUS_20;
        kit.motor(MOTOR, kind);
        kit.battery(SUPPLY);
        boolean[] on = {false, false};
        double[] lowest = {999};
        int[] switched = {0};
        helper.onEachTick(() -> {
            // With more it does not even start, because the cage is weak.
            load(helper, switched[0] > 0 ? load : Math.min(load, 0.4f));
            double rpm = kit.motor(MOTOR).rpm;
            boolean wanted = on[0] && rpm >= threshold * (on[1] ? 0.92 : 1);
            if (wanted != on[1]) {
                on[1] = wanted;
                switched[0]++;
                kit.volts(SUPPLY, wanted ? 24 : 0);
            }
            if (switched[0] > 0)
                lowest[0] = Math.min(lowest[0], rpm);
        });
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(SUPPLY, 0);
                    kit.wire(kit.plus(SUPPLY), kit.node(MOTOR, 4));
                    kit.wire(kit.minus(SUPPLY), kit.node(MOTOR, 5));
                    feed(kit);
                    on[0] = true;
                })
                .thenExecuteAfter(load > 0.5 ? 400 : 260, () -> {
                    MotorDevice motor = kit.motor(MOTOR);
                    LogUtils.getLogger().info("[rotor] excited at {} rpm with load {}: lowest {}, now {} rpm, {} A of {} A, switched {} times, heat {}", threshold, load, lowest[0], motor.rpm, motor.current, kind.amps, switched[0], motor.heat());
                    helper.assertTrue(motor.inStep() && motor.current < 1.1 * kind.amps, "excited at " + threshold + ": " + motor.rpm + " rpm, " + motor.current + " A, in step " + motor.inStep());
                    helper.assertTrue(lowest[0] > threshold * 0.9 && switched[0] == 1, "fell to " + lowest[0] + " rpm, switched " + switched[0] + " times");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 500)
    public static void excitedAt232(GameTestHelper helper) {
        excitedEarly(helper, 232, 0.4f);
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 500)
    public static void excitedAt208(GameTestHelper helper) {
        excitedEarly(helper, 208, 0.4f);
    }

    /** At what the speed relay is set to when it is new, with a heavy machine. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 1000)
    public static void excitedEarlyWithAHeavyLoad(GameTestHelper helper) {
        excitedEarly(helper, 200, 0.9f);
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 500)
    public static void excitedAt128(GameTestHelper helper) {
        excitedEarly(helper, 128, 0.4f);
    }
    /** Excited too early, it does not start. The other two sizes, one of them turning backwards. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 700)
    public static void excitedMotorDoesNotStart(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        kit.battery(SUPPLY);
        BlockPos other = new BlockPos(4, 1, 6);
        kit.motor(MOTOR, MotorKind.SYNCHRONOUS_110);
        kit.motor(other, MotorKind.SYNCHRONOUS_50);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(SUPPLY, 24);
                    for (BlockPos motor : new BlockPos[]{MOTOR, other}) {
                        kit.wire(kit.plus(SUPPLY), kit.node(motor, 4));
                        kit.wire(kit.minus(SUPPLY), kit.node(motor, 5));
                    }
                })
                .thenExecuteAfter(40, () -> {
                    for (int i = 0; i < 3; i++) {
                        kit.wire(kit.node(SOURCE, i), kit.node(MOTOR, i));
                        kit.wire(kit.node(SOURCE, 2 - i), kit.node(other, i));
                    }
                })
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(Math.abs(kit.motor(MOTOR).rpm) < 60 && !kit.motor(MOTOR).inStep(), "starts although it is excited: " + kit.motor(MOTOR).rpm);
                    kit.volts(SUPPLY, 0);
                })
                .thenExecuteAfter(250, () -> kit.volts(SUPPLY, 24))
                .thenExecuteAfter(60, () -> {
                    kit.near(256, kit.motor(MOTOR).rpm, 0.5, "110 kW");
                    kit.near(-256, kit.motor(other).rpm, 0.5, "50 kW the other way round");
                    helper.assertTrue(kit.motor(MOTOR).inStep() && kit.motor(other).inStep(), "not in step");
                    helper.assertTrue(Kit.craftable(helper, "rotor_resistor"), "no recipe for the resistors");
                })
                .thenSucceed();
    }
}
