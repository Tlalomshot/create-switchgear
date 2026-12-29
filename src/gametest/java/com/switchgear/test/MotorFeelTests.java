package com.switchgear.test;

import com.mojang.logging.LogUtils;
import com.switchgear.Switchgear;
import com.switchgear.motor.MotorBlockEntity;
import com.switchgear.motor.MotorKind;
import com.switchgear.motor.MotorWave;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What the client needs for the sound of a motor and for its shaking. */
@GameTestHolder(TestMod.MICRO)
@PrefixGameTestTemplate(false)
public class MotorFeelTests {
    private static final BlockPos SOURCE = new BlockPos(1, 1, 1);
    private static final BlockPos GOOD = new BlockPos(3, 1, 5);
    private static final BlockPos TWO_PHASES = new BlockPos(6, 1, 5);

    private static MotorBlockEntity be(GameTestHelper helper, BlockPos pos) {
        return (MotorBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
    }

    /** The loops have no click at the seam, do not clip, and are not silent. */
    @GameTest(template = "empty", batch = "microticks")
    public static void motorSoundsLoop(GameTestHelper helper) {
        for (MotorWave wave : MotorWave.values()) {
            float[] samples = wave.samples();
            double step = 0, highest = 0, square = 0, sum = 0;
            for (int i = 1; i < samples.length; i++) {
                step = Math.max(step, Math.abs(samples[i] - samples[i - 1]));
                highest = Math.max(highest, Math.abs(samples[i]));
                square += samples[i] * samples[i] / samples.length;
                sum += samples[i] / samples.length;
            }
            double seam = Math.abs(samples[0] - samples[samples.length - 1]);
            LogUtils.getLogger().info("[feel] {}: seam {}, biggest step {}, highest {}, rms {}, middle {}", wave, seam, step, highest, Math.sqrt(square), sum);
            helper.assertTrue(seam <= step, wave + " clicks: " + seam);
            helper.assertTrue(highest <= 0.91 && highest > 0.85 && Math.sqrt(square) > (wave.loops() ? 0.1 : 0.05) && Math.abs(sum) < 0.02, wave + " is not a good loop");
        }
        // The whine climbs without a gap while the motor starts, and nothing whines while it stands.
        for (double watts : new double[]{370, 7500, 315_000}) {
        double before = 0;
        for (double speed = 0.12; speed <= 1; speed += 0.01) {
            double low = MotorWave.LOW_WHINE.volume(watts, 4, speed, 1), high = MotorWave.WHINE.volume(watts, 4, speed, 1);
            helper.assertTrue(low + high > 0.1, "no whine at " + speed);
            // As parts of the full speed, both loops have to sound the same where one takes over from the other.
            double lowTone = MotorWave.LOW_WHINE.pitch(watts, 1, speed) * 0.15, highTone = MotorWave.WHINE.pitch(watts, 1, speed) * 0.5;
            double tone = low > high ? lowTone : highTone;
            helper.assertTrue(tone > before, "the whine does not climb at " + speed);
            if (low > 0 && high > 0)
                helper.assertTrue(Math.abs(lowTone - highTone) < 1e-6, "two whines at " + speed + ": " + lowTone + ", " + highTone);
            before = tone;
        }
        }
        helper.assertTrue(MotorWave.LOW_WHINE.volume(7500, 4, 0, 1) == 0 && MotorWave.WHINE.volume(7500, 4, 0, 1) == 0, "whines while it stands");
        helper.assertTrue(MotorWave.FAN.pitch(1500, 1, 1) > MotorWave.FAN.pitch(160_000, 1, 1), "big motors are not deeper");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 400)
    public static void motorsStrainWhenTheyStart(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        kit.motor(GOOD, MotorKind.KW_50);
        kit.motor(TWO_PHASES, MotorKind.KW_10);
        double[] peak = {0};
        helper.onEachTick(() -> peak[0] = Math.max(peak[0], be(helper, GOOD).strain()));
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    helper.assertTrue(be(helper, GOOD).strain() == 0 && be(helper, GOOD).humming() == 0, "sounds without power");
                    for (int i = 0; i < 3; i++)
                        kit.wire(kit.node(SOURCE, i), kit.node(GOOD, i));
                    for (int i = 0; i < 2; i++)
                        kit.wire(kit.node(SOURCE, i), kit.node(TWO_PHASES, i));
                })
                .thenExecuteAfter(150, () -> {
                    LogUtils.getLogger().info("[feel] strain {} at the start, {} later, {} with two phases", peak[0], be(helper, GOOD).strain(), be(helper, TWO_PHASES).strain());
                    helper.assertTrue(peak[0] > 0.8, "strain at the start " + peak[0]);
                    kit.near(0, be(helper, GOOD).strain(), 0.01, "strain at full speed");
                    helper.assertTrue(be(helper, GOOD).humming() > 0.1, "no hum");
                    kit.near(1, be(helper, GOOD).frequency(), 0.05, "frequency");
                    helper.assertTrue(be(helper, TWO_PHASES).strain() > 0.5, "strain with two phases " + be(helper, TWO_PHASES).strain());
                })
                .thenSucceed();
    }
}
