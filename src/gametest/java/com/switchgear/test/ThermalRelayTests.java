package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.contactor.ContactorSize;
import com.switchgear.thermal.ThermalRelayAttachment;
import com.switchgear.thermal.ThermalRelayAttachment.Trip;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TestMod.FIRST)
@PrefixGameTestTemplate(false)
public class ThermalRelayTests {

    private static Rig running(GameTestHelper helper, int setting, double amps) {
        Rig rig = new Rig(helper, ContactorSize.A95).withRelay(setting);
        helper.runAfterDelay(2, () -> { rig.wireAll(230 / amps); rig.supply(230, 230, 230); rig.coil(230); });
        return rig;
    }

    /** Checks that the relay trips within a range of ticks and that the contactor lets go. */
    private static void tripsBetween(GameTestHelper helper, Rig rig, Trip reason, int min, int max) {
        int[] tick = {0};
        helper.onEachTick(() -> {
            tick[0]++;
            if (rig.relay.trip == Trip.NONE) {
                helper.assertTrue(tick[0] <= max, "no trip, heat " + rig.relay.heat());
                return;
            }
            helper.assertTrue(rig.relay.trip == reason, "tripped by " + rig.relay.trip);
            helper.assertTrue(tick[0] >= min, "tripped after only " + tick[0] + " ticks");
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(rig.relay.trip == reason, "waiting for the trip");
            helper.assertFalse(rig.contactor.closed, "the contactor did not let go");
        });
    }

    @GameTest(template = "empty", timeoutTicks = 520)
    public static void tripsAtOneAndAHalf(GameTestHelper helper) {
        tripsBetween(helper, running(helper, 20, 30), Trip.OVERLOAD, 380, 450);
    }

    @GameTest(template = "empty", timeoutTicks = 260)
    public static void tripsFasterAtDouble(GameTestHelper helper) {
        tripsBetween(helper, running(helper, 20, 40), Trip.OVERLOAD, 170, 230);
    }

    /** The big one is as quick as the small one, but at 400 A. */
    @GameTest(template = "empty", timeoutTicks = 260)
    public static void bigRelayTripsAtDouble(GameTestHelper helper) {
        Rig rig = new Rig(helper, ContactorSize.A500).withBigRelay(200);
        helper.assertTrue(rig.relay.amps() == 200 && rig.relay.combTerminal(0) < 0, "setting " + rig.relay.amps());
        helper.runAfterDelay(2, () -> { rig.wireAll(230 / 400d - 0.0012); rig.supply(230, 230, 230); rig.coil(230); });
        tripsBetween(helper, rig, Trip.OVERLOAD, 160, 240);
    }

    /** Its setting stays on the item, and there is a recipe. */
    @GameTest(template = "empty")
    public static void bigRelayKeepsItsSetting(GameTestHelper helper) {
        Rig rig = new Rig(helper, ContactorSize.A300).withBigRelay(275);
        ItemStack drop = rig.relay.getDrops().getFirst();
        helper.assertTrue(drop.is(com.switchgear.Switchgear.THERMAL_RELAY_BIG.get()) && ThermalRelayAttachment.BIG_SETTINGS[ThermalRelayAttachment.settingOf(drop)] == 275, "drops " + drop);
        helper.assertTrue(Kit.craftable(helper, "thermal_relay_big"), "no recipe");
        helper.assertTrue(ThermalRelayAttachment.BIG_SETTINGS.length == ThermalRelayAttachment.SETTINGS.length, "the dials differ");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 1700)
    public static void ratedCurrentNeverTrips(GameTestHelper helper) {
        Rig rig = running(helper, 25, 25);
        helper.runAfterDelay(1600, () -> {
            helper.assertTrue(rig.relay.trip == Trip.NONE, "tripped at the set current");
            helper.assertTrue(rig.relay.heat() > 0.85, "did not warm up: " + rig.relay.heat());
            rig.near(25, rig.relay.shownCurrents[0], 0.5, "current");
            helper.succeed();
        });
    }

    /** Six times the current for half a second, then normal running. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void motorStartDoesNotTrip(GameTestHelper helper) {
        Rig rig = running(helper, 12, 72);
        helper.startSequence()
                .thenExecuteAfter(15, () -> { for (int i = 0; i < 3; i++) rig.loadOhms(i, 23); })
                .thenExecuteAfter(300, () -> {
                    helper.assertTrue(rig.relay.trip == Trip.NONE, "tripped by " + rig.relay.trip);
                    helper.assertTrue(rig.contactor.closed, "contactor is open");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void phaseLossTrips(GameTestHelper helper) {
        Rig rig = running(helper, 25, 20);
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(rig.relay.trip == Trip.NONE, "tripped with all phases");
            rig.supply(230, 0, 230);
        });
        tripsBetween(helper, rig, Trip.PHASE_LOSS, 30 + ThermalRelayAttachment.PHASE_LOSS_TICKS, 130);
    }

    /** Balanced 400 V three phase must be neither an overload nor a lost phase. */
    @GameTest(template = "empty", timeoutTicks = 500)
    public static void threePhaseRunsNormally(GameTestHelper helper) {
        Rig rig = running(helper, 25, 22);
        int[] tick = {0};
        helper.onEachTick(() -> {
            if (++tick[0] < 4)
                return;
            double[] v = new double[3];
            for (int i = 0; i < 3; i++)
                v[i] = 325 * Math.sin(Math.toRadians(tick[0] * 64 * 0.3) - i * Math.PI * 2 / 3);
            rig.supply(v);
        });
        helper.runAfterDelay(450, () -> {
            helper.assertTrue(rig.relay.trip == Trip.NONE, "tripped by " + rig.relay.trip);
            rig.near(0.77 * 0.5, rig.relay.heat(), 0.1, "heat after three quarters of the time constant");
            helper.succeed();
        });
    }

    /** Stays off until it has cooled down and RESET is pressed, then the contactor comes back. */
    @GameTest(template = "empty", timeoutTicks = 700)
    public static void needsCoolingAndReset(GameTestHelper helper) {
        Rig rig = running(helper, 10, 60);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(rig.relay.trip == Trip.OVERLOAD, "waiting for the trip"))
                .thenExecuteAfter(6, () -> {
                    helper.assertFalse(rig.contactor.closed, "contactor is still closed");
                    for (int i = 0; i < 3; i++)
                        rig.loadOhms(i, 46);
                    rig.pressReset();
                    helper.assertTrue(rig.relay.trip == Trip.OVERLOAD, "reset while hot");
                })
                .thenExecuteAfter(310, () -> {
                    helper.assertFalse(rig.contactor.closed, "restarted by itself");
                    rig.pressReset();
                    helper.assertTrue(rig.relay.trip == Trip.NONE, "did not reset, heat " + rig.relay.heat());
                })
                .thenExecuteAfter(10, () -> helper.assertTrue(rig.contactor.closed, "contactor did not come back"))
                .thenExecuteAfter(100, () -> helper.assertTrue(rig.relay.trip == Trip.NONE, "tripped again"))
                .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void dialChangesTheSetting(GameTestHelper helper) {
        Rig rig = new Rig(helper, ContactorSize.A25).withRelay(25);
        rig.step(Rig.RELAY, 9.7, 6.9, 1);
        helper.assertTrue(rig.relay.amps() == 32, "the slider gave " + rig.relay.amps());
        rig.step(Rig.RELAY, 9.7, 6.9, -2);
        helper.assertTrue(rig.relay.amps() == 20, "back gave " + rig.relay.amps());
        rig.pressReset();
        helper.assertTrue(rig.relay.amps() == 20, "RESET changed the setting");
        rig.step(Rig.RELAY, 9.7, 6.9, 7);
        helper.assertTrue(rig.relay.amps() == 100, "maximum is " + rig.relay.amps());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void settingStaysOnTheItem(GameTestHelper helper) {
        Rig rig = new Rig(helper, ContactorSize.A25).withRelay(63);
        ItemStack drop = rig.relay.getDrops().getFirst();
        helper.assertTrue(drop.is(Switchgear.THERMAL_RELAY.get()), "wrong drop");
        rig.placePanel(new net.minecraft.core.BlockPos(2, 1, 4));
        rig.use(new net.minecraft.core.BlockPos(2, 1, 4), drop);
        helper.assertTrue(((ThermalRelayAttachment) rig.attachment(new net.minecraft.core.BlockPos(2, 1, 4))).amps() == 63, "setting was lost");
        helper.assertTrue(Kit.craftable(helper, "thermal_relay"), "no recipe");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void relayStateSurvivesSaving(GameTestHelper helper) {
        Rig rig = running(helper, 10, 60);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(rig.relay.trip == Trip.OVERLOAD, "waiting for the trip"))
                .thenExecute(() -> {
                    CompoundTag saved = new CompoundTag();
                    rig.relay.write(saved, false, helper.getLevel().registryAccess());
                    ThermalRelayAttachment copy = new ThermalRelayAttachment(rig.relay.type);
                    copy.read(saved, false, helper.getLevel().registryAccess());
                    CompoundTag again = new CompoundTag();
                    copy.write(again, false, helper.getLevel().registryAccess());
                    helper.assertTrue(copy.trip == Trip.OVERLOAD && copy.heat() == rig.relay.heat(), "state was lost");
                    helper.assertTrue(saved.equals(again), "saved data differs");
                })
                .thenSucceed();
    }
}