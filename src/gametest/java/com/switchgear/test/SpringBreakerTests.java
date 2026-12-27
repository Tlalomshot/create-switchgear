package com.switchgear.test;

import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.simulation.WireType;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.switchgear.cable.PanoWires;
import com.switchgear.device.McbDevice;
import com.switchgear.device.SpringBreakerDevice;
import com.switchgear.device.SpringBreakerDevice.Trip;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class SpringBreakerTests {
    private static final BlockPos S1 = new BlockPos(1, 1, 1);
    private static final BlockPos S2 = new BlockPos(6, 1, 1);
    private static final BlockPos PANEL = new BlockPos(3, 2, 4);
    private static final BlockPos OTHER = new BlockPos(5, 2, 4);
    private static final BlockPos LOAD = new BlockPos(1, 1, 7);

    /** Strokes at the handle, then the green and the red button, all with real clicks. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void springIsChargedByHand(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        SpringBreakerDevice breaker = kit.panel(PANEL, "spring_breaker");
        helper.assertTrue(breaker.nodes.length == 6, "the one without a motor has " + breaker.nodes.length + " terminals");
        kit.click(PANEL, 12.5, 7.7);
        helper.assertFalse(breaker.closed, "closes with a released spring");
        // As fast as the game repeats a click while the button is held.
        boolean[] held = {true};
        helper.onEachTick(() -> {
            if (held[0] && helper.getTick() % 4 == 0)
                kit.click(PANEL, 8, 10);
        });
        helper.startSequence()
                .thenExecuteAfter(12, () -> helper.assertTrue(breaker.spring > 0.1 && breaker.spring < 0.9, "after half a second " + breaker.spring))
                .thenExecuteAfter(45, () -> {
                    held[0] = false;
                    helper.assertTrue(breaker.spring == 1, "is not charged: " + breaker.spring);
                    kit.click(PANEL, 12.5, 7.7);
                    helper.assertTrue(breaker.closed && breaker.spring == 0, "closed " + breaker.closed + ", spring " + breaker.spring);
                    kit.click(PANEL, 12.5, 10.2);
                    helper.assertTrue(!breaker.closed && breaker.trip == Trip.NONE, "the red button does not open it");
                })
                .thenExecuteAfter(100, () -> {
                    helper.assertTrue(breaker.spring == 0, "charges itself without a motor");
                    breaker.settings[0] = 9;
                    ItemStack drop = breaker.getDrops().getFirst();
                    kit.placePanel(OTHER);
                    kit.use(OTHER, drop);
                    helper.assertTrue(((SpringBreakerDevice) kit.attachment(OTHER)).amps() == 1600, "settings are lost on the item");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 500)
    public static void motorChargesTheSpring(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        SpringBreakerDevice breaker = kit.panel(PANEL, "spring_breaker_motor");
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wire(kit.plus(S1), breaker.node(SpringBreakerDevice.PLUS));
                    kit.wire(kit.minus(S1), breaker.node(SpringBreakerDevice.MINUS));
                    kit.volts(S1, 12);
                })
                .thenExecuteAfter(30, () -> { helper.assertTrue(breaker.spring == 0, "runs on 12 V"); kit.volts(S1, 230); })
                .thenExecuteAfter(30, () -> { helper.assertTrue(breaker.spring < 0.1, "runs on 230 V: " + breaker.spring); kit.volts(S1, 24); })
                .thenExecuteAfter(30, () -> helper.assertTrue(breaker.spring > 0.2 && breaker.spring < 0.8, "after 1.5 s: " + breaker.spring))
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(breaker.spring == 1, "is not charged: " + breaker.spring);
                    helper.assertTrue(breaker.close(), "does not close");
                })
                .thenExecuteAfter(90, () -> {
                    helper.assertTrue(breaker.closed && breaker.spring == 1, "is not charged again while closed");
                    kit.click(PANEL, 12.5, 10.2);
                    helper.assertTrue(breaker.close(), "cannot close again at once");
                    kit.volts(S1, 0);
                })
                // Without power the handle still works.
                .thenExecuteAfter(30, () -> { helper.assertTrue(breaker.spring < 0.1, "charges without power"); breaker.stroke(); })
                .thenExecuteAfter(10, () -> helper.assertTrue(breaker.spring > 0.15, "the handle does nothing"))
                .thenSucceed();
    }

    /** With a delay the small breaker in front of the fault trips alone, without one both do. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void smallBreakerTripsFirst(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.resistor(LOAD);
        SpringBreakerDevice breaker = kit.panel(PANEL, "spring_breaker");
        McbDevice small = kit.panel(OTHER, "mcb_4p");
        breaker.settings[SpringBreakerDevice.CURRENT] = 0;
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wire(kit.plus(S1), breaker.node(2));
                    kit.wire(breaker.node(5), small.node(3));
                    kit.wire(small.node(7), kit.node(LOAD, 0));
                    kit.wire(kit.node(LOAD, 1), kit.minus(S1));
                    kit.volts(S1, 230);
                    kit.ohms(LOAD, 23);
                    breaker.spring = 1;
                    breaker.close();
                    small.closed = true;
                })
                .thenExecuteAfter(40, () -> {
                    kit.near(10, breaker.shown[0], 0.5, "current");
                    helper.assertTrue(breaker.closed && small.closed, "trips at 10 A");
                    kit.ohms(LOAD, 0.05);
                })
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(small.tripped && !small.closed, "the small breaker holds a short circuit");
                    helper.assertTrue(breaker.closed && breaker.trip == Trip.NONE, "the main breaker trips too: " + breaker.trip);
                    // Again, but now the big one does not wait.
                    kit.ohms(LOAD, 23);
                    breaker.settings[SpringBreakerDevice.DELAY] = 0;
                    small.tripped = false;
                    small.closed = true;
                })
                .thenExecuteAfter(30, () -> { helper.assertTrue(breaker.closed && small.closed, "does not hold"); kit.ohms(LOAD, 0.05); })
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(!breaker.closed && breaker.trip == Trip.SHORT, "waits without a delay: " + breaker.trip);
                    // If the small one fails, the main breaker has to do it after its delay.
                    breaker.settings[SpringBreakerDevice.DELAY] = 4;
                    small.settings[0] = 8;
                    small.settings[1] = 2;
                    small.closed = true;
                    small.tripped = false;
                    kit.wire(small.node(3), small.node(7));
                    breaker.spring = 1;
                    breaker.close();
                })
                .thenExecuteAfter(6, () -> helper.assertTrue(breaker.closed, "does not wait for half a second"))
                .thenExecuteAfter(20, () -> helper.assertTrue(!breaker.closed && breaker.trip == Trip.SHORT, "never trips: " + breaker.trip))
                .thenSucceed();
    }

    /** 1600 A through the breaker and the thick bus. A copper wire melts, and 1.5 times the setting trips it after a while. */
    @GameTest(template = "empty", timeoutTicks = 1500)
    public static void carriesHighCurrents(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.resistor(LOAD);
        SpringBreakerDevice breaker = kit.panel(PANEL, "spring_breaker");
        breaker.settings[SpringBreakerDevice.CURRENT] = 9;
        var wires = InfrastructureSavedData.load(helper.getLevel());
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    WireType bus = PanoWires.COPPER_BUS.get();
                    wires.connect(kit.plus(S1), breaker.node(2), bus);
                    wires.connect(breaker.node(5), kit.node(LOAD, 0), bus);
                    wires.connect(kit.node(LOAD, 1), kit.minus(S1), bus);
                    kit.volts(S1, 230);
                    kit.ohms(LOAD, 0.1357);
                    breaker.spring = 1;
                    breaker.close();
                })
                .thenExecuteAfter(600, () -> {
                    kit.near(1600, breaker.shown[0], 60, "current");
                    helper.assertTrue(breaker.closed, "trips at its rated current: " + breaker.trip);
                    for (var end : new com.george_vi.electroenergetics.foundation.nodes.InWorldNode[]{breaker.node(2), breaker.node(5), kit.minus(S1)}) {
                        var there = wires.getConnections(end);
                        helper.assertTrue(!there.isEmpty() && wires.getConnectionData(there.iterator().next()).wireType() == PanoWires.COPPER_BUS.get(), "the bus melted");
                    }
                    helper.assertTrue(CEEWireTypes.COPPER.get().getMaxTemperature() < 48_000 && PanoWires.COPPER_BUS.get().getMaxTemperature() > 30 * PanoWires.BUS_AMPS, "limits of the wires");
                    helper.assertTrue(com.switchgear.device.Cabinets.of(helper.getLevel()).temperature(helper.absolutePos(PANEL)) < 60, "heats the cabinet too much");
                    breaker.settings[SpringBreakerDevice.CURRENT] = 7;
                })
                .thenWaitUntil(() -> helper.assertTrue(!breaker.closed, "waiting for the overload"))
                .thenExecute(() -> helper.assertTrue(breaker.trip == Trip.OVERLOAD, "tripped by " + breaker.trip))
                .thenSucceed();
    }
}
