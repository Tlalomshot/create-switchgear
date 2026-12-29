package com.switchgear.test;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.switchgear.Switchgear;
import com.switchgear.client.HomePanelDoor;
import com.switchgear.home.HomePanelBlock;
import com.switchgear.home.HomePanelKind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Measures how smoothly the doors of the home panels move after a real click. With "door_world" in the save "pano_kapi". */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class DoorShots {
    private static final int CLICKS = 6, PAUSE = 30;
    private static final String MODE = System.getProperty("switchgear.shots", "");
    /** So close that some of the pieces are not on the screen */
    private static final boolean CLOSE = MODE.equals("door_close");
    private static boolean opening;
    private static int ticks = -1;
    private static BlockPos base, watched;
    private static String name;
    private static boolean target;
    private static long clicked, last, changed, moved, done;
    private static float before;
    private static float jump;
    private static int picture;
    private static final List<Double> FRAMES = new ArrayList<>();

    private static boolean ready() {
        Minecraft mc = Minecraft.getInstance();
        if (!MODE.equals("door_world"))
            return Shots.ready();
        if (mc.level != null)
            return mc.player != null && mc.getSingleplayerServer() != null;
        if (!opening && mc.screen instanceof TitleScreen) {
            opening = true;
            mc.createWorldOpenFlows().openWorld("pano_kapi", () -> { });
        }
        return false;
    }

    private static void click(int i) {
        Minecraft mc = Minecraft.getInstance();
        watched = base.offset(i % 3 * 3, 0, 0);
        var state = mc.level.getBlockState(watched);
        if (!(state.getBlock() instanceof HomePanelBlock)) {
            System.out.println("DOOR nothing at " + watched + " " + state);
            watched = null;
            return;
        }
        target = !state.getValue(HomePanelBlock.OPEN);
        name = (target ? "open  " : "close ") + state.getBlock().getDescriptionId();
        FRAMES.clear();
        jump = 0;
        changed = moved = done = 0;
        before = target ? 0 : 1;
        clicked = last = System.nanoTime();
        // On the edge of the case, which also works while it is open
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atLowerCornerOf(watched).add(0.03, 0.5, 0.375), Direction.NORTH, watched, false));
    }

    private static double since(long time) {
        return time == 0 ? -1 : (time - clicked) / 1e6;
    }

    private static void report() {
        if (watched == null)
            return;
        List<Double> sorted = new ArrayList<>(FRAMES);
        Collections.sort(sorted);
        double tick = Minecraft.getInstance().getSingleplayerServer().getAverageTickTimeNanos() / 1e6;
        System.out.printf(Locale.ROOT, "DOOR %-38s block %4.0f ms, moves %4.0f, done %4.0f | frames: median %.0f worst %.0f ms, biggest jump %.0f%% | server tick %.0f ms%n", name,
                since(changed), since(moved), since(done), sorted.get(sorted.size() / 2), sorted.getLast(), jump * 100, tick);
        watched = null;
    }

    @SubscribeEvent
    @SuppressWarnings("unchecked")
    public static void frame(RenderFrameEvent.Post event) throws ReflectiveOperationException {
        if (watched == null)
            return;
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        var field = HomePanelDoor.class.getDeclaredField("MOVING");
        field.setAccessible(true);
        // The case keeps it at its lower left panel, as one looks at the front.
        float[] state = ((Map<ElectricalPanelBlockEntity, float[]>) field.get(null)).get(mc.level.getBlockEntity(watched.east()));
        if (done == 0)
            FRAMES.add((now - last) / 1e6);
        last = now;
        if (changed == 0 && mc.level.getBlockState(watched).getValue(HomePanelBlock.OPEN) == target)
            changed = now;
        if (state == null)
            return;
        if (CLOSE && FRAMES.size() % 8 == 1 && done == 0 && picture < 24)
            Shots.shot("kapi_" + (char) (97 + picture / 26) + (char) (97 + picture++ % 26));
        jump = Math.max(jump, Math.abs(state[0] - before));
        if (moved == 0 && state[0] != before)
            moved = now;
        if (done == 0 && state[0] == (target ? 1 : 0))
            done = now;
        before = state[0];
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!MODE.startsWith("door") || !ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        ticks++;
        if (ticks == 40) {
            // Above everything that stands there
            base = mc.player.blockPosition().offset(-4, 6, 3);
            BlockPos at = base;
            Shots.server(level -> {
                int i = 0;
                for (HomePanelKind kind : HomePanelKind.values()) {
                    int x = i++ * 3;
                    for (int turn = 0; turn < 3; turn++)
                        for (int dx = 0; dx < 2; dx++)
                            for (int y = 0; y < 2; y++) {
                                BlockPos pos = at.offset(x + dx, y, 0);
                                if (turn == 0)
                                    level.setBlockAndUpdate(pos.south(), Blocks.WHITE_CONCRETE.defaultBlockState());
                                else if (turn == 1)
                                    level.setBlockAndUpdate(pos, Switchgear.HOME_PANELS.get(kind).get().defaultBlockState().setValue(HomePanelBlock.FACING, Direction.NORTH));
                                else
                                    level.setBlockAndUpdate(pos, Block.updateFromNeighbourShapes(level.getBlockState(pos), level, pos));
                            }
                    for (int dx = 0; dx < 2; dx++)
                        for (int y = 0; y < 2; y++)
                            for (double slot : new double[]{4, 8, 12})
                                Shots.insert(level, level.players().getFirst(), at.offset(x + dx, y, 0), Switchgear.DEVICES.get("mcb_1p").toStack(), slot);
                }
            });
            if (CLOSE)
                Shots.look(at.getX() + 1, at.getY() - 0.6, at.getZ() - 1.3, 0, 10);
            else
                Shots.look(at.getX() + 4, at.getY() - 0.5, at.getZ() - 2.6, 0, 5);
            // Panels that were already there
            int radius = mc.options.getEffectiveRenderDistance();
            for (int cx = -radius; cx <= radius; cx++)
                for (int cz = -radius; cz <= radius; cz++)
                    mc.level.getChunk(mc.player.chunkPosition().x + cx, mc.player.chunkPosition().z + cz).getBlockEntities().forEach((pos, entity) -> {
                        if (entity.getBlockState().getBlock() instanceof HomePanelBlock)
                            System.out.println("DOOR found " + pos.toShortString() + " " + entity.getBlockState());
                    });
        }
        int step = ticks - 140;
        if (step >= 0 && step < CLICKS * PAUSE) {
            if (step % PAUSE == 0)
                click(CLOSE ? step / PAUSE * 3 : step / PAUSE);
            if (step % PAUSE == PAUSE - 5)
                report();
        }
        if (step == CLICKS * PAUSE)
            mc.stop();
    }
}