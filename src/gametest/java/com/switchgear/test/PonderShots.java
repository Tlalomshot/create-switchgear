package com.switchgear.test;

import com.switchgear.ponder.PanoPonder;
import com.google.gson.GsonBuilder;
import com.mojang.logging.LogUtils;
import net.createmod.ponder.foundation.PonderScene;
import net.createmod.ponder.foundation.ui.PonderUI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Opens every ponder scene, takes pictures at some moments of it, and writes down its texts. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class PonderShots {
    private static final double[] MOMENTS = {0.35, 0.65, 0.95};
    private static int ticks = -1;
    private static List<List<ResourceLocation>> scenes;
    private static int scene;
    private static int moment;
    private static int wait;
    private static PonderUI ui;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"ponder".equals(System.getProperty("switchgear.shots")) || !Shots.ready() || ++ticks < 40)
            return;
        Minecraft mc = Minecraft.getInstance();
        if (scenes == null) {
            scenes = new ArrayList<>(PanoPonder.scenes().values());
            check();
            // Only the scenes of one item, if there is little time
            String only = System.getenv("PONDER_ONLY");
            if (only != null)
                scenes.removeIf(items -> items.stream().noneMatch(id -> java.util.List.of(only.split(",")).contains(id.getPath())));
        }
        if (scene >= scenes.size()) {
            finish(mc);
            return;
        }
        if (ui == null) {
            ui = PonderUI.of(scenes.get(scene).getFirst());
            mc.setScreen(ui);
            wait = 4;
            // The second scene of an item that has two
            if (System.getenv("PONDER_LAST") != null) {
                ui.keyPressed(mc.options.keyRight.getKey().getValue(), 0, 0);
                wait = 40;
            }
            return;
        }
        if (wait-- > 0) {
            if (wait == 0 && moment > 0) {
                Shots.shot(String.format("p%02d_%d", scene, moment));
                if (moment == MOMENTS.length) {
                    scene++;
                    moment = 0;
                    ui = null;
                }
            }
            return;
        }
        PonderScene active = ui.getActiveScene();
        if (moment == 0)
            LogUtils.getLogger().info("[ponder] {} {} ticks", active.getId(), active.getTotalTime());
        ui.seekToTime((int) (active.getTotalTime() * MOMENTS[moment++]));
        wait = 5;
    }

    /** Every item of the mod has to have a scene. */
    private static void check() {
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet())
            if (id.getNamespace().equals("switchgear") && scenes.stream().noneMatch(s -> s.contains(id)))
                LogUtils.getLogger().error("[ponder] no scene for {}", id);
    }

    private static void finish(Minecraft mc) {
        try {
            Files.writeString(Path.of("ponder_texts.json"), new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create().toJson(PanoPonder.texts()));
        } catch (Exception e) {
            LogUtils.getLogger().error("[ponder]", e);
        }
        long missing = PanoPonder.texts().keySet().stream().filter(k -> !I18n.exists(k)).count();
        LogUtils.getLogger().info("[ponder] {} scenes, {} texts, {} without a translation", scenes.size(), PanoPonder.texts().size(), missing);
        mc.stop();
    }
}
