package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.field.FieldBlock;
import com.switchgear.field.FieldKind;
import com.switchgear.rcd.RcdAttachment;
import com.switchgear.rcd.RcdType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A bag of soil is an earth, but only just. */
@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class GroundBagTests {
    /** Hung on the side of a panel by a player. A live wire on it trips the sensitive RCD, and the other one does not notice. */
    private static void leak(GameTestHelper helper, RcdType type) {
        RcdRig rig = new RcdRig(helper, type);
        BlockPos bag = RcdRig.PANEL.west();
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        ItemStack stack = new ItemStack(Switchgear.FIELD.get(FieldKind.GROUND_BAG).get());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos panel = helper.absolutePos(RcdRig.PANEL);
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(panel).add(-0.5, 0, 0.2), Direction.WEST, panel, false)));
        helper.assertTrue(helper.getBlockState(bag).is(Switchgear.FIELD.get(FieldKind.GROUND_BAG).get()) && helper.getBlockState(bag).getValue(FieldBlock.FACING) == Direction.WEST, "is not on the side of the panel");
        helper.startSequence()
                .thenExecuteAfter(8, () -> { rig.wireAll(23, 23, 23); rig.lever(); })
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(rig.rcd.closed, "trips without a leak");
                    rig.wire(rig.rcd.node(RcdAttachment.LOAD[0]), rig.node(bag, 0));
                })
                .thenExecuteAfter(40, () -> {
                    if (type == RcdType.LIFE)
                        helper.assertTrue(rig.rcd.tripped && !rig.rcd.closed, "the RCD does not notice the bag");
                    else {
                        helper.assertTrue(rig.rcd.closed, "too much current for a bag");
                        rig.near(230 / 2000d, rig.rcd.shownResidual, 0.005, "current through the bag");
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void bagTripsTheSensitiveRcd(GameTestHelper helper) {
        leak(helper, RcdType.LIFE);
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void bagIsTooWeakForTheOtherRcd(GameTestHelper helper) {
        leak(helper, RcdType.FIRE);
    }
}
