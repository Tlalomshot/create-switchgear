package com.switchgear.test;

import com.mojang.logging.LogUtils;
import com.switchgear.Switchgear;
import com.switchgear.contactor.ContactorAttachment;
import com.switchgear.contactor.ContactorSize;
import com.switchgear.device.PhaseRelayDevice;
import com.switchgear.source.ThreePhaseSourceDevice;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The phase relay the way people use it: 11-14 in series with the coil of a contactor. */
@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class PhaseRelayTests {
    private static final BlockPos SOURCE = new BlockPos(1, 1, 1);
    private static final BlockPos RELAY = new BlockPos(4, 2, 4);
    private static final BlockPos CONTACTOR = new BlockPos(6, 2, 4);
    private static final BlockPos COIL = new BlockPos(1, 1, 7);

    @GameTest(template = "empty", timeoutTicks = 900)
    public static void switchesAContactor(GameTestHelper helper) {
        contactor(helper);
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 900)
    public static void switchesAContactorWithRealAc(GameTestHelper helper) {
        contactor(helper);
    }

    private static void contactor(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        kit.battery(COIL);
        PhaseRelayDevice relay = kit.panel(RELAY, "phase_relay");
        kit.placePanel(CONTACTOR);
        helper.assertTrue(kit.use(CONTACTOR, Switchgear.CONTACTORS.get(ContactorSize.A40).toStack()).consumesAction(), "contactor was not inserted");
        ContactorAttachment contactor = (ContactorAttachment) kit.attachment(CONTACTOR);
        var source = kit.device(SOURCE, ThreePhaseSourceDevice.class);
        var sequence = helper.startSequence().thenExecuteAfter(8, () -> {
            for (int i = 0; i < 3; i++) {
                kit.wire(kit.node(SOURCE, i), relay.node(3 - i));
                kit.wire(kit.node(SOURCE, i), contactor.node(3 - i));
            }
            // The coil has a supply of its own, so that only the contact decides.
            kit.volts(COIL, 230);
            kit.wire(kit.plus(COIL), relay.node(0));
            kit.wire(relay.node(4), contactor.node(ContactorAttachment.A1));
            kit.wire(contactor.node(ContactorAttachment.A2), kit.minus(COIL));
        });
        for (int volts : PhaseRelayDevice.NETS) {
            int[] changes = {0};
            boolean[] last = {true}, watching = {false};
            helper.onEachTick(() -> {
                if (watching[0] && contactor.closed != last[0]) {
                    changes[0]++;
                    last[0] = contactor.closed;
                }
            });
            sequence = sequence.thenExecute(() -> { source.voltage = volts; relay.settings[0] = volts == 400 ? 0 : 1; })
                    .thenExecuteAfter(80, () -> {
                        LogUtils.getLogger().info("[faz] {} V: {} {}, contactor {}", volts, relay.fault, java.util.Arrays.toString(relay.shown), contactor.closed);
                        helper.assertTrue(contactor.closed, volts + " V: " + relay.fault + ", the contactor stays open");
                        watching[0] = true;
                    })
                    .thenExecuteAfter(100, () -> {
                        watching[0] = false;
                        helper.assertTrue(changes[0] == 0, volts + " V: it chattered " + changes[0] + " times");
                        source.reversed = true;
                    })
                    .thenExecuteAfter(40, () -> {
                        helper.assertTrue(!contactor.closed && relay.fault == PhaseRelayDevice.Fault.SEQUENCE, volts + " V with swapped phases: " + relay.fault + ", closed " + contactor.closed);
                        source.reversed = false;
                    });
        }
        // Each net is wrong for the other setting.
        sequence.thenExecuteAfter(80, () -> { helper.assertTrue(contactor.closed, "does not come back"); source.voltage = 400; })
                .thenExecuteAfter(40, () -> { helper.assertTrue(!contactor.closed && relay.fault == PhaseRelayDevice.Fault.UNDERVOLTAGE, "400 V in a net for 690 V: " + relay.fault); relay.settings[0] = 0; })
                .thenExecuteAfter(80, () -> { helper.assertTrue(contactor.closed, "400 V after the change: " + relay.fault); source.voltage = 690; })
                .thenExecuteAfter(40, () -> helper.assertTrue(!contactor.closed && relay.fault == PhaseRelayDevice.Fault.OVERVOLTAGE, "690 V in a net for 400 V: " + relay.fault))
                .thenSucceed();
    }

    /** Fed by the net that it watches: 11 at L1, and the other end of the coil at N. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void coilFromTheSameNet(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        PhaseRelayDevice relay = kit.panel(RELAY, "phase_relay");
        kit.placePanel(CONTACTOR);
        kit.use(CONTACTOR, Switchgear.CONTACTORS.get(ContactorSize.A40).toStack());
        ContactorAttachment contactor = (ContactorAttachment) kit.attachment(CONTACTOR);
        var source = kit.device(SOURCE, ThreePhaseSourceDevice.class);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    for (int i = 0; i < 3; i++)
                        kit.wire(kit.node(SOURCE, i), relay.node(3 - i));
                    kit.wire(kit.node(SOURCE, 0), relay.node(0));
                    kit.wire(relay.node(4), contactor.node(ContactorAttachment.A1));
                    kit.wire(contactor.node(ContactorAttachment.A2), kit.node(SOURCE, ThreePhaseSourceDevice.N));
                })
                .thenExecuteAfter(100, () -> { helper.assertTrue(contactor.closed, "stays open: " + relay.fault + ", coil " + contactor.coil.voltage()); source.voltage = 250; })
                .thenExecuteAfter(40, () -> { helper.assertTrue(!contactor.closed, "holds at 250 V: " + relay.fault); source.voltage = 400; })
                .thenExecuteAfter(100, () -> helper.assertTrue(contactor.closed, "does not come back: " + relay.fault))
                .thenSucceed();
    }
}
