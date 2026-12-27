package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.device.AuxRelayDevice;
import com.switchgear.device.BreakerDevice;
import com.switchgear.device.ConnectorDevice;
import com.switchgear.device.FuseBaseDevice;
import com.switchgear.device.PanelDevice;
import com.switchgear.device.PanelVisuals;
import com.switchgear.device.SurgeArresterDevice;
import com.switchgear.device.TimeRelayDevice;
import com.switchgear.device.TransformerPanelDevice;
import com.switchgear.plc.PlcDevice;
import com.switchgear.plc.PlcException;
import com.switchgear.plc.PlcProgram;
import com.switchgear.plc.PlcProgramPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

@GameTestHolder(TestMod.FIRST)
@PrefixGameTestTemplate(false)
public class DeviceTests {
    private static final BlockPos S1 = Rig.source(0);
    private static final BlockPos S2 = Rig.source(1);
    private static final BlockPos R1 = Rig.load(0);
    private static final BlockPos R2 = Rig.load(1);
    private static final BlockPos R3 = Rig.load(2);

    /** Every device: insert, draw, save, load, drop and craft. */
    @GameTest(template = "empty")
    public static void everyDeviceIsComplete(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        var registries = helper.getLevel().registryAccess();
        PanelVisuals checker = new PanelVisuals() {
            @Override
            public void part(String name, double x, double y, double push, double degrees) {
                helper.assertTrue(Switchgear.class.getResource("/assets/switchgear/models/block/part/" + name + ".json") != null,
                        "no model for part " + name);
                helper.assertTrue(x > 2 && x < 14 && y > 4 && y < 12, name + " is outside of the housing");
            }

            @Override
            public void text(String text, double x, double top, double height, int color, double raised) {
                helper.assertFalse(text.isEmpty(), "empty text");
            }

            @Override
            public double animation() {
                return 0;
            }
        };
        for (String id : Switchgear.DEVICES.keySet()) {
            PanelDevice device = kit.panel(Kit.A, id);
            device.draw(checker);
            CompoundTag saved = new CompoundTag();
            device.write(saved, false, registries);
            PanelDevice copy = (PanelDevice) device.type.createNew(device.pos, device.nodes, device.level, device.slot, device.panelFacing, registries);
            copy.read(saved, false, registries);
            CompoundTag again = new CompoundTag();
            copy.write(again, false, registries);
            helper.assertTrue(saved.equals(again), id + " changes when it is loaded");
            helper.assertTrue(device.getDrops().getFirst().is(Switchgear.DEVICES.get(id).get()), id + " drops something else");
            helper.assertTrue(helper.getLevel().getRecipeManager().byKey(Switchgear.rl(id)).isPresent(), id + " has no recipe");
            for (int i = 0; i < device.nodes.length; i++)
                device.getNodeLabel(helper.getLevel(), device.pos, helper.getLevel().getBlockState(device.pos), i);
            helper.setBlock(Kit.A, net.minecraft.world.level.block.Blocks.AIR);
        }
        for (String id : List.of("fuse_link_63a", "fuse_link_100a", "fuse_link_160a", "three_phase_motor", "single_phase_motor"))
            helper.assertTrue(helper.getLevel().getRecipeManager().byKey(Switchgear.rl(id)).isPresent(), id + " has no recipe");
        helper.succeed();
    }

    // ---- breakers

    private static void feedLoads(Kit kit, PanelDevice device, double ohms) {
        kit.wireSupply();
        for (int i = 0; i < 3; i++) {
            kit.wire(kit.plus(Rig.source(i)), device.node(2 - i));
            kit.wire(device.node(5 - i), kit.node(Rig.load(i), 0));
            kit.wire(kit.node(Rig.load(i), 1), kit.minus(S1));
            kit.ohms(Rig.load(i), ohms);
        }
        kit.supplyVolts(230);
    }

    private static Kit loads(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.supply();
        for (int i = 0; i < 3; i++)
            kit.resistor(Rig.load(i));
        return kit;
    }

    @GameTest(template = "empty", timeoutTicks = 500)
    public static void breakerTripsAllPoles(GameTestHelper helper) {
        Kit kit = loads(helper);
        BreakerDevice breaker = kit.panel(Kit.A, "breaker_3p");
        helper.startSequence()
                .thenExecuteAfter(8, () -> { feedLoads(kit, breaker, 230 / 16d); kit.click(Kit.A, 10, 7.5); })
                .thenExecuteAfter(300, () -> {
                    helper.assertTrue(breaker.closed && breaker.amps() == 16, "tripped at the rated current");
                    kit.near(16, breaker.shown[2], 0.5, "current");
                    kit.ohms(R2, 230 / 100d); // 100 A is not enough for a C16
                })
                .thenExecuteAfter(2, () -> { helper.assertTrue(breaker.closed, "C16 tripped at once at 100 A"); kit.ohms(R2, 230 / 200d); })
                .thenExecuteAfter(3, () -> helper.assertTrue(breaker.tripped && !breaker.closed, "C16 did not trip at 200 A"))
                .thenExecuteAfter(15, () -> {
                    for (int i = 0; i < 3; i++)
                        kit.near(0, breaker.shown[i], 0.01, "pole " + i + " after the trip");
                    kit.ohms(R2, 23);
                    kit.click(Kit.A, 10, 7.5);
                })
                .thenExecuteAfter(20, () -> helper.assertTrue(breaker.closed && !breaker.tripped, "could not be switched on again"))
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 900)
    public static void breakerTripsByHeat(GameTestHelper helper) {
        Kit kit = loads(helper);
        BreakerDevice breaker = kit.panel(Kit.A, "breaker_3p");
        helper.startSequence()
                .thenExecuteAfter(8, () -> { feedLoads(kit, breaker, 230 / 32d); kit.click(Kit.A, 10, 7.5); })
                .thenExecuteAfter(150, () -> helper.assertTrue(breaker.closed, "tripped too early at twice the current"))
                .thenWaitUntil(() -> helper.assertTrue(breaker.tripped, "waiting for the trip"))
                .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void breakerSettings(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BreakerDevice breaker = kit.panel(Kit.A, "breaker_3p");
        kit.click(Kit.A, 4.2, 8.4);
        kit.click(Kit.A, 4.2, 8.4);
        kit.click(Kit.A, 5.2, 6.4);
        helper.assertTrue(breaker.amps() == 25 && breaker.settings[1] == 2, "expected D25, got " + breaker.amps() + " " + breaker.settings[1]);
        kit.click(Kit.A, 6.2, 8.4);
        helper.assertTrue(breaker.amps() == 20, "minus does not work");
        ItemStack drop = breaker.getDrops().getFirst();
        kit.placePanel(Kit.B);
        kit.use(Kit.B, drop);
        BreakerDevice copy = (BreakerDevice) kit.attachment(Kit.B);
        helper.assertTrue(copy.amps() == 20 && copy.settings[1] == 2, "settings were lost");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void onlyTheFaultyFuseBlows(GameTestHelper helper) {
        Kit kit = loads(helper);
        FuseBaseDevice base = kit.panel(Kit.A, "fuse_base");
        helper.startSequence()
                .thenExecuteAfter(8, () -> feedLoads(kit, base, 23))
                .thenExecuteAfter(15, () -> {
                    kit.near(0, base.shown[0], 0.01, "current without fuses");
                    for (double x : new double[]{11.2, 8, 4.8})
                        clickWith(kit, x, Switchgear.FUSE_LINKS.get(63).toStack());
                    helper.assertTrue(base.links[0] == 63 && base.links[1] == 63 && base.links[2] == 63, "fuses are not in");
                })
                .thenExecuteAfter(20, () -> { kit.near(10, base.shown[1], 0.3, "current"); kit.ohms(R1, 0.05); })
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(base.blown[0], "L1 did not blow");
                    helper.assertFalse(base.blown[1] || base.blown[2], "a healthy fuse blew");
                    kit.near(10, base.shown[2], 0.3, "current of a healthy phase");
                    helper.assertTrue(base.getDrops().size() == 3, "drops: " + base.getDrops().size());
                    kit.ohms(R1, 23);
                    clickWith(kit, 11.2, Switchgear.FUSE_LINKS.get(100).toStack());
                })
                .thenExecuteAfter(20, () -> { helper.assertTrue(base.links[0] == 100 && !base.blown[0], "not replaced"); kit.near(10, base.shown[0], 0.3, "current after"); })
                .thenSucceed();
    }

    private static void clickWith(Kit kit, double x, ItemStack stack) {
        BlockPos abs = kit.helper.absolutePos(Kit.A);
        kit.player.setPos(abs.getX() + 0.5, abs.getY(), abs.getZ() - 1.5);
        var eye = kit.player.getEyePosition();
        var front = net.minecraft.world.phys.Vec3.atLowerCornerOf(abs).add(x / 16, 0.5, com.switchgear.ThreePoleAttachment.BUTTONS);
        var hit = eye.add(front.subtract(eye).scale((abs.getZ() + 11 / 16d - eye.z) / (front.z - eye.z)));
        kit.helper.getLevel().getBlockState(abs).useItemOn(stack, kit.helper.getLevel(), kit.player, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(hit, net.minecraft.core.Direction.NORTH, abs, false));
    }

    // ---- transformer and relays

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void transformer400To230(GameTestHelper helper) {
        transformer(helper, "transformer_380_220", 400, 230);
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void transformer230To24(GameTestHelper helper) {
        transformer(helper, "transformer_220_24", 230, 24);
    }

    private static void transformer(GameTestHelper helper, String id, double in, double out) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.resistor(R1);
        TransformerPanelDevice transformer = kit.panel(Kit.A, id);
        double rated = out * out / transformer.kind.watts;
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wire(kit.plus(S1), transformer.node(TransformerPanelDevice.P1));
                    kit.wire(kit.minus(S1), transformer.node(TransformerPanelDevice.P2));
                    kit.wire(transformer.node(TransformerPanelDevice.S1), kit.node(R1, 0));
                    kit.wire(transformer.node(TransformerPanelDevice.S2), kit.node(R1, 1));
                    kit.volts(S1, in);
                    kit.ohms(R1, rated);
                })
                .thenExecuteAfter(40, () -> {
                    kit.near(in, transformer.shown[0], 2, "primary");
                    kit.near(out * 0.945, transformer.shown[1], out * 0.02, "secondary at the rated load");
                    helper.assertFalse(transformer.overheated, "overheated at the rated load");
                    kit.ohms(R1, rated / 20);
                })
                .thenExecuteAfter(60, () -> { helper.assertTrue(transformer.overheated, "no thermal cut-out"); kit.near(0, transformer.shown[1], 0.1, "secondary while off"); })
                .thenSucceed();
    }

    /** Start button, sealing contact and stop: the classic circuit. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void auxRelaySeals(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.resistor(R1); // start button
        kit.resistor(R2); // lamp on the closed contact
        AuxRelayDevice relay = kit.panel(Kit.A, "aux_relay_24v");
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(S1, 24);
                    kit.wire(kit.plus(S1), kit.node(R1, 0));
                    kit.wire(kit.node(R1, 1), relay.node(AuxRelayDevice.A1));
                    kit.wire(relay.node(AuxRelayDevice.A2), kit.minus(S1));
                    kit.wire(kit.plus(S1), relay.node(3)); // 13
                    kit.wire(relay.node(7), relay.node(AuxRelayDevice.A1)); // 14
                    kit.wire(kit.plus(S1), relay.node(1)); // 31
                    kit.wire(relay.node(5), kit.node(R2, 0)); // 32
                    kit.wire(kit.node(R2, 1), kit.minus(S1));
                    kit.ohms(R1, 1_000_000);
                    kit.ohms(R2, 24);
                })
                .thenExecuteAfter(15, () -> {
                    helper.assertFalse(relay.pulled, "pulled in by itself");
                    kit.near(1, relay.contacts[2].rms(), 0.1, "normally closed contact");
                    kit.ohms(R1, 0.01);
                })
                .thenExecuteAfter(10, () -> { helper.assertTrue(relay.pulled, "did not pull in"); kit.ohms(R1, 1_000_000); })
                .thenExecuteAfter(30, () -> {
                    helper.assertTrue(relay.pulled, "did not seal");
                    kit.near(0, relay.contacts[2].rms(), 0.01, "normally closed contact while pulled in");
                    kit.volts(S1, 0);
                })
                .thenExecuteAfter(10, () -> kit.volts(S1, 24))
                .thenExecuteAfter(10, () -> helper.assertFalse(relay.pulled, "restarted after a power cut"))
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void timerOnDelay(GameTestHelper helper) {
        timer(helper, TimeRelayDevice.Mode.ON_DELAY, false, true, false);
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void timerOffDelay(GameTestHelper helper) {
        timer(helper, TimeRelayDevice.Mode.OFF_DELAY, true, true, true);
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void timerPulse(GameTestHelper helper) {
        timer(helper, TimeRelayDevice.Mode.PULSE, true, false, false);
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void timerFlash(GameTestHelper helper) {
        timer(helper, TimeRelayDevice.Mode.FLASH, true, false, false);
    }

    /** With 2 s: the output after 1 s, after 3 s, and 1 s after switching off. */
    private static void timer(GameTestHelper helper, TimeRelayDevice.Mode mode, boolean early, boolean late, boolean after) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        TimeRelayDevice timer = kit.panel(Kit.A, "time_relay");
        timer.settings[0] = 2;
        timer.settings[1] = mode.ordinal();
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wire(kit.plus(S1), timer.node(TimeRelayDevice.A1));
                    kit.wire(kit.minus(S1), timer.node(TimeRelayDevice.A2));
                    kit.volts(S1, 0);
                })
                .thenExecuteAfter(5, () -> { helper.assertFalse(timer.output, "on without power"); kit.volts(S1, 24); })
                .thenExecuteAfter(20, () -> helper.assertTrue(timer.output == early, "after 1 s: " + timer.output))
                .thenExecuteAfter(40, () -> { helper.assertTrue(timer.output == late, "after 3 s: " + timer.output); kit.volts(S1, 0); })
                .thenExecuteAfter(20, () -> helper.assertTrue(timer.output == after, "1 s after switching off: " + timer.output))
                .thenExecuteAfter(40, () -> helper.assertFalse(timer.output, "still on 3 s after switching off"))
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void surgeArresterClamps(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.resistor(R1);
        kit.resistor(R2);
        SurgeArresterDevice arrester = kit.panel(Kit.A, "surge_arrester");
        double[] conducted = {0};
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wire(kit.plus(S1), kit.node(R1, 0));
                    kit.wire(kit.node(R1, 1), arrester.node(3));
                    kit.wire(arrester.node(4), kit.minus(S1));
                    kit.ohms(R1, 5);
                    kit.volts(S1, 325);
                })
                .thenExecuteAfter(40, () -> { kit.near(0, arrester.wear, 1e-9, "wear at a normal voltage"); kit.volts(S1, 2000); })
                .thenExecuteAfter(20, () -> { conducted[0] = arrester.wear; helper.assertTrue(arrester.wear > 0.01, "did not conduct"); kit.volts(S1, 325); })
                .thenExecuteAfter(20, () -> { helper.assertTrue(arrester.wear < conducted[0] + 0.01 && !arrester.dead(), "keeps conducting"); kit.volts(S1, 20_000); })
                .thenExecuteAfter(60, () -> { helper.assertTrue(arrester.dead(), "survived 20 kV"); helper.assertTrue(arrester.getDrops().isEmpty(), "drops although used up"); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void connectorsConduct(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.resistor(R1);
        BlockPos c = new BlockPos(2, 2, 4);
        ConnectorDevice bar = kit.panel(Kit.A, "busbar");
        ConnectorDevice lamps = kit.panel(Kit.B, "phase_lamps");
        ConnectorDevice terminals = kit.panel(c, "terminal_block");
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wire(kit.plus(S1), bar.node(0));
                    kit.wire(bar.node(7), terminals.node(2));
                    kit.wire(terminals.node(6), lamps.node(3));
                    kit.wire(kit.minus(S1), lamps.node(0));
                    kit.volts(S1, 230);
                })
                .thenExecuteAfter(30, () -> {
                    kit.near(230, lamps.shown[0], 2, "L1 lamp");
                    kit.near(0, lamps.shown[1], 0.1, "L2 lamp");
                })
                .thenSucceed();
    }

    // ---- PLC

    private static void run(PlcProgram program, PlcProgram.State state, int ticks) {
        for (int i = 0; i < ticks; i++)
            program.run(state);
    }

    @GameTest(template = "empty")
    public static void plcLanguage(GameTestHelper helper) {
        try {
            PlcProgram.State s = new PlcProgram.State();
            PlcProgram seal = PlcProgram.compile("# mühürleme\nq1 = (i1 veya q1) ve değil i2\nQ2 = I1 XOR I2\nQ3 = !I1 & 1 | 0");
            s.inputs[0] = true;
            run(seal, s, 1);
            helper.assertTrue(s.outputs[0] && s.outputs[1] && !s.outputs[2], "start");
            s.inputs[0] = false;
            run(seal, s, 5);
            helper.assertTrue(s.outputs[0] && !s.outputs[1] && s.outputs[2], "seal");
            s.inputs[1] = true;
            run(seal, s, 1);
            helper.assertFalse(s.outputs[0], "stop");

            PlcProgram timers = PlcProgram.compile("T1 = TON(I1, 0.5)\nT2 = TOF(I1, 0.5)\nT3 = TP(I1, 0.5)\nQ1 = T1\nQ2 = T2\nQ3 = T3");
            s = new PlcProgram.State();
            s.inputs[0] = true;
            run(timers, s, 9);
            helper.assertTrue(!s.outputs[0] && s.outputs[1] && s.outputs[2], "timers after 9 ticks");
            run(timers, s, 1);
            helper.assertTrue(s.outputs[0], "TON after 10 ticks");
            run(timers, s, 1);
            helper.assertFalse(s.outputs[2], "TP after 11 ticks");
            s.inputs[0] = false;
            run(timers, s, 9);
            helper.assertTrue(!s.outputs[0] && s.outputs[1], "TOF 9 ticks after");
            run(timers, s, 1);
            helper.assertFalse(s.outputs[1], "TOF 10 ticks after");

            PlcProgram counter = PlcProgram.compile("C1 = CTU(I1, I2, 3)\nQ1 = C1\nM1 = RISE(I1)\nM2 = M1 XOR M2\nQ2 = M2");
            s = new PlcProgram.State();
            for (int i = 0; i < 3; i++) {
                helper.assertFalse(s.outputs[0], "counted too early");
                s.inputs[0] = true;
                run(counter, s, 3);
                s.inputs[0] = false;
                run(counter, s, 3);
            }
            helper.assertTrue(s.outputs[0] && s.outputs[1], "counter and toggle");
            PlcProgram.State copy = new PlcProgram.State();
            copy.unpack(s.pack());
            helper.assertTrue(java.util.Arrays.equals(copy.pack(), s.pack()), "state is not restored");
            copy.unpack(new int[]{5, 1, 2});
            helper.assertTrue(java.util.Arrays.equals(copy.pack(), s.pack()), "accepted broken data");
            s.inputs[1] = true;
            run(counter, s, 1);
            helper.assertFalse(s.outputs[0], "reset");
        } catch (PlcException e) {
            helper.fail("does not compile: " + e.getMessage());
        }

        String[][] wrong = {{"Q1 = I1 AND", "incomplete"}, {"I1 = Q1", "input"}, {"M9 = I1", "range"}, {"Q1 = I0", "range"}, {"Q1 = (I1", "expected"},
                {"Q1 I1", "expected"}, {"Q1 = I1 I2", "unexpected"}, {"T1 = I1", "timer"}, {"Q1 = I1 $", "character"},
                {"T1 = TON(I1, X)", "number"}, {"FOO = I1", "target"}, {"Q1 = " + "(".repeat(60) + "I1" + ")".repeat(60), "too_deep"}};
        for (String[] program : wrong)
            try {
                PlcProgram.compile("\n" + program[0]);
                helper.fail("compiled: " + program[0]);
            } catch (PlcException e) {
                helper.assertTrue(e.key.equals(program[1]) && e.line == 2, program[0] + " gave " + e.getMessage());
            }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void plcControlsACircuit(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.battery(S2); // start button
        kit.resistor(R1);
        PlcDevice plc = kit.panel(Kit.A, "plc");
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(S1, 24);
                    kit.volts(S2, 0);
                    kit.wire(kit.plus(S1), plc.node(PlcDevice.L));
                    kit.wire(kit.minus(S1), plc.node(PlcDevice.M));
                    kit.wire(kit.minus(S2), plc.node(PlcDevice.M));
                    kit.wire(kit.plus(S2), plc.node(PlcDevice.INPUTS[0]));
                    kit.wire(plc.node(PlcDevice.OUTPUTS[0]), kit.node(R1, 0));
                    kit.wire(kit.node(R1, 1), kit.minus(S1));
                    kit.ohms(R1, 24);
                    BlockPos abs = helper.absolutePos(Kit.A);
                    PlcProgramPayload payload = new PlcProgramPayload(abs, "T1 = TON(I1, 1)\nQ1 = T1 OR Q1");
                    kit.player.setPos(abs.getX() + 100, abs.getY(), abs.getZ());
                    helper.assertFalse(payload.apply(kit.player), "programmed from 100 blocks away");
                    kit.player.setPos(abs.getX(), abs.getY(), abs.getZ() - 1.5);
                    helper.assertTrue(payload.apply(kit.player), "program was refused");
                })
                .thenExecuteAfter(10, () -> { helper.assertTrue(plc.powered && !plc.input(0), "supply"); kit.volts(S2, 24); })
                .thenExecuteAfter(12, () -> helper.assertTrue(plc.input(0) && !plc.output(0), "output before the delay"))
                .thenExecuteAfter(20, () -> { helper.assertTrue(plc.output(0), "no output after the delay"); kit.volts(S2, 0); })
                .thenExecuteAfter(10, () -> {
                    helper.assertTrue(plc.output(0), "did not seal");
                    ItemStack drop = plc.getDrops().getFirst();
                    helper.assertTrue(drop.has(Switchgear.PLC_PROGRAM.get()), "the program is not on the item");
                    kit.volts(S1, 0);
                })
                .thenExecuteAfter(10, () -> helper.assertFalse(plc.output(0) || plc.powered, "runs without power"))
                .thenSucceed();
    }
}