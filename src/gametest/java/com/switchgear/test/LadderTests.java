package com.switchgear.test;

import com.switchgear.plc.Ladder;
import com.switchgear.plc.Ladder.Contact;
import com.switchgear.plc.Ladder.Output;
import com.switchgear.plc.Ladder.Parallel;
import com.switchgear.plc.Ladder.Rung;
import com.switchgear.plc.Ladder.Words;
import com.switchgear.plc.PlcDevice;
import com.switchgear.plc.PlcException;
import com.switchgear.plc.PlcProgram;
import com.switchgear.plc.PlcTemplate;
import com.switchgear.plc.PlcWatchPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Programs as ladder diagrams. */
@GameTestHolder(TestMod.FIRST)
@PrefixGameTestTemplate(false)
public class LadderTests {
    private static final Words TURKISH = new Words("VE", "VEYA", "DEĞİL");

    private static PlcProgram compile(String text) {
        try {
            return PlcProgram.compile(text);
        } catch (PlcException e) {
            throw new IllegalStateException(e.getMessage() + " in\n" + text, e);
        }
    }

    /** Both have to do the same for a long time with the same random inputs. */
    private static void same(GameTestHelper helper, String a, String b) {
        PlcProgram first = compile(a);
        PlcProgram second = compile(b);
        PlcProgram.State one = new PlcProgram.State();
        PlcProgram.State two = new PlcProgram.State();
        Random random = new Random(7);
        for (int tick = 0; tick < 4000; tick++) {
            for (int i = 0; i < 3; i++)
                if (random.nextInt(12) == 0)
                    one.inputs[i] = two.inputs[i] = random.nextBoolean();
            for (int i = 0; i < 2; i++)
                one.keys[i] = two.keys[i] = random.nextInt(20) == 0;
            first.run(one);
            second.run(two);
            for (char group : new char[]{'Q', 'M', 'T', 'C'})
                for (int i = 1; i <= PlcProgram.size(group); i++)
                    helper.assertTrue(one.get(group, i) == two.get(group, i), group + "" + i + " differs in tick " + tick + ":\n" + a + "\n---\n" + b);
        }
    }

    private static List<Contact> contacts(Rung rung) {
        List<Contact> out = new ArrayList<>();
        Ladder.forEach(rung.logic, out::add);
        return out;
    }

    @GameTest(template = "empty")
    public static void laddersDoTheSameAsTheText(GameTestHelper helper) {
        List<String> programs = new ArrayList<>(List.of(PlcDevice.EXAMPLE,
                "Q1 = NOT (I1 AND (I2 OR NOT I3)) XOR I2",
                "Q2 = RISE(I1) XOR Q2\nM1 = NOT FALL(I2) AND (I1 OR 1)\nQ1 = 1",
                "T1 = TP((I1 OR I2) AND !I3, 0.75)\nC2 = CTU(T1 AND NOT Q1, I2 | I3 & I1, 4)\nQ1 = C2 ^ T1"));
        for (PlcTemplate template : PlcTemplate.values())
            programs.add(template.text(key -> key.endsWith("and") ? "VE" : key.endsWith("or") ? "VEYA" : key.endsWith("not") ? "DEĞİL" : "x"));
        for (String program : programs) {
            Ladder ladder = Ladder.read(program);
            helper.assertTrue(ladder.text(TURKISH).equals(program), "changed by reading:\n" + program + "\n---\n" + ladder.text(TURKISH));
            for (Rung rung : ladder.rungs) {
                helper.assertFalse(rung.isText(), "not a ladder: " + program);
                rung.changed();
            }
            for (Words words : new Words[]{TURKISH, Words.ENGLISH}) {
                String text = ladder.text(words);
                same(helper, program, text);
                // Written once, it stays like that.
                Ladder again = Ladder.read(text);
                again.rungs.forEach(Rung::changed);
                helper.assertTrue(again.text(words).equals(text), "not stable:\n" + text + "\n---\n" + again.text(words));
            }
        }
        // What does not fit into a ladder is kept as text, also between others and if it is wrong.
        String odd = "Q1 = I1  # one\n\nQ2 = RISE(I1 AND I2)\nQ3 = = I2\nM1 = 0\n# end";
        Ladder ladder = Ladder.read(odd);
        helper.assertTrue(ladder.rungs.stream().map(Rung::isText).toList().equals(List.of(false, true, true, true)), "text rungs");
        ladder.rungs.getFirst().changed();
        helper.assertTrue(ladder.text(Words.ENGLISH).equals(odd), "odd lines: " + ladder.text(Words.ENGLISH));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void laddersCanBeBuilt(GameTestHelper helper) {
        Ladder ladder = Ladder.read("");
        Rung rung = ladder.add(Output.COIL);
        text(helper, ladder, "Q1 = I1\n");
        Contact start = contacts(rung).getFirst();
        Contact stop = new Contact('I', ladder.unused('I'));
        stop.negated = true;
        Ladder.insert(rung, start, true, stop);
        Contact seal = new Contact('Q', 1);
        helper.assertTrue(Ladder.branch(rung, start, start, seal), "no branch");
        text(helper, ladder, "Q1 = (I1 OR Q1) AND NOT I2\n");
        // Another one next to it, then one around everything, from right to left.
        Contact third = new Contact('H', 1);
        Ladder.branch(rung, seal, seal, third);
        text(helper, ladder, "Q1 = (I1 OR Q1 OR H1) AND NOT I2\n");
        Contact manual = new Contact('M', 1);
        Ladder.branch(rung, stop, start, manual);
        text(helper, ladder, "Q1 = ((I1 OR Q1 OR H1) AND NOT I2) OR M1\n");
        Contact both = new Contact('M', 2);
        Ladder.insert(rung, seal, false, both);
        text(helper, ladder, "Q1 = ((I1 OR (M2 AND Q1) OR H1) AND NOT I2) OR M1\n");
        // And back again.
        Ladder.remove(rung, both);
        Ladder.remove(rung, manual);
        Ladder.remove(rung, third);
        text(helper, ladder, "Q1 = (I1 OR Q1) AND NOT I2\n");
        Ladder.remove(rung, start);
        text(helper, ladder, "Q1 = Q1 AND NOT I2\n");
        Ladder.remove(rung, seal);
        Ladder.remove(rung, stop);
        text(helper, ladder, "Q1 = 1\n");
        helper.assertTrue(rung.logic.parts.stream().noneMatch(node -> node instanceof Parallel), "empty branches are left");

        Rung timer = ladder.add(Output.TON);
        timer.limit = 2.5;
        ladder.add(Output.CTU);
        text(helper, ladder, "Q1 = 1\nT1 = TON(I1, 2.5)\nC1 = CTU(I2, I3, 5)\n");
        ladder.setOutput(timer, Output.TOF);
        helper.assertTrue(timer.limit == 2.5 && timer.number == 1, "the time is lost");
        Rung second = ladder.add(Output.COIL);
        helper.assertTrue(second.address().equals("Q2") && ladder.doubleOutput() == null, "the second coil is " + second.address());
        second.number = 1;
        second.changed();
        helper.assertTrue("Q1".equals(ladder.doubleOutput()), "two of Q1");
        ladder.move(second, -3);
        helper.assertTrue(ladder.rungs.getFirst() == second, "not moved");
        compile(ladder.text(Words.ENGLISH));
        helper.succeed();
    }

    private static void text(GameTestHelper helper, Ladder ladder, String expected) {
        String text = ladder.text(Words.ENGLISH);
        helper.assertTrue(text.equals(expected), "expected\n" + expected + "but it is\n" + text);
        helper.assertTrue(Ladder.read(text).text(Words.ENGLISH).equals(text), "not read back");
    }

    @GameTest(template = "empty")
    public static void laddersHaveNames(GameTestHelper helper) {
        Ladder ladder = Ladder.read("# Pump\n# I1: START, I2: STOP\nQ1 = (I1 OR Q1) AND I2  # Q1: PUMP\nQ2 = I3");
        Rung first = ladder.rungs.getFirst();
        helper.assertTrue(first.title().equals("Pump") && ladder.rungs.get(1).title().isEmpty(), "titles");
        helper.assertTrue(ladder.name("I1").equals("START") && ladder.name("I2").equals("STOP") && ladder.name("Q1").equals("PUMP") && ladder.name("I3").isEmpty(), "names");
        ladder.setName("I1", "GO, now: # ");
        ladder.setName("I3", "LEVEL");
        ladder.setName("Q1", "MOTOR");
        first.setTitle("Water");
        ladder.rungs.get(1).setTitle("Lamp");
        text(helper, ladder, "# Water\n# I1: GO  now, I2: STOP\n# I3: LEVEL\nQ1 = (I1 OR Q1) AND I2  # Q1: MOTOR\n# Lamp\nQ2 = I3");
        ladder.setName("I1", "");
        ladder.setName("I2", "");
        first.setTitle("");
        text(helper, ladder, "# I3: LEVEL\nQ1 = (I1 OR Q1) AND I2  # Q1: MOTOR\n# Lamp\nQ2 = I3");
        ladder.remove(first);
        helper.assertTrue(ladder.name("I3").equals("LEVEL"), "the name went with the rung");
        helper.succeed();
    }

    /** The window asks for the values while it is open. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void laddersSeeTheRunningProgram(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos supply = new BlockPos(1, 1, 5);
        kit.battery(supply);
        PlcDevice plc = kit.panel(Kit.A, "plc");
        BlockPos pos = helper.absolutePos(Kit.A);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(supply, 24);
                    kit.wire(kit.plus(supply), plc.node(PlcDevice.L));
                    kit.wire(kit.minus(supply), plc.node(PlcDevice.M));
                    plc.setSource("T1 = TON(NOT I1, 100)\nQ2 = NOT I1\nM3 = Q2");
                    kit.player.setPos(pos.getX() + 100, pos.getY(), pos.getZ());
                    helper.assertTrue(new PlcWatchPayload(pos).answer(kit.player) == null, "seen from 100 blocks away");
                    kit.player.setPos(pos.getX(), pos.getY(), pos.getZ() - 1.5);
                })
                .thenExecuteAfter(30, () -> {
                    var answer = new PlcWatchPayload(pos).answer(kit.player);
                    helper.assertTrue(answer != null && answer.powered(), "no answer");
                    PlcProgram.State shown = new PlcProgram.State();
                    shown.showLive(answer.values());
                    helper.assertTrue(shown.get('Q', 2) && shown.get('M', 3) && !shown.get('Q', 1) && !shown.get('T', 1), "wrong values");
                    helper.assertTrue(shown.ticks(1) > 5 && shown.ticks(1) < 40, "timer at " + shown.ticks(1));
                })
                .thenSucceed();
    }
}
