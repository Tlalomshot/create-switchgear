package com.switchgear.test;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.switchgear.Switchgear;
import com.switchgear.field.FieldBlock;
import com.switchgear.field.FieldKind;
import com.switchgear.field.SirenWave;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class FieldShapeTests {
    private static JsonObject json(String path) {
        try (var in = new InputStreamReader(Switchgear.class.getResourceAsStream("/assets/switchgear/" + path), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(in).getAsJsonObject();
        } catch (Exception e) {
            throw new IllegalStateException(path, e);
        }
    }

    private static Vector3f vector(JsonArray array) {
        return new Vector3f(array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat()).div(16).sub(0.5f, 0.5f, 0.5f);
    }

    /** The terminals are where the model shows them, on walls, floors and ceilings, and can be hit there. */
    @GameTest(template = "empty")
    public static void terminalsAreWhereTheModelHasThem(GameTestHelper helper) {
        List<String> wrong = new ArrayList<>();
        for (FieldKind kind : FieldKind.values()) {
            FieldBlock block = Switchgear.FIELD.get(kind).get();
            JsonObject variants = json("blockstates/" + kind.id + ".json").getAsJsonObject("variants");
            for (Direction facing : Direction.values()) {
                if (kind == FieldKind.ELEVATOR_STATION && facing.getAxis().isVertical())
                    continue;
                JsonObject variant = variants.getAsJsonObject("facing=" + facing.getName() + ",signal=0");
                // As the game turns the model.
                Quaternionf turn = new Quaternionf().rotateYXZ((float) Math.toRadians(variant.has("y") ? -variant.get("y").getAsInt() : 0),
                        (float) Math.toRadians(variant.has("x") ? -variant.get("x").getAsInt() : 0), 0);
                List<AABB> boxes = new ArrayList<>();
                for (var element : json("models/" + variant.get("model").getAsString().replace("switchgear:", "") + ".json").getAsJsonArray("elements")) {
                    Vector3f a = turn.transform(vector(element.getAsJsonObject().getAsJsonArray("from")));
                    Vector3f b = turn.transform(vector(element.getAsJsonObject().getAsJsonArray("to")));
                    boxes.add(new AABB(a.x + 0.5, a.y + 0.5, a.z + 0.5, b.x + 0.5, b.y + 0.5, b.z + 0.5));
                }
                BlockState state = block.defaultBlockState().setValue(FieldBlock.FACING, facing);
                var shape = state.getShape(helper.getLevel(), BlockPos.ZERO);
                for (var node : block.getNodePositions(helper.getLevel(), BlockPos.ZERO, state).entrySet()) {
                    Vec3 pos = node.getValue();
                    String name = kind.id + " " + facing.getName() + " " + node.getKey() + " ";
                    if (pos.distanceTo(block.getNodePosition(helper.getLevel(), BlockPos.ZERO, state, node.getKey())) > 1e-4)
                        wrong.add(name + "has two places");
                    // Those of the transfer switch are rows of bigger blocks.
                    if (boxes.stream().noneMatch(box -> kind == FieldKind.TRANSFER_SWITCH ? box.getSize() < 0.5 && box.inflate(0.8 / 16).contains(pos)
                            : box.getSize() < 2.5 / 16 && box.getCenter().distanceTo(pos) < 0.95 / 16))
                        wrong.add(name + "is not at a terminal of the model: " + pos.scale(16));
                    if (shape.toAabbs().stream().noneMatch(box -> box.inflate(0.5 / 16).contains(pos)))
                        wrong.add(name + "is outside of the shape");
                }
            }
        }
        helper.assertTrue(wrong.isEmpty(), wrong.size() + ": " + String.join("; ", wrong.subList(0, Math.min(6, wrong.size()))));
        helper.succeed();
    }

    /** The siren does not shine, and its horn does not cover the terminals from the front. */
    @GameTest(template = "empty")
    public static void sirenIsDarkAndLeavesItsTerminalsFree(GameTestHelper helper) {
        FieldBlock block = Switchgear.FIELD.get(FieldKind.SIREN).get();
        BlockPos pos = new BlockPos(3, 2, 3), abs = helper.absolutePos(pos);
        for (Direction facing : Direction.values()) {
            BlockState on = block.defaultBlockState().setValue(FieldBlock.FACING, facing).setValue(FieldBlock.SIGNAL, 1);
            helper.assertTrue(on.getLightEmission(helper.getLevel(), abs) == 0, "shines");
            for (int id = 0; id < 2; id++) {
                Vec3 node = block.getNodePosition(helper.getLevel(), abs, on, id).add(Vec3.atLowerCornerOf(abs));
                Vec3 eye = node.add(Vec3.atLowerCornerOf(facing.getNormal()).scale(2));
                var hit = on.getShape(helper.getLevel(), abs).clip(eye, node, abs);
                helper.assertTrue(hit != null && hit.getLocation().distanceTo(node) < 1.2 / 16, facing + ": terminal " + id + " is covered");
            }
        }
        var variants = json("blockstates/siren.json").getAsJsonObject("variants");
        for (String key : variants.keySet())
            helper.assertTrue(variants.getAsJsonObject(key).get("model").getAsString().equals("switchgear:block/siren"), key + " looks different");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void sirenWails(GameTestHelper helper) {
        SirenWave wave = new SirenWave();
        double highest = 0, last = 0, jump = 0;
        double[] loud = new double[8];
        for (int i = 0; i < loud.length * SirenWave.RATE; i++) {
            double value = wave.next();
            highest = Math.max(highest, Math.abs(value));
            jump = Math.max(jump, Math.abs(value - last));
            last = value;
            loud[i / SirenWave.RATE] += value * value / SirenWave.RATE;
        }
        helper.assertTrue(highest > 0.4 && highest < 1, "peak " + highest);
        helper.assertTrue(jump < 0.6, "clicks: " + jump);
        for (int i = 1; i < loud.length; i++)
            helper.assertTrue(Math.sqrt(loud[i]) > 0.12, "second " + i + " is quiet: " + Math.sqrt(loud[i]));
        helper.assertTrue(SirenWave.pitch(0) < 120 && SirenWave.pitch(1.8) > 750 && SirenWave.pitch(3.6) < 450 && SirenWave.pitch(5.4) > 750, "does not rise and fall");
        helper.succeed();
    }
}
