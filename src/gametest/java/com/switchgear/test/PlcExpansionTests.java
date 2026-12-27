package com.switchgear.test;

import com.switchgear.plc.PlcDevice;
import com.switchgear.plc.PlcException;
import com.switchgear.plc.PlcExpansionDevice;
import com.switchgear.plc.PlcProgram;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TestMod.FIRST)
@PrefixGameTestTemplate(false)
public class PlcExpansionTests {
    private static final BlockPos S1 = Rig.source(0);
    private static final BlockPos S2 = Rig.source(1);
    private static final BlockPos R1 = Rig.load(0);
    /** Seen from the front, the next panel to the right has a smaller x. */
    private static final BlockPos PLC = new BlockPos(6, 3, 4);

    /** An input of the second module, below the first one, switches an output of the first one. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void modulesExtendThePlc(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.battery(S2);
        kit.resistor(R1);
        PlcDevice plc = kit.panel(PLC, "plc");
        PlcExpansionDevice first = kit.panel(PLC.west(), "plc_expansion");
        PlcExpansionDevice second = kit.panel(PLC.west().below(), "plc_expansion");
        PlcExpansionDevice third = kit.panel(PLC.west().below().west(), "plc_expansion");
        plc.setSource("Q4 = I7 AND NOT I1\nQ1 = Q4\nQ9 = I9");
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(S1, 24);
                    kit.volts(S2, 0);
                    kit.ohms(R1, 24);
                    for (var device : new com.switchgear.ThreePoleAttachment[]{plc, first, second}) {
                        kit.wire(kit.plus(S1), device.node(PlcDevice.L));
                        kit.wire(kit.minus(S1), device.node(PlcDevice.M));
                    }
                    kit.wire(kit.minus(S2), kit.minus(S1));
                    kit.wire(kit.plus(S2), second.node(PlcDevice.INPUTS[0]));
                    kit.wire(first.node(PlcDevice.OUTPUTS[0]), kit.node(R1, 0));
                    kit.wire(kit.node(R1, 1), kit.minus(S1));
                })
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(plc.modules == 2 && first.number == 1 && second.number == 2 && third.number == 0,
                            plc.modules + " modules: " + first.number + " " + second.number + " " + third.number);
                    kit.near(0, kit.voltage(R1), 0.5, "Q4 without I7");
                    kit.volts(S2, 24);
                })
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(second.inputs[0] && first.output(0) && plc.output(0), "I7 does not switch Q4");
                    kit.near(24, kit.voltage(R1), 0.5, "Q4 with I7");
                    // Without its PLC a module switches everything off.
                    helper.setBlock(PLC, Blocks.AIR);
                })
                .thenExecuteAfter(15, () -> {
                    helper.assertTrue(first.number == 0 && !first.output(0), "goes on without a PLC");
                    kit.near(0, kit.voltage(R1), 0.5, "Q4 without a PLC");
                })
                .thenSucceed();
    }

    /** Programs from before must go on running after the update, with their outputs on. */
    @GameTest(template = "empty")
    public static void oldStatesAreStillRead(GameTestHelper helper) throws PlcException {
        PlcProgram.State state = new PlcProgram.State();
        PlcProgram program = PlcProgram.compile("Q2 = I1 OR Q2\nM3 = Q2\nT1 = TON(Q2, 5)\nM1 = RISE(I1)");
        state.inputs[0] = true;
        for (int i = 0; i < 30; i++)
            program.run(state);
        int[] now = state.pack();
        // The outputs follow the number of edges. Six of them did not exist.
        int[] old = new int[now.length - 6];
        System.arraycopy(now, 0, old, 0, 4);
        System.arraycopy(now, 10, old, 4, now.length - 10);
        PlcProgram.State read = new PlcProgram.State();
        read.unpack(old);
        helper.assertTrue(read.outputs[1] && java.util.Arrays.equals(read.pack(), now), "an old state is lost");
        read = new PlcProgram.State();
        read.unpack(now);
        helper.assertTrue(java.util.Arrays.equals(read.pack(), now), "a new state is lost");
        helper.succeed();
    }
}