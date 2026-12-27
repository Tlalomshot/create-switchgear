package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.device.PhaseRelayDevice;
import com.switchgear.motor.MotorKind;
import com.switchgear.source.ThreePhaseSourceBlockEntity;
import com.switchgear.source.ThreePhaseSourceDevice;
import com.simibubi.create.AllItems;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsBehaviour.ValueSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The creative three phase source. */
@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class SourceTests {
    private static final BlockPos SOURCE = new BlockPos(2, 1, 2);
    private static final BlockPos MOTOR = new BlockPos(5, 1, 5);

    private static ThreePhaseSourceBlockEntity box(Kit kit) {
        return (ThreePhaseSourceBlockEntity) kit.helper.getLevel().getBlockEntity(kit.helper.absolutePos(SOURCE));
    }

    private static void wrench(Kit kit) {
        BlockPos abs = kit.helper.absolutePos(SOURCE);
        Switchgear.SOURCE.get().onWrenched(kit.helper.getLevel().getBlockState(abs), new UseOnContext(kit.helper.getLevel(), kit.player,
                InteractionHand.MAIN_HAND, AllItems.WRENCH.asStack(), new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false)));
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 500)
    public static void sourceDrivesAMotor(GameTestHelper helper) {
        drive(helper);
    }

    /** The same with the settings Electro Energetics comes with. */
    @GameTest(template = "empty", timeoutTicks = 500)
    public static void sourceDrivesAMotorWithOneSample(GameTestHelper helper) {
        drive(helper);
    }

    private static void drive(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        kit.motor(MOTOR, MotorKind.KW_5);
        PhaseRelayDevice relay = kit.panel(new BlockPos(4, 2, 3), "phase_relay");
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    for (int i = 0; i < 3; i++) {
                        kit.wire(kit.node(SOURCE, i), kit.node(MOTOR, i));
                        kit.wire(kit.node(SOURCE, i), relay.node(3 - i));
                    }
                })
                .thenExecuteAfter(80, () -> {
                    kit.near(256, kit.motor(MOTOR).rpm, 3, "speed at 50 Hz");
                    kit.near(231, kit.motor(MOTOR).volts, 4, "voltage between phase and star");
                    helper.assertTrue(relay.fault == PhaseRelayDevice.Fault.OK, "phase relay: " + relay.fault);
                    box(kit).frequency.setValueSettings(kit.player, new ValueSettings(0, 20), false);
                    box(kit).voltage.setValueSettings(kit.player, new ValueSettings(0, 110), false); // 200 V
                    ThreePhaseSourceDevice device = kit.device(SOURCE, ThreePhaseSourceDevice.class);
                    helper.assertTrue(device.hertz == 20 && device.voltage == 200, "set to " + device.hertz + " Hz, " + device.voltage + " V");
                })
                .thenExecuteAfter(80, () -> {
                    kit.near(128, kit.motor(MOTOR).rpm, 3, "speed at 20 Hz");
                    kit.near(115, kit.motor(MOTOR).volts, 3, "voltage after turning it down");
                    box(kit).voltage.setValueSettings(kit.player, new ValueSettings(0, 130), false); // 400 V
                    wrench(kit);
                })
                .thenExecuteAfter(100, () -> {
                    kit.near(-128, kit.motor(MOTOR).rpm, 3, "speed with swapped phases");
                    helper.assertTrue(relay.fault == PhaseRelayDevice.Fault.SEQUENCE, "phase relay with swapped phases: " + relay.fault);
                })
                .thenSucceed();
    }

    /** Both values share one block entity and must not end up in the same place. */
    @GameTest(template = "empty")
    public static void sourceKeepsBothValues(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        box(kit).voltage.setValueSettings(kit.player, new ValueSettings(0, 150), false); // 600 V
        box(kit).frequency.setValueSettings(kit.player, new ValueSettings(0, 25), false);
        var registries = helper.getLevel().registryAccess();
        var saved = box(kit).saveWithoutMetadata(registries);
        box(kit).voltage.setValueSettings(kit.player, new ValueSettings(0, 50), false);
        box(kit).frequency.setValueSettings(kit.player, new ValueSettings(0, 60), false);
        box(kit).loadWithComponents(saved, registries);
        helper.assertTrue(box(kit).voltage.getVoltage() == 600 && box(kit).frequency.getValue() == 25,
                "loaded " + box(kit).voltage.getVoltage() + " V, " + box(kit).frequency.getValue() + " Hz");
        helper.assertTrue(box(kit).voltage.netId() != box(kit).frequency.netId(), "the boxes answer to the same number");
        helper.succeed();
    }
}