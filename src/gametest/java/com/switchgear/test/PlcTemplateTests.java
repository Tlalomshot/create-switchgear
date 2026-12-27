package com.switchgear.test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.switchgear.Switchgear;
import com.switchgear.plc.PlcDevice;
import com.switchgear.plc.PlcException;
import com.switchgear.plc.PlcProgram;
import com.switchgear.plc.PlcTemplate;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** The programs to choose from, in both languages. */
@GameTestHolder(TestMod.FIRST)
@PrefixGameTestTemplate(false)
public class PlcTemplateTests {
    private static final String[] LANGUAGES = {"tr_tr", "en_us"};

    /** Runs a program without a world around it. */
    private record Runner(GameTestHelper helper, String name, PlcProgram program, PlcProgram.State state) {
        Runner in(boolean... inputs) {
            System.arraycopy(inputs, 0, state.inputs, 0, inputs.length);
            return this;
        }

        Runner keys(boolean... keys) {
            System.arraycopy(keys, 0, state.keys, 0, keys.length);
            return this;
        }

        Runner run(double seconds) {
            for (int i = 0; i < Math.max(1, Math.round(seconds * 20)); i++) {
                program.run(state);
                if (name.contains("STAR_DELTA"))
                    helper.assertFalse(state.outputs[1] && state.outputs[2], "star and delta together");
                if (name.contains("REVERSING"))
                    helper.assertFalse(state.outputs[0] && state.outputs[1], "both directions together");
            }
            return this;
        }

        Runner out(String when, boolean... outputs) {
            for (int i = 0; i < outputs.length; i++)
                helper.assertTrue(state.outputs[i] == outputs[i], name + " " + when + ": Q" + (i + 1) + " is " + state.outputs[i]);
            return this;
        }
    }

    private static Runner runner(GameTestHelper helper, PlcTemplate template, String language) {
        try (var in = new InputStreamReader(Switchgear.class.getResourceAsStream("/assets/switchgear/lang/" + language + ".json"), StandardCharsets.UTF_8)) {
            JsonObject lang = JsonParser.parseReader(in).getAsJsonObject();
            String text = template.text(key -> {
                helper.assertTrue(lang.has(key), language + " has no " + key);
                return lang.get(key).getAsString();
            });
            helper.assertTrue(lang.has(template.descriptionKey()), language + " has no " + template.descriptionKey());
            helper.assertTrue(text.length() < PlcProgram.MAX_LENGTH, template + " is too long");
            // Every terminal of the program is explained.
            for (String terminal : new String[]{"I1", "I2", "I3", "Q1", "Q2", "Q3", "H1", "H2"}) {
                boolean used = text.lines().filter(l -> !l.startsWith("#")).anyMatch(l -> l.contains(terminal));
                helper.assertTrue(used == text.lines().anyMatch(l -> l.startsWith("# " + terminal + ":")), template + " " + language + " wiring of " + terminal);
            }
            return new Runner(helper, template + " " + language, PlcProgram.compile(text), new PlcProgram.State());
        } catch (IOException | PlcException e) {
            throw new IllegalStateException(template + " " + language + ": " + e.getMessage(), e);
        }
    }

    @GameTest(template = "empty")
    public static void templatesDoWhatTheySay(GameTestHelper helper) {
        for (String language : LANGUAGES) {
            // The stop button is closed, so its input is on until it is pressed.
            runner(helper, PlcTemplate.START_STOP, language).in(false, true).run(1).out("before", false)
                    .in(true, true).run(1).in(false, true).run(1).out("started", true)
                    .in(false, false).run(0).in(false, true).run(1).out("stopped", false);
            runner(helper, PlcTemplate.DELAYED, language).in(true, true).run(0.1).in(false, true).run(4).out("after 4 s", true, false)
                    .run(1.5).out("after 5.5 s", true, true).in(false, false).run(0).out("stopped", false, false);
            runner(helper, PlcTemplate.RUN_ON, language).in(true, true).run(1).out("started", true, true)
                    .in(false, false).run(9).out("9 s after", false, true).run(1.5).out("10.5 s after", false, false);
            runner(helper, PlcTemplate.REVERSING, language).in(true, false, true).run(1).out("forward", true, false)
                    .in(false, true, true).run(1).out("backward without stop", true, false)
                    .in(false, false, false).run(1).in(false, true, true).run(1).out("backward", false, true);
            runner(helper, PlcTemplate.STAR_DELTA, language).in(true, true).run(1).in(false, true).out("star", true, true, false)
                    .run(3.1).out("between", true, false, false).run(1).out("delta", true, false, true)
                    .in(false, false).run(0).out("stopped", false, false, false);
            runner(helper, PlcTemplate.ONE_BUTTON, language).in(true).run(1).out("first press", true).in(false).run(1).out("released", true)
                    .in(true).run(1).out("second press", false);
            runner(helper, PlcTemplate.MANUAL_AUTO, language).in(true, false, false).run(1).out("manual", true)
                    .in(false, false, true).run(1).out("off", false).in(false, true, false).run(1).out("automatic, no signal", false)
                    .in(false, true, true).run(1).out("automatic with signal", true);
            // Lower and upper float switch, on under water.
            runner(helper, PlcTemplate.TANK, language).in(false, false).run(1).out("empty", true).in(true, false).run(1).out("filling", true)
                    .in(true, true).run(1).out("full", false).in(true, false).run(1).out("draining", false).in(false, false).run(1).out("empty again", true);
            runner(helper, PlcTemplate.OPERATOR, language).run(1).out("before", false).keys(true).run(0.5).keys(false).run(1).out("started", true)
                    .keys(false, true).run(0.5).keys(false, false).run(1).out("stopped", false);
            Runner batch = runner(helper, PlcTemplate.BATCH, language);
            for (int round = 0; round < 2; round++) {
                batch.keys(true).run(0.5).keys(false).run(0);
                for (int i = 0; i < 10; i++)
                    batch.out("round " + round + " after " + i, true).in(true).run(0.2).in(false).run(0.2);
                batch.out("round " + round + " after 10", false);
            }
            Runner counter = runner(helper, PlcTemplate.COUNTER, language);
            for (int i = 0; i < 5; i++)
                counter.out("after " + i, false).in(true, false).run(0.2).in(false, false).run(0.2);
            counter.out("after 5", true).in(false, true).run(0).out("reset", false);
            Runner blinker = runner(helper, PlcTemplate.BLINKER, language).in(true);
            int changes = 0;
            for (int i = 0; i < 200; i++) {
                boolean before = blinker.state.outputs[0];
                blinker.run(0);
                changes += before != blinker.state.outputs[0] ? 1 : 0;
            }
            helper.assertTrue(changes >= 16 && changes <= 20, "the blinker changes " + changes + " times in 10 s");
            blinker.in(false).run(1).out("off", false);
            Runner light = runner(helper, PlcTemplate.TRAFFIC_LIGHT, language);
            for (int round = 0; round < 3; round++)
                light.run(2).out("red", true, false, false).run(3.5).out("yellow", false, true, false).run(2).out("green", false, false, true).run(3.6);
        }
        try {
            PlcProgram.compile(PlcDevice.EXAMPLE);
        } catch (PlcException e) {
            helper.fail("the example does not compile: " + e.getMessage());
        }
        helper.succeed();
    }
}
