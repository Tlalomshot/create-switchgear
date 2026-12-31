package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsBehaviour.ValueSettings;
import com.switchgear.Switchgear;
import com.switchgear.device.WaveReader;
import com.switchgear.source.ThreePhaseSourceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What the meters of Electro Energetics show of the creative three phase source. */
@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class WaveTests {
    private static final BlockPos SOURCE = new BlockPos(2, 1, 2), METER = new BlockPos(5, 2, 4);

    private static double[] samples(int count, double hertz, double tick, double volts, double harmonics, double dc) {
        double[] v = new double[count];
        for (int i = 0; i < count; i++) {
            double angle = 2 * Math.PI * hertz * (tick + i / (double) count) / 20 + 0.4;
            v[i] = volts * Math.sqrt(2) * (Math.sin(angle) + harmonics * Math.sin(5 * angle)) + dc;
        }
        return v;
    }

    /** The client does not get every tick, so there are gaps. */
    @GameTest(template = "empty")
    public static void everyFrequencyIsRead(GameTestHelper helper) {
        for (int count : new int[]{8, 16, 32})
            for (int hertz = 5; hertz <= 60; hertz++)
                for (int gap = 1; gap <= 3; gap++) {
                    WaveReader wave = new WaveReader();
                    for (int tick = 0; tick < 60; tick += gap) {
                        helper.assertTrue(wave.add(samples(count, hertz, tick, 231, 0, 0)), hertz + " Hz is not AC");
                        helper.assertTrue(Math.abs(wave.hertz() - hertz) < 0.01 && Math.abs(wave.volts() - 231) < 0.1, hertz + " Hz, 231 V is read as " + wave.hertz() + " Hz, " + wave.volts() + " V");
                    }
                    for (int tick = 0; tick < 20; tick++)
                        wave.add(samples(count, 20, tick, 115, 0, 0));
                    helper.assertTrue(Math.abs(wave.hertz() - 20) < 0.1 && Math.abs(wave.volts() - 115) < 0.5, "after a change it is " + wave.hertz() + " Hz, " + wave.volts() + " V");
                }
        WaveReader wave = new WaveReader();
        for (int tick = 0; tick < 60; tick++)
            helper.assertTrue(wave.add(samples(8, 50, tick, 231, 0.05, 0)) && (tick < 10 || Math.abs(wave.hertz() - 50) < 1.5 && Math.abs(wave.volts() - 231) < 5), "with harmonics it is " + wave.hertz() + " Hz, " + wave.volts() + " V");
        helper.assertFalse(new WaveReader().add(samples(8, 0, 0, 0, 0, 24)), "DC is read as AC");
        fewSamples(helper);
        helper.succeed();
    }

    /** With the settings that Electro Energetics comes with there is one sample in a tick, and this mod turns its field slower. */
    private static void fewSamples(GameTestHelper helper) {
        for (int hertz = 5; hertz <= 60; hertz++) {
            WaveReader wave = new WaveReader();
            double step = Math.toRadians(hertz / 0.15625 * 0.3);
            for (int tick = 0; tick < 100; tick++) {
                // Some ticks are missed, and some come twice.
                if (tick % 23 == 7)
                    continue;
                for (int i = 0; i < (tick % 31 == 5 ? 2 : 1); i++) {
                    boolean read = wave.add(new double[]{231 * Math.sqrt(2) * Math.sin(step * tick + 0.4)});
                    if (tick > 40)
                        helper.assertTrue(read && Math.abs(wave.hertz() - hertz) < 2 && Math.abs(wave.volts() - 231) < 12, hertz + " Hz with one sample is read as " + wave.hertz() + " Hz, " + wave.volts() + " V: " + read);
                }
            }
            for (int tick = 0; tick < 12; tick++)
                helper.assertTrue(!wave.add(new double[]{24}) || tick < 10, "DC after AC is read as AC");
        }
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 500)
    public static void metersShowTheSource(GameTestHelper helper) {
        show(helper);
    }

    @GameTest(template = "empty", timeoutTicks = 500)
    public static void metersShowTheSourceWithOneSample(GameTestHelper helper) {
        show(helper);
    }

    private static void show(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        helper.setBlock(METER, CEEBlocks.FREQUENCY_METER.getDefaultState());
        var sequence = helper.startSequence().thenIdle(5).thenExecute(() -> {
            kit.wire(kit.node(SOURCE, 0), kit.node(METER, 0));
            kit.wire(kit.node(SOURCE, 3), kit.node(METER, 1));
        });
        for (int hertz : new int[]{50, 60, 45, 33, 20}) {
            WaveReader wave = new WaveReader();
            sequence = sequence.thenExecute(() -> ((ThreePhaseSourceBlockEntity) helper.getBlockEntity(SOURCE)).frequency.setValueSettings(kit.player, new ValueSettings(0, hertz), false))
                    .thenIdle(25).thenExecuteFor(12, () -> wave.add(InfrastructureSavedData.load(helper.getLevel()).ticker.lastResults.getVoltages(kit.node(SOURCE, 0)))).thenExecuteFor(20, () -> {
                        var results = InfrastructureSavedData.load(helper.getLevel()).ticker.lastResults;
                        helper.assertTrue(wave.add(results.getVoltages(kit.node(SOURCE, 0))), "no AC at " + hertz + " Hz");
                        kit.near(hertz, wave.hertz(), 0.05, "frequency at the terminal");
                        kit.near(230.9, wave.volts(), 0.5, "voltage at the terminal");
                        kit.near(hertz, helper.getBlockEntity(METER).saveWithoutMetadata(helper.getLevel().registryAccess()).getFloat("Frequency"), 0.05, "the frequency meter");
                    });
        }
        sequence.thenSucceed();
    }
}