package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.mojang.logging.LogUtils;
import com.switchgear.Switchgear;
import com.switchgear.client.SliderScreen;
import com.switchgear.client.VariantScreen;
import com.switchgear.device.PanelDevice;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec2;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.Arrays;
import java.util.Objects;

/** Presses the right mouse button on real buttons, short and long, and looks at the sliders. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class SliderShots {
    private static final String[] DEVICES = {"ups", "breaker_3p", "surge_arrester", "inverter", "mcb_4p", "time_relay", "soft_starter", "servo_drive", "phase_relay", "thermostat", "spring_breaker", "spring_breaker_motor"};
    private static int ticks = -1;
    private static int failed;
    private static boolean holding;

    /** Opens the variants and points at one. @return whether they are open and it is selected */
    private static boolean pick(Minecraft mc, int choice) {
        holding = true;
        if (!com.switchgear.client.SliderClient.chooseVariant(mc, () -> holding) || !(mc.screen instanceof VariantScreen screen))
            return false;
        Vec2 to = screen.positionOf(choice);
        screen.mouseMoved(mc.getWindow().getGuiScaledWidth() / 2d, 0);
        screen.mouseMoved(to.x, to.y);
        return screen.selected() == choice;
    }

    private static BlockPos place(int i) {
        return i < 10 ? new BlockPos(-(i % 5), -58 - i / 5, 0) : new BlockPos(10 - i, -57, 0);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"slider".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 40 -> Shots.server(SliderShots::build);
            case 60 -> { mc.options.hideGui = true; Shots.look(-1.5, -59.7, -2.1, 0, 0); }
            case 80 -> Shots.shot("sl_hepsi");
            // The blue button of the UPS: x = 9.3, y = 6.8
            case 81 -> { texts(mc); mc.options.hideGui = false; aim(0, 9.3, 6.8); }
            case 95 -> { Shots.shot("sl_ipucu"); press(mc, true); }
            case 96 -> press(mc, false);
            case 104 -> { expect("short click", 0, 3, 1); press(mc, true); }
            case 114 -> { check("slider is open", mc.screen instanceof SliderScreen); check("nothing changed yet", setting(0, 3) == 1); }
            case 118 -> Shots.shot("sl_ups");
            case 119 -> { release(mc, 5); check("slider is closed", mc.screen == null); }
            case 130 -> { expect("UPS after the slider", 0, 3, 5); aim(3, 10.2, 6.8); }
            case 142 -> press(mc, true);
            case 154 -> { check("second slider", mc.screen instanceof SliderScreen); Shots.shot("sl_inverter"); }
            case 155 -> release(mc, 11);
            case 165 -> { expect("inverter after the slider", 3, 0, 11); aim(1, 10, 7.5); }
            case 177 -> { press(mc, true); }
            // The lever is no setting, so the click must arrive at once.
            case 178 -> press(mc, false);
            case 190 -> { check("no slider on the lever", mc.screen == null); Shots.shot("sl_kol");
            }
            case 191 -> Shots.server(level -> level.players().getFirst().getInventory().setItem(0, Switchgear.DEVICES.get("transformer_380_24").toStack(3)));
            case 195 -> { holding = true; com.switchgear.client.SliderClient.chooseVariant(mc, () -> holding); holding = false; }
            case 199 -> check("a quick click changes nothing", mc.screen == null && mc.player.getMainHandItem().is(Switchgear.DEVICES.get("transformer_380_24").get()));
            case 200 -> check("variants open", pick(mc, 10));
            case 206 -> Shots.shot("sl_cesit");
            case 207 -> holding = false;
            case 217 -> {
                var stack = mc.player.getMainHandItem();
                check("in the hand is " + stack, stack.is(Switchgear.DEVICES.get("transformer_380_220").get()) && stack.getCount() == 3);
                mc.options.hideGui = true;
                Shots.look(0, -58.12, -1.15, 0, 0);
                Shots.server(level -> {
                    for (int i = 10; i < 12; i++) {
                        var breaker = (com.switchgear.device.SpringBreakerDevice) Arrays.stream(((ElectricalPanelBlockEntity) level.getBlockEntity(place(i))).getAttachments()).filter(Objects::nonNull).findFirst().orElseThrow();
                        breaker.spring = i == 10 ? 0.6f : 1;
                        breaker.closed = i == 11;
                        breaker.sendData();
                    }
                });
            }
            case 235 -> Shots.shot("sl_salter");
            case 236 -> Shots.look(-1.3, -57.7, -0.9, -35, 14);
            case 248 -> Shots.shot("sl_salter_yan");
            case 250 -> { mc.options.hideGui = false; Shots.server(level -> level.players().getFirst().getInventory().setItem(0, Switchgear.MOTORS.get(com.switchgear.motor.MotorKind.KW_20).toStack())); }
            case 256 -> check("motors open", pick(mc, 3));
            case 262 -> Shots.shot("sl_motor");
            // The wheel, and Esc
            case 263 -> { mc.screen.mouseScrolled(0, 0, 0, 1); check("wheel gives " + ((VariantScreen) mc.screen).selected(), ((VariantScreen) mc.screen).selected() == 2); mc.screen.keyPressed(256, 0, 0); }
            case 270 -> { check("Esc changes nothing", mc.screen == null && mc.player.getMainHandItem().is(Switchgear.MOTORS.get(com.switchgear.motor.MotorKind.KW_20).get().asItem())); pick(mc, 3); }
            case 272 -> holding = false;
            case 280 -> {
                check("motor is " + mc.player.getMainHandItem(), mc.player.getMainHandItem().is(Switchgear.MOTORS.get(com.switchgear.motor.MotorKind.KW_50).get().asItem()));
                Shots.server(level -> level.players().getFirst().getInventory().setItem(0, Switchgear.FANS.get(com.switchgear.door.FanKind.DC_24).toStack()));
            }
            case 286 -> pick(mc, 6);
            case 291 -> { Shots.shot("sl_fan"); holding = false; Shots.server(level -> level.players().getFirst().getInventory().setItem(0, Switchgear.MOTORS.get(com.switchgear.motor.MotorKind.KW_5).toStack())); }
            case 298 -> pick(mc, 5);
            case 303 -> { Shots.shot("sl_gri"); holding = false; }
            case 304 -> { mc.options.hideGui = false; mc.setScreen(null); }
            case 308 -> { LogUtils.getLogger().info("[slider] {} failed", failed); }
            case 312 -> mc.stop();
            default -> { }
        }
    }

    /** The cursor of the slider is not wider. */
    private static void texts(Minecraft mc) {
        int count = 0;
        for (int i = 0; i < DEVICES.length; i++) {
            var panel = (ElectricalPanelBlockEntity) mc.level.getBlockEntity(place(i));
            var device = (PanelDevice) Arrays.stream(panel.getAttachments()).filter(Objects::nonNull).findFirst().orElseThrow();
            for (double x = 2; x < 14; x += 0.5)
                for (double y = 4; y < 12; y += 0.5) {
                    var slider = device.sliderAt(x, y);
                    for (int choice = 0; slider != null && choice < slider.count(); choice++, count++)
                        if (mc.font.width(slider.text().apply(choice)) > com.switchgear.slider.Slider.MAX_WIDTH)
                            check(DEVICES[i] + ": " + slider.text().apply(choice).getString() + " is too wide", false);
                }
        }
        for (var kind : com.switchgear.field.FieldKind.values())
            for (int choice = 0; kind.settings() != null && choice < kind.settings().length; choice++, count++)
                if (mc.font.width(kind.describe(kind.settings()[choice])) > com.switchgear.slider.Slider.MAX_WIDTH)
                    check(kind + " is too wide", false);
        for (var family : com.switchgear.variant.Variants.values()) {
            for (int choice = 0; choice < family.items().size(); choice++, count++)
                if (mc.font.width(family.name(choice)) > VariantScreen.CELL_WIDTH - 2)
                    check(family.name(choice).getString() + " is too wide", false);
        }
        check("measured " + count + " texts", count > 1000);
    }

    private static void press(Minecraft mc, boolean down) {
        var key = mc.options.keyUse.getKey();
        KeyMapping.set(key, down);
        if (down)
            KeyMapping.click(key);
    }

    private static void release(Minecraft mc, int choice) {
        if (!(mc.screen instanceof SliderScreen screen)) {
            check("slider to release", false);
            return;
        }
        Vec2 at = screen.positionOf(choice);
        screen.mouseReleased(at.x, at.y, mc.options.keyUse.getKey().getValue());
    }

    private static int setting(int device, int setting) {
        var panel = (ElectricalPanelBlockEntity) Minecraft.getInstance().level.getBlockEntity(place(device));
        return ((PanelDevice) Arrays.stream(panel.getAttachments()).filter(Objects::nonNull).findFirst().orElseThrow()).settings[setting];
    }

    private static void expect(String what, int device, int setting, int value) {
        check(what + " gives " + setting(device, setting), setting(device, setting) == value);
    }

    private static void check(String what, boolean right) {
        if (!right)
            failed++;
        LogUtils.getLogger().info("[slider] {}: {}", right ? "ok" : "WRONG", what);
    }

    /** From straight ahead, in pixels of the model. */
    private static void aim(int device, double x, double y) {
        BlockPos pos = place(device);
        Shots.look(pos.getX() + x / 16, pos.getY() + y / 16 - 1.62, -1.1, 0, 0);
    }

    private static void build(ServerLevel level) {
        var player = level.players().getFirst();
        level.setDayTime(6000);
        for (int x = -6; x <= 2; x++)
            for (int y = -60; y <= -56; y++)
                level.setBlockAndUpdate(new BlockPos(x, y, 1), Blocks.SMOOTH_STONE.defaultBlockState());
        for (int i = 0; i < DEVICES.length; i++) {
            level.setBlockAndUpdate(place(i), CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
            Shots.insert(level, player, place(i), Switchgear.DEVICES.get(DEVICES[i]).toStack(), 7);
        }
    }
}
