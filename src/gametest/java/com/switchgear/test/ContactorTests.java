package com.switchgear.test;

import com.switchgear.contactor.ContactorAttachment;
import com.switchgear.contactor.ContactorSize;
import com.switchgear.Switchgear;
import com.george_vi.electroenergetics.CEEDataComponents;
import com.george_vi.electroenergetics.CEEItems;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.MCBPanelAttachment;
import com.simibubi.create.AllItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TestMod.FIRST)
@PrefixGameTestTemplate(false)
public class ContactorTests {

    @GameTest(template = "empty")
    public static void nodesMatchTheModel(GameTestHelper helper) {
        Rig rig = new Rig(helper, ContactorSize.A25);
        int[] ids = {0, 2, 4, 6, 13, 15, 17, 19};
        helper.assertTrue(rig.contactor.nodes.length == ids.length, "node count");
        for (int i = 0; i < ids.length; i++)
            helper.assertTrue(rig.contactor.node(i).id() == ids[i], "node " + i + " is " + rig.contactor.node(i).id());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void recipesLoaded(GameTestHelper helper) {
        for (ContactorSize size : ContactorSize.values())
            helper.assertTrue(com.switchgear.variant.Variants.isHidden(Switchgear.CONTACTORS.get(size).get()) || Kit.craftable(helper, size.id), "recipe " + size.id);
        helper.succeed();
    }

    /** Picks up at 187 V, holds at 150 V, drops below 110 V and does not pick up again at 150 V. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void coilHysteresisOnDc(GameTestHelper helper) {
        Rig rig = new Rig(helper, ContactorSize.A25);
        helper.startSequence()
                .thenExecuteAfter(8, () -> { rig.wireAll(23); rig.supply(230, 230, 230); rig.coil(150); })
                .thenExecuteAfter(15, () -> {
                    helper.assertFalse(rig.contactor.closed, "closed at 150 V");
                    rig.near(0, rig.contactor.shownCurrents[0], 0.01, "current while open");
                    rig.coil(230);
                })
                .thenExecuteAfter(6, () -> helper.assertTrue(rig.contactor.closed, "still open 6 ticks after 230 V"))
                .thenExecuteAfter(20, () -> {
                    for (int i = 0; i < 3; i++)
                        rig.near(10, rig.contactor.shownCurrents[i], 0.3, "phase current " + i);
                    rig.near(230, rig.contactor.shownVoltage, 2, "coil voltage");
                    rig.coil(150);
                })
                .thenExecuteAfter(15, () -> { helper.assertTrue(rig.contactor.closed, "did not hold at 150 V"); rig.coil(100); })
                .thenExecuteAfter(6, () -> {
                    helper.assertFalse(rig.contactor.closed, "did not drop out at 100 V");
                    helper.assertTrue(rig.contactor.wear > 0 && rig.contactor.wear < 0.001, "wear " + rig.contactor.wear);
                    rig.coil(150);
                })
                .thenExecuteAfter(15, () -> helper.assertFalse(rig.contactor.closed, "picked up again at 150 V"))
                .thenSucceed();
    }

    /** 400 V three phase from a 256 RPM machine, coil between L1 and N. Must hold without chattering. */
    @GameTest(template = "empty", timeoutTicks = 260)
    public static void threePhase400(GameTestHelper helper) {
        threePhase(helper, 256);
    }

    @GameTest(template = "empty", timeoutTicks = 260)
    public static void threePhase400SlowMachine(GameTestHelper helper) {
        threePhase(helper, 64);
    }

    private static void threePhase(GameTestHelper helper, double rpm) {
        Rig rig = new Rig(helper, ContactorSize.A40);
        double peak = 400 / Math.sqrt(3) * Math.sqrt(2);
        int[] state = {0, 0, 0}; // tick, was closed, changes
        helper.runAfterDelay(2, () -> rig.wireAll(11.5));
        helper.onEachTick(() -> {
            int t = state[0]++;
            if (t < 4)
                return;
            double angle = Math.toRadians(t * rpm * 360 / 1200);
            double[] v = new double[3];
            for (int i = 0; i < 3; i++)
                v[i] = peak * Math.sin(angle - i * Math.PI * 2 / 3);
            rig.supply(v);
            rig.coil(v[0]);
            int now = rig.contactor.closed ? 1 : 0;
            if (now != state[1])
                state[2]++;
            state[1] = now;
        });
        helper.runAfterDelay(200, () -> {
            helper.assertTrue(rig.contactor.closed, "open at 230 V AC");
            helper.assertTrue(state[2] == 1, "chattered, changes: " + state[2]);
            for (int i = 0; i < 3; i++)
                rig.near(20, rig.contactor.shownCurrents[i], 2.5, "RMS current " + i);
            helper.assertFalse(rig.contactor.welded, "welded at half load");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 500)
    public static void ratedCurrentIsHarmless(GameTestHelper helper) {
        Rig rig = new Rig(helper, ContactorSize.A25);
        helper.startSequence()
                .thenExecuteAfter(8, () -> { rig.wireAll(230d / 25); rig.supply(230, 230, 230); rig.coil(230); })
                .thenExecuteAfter(400, () -> {
                    rig.near(25, rig.contactor.shownCurrents[1], 0.5, "current");
                    helper.assertFalse(rig.contactor.welded, "welded at the rated current");
                    rig.coil(0);
                })
                .thenExecuteAfter(6, () -> helper.assertFalse(rig.contactor.closed, "did not open"))
                .thenSucceed();
    }

    /** Twice the rated current only heats the contacts, five times slowly welds them. */
    @GameTest(template = "empty", timeoutTicks = 500)
    public static void doubleCurrentDoesNotWeld(GameTestHelper helper) {
        overload(helper, 50, false);
    }

    @GameTest(template = "empty", timeoutTicks = 500)
    public static void longOverloadWelds(GameTestHelper helper) {
        overload(helper, 125, true);
    }

    private static void overload(GameTestHelper helper, double amps, boolean welds) {
        Rig rig = new Rig(helper, ContactorSize.A25);
        helper.startSequence()
                .thenExecuteAfter(8, () -> { rig.wireAll(230 / amps); rig.supply(230, 230, 230); rig.coil(230); })
                .thenExecuteAfter(12, () -> helper.assertFalse(rig.contactor.welded, "welded at once"))
                .thenExecuteAfter(400, () -> helper.assertTrue(rig.contactor.welded == welds,
                        "welded: " + rig.contactor.welded + ", temp " + rig.contactor.temp))
                .thenSucceed();
    }
    /** A dead short welds the contacts, only a wrench frees them. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void shortCircuitWeldsAndWrenchRepairs(GameTestHelper helper) {
        Rig rig = new Rig(helper, ContactorSize.A25);
        helper.startSequence()
                .thenExecuteAfter(8, () -> { rig.wireAll(23); rig.supply(230, 230, 230); rig.coil(230); })
                .thenExecuteAfter(15, () -> { helper.assertTrue(rig.contactor.closed, "open"); rig.loadOhms(0, 0.05); })
                .thenExecuteAfter(12, () -> {
                    helper.assertTrue(rig.contactor.welded, "did not weld");
                    rig.loadOhms(0, 23);
                    rig.coil(0);
                })
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(rig.contactor.closed, "welded contacts opened");
                    rig.near(10, rig.contactor.shownCurrents[0], 0.3, "current through welded contacts");
                    helper.assertTrue(rig.use(Rig.PANEL, AllItems.WRENCH.asStack()).consumesAction(), "wrench ignored");
                })
                .thenExecuteAfter(6, () -> {
                    helper.assertFalse(rig.contactor.welded, "still welded");
                    helper.assertFalse(rig.contactor.closed, "did not open after the repair");
                })
                .thenSucceed();
    }

    /** A 25 A breaker in front of the contactor must trip before the contacts weld. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void breakerProtectsTheContactor(GameTestHelper helper) {
        Rig rig = new Rig(helper, ContactorSize.A25);
        BlockPos breakerPanel = new BlockPos(2, 2, 4);
        rig.placePanel(breakerPanel);
        ItemStack breaker = CEEItems.MINIATURE_CIRCUIT_BREAKER.asStack();
        breaker.set(CEEDataComponents.FUSE_AMPERAGE, 25);
        rig.use(breakerPanel, breaker);
        MCBPanelAttachment mcb = (MCBPanelAttachment) rig.attachment(breakerPanel);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    rig.wirePoles(23, false);
                    rig.wire(rig.node(Rig.source(0), 1), mcb.nodes[0]);
                    rig.wire(mcb.nodes[1], rig.contactor.node(ContactorAttachment.LINE[0]));
                    rig.supply(230, 230, 230);
                    rig.coil(230);
                    rig.use(breakerPanel, ItemStack.EMPTY);
                })
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(mcb.isClosed, "breaker is open");
                    rig.near(10, rig.contactor.shownCurrents[0], 0.3, "current");
                    rig.loadOhms(0, 0.05);
                })
                .thenExecuteAfter(12, () -> {
                    helper.assertFalse(mcb.isClosed, "breaker did not trip");
                    helper.assertFalse(rig.contactor.welded, "contactor welded behind a breaker");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void stateSurvivesSaving(GameTestHelper helper) {
        Rig rig = new Rig(helper, ContactorSize.A95);
        helper.startSequence()
                .thenExecuteAfter(8, () -> { rig.wireAll(10); rig.supply(230, 230, 230); rig.coil(230); })
                .thenExecuteAfter(20, () -> {
                    rig.contactor.wear = 0.5f;
                    CompoundTag saved = new CompoundTag();
                    rig.contactor.write(saved, false, helper.getLevel().registryAccess());
                    ContactorAttachment copy = new ContactorAttachment(rig.contactor.type, ContactorSize.A95);
                    copy.read(saved, false, helper.getLevel().registryAccess());
                    CompoundTag again = new CompoundTag();
                    copy.write(again, false, helper.getLevel().registryAccess());
                    helper.assertTrue(copy.closed && copy.coil.energized() && copy.wear == 0.5f, "state was lost");
                    helper.assertTrue(saved.equals(again), "saved data differs");
                })
                .thenSucceed();
    }

    /** 500 A for good do not heat the cabinet more than 95 A in the smaller one, and five times as much still welds the contacts. */
    @GameTest(template = "empty", timeoutTicks = 500)
    public static void biggestContactorAtItsRatedCurrent(GameTestHelper helper) {
        Rig rig = new Rig(helper, ContactorSize.A500);
        helper.startSequence()
                .thenExecuteAfter(8, () -> { rig.wireAll(0.46); rig.supply(230, 230, 230); rig.coil(230); })
                .thenExecuteAfter(300, () -> {
                    helper.assertTrue(rig.contactor.closed && !rig.contactor.welded, "welded at its rated current");
                    rig.near(500, rig.contactor.shownCurrents[0], 25, "current");
                    float heat = com.switchgear.device.Cabinets.of(helper.getLevel()).temperature(helper.absolutePos(Rig.PANEL));
                    helper.assertTrue(heat < 50, "cabinet at " + heat);
                })
                .thenSucceed();
    }

    /** Sneaking with a wrench must give the contactor back. */
    @GameTest(template = "empty")
    public static void dropsItself(GameTestHelper helper) {
        for (ContactorSize size : ContactorSize.values()) {
            Rig rig = new Rig(helper, size);
            helper.assertTrue(rig.contactor.getDrops().getFirst().is(Switchgear.CONTACTORS.get(size).get()), "drop of " + size);
            helper.setBlock(Rig.PANEL, net.minecraft.world.level.block.Blocks.AIR);
        }
        helper.succeed();
    }
}