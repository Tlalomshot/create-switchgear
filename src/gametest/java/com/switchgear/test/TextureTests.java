package com.switchgear.test;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@GameTestHolder(TestMod.FIRST)
@PrefixGameTestTemplate(false)
public class TextureTests {
    /** A face that shows a part of a single pixel flickers in the color of the next one, when a renderer rounds its corners. */
    @GameTest(template = "empty")
    public static void facesShowWholePixels(GameTestHelper helper) throws Exception {
        Path root = ModList.get().getModFileById("switchgear").getFile().findResource("assets", "switchgear");
        Map<String, Integer> widths = new HashMap<>();
        List<Path> models;
        try (var walk = Files.walk(root.resolve("models"))) {
            models = walk.filter(path -> path.toString().endsWith(".json")).toList();
        }
        helper.assertTrue(models.size() > 1000, "only " + models.size() + " models");
        List<String> wrong = new ArrayList<>();
        for (Path path : models) {
            JsonObject model = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            if (!model.has("elements") || !model.has("textures"))
                continue;
            JsonObject textures = model.getAsJsonObject("textures");
            for (JsonElement element : model.getAsJsonArray("elements"))
                for (var face : element.getAsJsonObject().getAsJsonObject("faces").entrySet()) {
                    JsonObject json = face.getValue().getAsJsonObject();
                    String texture = json.get("texture").getAsString();
                    while (texture.startsWith("#") && textures.has(texture.substring(1)))
                        texture = textures.get(texture.substring(1)).getAsString();
                    if (!json.has("uv") || !texture.startsWith("switchgear:"))
                        continue;
                    if (!widths.containsKey(texture))
                        try (var in = Files.newInputStream(root.resolve("textures/" + texture.substring("switchgear:".length()) + ".png"))) {
                            widths.put(texture, ImageIO.read(in).getWidth());
                        }
                    if (cutsPixel(json.getAsJsonArray("uv"), widths.get(texture) / 16d))
                        wrong.add(path.getFileName() + " " + face.getKey());
                }
        }
        helper.assertTrue(wrong.isEmpty(), wrong.size() + " faces, such as " + wrong.stream().limit(5).toList());
        helper.succeed();
    }

    private static boolean cutsPixel(JsonArray uv, double scale) {
        for (int i = 0; i < 2; i++) {
            double a = uv.get(i).getAsDouble() * scale, b = uv.get(i + 2).getAsDouble() * scale, low = Math.min(a, b), high = Math.max(a, b), pixel = Math.floor((low + high) / 2);
            if (low > pixel - 0.01 && high < pixel + 1.01 && high - low < 0.98)
                return true;
        }
        return false;
    }
}