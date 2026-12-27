package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.device.BreakerDevice;
import com.switchgear.device.McbDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class McbTests {
    private static final BlockPos S1 = Rig.source(0);
    private static final BlockPos R1 = Rig.load(0);
    private static final BlockPos PANEL = new BlockPos(4, 2, 4);

    /** Just below the limit every curve holds for half a second, just above it trips at once. */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void curvesTripAtTheirMultiples(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.resistor(R1);
        McbDevice breaker = kit.panel(PANEL, "mcb_1p");
        var sequence = helper.startSequence().thenExecuteAfter(8, () -> {
            kit.volts(S1, 230);
            kit.ohms(R1, 1_000_000);
            kit.wire(kit.plus(S1), breaker.node(0));
            kit.wire(breaker.node(1), kit.node(R1, 0));
            kit.wire(kit.node(R1, 1), kit.minus(S1));
        });
        for (int c = 0; c < McbDevice.CURVES.length; c++) {
            int curve = c;
            for (double share : new double[]{0.9, 1.1})
                sequence = sequence.thenExecute(() -> {
                    // Cools down in no time, because it is a new one for every curve.
                    breaker.read(new net.minecraft.nbt.CompoundTag(), false, helper.getLevel().registryAccess());
                    breaker.settings[0] = 0;
                    breaker.settings[1] = curve;
                    kit.ohms(R1, 1_000_000);
                    breaker.closed = true;
                }).thenExecuteAfter(12, () -> kit.ohms(R1, 230 / (6 * McbDevice.MULTIPLES[curve] * share) - 0.001))
                        .thenExecuteAfter(5, () -> helper.assertTrue(breaker.tripped == share > 1,
                                McbDevice.CURVES[curve] + "6 at " + share + " times its limit: " + (breaker.tripped ? "tripped" : "holds")));
        }
        sequence.thenSucceed();
    }

    /** 1.2 times the rated current: K trips, the others do not. */
    @GameTest(template = "empty", timeoutTicks = 3000)
    public static void onlyKMindsASmallOverload(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        McbDevice[] breakers = new McbDevice[2];
        for (int i = 0; i < 2; i++) {
            breakers[i] = kit.panel(new BlockPos(3 + 2 * i, 2, 4), "mcb_1p");
            kit.resistor(Rig.load(i));
        }
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(S1, 230);
                    for (int i = 0; i < 2; i++) {
                        breakers[i].settings[1] = i == 0 ? 3 : 1;
                        breakers[i].closed = true;
                        kit.ohms(Rig.load(i), 230 / (16 * 1.2));
                        kit.wire(kit.plus(S1), breakers[i].node(0));
                        kit.wire(breakers[i].node(1), kit.node(Rig.load(i), 0));
                        kit.wire(kit.node(Rig.load(i), 1), kit.minus(S1));
                    }
                })
                .thenWaitUntil(() -> helper.assertTrue(breakers[0].tripped, "waiting for K"))
                .thenExecuteAfter(100, () -> helper.assertFalse(breakers[1].tripped, "C trips too"))
                .thenSucceed();
    }

    /** An overload in L2 alone has to open everything, the neutral too. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void allPolesOpenTogether(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.resistor(R1);
        kit.resistor(Rig.load(1));
        McbDevice breaker = kit.panel(PANEL, "mcb_4p");
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(S1, 230);
                    kit.ohms(R1, 100);
                    kit.ohms(Rig.load(1), 100);
                    // L1 and L2 from the same battery, both back over N.
                    kit.wire(kit.plus(S1), breaker.node(3));
                    kit.wire(kit.plus(S1), breaker.node(2));
                    kit.wire(kit.minus(S1), breaker.node(0));
                    kit.wire(breaker.node(7), kit.node(R1, 0));
                    kit.wire(breaker.node(6), kit.node(Rig.load(1), 0));
                    kit.wire(kit.node(R1, 1), breaker.node(4));
                    kit.wire(kit.node(Rig.load(1), 1), breaker.node(4));
                    breaker.closed = true;
                })
                .thenExecuteAfter(30, () -> {
                    kit.near(2.3, breaker.shown[0], 0.1, "L1");
                    kit.near(2.3, breaker.shown[1], 0.1, "L2");
                    kit.near(0, breaker.shown[2], 0.05, "L3");
                    kit.near(4.6, breaker.shown[3], 0.15, "N");
                    kit.ohms(Rig.load(1), 0.5);
                })
                .thenExecuteAfter(30, () -> {
                    helper.assertTrue(breaker.tripped && !breaker.closed, "holds 460 A");
                    for (int i = 0; i < 4; i++)
                        kit.near(0, breaker.shown[i], 0.05, "current of pole " + i);
                })
                .thenSucceed();
    }

    private static McbDevice insert(Kit kit, double x, ElectricalPanelSlot slot, String id) {
        BlockPos abs = kit.helper.absolutePos(PANEL);
        ItemStack stack = Switchgear.DEVICES.get(id).toStack();
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        kit.helper.getLevel().getBlockState(abs).useItemOn(stack, kit.helper.getLevel(), kit.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atLowerCornerOf(abs).add(x / 16, 0.5, 11 / 16d), Direction.NORTH, abs, false));
        kit.helper.assertTrue(kit.device(PANEL, ElectricalPanelDevice.class).attachments[slot.ordinal()] instanceof McbDevice, id + " is not in " + slot);
        return (McbDevice) kit.device(PANEL, ElectricalPanelDevice.class).attachments[slot.ordinal()];
    }

    /** Three single ones in one panel, fed by a comb from a breaker next to them. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void threeSinglesShareACombs(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.supply();
        // Seen from the front, x grows to the left.
        BreakerDevice main = kit.panel(PANEL.east(), "breaker_3p");
        kit.placePanel(PANEL);
        McbDevice[] singles = {insert(kit, 12, ElectricalPanelSlot.THIRD_LEFT, "mcb_1p"), insert(kit, 8, ElectricalPanelSlot.THIRD_CENTERED, "mcb_1p"),
                insert(kit, 4, ElectricalPanelSlot.THIRD_RIGHT, "mcb_1p")};
        for (int i = 0; i < 3; i++)
            kit.resistor(Rig.load(i));
        // Clicks reach the one that was meant.
        kit.click(PANEL, 12, 8);
        helper.assertTrue(singles[0].closed && !singles[1].closed && !singles[2].closed, "the lever of another one moved");
        kit.click(PANEL, 7.2, 10.4);
        helper.assertTrue(singles[1].settings[0] == 3 && singles[0].settings[0] == 2, "right side of the rating gives " + singles[1].settings[0]);
        kit.click(PANEL, 4, 5.6);
        helper.assertTrue(singles[2].settings[1] == 2, "curve " + singles[2].settings[1]);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wireSupply();
                    main.comb = true;
                    for (int i = 0; i < 3; i++) {
                        kit.volts(Rig.source(i), 200 + 10 * i);
                        kit.wire(kit.plus(Rig.source(i)), main.node(2 - i));
                        singles[i].comb = singles[i].closed = true;
                        kit.ohms(Rig.load(i), 100);
                        kit.wire(singles[i].node(1), kit.node(Rig.load(i), 0));
                        kit.wire(kit.node(Rig.load(i), 1), kit.minus(S1));
                    }
                })
                .thenExecuteAfter(30, () -> {
                    for (int i = 0; i < 3; i++)
                        kit.near(2 + 0.1 * i, singles[i].shown[0], 0.03, "current of L" + (i + 1));
                })
                .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void breakersHaveRecipesAndK(GameTestHelper helper) {
        for (McbDevice.Kind kind : McbDevice.Kind.values())
            helper.assertTrue(helper.getLevel().getRecipeManager().byKey(Switchgear.rl(kind.id)).isPresent(), kind + " has no recipe");
        Kit kit = new Kit(helper);
        BreakerDevice breaker = kit.panel(PANEL, "breaker_3p");
        for (int i = 0; i < 2; i++)
            kit.click(PANEL, 5.2, 6.4);
        helper.assertTrue(breaker.settings[1] == 3 && breaker.kind.multiples[3] == 12, "three poles have no curve K: " + breaker.settings[1]);
        kit.click(PANEL, 5.2, 6.4);
        helper.assertTrue(breaker.settings[1] == 0, "does not start again with B");
        helper.succeed();
    }
}
