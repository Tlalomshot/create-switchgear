package com.switchgear.test;

import com.mojang.logging.LogUtils;
import com.switchgear.Switchgear;
import com.switchgear.contactor.ContactorSize;
import com.switchgear.device.BreakerDevice;
import com.switchgear.device.ControlDevice;
import com.switchgear.device.InverterDevice;
import com.switchgear.device.McbDevice;
import com.switchgear.device.RotorResistorDevice;
import com.switchgear.guide.Guide;
import com.switchgear.guide.GuideItem;
import com.switchgear.guide.GuidePayload;
import com.switchgear.guide.GuideScheme;
import com.switchgear.guide.GuideState;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorDevice;
import com.switchgear.motor.MotorKind;
import com.switchgear.thermal.ThermalRelayAttachment;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachment;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.Set;

/** Builds every circuit with nothing but what the guide says, switches it on, and expects the motor to run. */
@GameTestHolder(TestMod.MICRO)
@PrefixGameTestTemplate(false)
public class GuideTests {
    private static final BlockPos SOURCE = new BlockPos(1, 1, 1);
    private static final BlockPos MOTOR = new BlockPos(6, 1, 6);

    /** Has something for every part of a circuit, each in a panel of its own. */
    private static class Site {
        final Kit kit;
        final GameTestHelper helper;
        final GuideScheme scheme;
        final BlockPos[] places;
        final ItemStack guide = Switchgear.WIRING_GUIDE.toStack();

        Site(GameTestHelper helper, GuideScheme scheme, MotorKind motor) {
            this.helper = helper;
            this.scheme = scheme;
            kit = new Kit(helper);
            places = new BlockPos[scheme.parts.size()];
            for (int i = 0; i < places.length; i++) {
                GuideScheme.Part part = scheme.parts.get(i);
                places[i] = part.name().equals("S") ? SOURCE : part.name().equals("M") ? MOTOR : new BlockPos(1 + i % 4 * 2, 2 + i / 4, 4);
                switch (part.name()) {
                    case "S" -> helper.setBlock(SOURCE, Switchgear.SOURCE.get());
                    case "M" -> helper.setBlock(MOTOR, Switchgear.MOTORS.get(motor).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH).setValue(MotorBlock.ENCODER, scheme == GuideScheme.SLIP_RING_SPEED));
                    default -> {
                        kit.placePanel(places[i]);
                        ItemStack item = switch (part.name()) {
                            case "K1", "K2", "K3" -> Switchgear.CONTACTORS.get(ContactorSize.A95).toStack();
                            case "F" -> Switchgear.THERMAL_RELAY.toStack();
                            case "Q" -> Switchgear.DEVICES.get("mccb").toStack();
                            case "T" -> Switchgear.DEVICES.get("time_relay").toStack();
                            case "H" -> Switchgear.DEVICES.get("aux_relay_24v").toStack();
                            case "R" -> Switchgear.DEVICES.get("rotor_resistor").toStack();
                            case "D" -> Switchgear.DEVICES.get("speed_relay").toStack();
                            case "Y" -> Switchgear.DEVICES.get("soft_starter").toStack();
                            case "V" -> Switchgear.DEVICES.get("inverter").toStack();
                            case "P" -> Switchgear.DEVICES.get("smps_24v").toStack();
                            case "B" -> Switchgear.DEVICES.get("mcb_2p").toStack();
                            default -> new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(Switchgear.rl("door_selector")));
                        };
                        helper.assertTrue(kit.use(places[i], item).consumesAction(), part.name() + " was not inserted");
                    }
                }
            }
            kit.player.setItemInHand(InteractionHand.MAIN_HAND, guide);
            helper.assertTrue(new GuidePayload(scheme.ordinal()).apply(kit.player), "the guide refuses the circuit");
        }

        PanelAttachment part(String name) {
            return kit.attachment(places[scheme.indexOf(name)]);
        }

        GuideState.Target target(int i) {
            boolean panel = !scheme.parts.get(i).name().matches("[SM]");
            return new GuideState.Target(helper.absolutePos(places[i]), panel ? kit.attachment(places[i]).slot.ordinal() : -1);
        }

        void pickAll() {
            for (int i = 0; i < places.length; i++) {
                helper.assertTrue(next().kind() == Guide.Kind.PICK && next().part() == i, "asks for " + next());
                helper.assertFalse(GuideItem.pick(guide, GuideState.of(guide), target((i + 1) % places.length), helper.getLevel(), kit.player) && !sameKind(i), "accepts something else for part " + i);
                if (GuideState.of(guide).targets().size() > i)
                    guide.set(Switchgear.GUIDE_STATE.get(), new GuideState(scheme.ordinal(), GuideState.of(guide).targets().subList(0, i)));
                helper.assertTrue(GuideItem.pick(guide, GuideState.of(guide), target(i), helper.getLevel(), kit.player), "refuses part " + i);
            }
        }

        private boolean sameKind(int i) {
            return scheme.parts.get(i).ids().equals(scheme.parts.get((i + 1) % places.length).ids());
        }

        Guide.Next next() {
            InfrastructureSavedData wires = InfrastructureSavedData.load(helper.getLevel());
            Set<InWorldNodeConnection> all = new HashSet<>();
            for (BlockPos pos : places)
                for (var node : wires.getNodesAt(helper.absolutePos(pos)))
                    all.addAll(wires.getConnections(node));
            return Guide.next(helper.getLevel(), GuideState.of(guide), all);
        }

        /** Does what the guide says until it is happy. */
        void wireAll() {
            for (int i = 0; i <= scheme.wires.size(); i++) {
                Guide.Next next = next();
                if (next.kind() == Guide.Kind.DONE)
                    return;
                helper.assertTrue(next.kind() == Guide.Kind.WIRE, scheme + " after " + i + " wires: " + next);
                kit.wire(next.from(), next.to());
            }
            helper.fail(scheme + " is never done: " + next());
        }

        MotorDevice motor() {
            return kit.motor(MOTOR);
        }
    }

    private static void runs(GameTestHelper helper, GuideScheme scheme, MotorKind motor, double speed, int time, java.util.function.Consumer<Site> on) {
        Site[] site = {null};
        double[] peak = {0};
        helper.onEachTick(() -> {
            if (site[0] != null && helper.getTick() > 20)
                peak[0] = Math.max(peak[0], site[0].motor().current);
        });
        helper.startSequence()
                .thenExecute(() -> site[0] = new Site(helper, scheme, motor))
                .thenExecuteAfter(10, () -> {
                    site[0].pickAll();
                    site[0].wireAll();
                    if (scheme.parts.stream().anyMatch(p -> p.name().equals("Q"))) {
                        BreakerDevice breaker = (BreakerDevice) site[0].part("Q");
                        breaker.settings[0] = 6;
                        breaker.closed = true;
                    }
                    if (scheme.parts.stream().anyMatch(p -> p.name().equals("F")))
                        ((ThermalRelayAttachment) site[0].part("F")).setting = 10;
                    on.accept(site[0]);
                })
                .thenExecuteAfter(time, () -> {
                    MotorDevice device = site[0].motor();
                    for (GuideScheme.Part part : scheme.parts)
                        if (part.name().startsWith("K") && site[0].part(part.name()) instanceof com.switchgear.contactor.ContactorAttachment contactor)
                            LogUtils.getLogger().info("[guide] {} {}: closed {}, welded {}", scheme, part.name(), contactor.closed, contactor.welded);
                        else if (part.name().equals("Q"))
                            LogUtils.getLogger().info("[guide] {} breaker closed {}", scheme, ((BreakerDevice) site[0].part("Q")).closed);
                    LogUtils.getLogger().info("[guide] {}: {} wires, {} RPM, peak {} A of {} A", scheme, scheme.wires.size(), device.rpm, peak[0], motor.amps);
                    helper.assertTrue(Math.abs(device.rpm - speed) < 4 && !device.burnt, scheme + ": " + device.rpm + " RPM instead of " + speed);
                    if (scheme.parts.stream().anyMatch(p -> p.name().equals("Q")))
                        helper.assertTrue(((BreakerDevice) site[0].part("Q")).closed, scheme + " trips the breaker");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 500)
    public static void direct(GameTestHelper helper) {
        runs(helper, GuideScheme.DIRECT, MotorKind.KW_10, 256, 150, site -> { });
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 500)
    public static void reversing(GameTestHelper helper) {
        runs(helper, GuideScheme.REVERSING, MotorKind.KW_10, -256, 150, site -> ((ControlDevice) site.part("W")).settings[0] = 2);
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 600)
    public static void starDelta(GameTestHelper helper) {
        runs(helper, GuideScheme.STAR_DELTA, MotorKind.KW_15, 256, 250, site -> { });
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 600)
    public static void slipRing(GameTestHelper helper) {
        runs(helper, GuideScheme.SLIP_RING, MotorKind.SLIP_RING_50, 256, 250, site -> ((RotorResistorDevice) site.part("R")).settings[0] = 6);
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 600)
    public static void slipRingWithSpeedRelay(GameTestHelper helper) {
        runs(helper, GuideScheme.SLIP_RING_SPEED, MotorKind.SLIP_RING_50, 256, 250, site -> ((RotorResistorDevice) site.part("R")).settings[0] = 6);
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 600)
    public static void softStarter(GameTestHelper helper) {
        runs(helper, GuideScheme.SOFT_STARTER, MotorKind.KW_10, 256, 300, site -> { });
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 700)
    public static void inverter(GameTestHelper helper) {
        runs(helper, GuideScheme.INVERTER, MotorKind.KW_10, 256, 350, site -> {
            InverterDevice inverter = (InverterDevice) site.part("V");
            inverter.settings[0] = InverterDevice.SPEEDS.length - 1;
            inverter.started = true;
        });
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 700)
    public static void synchronous(GameTestHelper helper) {
        runs(helper, GuideScheme.SYNCHRONOUS, MotorKind.SYNCHRONOUS_20, 256, 350, site -> ((com.switchgear.device.TimeRelayDevice) site.part("T")).settings[0] = 6);
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 500)
    public static void singlePhase(GameTestHelper helper) {
        runs(helper, GuideScheme.SINGLE_PHASE, MotorKind.SINGLE_1_5, 128, 150, site -> ((McbDevice) site.part("B")).closed = true);
    }

    /** As it happened: the mains on the rings instead of the stator. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 300)
    public static void wrongWiresAreFound(GameTestHelper helper) {
        Site[] site = {null};
        helper.startSequence()
                .thenExecute(() -> site[0] = new Site(helper, GuideScheme.SLIP_RING, MotorKind.SLIP_RING_50))
                .thenExecuteAfter(10, () -> {
                    site[0].pickAll();
                    Kit kit = site[0].kit;
                    var main = (com.switchgear.contactor.ContactorAttachment) site[0].part("K1");
                    kit.wire(main.node(7), kit.node(MOTOR, 4));
                    Guide.Next next = site[0].next();
                    helper.assertTrue(next.kind() == Guide.Kind.WRONG, "does not see the wrong wire: " + next);
                    LogUtils.getLogger().info("[guide] wrong: {} and {}", next.from(), next.to());
                    var wires = InfrastructureSavedData.load(helper.getLevel());
                    wires.removeConnectionNoDrops(new InWorldNodeConnection(next.from(), next.to()));
                    helper.assertTrue(site[0].next().kind() == Guide.Kind.WIRE, "still wrong: " + site[0].next());
                    helper.setBlock(MOTOR, net.minecraft.world.level.block.Blocks.AIR);
                    helper.assertTrue(site[0].next().kind() == Guide.Kind.MISSING, "does not notice that the motor is gone");
                    helper.assertTrue(Kit.craftable(helper, "wiring_guide"), "no recipe");
                })
                .thenSucceed();
    }
}
