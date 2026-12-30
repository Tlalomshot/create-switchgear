package com.switchgear.test;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.switchgear.Switchgear;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachment;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** What one clicks on has to be where the model shows a terminal, for everything in the mod. */
@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class TerminalTests {
    /** [pixels] */
    private static final double TOLERANCE = 0.1;

    static JsonObject json(String path) {
        try (var in = Switchgear.class.getResourceAsStream("/assets/switchgear/" + path)) {
            return in == null ? null : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(path, e);
        }
    }

    /** Boxes of a model as {x1, y1, z1, x2, y2, z2}. */
    static List<double[]> boxes(JsonObject model) {
        List<double[]> boxes = new ArrayList<>();
        for (var e : model.getAsJsonArray("elements")) {
            JsonArray a = e.getAsJsonObject().getAsJsonArray("from"), b = e.getAsJsonObject().getAsJsonArray("to");
            double[] box = new double[6];
            for (int i = 0; i < 3; i++) {
                box[i] = a.get(i).getAsDouble();
                box[i + 3] = b.get(i).getAsDouble();
            }
            boxes.add(box);
        }
        return boxes;
    }

    /** From the middle of the closest small box to the terminal. @param depth whether z counts */
    private static double[] offset(List<double[]> boxes, Vec3 node, double shift, boolean depth) {
        double[] best = null;
        double closest = Double.MAX_VALUE;
        for (double[] b : boxes) {
            if (b[3] - b[0] > 4.1 || b[4] - b[1] > 4.1 || depth && b[5] - b[2] > 4.1)
                continue;
            double[] d = {node.x * 16 - (b[0] + b[3]) / 2 - shift, node.y * 16 - (b[1] + b[4]) / 2, depth ? node.z * 16 - (b[2] + b[5]) / 2 : 0};
            double far = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
            if (far < closest) {
                closest = far;
                best = d;
            }
        }
        return best == null ? new double[]{99, 99, 99} : best;
    }

    private static String text(Map<Integer, double[]> offsets) {
        StringBuilder s = new StringBuilder();
        offsets.forEach((id, d) -> s.append(String.format(Locale.ROOT, " %d(%.1f %.1f %.1f)", id, d[0], d[1], d[2])));
        return s.toString();
    }

    private static Collection<ItemLike> panelItems() {
        List<ItemLike> items = new ArrayList<>(Switchgear.DEVICES.values());
        items.addAll(Switchgear.CONTACTORS.values());
        items.addAll(Switchgear.RCDS.values());
        items.add(Switchgear.THERMAL_RELAY);
        items.add(Switchgear.THERMAL_RELAY_BIG);
        return items;
    }

    @GameTest(template = "empty")
    public static void panelTerminalsFitTheirModels(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        List<String> wrong = new ArrayList<>();
        for (ItemLike item : panelItems()) {
            String id = BuiltInRegistries.ITEM.getKey(item.asItem()).getPath();
            BlockPos pos = Kit.A;
            helper.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR);
            kit.placePanel(pos);
            if (!kit.use(pos, new ItemStack(item)).consumesAction()) {
                wrong.add(id + " was not inserted");
                continue;
            }
            JsonObject model = json("models/block/" + id + ".json");
            if (model == null) {
                LogUtils.getLogger().info("[terminal] {} has no model of this name", id);
                continue;
            }
            List<double[]> boxes = boxes(model);
            BlockPos abs = helper.absolutePos(pos);
            BlockState state = helper.getLevel().getBlockState(abs);
            var block = (ElectricalPanelBlock) state.getBlock();
            for (PanelAttachment part : kit.device(pos, ElectricalPanelDevice.class).attachments) {
                if (part == null || part.nodes == null)
                    continue;
                // Low ones are modelled in the middle.
                double height = part.type instanceof com.switchgear.rail.HalfHeightType ? part.slot == com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot.HALF_UPPER ? 3.5 / 16 : -3.5 / 16 : 0;
                // Narrow devices are drawn at their slot, wherever that is.
                Map<Integer, double[]> best = null;
                double lowest = Double.MAX_VALUE;
                for (double shift : new double[]{0, 6, -6, 3, -3, 4, -4, 8, -8, 9, -9}) {
                    Map<Integer, double[]> offsets = new TreeMap<>();
                    double worst = 0;
                    for (int i = 0; i < part.nodes.length; i++) {
                        double[] d = offset(boxes, block.getNodePosition(helper.getLevel(), abs, state, part.nodes[i].id()).subtract(0, height, 0), shift, false);
                        offsets.put(i, d);
                        worst = Math.max(worst, Math.hypot(d[0], d[1]));
                    }
                    if (worst < lowest - 1e-6) {
                        lowest = worst;
                        best = offsets;
                    }
                }
                LogUtils.getLogger().info("[terminal] {} {} {}", lowest > TOLERANCE ? "KAYIK" : "iyi", id, String.format(Locale.ROOT, "%.2f", lowest) + text(best));
                if (lowest > TOLERANCE)
                    wrong.add(id + " by " + String.format(Locale.ROOT, "%.1f", lowest));
            }
        }
        helper.assertTrue(wrong.isEmpty(), wrong.size() + ": " + String.join("; ", wrong));
        helper.succeed();
    }

    /** The model of a state and how it is turned, or null. */
    private static JsonObject variant(BlockState state, String id) {
        JsonObject file = json("blockstates/" + id + ".json");
        if (file != null && file.has("multipart")) {
            // The first part is the body.
            for (var entry : file.getAsJsonArray("multipart")) {
                JsonObject part = entry.getAsJsonObject();
                boolean fits = true;
                for (var when : part.has("when") ? part.getAsJsonObject("when").entrySet() : java.util.Set.<Map.Entry<String, com.google.gson.JsonElement>>of()) {
                    var property = state.getBlock().getStateDefinition().getProperty(when.getKey());
                    fits &= property != null && named(state, property).equals(when.getValue().getAsString());
                }
                if (fits)
                    return part.getAsJsonObject("apply");
            }
        }
        if (file == null || !file.has("variants"))
            return null;
        for (var entry : file.getAsJsonObject("variants").entrySet()) {
            boolean fits = true;
            for (String pair : entry.getKey().isEmpty() ? new String[0] : entry.getKey().split(",")) {
                String[] kv = pair.split("=");
                var property = state.getBlock().getStateDefinition().getProperty(kv[0]);
                fits &= property != null && named(state, property).equals(kv[1]);
            }
            if (fits)
                return entry.getValue().getAsJsonObject();
        }
        return null;
    }

    private static <T extends Comparable<T>> String named(BlockState state, net.minecraft.world.level.block.state.properties.Property<T> property) {
        return property.getName(state.getValue(property));
    }

    /** Boxes in the world, in pixels, turned as the game turns them. */
    static List<double[]> turned(List<double[]> boxes, JsonObject variant) {
        var turn = new org.joml.Quaternionf().rotateYXZ((float) Math.toRadians(variant.has("y") ? -variant.get("y").getAsInt() : 0), (float) Math.toRadians(variant.has("x") ? -variant.get("x").getAsInt() : 0), 0);
        List<double[]> all = new ArrayList<>();
        for (double[] b : boxes) {
            var from = turn.transform(new org.joml.Vector3f((float) b[0] - 8, (float) b[1] - 8, (float) b[2] - 8));
            var to = turn.transform(new org.joml.Vector3f((float) b[3] - 8, (float) b[4] - 8, (float) b[5] - 8));
            all.add(new double[]{Math.min(from.x, to.x) + 8, Math.min(from.y, to.y) + 8, Math.min(from.z, to.z) + 8, Math.max(from.x, to.x) + 8, Math.max(from.y, to.y) + 8, Math.max(from.z, to.z) + 8});
        }
        return all;
    }

    /** Machines that stand on their own, to all sides. Doors draw their parts themselves. */
    @GameTest(template = "empty")
    public static void blockTerminalsFitTheirModels(GameTestHelper helper) {
        List<String> wrong = new ArrayList<>();
        var level = helper.getLevel();
        for (Block block : BuiltInRegistries.BLOCK) {
            var key = BuiltInRegistries.BLOCK.getKey(block);
            if (!key.getNamespace().equals(Switchgear.ID) || !(block instanceof ElectricalDeviceBlock<?> device))
                continue;
            for (Direction side : Direction.values()) {
            BlockState state = block.defaultBlockState();
            boolean turns = false;
            for (var facing : List.of(BlockStateProperties.FACING, BlockStateProperties.HORIZONTAL_FACING))
                if (state.hasProperty(facing)) {
                    if (!facing.getPossibleValues().contains(side))
                        continue;
                    state = state.setValue(facing, side);
                    turns = true;
                }
            if (!turns && side != Direction.NORTH)
                continue;
            String name = key.getPath() + " " + side.getSerializedName();
            BlockPos pos = helper.absolutePos(new BlockPos(4, 1, 4));
            level.setBlock(pos, state, 2);
            Map<Integer, Vec3> nodes = new TreeMap<>(device.getNodePositions(level, pos, state));
            // The boxes of motors are closed now. The end of the cord of a plug is never clicked.
            BlockState placed = state;
            if (!(block instanceof com.switchgear.motor.MotorBlock))
                nodes.keySet().removeIf(id -> !device.isNodeAccessible(level, pos, placed, id));
            JsonObject variant = variant(state, key.getPath());
            JsonObject model = variant == null ? null : json("models/" + variant.get("model").getAsString().replace("switchgear:", "") + ".json");
            if (nodes.isEmpty() || model == null || !model.has("elements")) {
                LogUtils.getLogger().info("[terminal] {}: {} terminals, no such model", name, nodes.size());
                continue;
            }
            List<double[]> boxes = turned(boxes(model), variant);
            Map<Integer, double[]> offsets = new TreeMap<>();
            double worst = 0;
            for (var node : nodes.entrySet()) {
                double[] d = offset(boxes, node.getValue(), 0, true);
                offsets.put(node.getKey(), d);
                // The long terminals of the transfer switch are clicked at their front end, the cable of a tray is a big one.
                double far = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
                worst = Math.max(worst, far - (key.getPath().equals("transfer_switch") ? 1.6 : key.getPath().equals("cable_tray") ? 0.8 : 0));
            }
            // How far the mark is from the outside of what can be hit.
            var shape = state.getShape(level, pos);
            StringBuilder outside = new StringBuilder();
            nodes.forEach((id, at) -> {
                double far = shape.isEmpty() ? 99 : shape.closestPointTo(at).map(p -> p.distanceTo(at) * 16).orElse(99d);
                if (far > 1)
                    outside.append(" ").append(id).append(String.format(Locale.ROOT, " disarida %.1f", far));
            });
            boolean bad = worst > 0.35 || !outside.isEmpty();
            LogUtils.getLogger().info("[terminal] {} {} {}{}", bad ? "KAYIK" : "iyi", name, String.format(Locale.ROOT, "%.2f", worst) + text(offsets), outside);
            if (bad)
                wrong.add(name + " by " + String.format(Locale.ROOT, "%.1f", worst) + outside);
            }
        }
        helper.assertTrue(wrong.isEmpty(), wrong.size() + ": " + String.join("; ", wrong));
        helper.succeed();
    }
}
