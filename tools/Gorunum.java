import com.google.gson.*;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Paints every model in the style of Create: Electro Energetics: one texel per pixel of the model, and its colors.
 * tools/govde holds the bare shapes, whose old texture coordinates only tell what an element is made of.
 *
 * java -cp gson.jar Gorunum.java (project) (extracted jar of Electro Energetics)
 */
public class Gorunum {
    // Colors of Electro Energetics, dark to light.
    static final int[] ZINC = {0x494848, 0x595858, 0x707570, 0x828784, 0x8f9691, 0x9aa49d, 0xa8b3ab, 0xb4c1b8};
    static final int[] BAKELITE = {0x19191c, 0x222227, 0x2b2b2e, 0x2b2b2e, 0x353438, 0x3f3e42};
    static final int[] WHITE = {0x757171, 0xa4a2a2, 0xb2b2b3, 0xcececf, 0xe9e9e9, 0xe9e9e9};
    static final int[] COPPER = {0x5b2924, 0x793b2b, 0x904931, 0x9a5038, 0xb26247, 0xc26b4c, 0xd67b5b};
    static final int[] BROWN = {0x261b13, 0x34261c, 0x403022, 0x463525, 0x4c3a28};
    static final int[] IRON = {0x3a3e3c, 0x404543, 0x494c4a, 0x505351, 0x60635f, 0x707570};
    static final int[] CABLE = {0x181714, 0x23201d, 0x2c2924, 0x322e28};
    static final int[] CREAM = {0xb8a888, 0xdccfae, 0xeadfc4, 0xf6eeda};
    static final int[] BRASS = {0x7d5230, 0x9b6e3a, 0xc08f48, 0xdcb35c, 0xeccb78};
    static final int[] BLUE = {0x2f315b, 0x313969, 0x334177, 0x354a85, 0x375393, 0x395ca1, 0x3b65af};
    static final int[] GREEN = {0x1d3e2a, 0x1f462c, 0x224e31, 0x255634, 0x285e39, 0x2a673d, 0x2d6f40};
    static final int[] GRAY = {0x595959, 0x636361, 0x6d6d69, 0x777771, 0x80807b, 0x8a8a83, 0x94948b};
    static final int[] ORANGE = {0x8e4f34, 0x9b5a34, 0xa96634, 0xb67134, 0xc37c36, 0xd08736, 0xde9236};
    static final int[] RED = {0x4d1b2d, 0x5b2135, 0x6a2033, 0x772434, 0x832836, 0x902d36, 0x9c3137};
    static final int[] TINT = {0x9a9a9a, 0xb2b2b3, 0xcececf, 0xdcdcdc, 0xe9e9e9};
    static final int[] LENS = {0xcececf, 0xe9e9e9, 0xffffff};

    static final int DARK = 0x2b2b2e;

    /** Where a pixel lies on a face. The left edge of a north face is the high x of the model. */
    record Spot(String model, String face, int x, int y, int w, int h) {
        boolean front() { return face.equals("north"); }
        boolean edge() { return x == 0 || y == 0 || x == w - 1 || y == h - 1; }
    }

    interface Paint { int at(Spot s); }

    static int tone(int[] ramp, double t) {
        return ramp[(int) Math.round(Math.max(0, Math.min(1, t)) * (ramp.length - 1))];
    }

    static double noise(int x, int y, int seed) {
        long n = x * 374761393L + y * 668265263L + seed * 1274126177L;
        n = (n ^ (n >>> 13)) * 1274126177L;
        return ((n ^ (n >>> 16)) & 1023) / 1023d;
    }

    /** Dark rim, light middle, and blotches two pixels wide. */
    static int solid(int[] ramp, Spot s) {
        int small = Math.min(s.w, s.h);
        if (small <= 1)
            return tone(ramp, s.w > s.h ? 0.65 - 0.3 * s.x / Math.max(1, s.w - 1) : 0.65 - 0.3 * s.y / Math.max(1, s.h - 1));
        if (small == 2)
            return tone(ramp, s.w <= s.h && s.x == 1 || s.w > s.h && s.y == 1 ? 0.38 : 0.78);
        int d = Math.min(Math.min(s.x, s.w - 1 - s.x), Math.min(s.y, s.h - 1 - s.y));
        boolean corner = (s.x == 0 || s.x == s.w - 1) && (s.y == 0 || s.y == s.h - 1);
        double t = corner ? 0 : d == 0 ? (s.y == 0 ? 0.28 : 0.14) : small == 3 ? 0.8 : d == 1 ? 0.55 : 0.72;
        if (d > 0) {
            double blot = noise(s.x / 2, s.y, s.w * 31 + s.h);
            t += blot > 0.8 ? 0.14 : blot < 0.2 ? -0.12 : 0;
        }
        return tone(ramp, t);
    }

    static Paint of(int[] ramp) { return s -> solid(ramp, s); }

    /** Lit things: a light corner and a darker rest. */
    static Paint light(int bright, int mid, int dark) {
        return s -> !s.front() ? dark : s.x == 0 && s.y == 0 ? bright : s.x == s.w - 1 && s.y == s.h - 1 ? dark : mid;
    }

    /** Clamp with a screw, like the ones of the energy meter. */
    static Paint terminal(int[] metal) {
        return s -> {
            boolean side = s.x == 0 || s.x == s.w - 1;
            if (s.face.equals("up") || s.face.equals("down"))
                return side ? tone(ZINC, s.y == 0 ? 0.15 : 0.35) : s.y == s.h / 2 ? tone(metal, 0) : tone(metal, 0.85);
            if (s.front())
                return side ? tone(ZINC, s.y == 0 ? 0.3 : 0.15) : tone(metal, s.y == 0 ? 1 : 0.6);
            return tone(ZINC, s.y == 0 ? 0.3 : 0.15);
        };
    }

    static Paint laminated() {
        return s -> s.edge() ? 0x4a4949 : s.x % 2 == 0 ? 0x6e6d66 : s.y % 5 == 4 ? 0x4a4949 : 0x545353;
    }

    static Paint winding(boolean vertical) {
        return s -> {
            int across = vertical ? s.y : s.x, n = vertical ? s.w : s.h, along = vertical ? s.x : s.y;
            if (along == 0 || along == n - 1)
                return tone(COPPER, across % 2 == 0 ? 0.35 : 0.1);
            return tone(COPPER, across % 2 == 0 ? (along == n / 2 ? 1 : 0.8) : 0.3);
        };
    }

    /** Coordinates of a pixel on the front plate, which has its middle at x 8 and reaches from y 5 to 11. */
    static boolean in(Spot s, double x1, double y1, double x2, double y2) {
        double x = 8 + s.w / 2d - s.x - 0.5, y = 11 - s.y - 0.5;
        return s.front() && x > x1 && x < x2 && y > y1 && y < y2;
    }

    static int plate(Spot s, double x1, double x2) {
        double x = 8 + s.w / 2d - s.x - 0.5;
        return s.y == 0 ? CREAM[3] : x < x1 + 1 || x > x2 - 1 ? CREAM[1] : CREAM[2];
    }

    /** The front plates, by device. */
    static int front(Spot s) {
        String id = s.model;
        double x = 8 + s.w / 2d - s.x - 0.5;
        // Where one module ends and the next one begins.
        boolean groove = (x == 9.5 || x == 5.5) && s.y != 0;
        if (id.startsWith("contactor")) {
            if (in(s, 7, 9, 9, 10)) return 0x5ad16a;
            if (in(s, 6, 8, 10, 10)) return BAKELITE[0];
            if (in(s, 5, 6, 11, 8)) return plate(s, 5, 11);
            // The bigger ones have more brass.
            if (in(s, 11, 9, id.contains("25") ? 12 : 13, 10) || id.contains("95") && in(s, 3, 9, 5, 10)) return BRASS[3];
            return solid(BAKELITE, s);
        }
        if (id.startsWith("thermal_relay"))
            return in(s, 8, 9, 12, 11) ? plate(s, 8, 12) : in(s, 4, 9, 7, 11) ? BAKELITE[0] : solid(BAKELITE, s);
        if (id.startsWith("rcd"))
            return in(s, 12, 9, 13, 11) ? (id.contains("300") ? ORANGE[5] : BLUE[6]) : in(s, 4, 9, 6, 10) ? 0x757171
                    : in(s, 8, 5, 12, 9) ? (s.y == 2 ? 0xa52c3c : s.y == 5 ? 0x50b85e : BAKELITE[1]) : solid(WHITE, s);
        if (id.startsWith("transformer"))
            return in(s, 5, 9, 13, 11) ? plate(s, 5, 13) : laminated().at(s);
        switch (id) {
            case "breaker_3p": return groove ? WHITE[1] : solid(WHITE, s);
            case "surge_arrester": return s.x % 3 == 2 && s.y > 1 ? WHITE[1] : solid(WHITE, s);
            case "terminal_block": return x == 10.5 || x == 7.5 || x == 5.5 ? BROWN[0] : solid(BROWN, s);
            case "mccb", "fuse_base": return groove ? BAKELITE[0] : solid(BAKELITE, s);
            case "busbar", "phase_lamps", "plc": return solid(BAKELITE, s);
            case "soft_starter": return in(s, 8, 9, 12, 11) ? plate(s, 8, 12) : solid(IRON, s);
            case "inverter": return solid(IRON, s);
            case "time_relay": return in(s, 8, 9, 12, 11) ? plate(s, 8, 12) : solid(ZINC, s);
            case "aux_relay_24v", "aux_relay_220v":
                if (in(s, 7, 9, 12, 11)) return plate(s, 7, 12);
                if (in(s, 5, 6, 11, 8)) {
                    int c = s.x - 2;
                    return c == 0 || c == 5 ? ZINC[0] : tone(COPPER, c % 2 == 1 ? 0.95 : 0.45);
                }
                return in(s, 12, 9, 13, 11) ? (id.contains("220") ? RED[6] : BLUE[6]) : solid(ZINC, s);
            default:
                if (id.startsWith("smps") && in(s, 6, 9, 13, 11)) return plate(s, 6, 13);
                return solid(ZINC, s);
        }
    }

    static int[] base(String id) {
        if (id.matches("contactor.*|thermal.*|mccb|fuse_base|plc|busbar|phase_lamps")) return BAKELITE;
        if (id.matches("breaker_3p|rcd.*")) return WHITE;
        if (id.matches("inverter|soft_starter")) return IRON;
        if (id.equals("terminal_block")) return BROWN;
        return ZINC;
    }

    static int[] motorColor(String id) {
        if (id.startsWith("single")) return ORANGE;
        if (id.contains("690v")) return RED;
        if (id.contains("slip_ring")) return YELLOW;
        if (id.contains("synchronous")) return TEAL;
        if (id.matches(".*_(1_5|3|5)kw")) return GRAY;
        return id.matches(".*_(20|30|40|50|75|110|160)kw") ? GREEN : BLUE;
    }

    static final Paint HOLE = s -> s.front() ? 0x19191c : 0x222227;
    static final Paint DISPLAY = s -> s.edge() ? BAKELITE[1] : 0x16201f;

    /** @param key old texture coordinates of the element */
    static Paint material(String id, String texture, String key, JsonObject e) {
        if (texture.equals("parts")) {
            switch (key) {
                case "0,0": return s -> !s.front() ? 0x545353 : s.y == 0 || s.y == s.h - 1 || s.x == 0 || s.x == s.w - 1 || s.x == s.w / 2 || s.x == s.w / 2 - 1 ? (s.x % 2 == 0 ? 0x6e6d66 : 0x545353) : winding(true).at(new Spot(s.model, s.face, s.x < s.w / 2 ? s.x - 1 : s.x - s.w / 2 - 1, s.y, s.w / 2 - 2, s.h));
                case "4.75,0": return s -> s.front() && s.y == s.h / 2 && s.x % 3 == 1 ? 0x757171 : solid(COPPER, s);
                case "10.25,0": return DISPLAY;
                case "0,2.5": return id.contains("breaker") || id.contains("mccb") || true ? of(BAKELITE) : null;
                case "2.25,2.5": return s -> !s.front() ? 0x222227 : s.edge() ? 0x494848 : s.y == 1 ? 0xa52c3c : s.y == s.h - 2 ? 0x50b85e : 0x19191c;
                case "5,2.5": return s -> !s.front() ? 0x222227 : s.x == s.w / 2 && s.y < 2 ? 0xe9e9e9 : solid(BAKELITE, s);
                case "7,2.5": return light(0xc63f51, 0xa52c3c, 0x772434);
                case "8.75,2.5": return light(0x5ad16a, 0x50b85e, 0x285e39);
                case "10.5,2.5": return light(0x3b65af, 0x395ca1, 0x313969);
                case "12.5,2.5": return light(0xec9e37, 0xd08736, 0x9b5a34);
                case "14.25,2.5": return light(0x676161, 0x595858, 0x3f3e42);
                case "0,4.75": return light(0xff7a78, 0xd8404a, 0x902d36);
                case "1.5,4.75": return light(0xf6ee7a, 0xdcda36, 0xa98f2a);
                case "3,4.75": return light(0x8fd8ff, 0x3fa4e8, 0x395ca1);
                case "4.5,4.75": return light(0xa8f0a8, 0x5ad16a, 0x2d6f40);
                case "6,4.75": return light(0x595858, 0x3f3e42, 0x2b2b2e);
                case "7.5,4.75", "10.75,4.75": return light(0xd8404a, 0xc63f51, 0x902d36);
                case "9.25,4.75": return light(0x5ad16a, 0x5ad16a, 0x2d6f40);
                case "12.25,4.75", "0,7.5": return s -> {
                    if (s.y == 0 || s.y == s.h - 1) return tone(COPPER, s.x == 0 ? 1 : 0.6);
                    if (key.equals("0,7.5") && s.front() && s.y == 1) return 0xc63f51;
                    return s.x == s.w - 1 ? WHITE[2] : s.x == 0 ? WHITE[4] : WHITE[3];
                };
                case "0,10.75": return s -> s.front() && s.x % 2 == 1 && s.y > 0 && s.y < s.h - 1 && s.x < s.w - 1 ? 0x353438 : solid(ZINC, s);
                case "7.5,10.75": return of(BAKELITE);
                case "5,10.75": return of(ZINC);
                case "0,13": return winding(true);
                case "1.5,13": return s -> s.x % 2 == 0 ? 0x6e6d66 : 0x4a4949;
                case "3.5,13": return core(0x6b4329, 0x4c3a28);
                case "4.5,13": return core(0x353438, 0x222227);
                case "5.5,13": return core(0xa4a2a2, 0x757171);
                case "6.5,13": return core(0x395ca1, 0x313969);
                case "7.5,13": return s -> s.y / 1 % 2 == 0 ? GREEN[6] : 0xd1c62c;
                case "9,13": return of(BAKELITE);
            }
        }
        if (texture.equals("panel_door")) {
            switch (key) {
                case "0,0": return id.equals("door_plate_dyed") ? s -> doorPlate(TINT, s) : s -> doorPlate(ZINC, s);
                case "8,0": return s -> s.edge() ? 0x595858 : noise(s.x / 2, s.y, 3) > 0.8 ? 0x707372 : 0x626362;
                // The terminals of the switch, the LED and the fan.
                case "0,9": return s -> (s.front() || s.face.equals("up")) && (s.x == 3 || s.x == 5 || s.x == 10 || s.x == 12) ? COPPER[s.front() ? 4 : 6] : solid(ZINC, s);
                case "8.25,0.25": return id.startsWith("door_fan_guard") ? of(IRON) : e.getAsJsonArray("to").get(2).getAsDouble() - e.getAsJsonArray("from").get(2).getAsDouble() < 0.3 ? of(IRON) : of(ZINC);
                case "0.25,10.25": return s -> 0x222227;
                case "0,10": return of(BAKELITE);
                case "2.5,10.5": return of(LENS);
                case "4,10": return of(BRASS);
                case "5,10": return s -> s.front() && s.y == 0 ? 0xe9e9e9 : solid(RED, s);
                case "6.5,10.5": return light(0xa8f0a8, 0x5ad16a, 0x50b85e);
            }
        }
        if (texture.startsWith("fan_"))
            return of(Map.of("fan_dc_12v", GRAY, "fan_dc_24v", BLUE, "fan_dc_36v", GREEN, "fan_dc_48v", ORANGE,
                    "fan_ac_120v", WHITE, "fan_ac_220v", BRASS, "fan_ac_380v", RED).get(texture));
        if (texture.equals("cable")) {
            int[] ramp = id.startsWith("cord") ? new int[]{0x6b3f2c, 0x8e4f34, 0xa96634, 0xb67134} : CABLE;
            return s -> {
                boolean end = s.face.equals("north") || s.face.equals("south");
                boolean lying = s.face.equals("up") || s.face.equals("down");
                int across = lying ? s.x : s.y, along = lying ? s.y : s.x;
                if (end) return s.edge() ? ramp[1] : COPPER[5];
                return ramp[across == 0 ? 2 : across == (lying ? s.w : s.h) - 1 ? 0 : noise(along / 2, across, 5) > 0.6 ? 3 : 2];
            };
        }
        // What is left are the housings.
        switch (key) {
            case "0,0": return of(base(id));
            case "0,6.5": return s -> s.front() ? front(s) : solid(base(id), s);
            case "8.5,0": return terminal(COPPER);
            case "10.5,2.5": return terminal(WHITE);
            case "10.5,0": return s -> s.front() ? s.y == 0 ? BRASS[4] : BRASS[2] : BRASS[1];
            case "0,11.5": return id.contains("dial") || id.contains("thermal")
                    ? s -> !s.front() ? WHITE[1] : s.x == s.w / 2 && s.y < 2 ? 0xa52c3c : solid(WHITE, s) : of(BAKELITE);
            case "3,11.5": return id.contains("rcd") ? light(0x3b65af, 0x395ca1, 0x313969) : light(0xc63f51, 0xa52c3c, 0x772434);
            case "5,11.5": return light(0xec9e37, 0xde9236, 0xa96634);
        }
        throw new IllegalStateException(id + ": unknown element " + texture + " " + key);
    }

    static Paint core(int bright, int dark) { return s -> s.x == s.w - 1 ? dark : bright; }

    /** Pressed sheet metal with rivets, like the panel behind it. */
    static int doorPlate(int[] ramp, Spot s) {
        int d = Math.min(Math.min(s.x, s.w - 1 - s.x), Math.min(s.y, s.h - 1 - s.y));
        if (Math.min(s.w, s.h) < 4) return tone(ramp, 0.4);
        if (d == 0) return tone(ramp, s.y == 0 || s.x == 0 ? 0.55 : 0.2);
        if (d == 1) return tone(ramp, Math.min(s.x, s.w - 1 - s.x) == 1 && Math.min(s.y, s.h - 1 - s.y) == 1 ? 0.1 : 0.72);
        if (d == 2) return tone(ramp, s.y == 2 || s.x == 2 ? 0.3 : 0.86);
        double blot = noise(s.x / 3, s.y / 2, 11);
        return tone(ramp, blot > 0.75 ? 0.72 : 0.57);
    }

    // ---- details that the bare shapes do not have

    static void box(List<Part> out, String texture, Paint paint, double... c) {
        JsonObject e = new JsonObject();
        JsonArray from = new JsonArray(), to = new JsonArray();
        for (int i = 0; i < 3; i++) { from.add(c[i]); to.add(c[i + 3]); }
        e.add("from", from);
        e.add("to", to);
        JsonObject faces = new JsonObject();
        for (String f : new String[]{"north", "east", "south", "west", "up", "down"}) faces.add(f, new JsonObject());
        e.add("faces", faces);
        out.add(new Part(e, texture, paint));
    }

    /** The devices that are clipped onto the rail. */
    static boolean onRail(String id) {
        return id.matches("contactor_\\d+a|thermal_relay|rcd_\\d+ma|breaker_3p|mccb|fuse_base|cable_entry|aux_relay_.*|soft_starter|inverter"
                + "|time_relay|phase_relay|surge_arrester|busbar|terminal_block|phase_lamps|plc");
    }

    /** Tab that releases the device from the rail. */
    static void foot(String id, List<Part> out, double x) {
        box(out, id, of(ORANGE), x - 1, 1.2, 12.6, x + 1, 2, 14);
    }

    /** The old housings filled the panel to its back, where the rail is now. */
    static void makeRoom(String id, String key, JsonObject e) {
        if (!onRail(id) && !id.startsWith("transformer_3p"))
            return;
        JsonArray from = e.getAsJsonArray("from"), to = e.getAsJsonArray("to");
        if (key.equals("0,0") && onRail(id)) to.set(2, new JsonPrimitive(14));
        if ((key.equals("8.5,0") || key.equals("10.5,2.5")) && onRail(id)) to.set(2, new JsonPrimitive(14.4));
        if (key.equals("0,6.5")) {
            from.set(0, new JsonPrimitive(2));
            to.set(0, new JsonPrimitive(14));
        }
    }

    // ---- half as wide devices, modelled in the right half of the panel

    static void half(String id, List<Part> out) {
        boolean transformer = id.startsWith("transformer");
        box(out, id, of(ZINC), 2, 4, 10, 8, 12, 14);
        box(out, id, s -> !s.front() ? solid(ZINC, s) : s.y < 2 ? (s.y == 0 ? CREAM[3] : s.x == 0 || s.x == s.w - 1 ? CREAM[1] : CREAM[2])
                : transformer ? laminated().at(s) : solid(ZINC, s), 2, 5, 8.6, 8, 11, 10);
        for (double x : new double[]{2.1, 5.1})
            for (double y : new double[]{2, 12})
                box(out, id, terminal(COPPER), x, y, 12, x + 2.8, y + 2, 14.4);
        foot(id, out, 5);
    }

    static void coilHalf(List<Part> out, double dx, double dy) {
        box(out, "parts", s -> !s.front() ? 0x545353 : s.x == 0 || s.x == s.w - 1 ? (s.y % 2 == 0 ? 0x6e6d66 : 0x4a4949)
                : winding(true).at(new Spot(s.model(), s.face(), s.x - 1, s.y, s.w - 2, s.h)), 6 + dx, 6 + dy, 7.8, 10 + dx, 10 + dy, 8.9);
    }

    static void grilleHalf(List<Part> out, double dx, double dy) {
        box(out, "parts", s -> s.front() && s.y % 2 == 1 && s.x > 0 && s.x < s.w - 1 ? 0x353438 : solid(ZINC, s), 6 + dx, 6 + dy, 8.2, 10 + dx, 10 + dy, 8.9);
    }

    static void rails(Path shapes, Map<Path, JsonObject> models) throws Exception {
        JsonObject display = JsonParser.parseString(Files.readString(shapes.resolve("item").resolve("plc.json"))).getAsJsonObject().getAsJsonObject("display");
        List<String> ids = new ArrayList<>();
        try (var files = Files.list(shapes.resolve("block"))) {
            files.map(p -> p.getFileName().toString().replace(".json", "")).filter(id -> id.matches("transformer_\\d\\d\\d_.*|smps_.*")).sorted().forEach(ids::add);
        }
        for (String id : ids) {
            List<Part> block = new ArrayList<>(), item = new ArrayList<>();
            half(id, block);
            half(id, item);
            if (id.startsWith("transformer")) coilHalf(item, -2.3, -1);
            else grilleHalf(item, -2.3, -1);
            models.put(Path.of("block", id + ".json"), model(id, block, null, true));
            models.put(Path.of("item", id + ".json"), item(id, item, 3, 0, display));
        }
        List<Part> coil = new ArrayList<>(), grille = new ArrayList<>();
        coilHalf(coil, 0, 0);
        grilleHalf(grille, 0, 0);
        models.put(Path.of("block", "part", "coil_half.json"), model("coil_half", coil, null, true));
        models.put(Path.of("block", "part", "grille_half.json"), model("grille_half", grille, null, true));

        // The rail: a hat profile with slots for the screws.
        for (boolean item : new boolean[]{false, true}) {
            List<Part> rail = new ArrayList<>();
            Paint web = s -> s.front() && s.y == s.h / 2 && s.x % 4 != 0 && s.x % 4 != 3 ? 0x353438 : solid(ZINC, s);
            Paint lip = s -> s.front() ? (s.y == 0 ? ZINC[7] : ZINC[4]) : ZINC[5];
            box(rail, "rail", web, 2, 6.5, 15.2, 14, 9.5, 15.6);
            box(rail, "rail", lip, 2, 9.5, 14.4, 14, 9.9, 15.6);
            box(rail, "rail", lip, 2, 6.1, 14.4, 14, 6.5, 15.6);
            box(rail, "rail", lip, 2, 9.9, 14.2, 14, 10.9, 14.6);
            box(rail, "rail", lip, 2, 5.1, 14.2, 14, 6.1, 14.6);
            if (item) models.put(Path.of("item", "din_rail.json"), item("din_rail", rail, 0, -6.5, display));
            else models.put(Path.of("block", "din_rail.json"), model("din_rail", rail, null, true));
            // The same profile where the walls of two panels would be.
            for (int side = 0; side < 2 && !item; side++) {
                List<Part> end = new ArrayList<>();
                for (Part p : rail) {
                    JsonArray a = p.json.getAsJsonArray("from"), b = p.json.getAsJsonArray("to");
                    box(end, "rail", p.paint == web ? plain(ZINC[4]) : p.paint, side == 0 ? 14 : 0, a.get(1).getAsDouble(), a.get(2).getAsDouble(), side == 0 ? 16 : 2, b.get(1).getAsDouble(), b.get(2).getAsDouble());
                }
                models.put(Path.of("block", side == 0 ? "din_rail_left.json" : "din_rail_right.json"), model("din_rail_end", end, null, true));
            }
        }

        // The comb: an insulated bar, and pins that reach into the clamps.
        Paint bar = s -> s.face().equals("down") ? COPPER[4] : s.y == 0 ? 0x494848 : s.y == s.h - 1 ? 0x222227 : 0x353438;
        List<Part> unit = new ArrayList<>(), pin = new ArrayList<>(), comb = new ArrayList<>();
        box(unit, "rail", bar, 0, 13.6, 10, 1, 15.6, 11.6);
        box(pin, "rail", of(COPPER), -0.5, 12.6, 10.6, 0.5, 13.6, 12.1);
        models.put(Path.of("block", "comb_bar.json"), model("comb_bar", unit, null, true));
        models.put(Path.of("block", "comb_pin.json"), model("comb_pin", pin, null, true));
        box(comb, "rail", s -> s.front() && s.y == 1 && s.w > 4 && s.x % 3 == 1 ? new int[]{0x6b4329, 0x222227, 0xa4a2a2, 0x395ca1}[s.x / 3 % 4] : bar.at(s), 1, 8, 7, 15, 11, 9);
        for (double x = 2; x < 15; x += 3) box(comb, "rail", of(COPPER), x, 5, 7.5, x + 1, 8, 8.5);
        models.put(Path.of("item", "comb_busbar.json"), item("comb_busbar", comb, 0, 0, display));
    }

    static JsonObject item(String id, List<Part> parts, double dx, double dz, JsonObject display) {
        JsonObject model = model(id, parts, null, true);
        for (JsonElement e : model.getAsJsonArray("elements"))
            for (String end : new String[]{"from", "to"}) {
                JsonArray c = e.getAsJsonObject().getAsJsonArray(end);
                c.set(0, new JsonPrimitive(Math.round((c.get(0).getAsDouble() + dx) * 1000) / 1000d));
                c.set(2, new JsonPrimitive(Math.round((c.get(2).getAsDouble() + dz) * 1000) / 1000d));
            }
        model.addProperty("gui_light", "front");
        model.add("display", display);
        return model;
    }

    static void details(String id, List<Part> out) {
        if (onRail(id))
            foot(id, out, 8);
        if (id.matches("inverter|soft_starter"))
            for (int x = 3; x < 13; x += 2)
                box(out, id, of(IRON), x + 0.5, 11, 8.8, x + 1.5, 12, 10);
        else if (id.matches("contactor_\\d+a"))
            for (int x = 3; x < 13; x += 3)
                box(out, id, of(BAKELITE), x, 11, 9, x + 1, 12, 10);
        else if (id.matches("breaker_3p|mccb"))
            for (double x : new double[]{2, 5.5, 9.5, 13})
                box(out, id, of(id.equals("mccb") ? BAKELITE : WHITE), x, 12, 11, x + 1, 13, 14);
        else if (id.equals("surge_arrester"))
            for (double x : new double[]{3, 5.5, 8, 10.5})
                box(out, id, of(BROWN), x, 11, 9, x + 2, 11.8, 10);
    }

    // ---- motors: built from the same numbers as in MotorKind.java

    /** id, width, front, rear */
    static final Object[][] MOTORS = {
            {"three_phase_motor_1_5kw", 9, 5, 14}, {"three_phase_motor_3kw", 9.5, 4.5, 14.5}, {"three_phase_motor_5kw", 10, 4, 15},
            {"three_phase_motor", 10.5, 3.5, 15.5}, {"three_phase_motor_10kw", 11, 3, 16}, {"three_phase_motor_15kw", 11.5, 2, 16},
            {"three_phase_motor_20kw", 12, 2, 20}, {"three_phase_motor_30kw", 12.5, 2, 24}, {"three_phase_motor_40kw", 13, 2, 28},
            {"three_phase_motor_50kw", 13.5, 2, 32},
            {"single_phase_motor_0_37kw", 8, 6, 13.5}, {"single_phase_motor_0_75kw", 8.5, 5.5, 14}, {"single_phase_motor_1_1kw", 9, 5, 14.5},
            {"single_phase_motor_1_5kw", 9.5, 4.5, 15}, {"single_phase_motor", 10, 4, 15.5}, {"single_phase_motor_3kw", 10.5, 3.5, 16},
            {"three_phase_brake_motor_1_5kw", 9, 5, 16}, {"three_phase_brake_motor_5kw", 10, 3, 16},
            {"three_phase_brake_motor_10kw", 11, 2, 19}, {"three_phase_brake_motor_20kw", 12, 2, 23},
            {"three_phase_motor_690v_55kw", 13.8, 1.7, 32}, {"three_phase_motor_690v_75kw", 14.1, 1.4, 32}, {"three_phase_motor_690v_90kw", 14.4, 1.1, 32},
            {"three_phase_motor_690v_132kw", 14.5, 1.1, 42}, {"three_phase_motor_690v_200kw", 14.6, 1.1, 45}, {"three_phase_motor_690v_315kw", 14.8, 1.1, 48},
            {"three_phase_motor_75kw", 13.8, 1.7, 32}, {"three_phase_motor_110kw", 14.2, 1.4, 32}, {"three_phase_motor_160kw", 14.6, 1.1, 32},
            {"three_phase_dahlander_motor_5kw", 10, 4, 15}, {"three_phase_dahlander_motor_10kw", 11, 3, 16}, {"three_phase_dahlander_motor_20kw", 12, 2, 20},
            {"three_phase_slip_ring_motor_20kw", 12, 2, 24}, {"three_phase_slip_ring_motor_50kw", 13.5, 2, 32}, {"three_phase_slip_ring_motor_110kw", 14.2, 1.4, 32},
            {"three_phase_synchronous_motor_20kw", 12, 2, 24}, {"three_phase_synchronous_motor_50kw", 13.5, 2, 32}, {"three_phase_synchronous_motor_110kw", 14.2, 1.4, 32}};
    static final int[] YELLOW = {0x7a5a14, 0x8f6b18, 0xa57d1d, 0xbb9022, 0xcfa228, 0xdfb332, 0xecc548};
    static final int[] TEAL = {0x123c42, 0x164a51, 0x1b5860, 0x206670, 0x26757f, 0x2d848e, 0x38959f};

    static int[] shades(int[] ramp, int from, int to) { return Arrays.copyOfRange(ramp, from, to); }

    /** Around the shaft. The upper part leaves a gap for a sunken terminal box between z gap0 and gap1. */
    static void octagon(List<Part> out, String id, Paint paint, double w, double z0, double z1, double floor, double gap0, double gap1) {
        double h = w / 2, a = w * 0.32, d = w * 0.42;
        box(out, id, paint, 8 - h, 8 - a, z0, 8 + h, 8 + a, z1);
        box(out, id, paint, 8 - d, 8 - d, z0 + 0.03, 8 + d, Math.min(8 + d, floor), z1 - 0.03);
        upright(out, id, paint, 8 - a, 8 + a, 8 - h, 8 + h, z0 + 0.06, z1 - 0.06, floor, gap0, gap1);
    }

    static void upright(List<Part> out, String id, Paint paint, double x0, double x1, double y0, double y1, double z0, double z1,
                        double floor, double gap0, double gap1) {
        if (y1 <= floor || gap1 <= z0 || gap0 >= z1) {
            box(out, id, paint, x0, y0, z0, x1, y1, z1);
            return;
        }
        box(out, id, paint, x0, y0, z0, x1, floor, z1);
        if (gap0 > z0) box(out, id, paint, x0, floor, z0, x1, y1, gap0);
        if (gap1 < z1) box(out, id, paint, x0, floor, gap1, x1, y1, z1);
    }

    /** What is in front of the motors with terminals for their rotor, around the shaft, 5 pixels long. */
    static void rotorEnd(String id, double w, double f, List<Part> out) {
        double end = f + 5;
        if (id.contains("slip_ring")) {
            // Three rings with their brushes behind a cage.
            octagon(out, id, of(BAKELITE), w * 0.5, f + 0.8, end, 99, 0, 0);
            for (int i = 0; i < 3; i++)
                octagon(out, id, of(COPPER), w * 0.62, f + 1.2 + 1.3 * i, f + 1.9 + 1.3 * i, 99, 0, 0);
            octagon(out, id, of(IRON), w * 0.8, f, f + 0.8, 99, 0, 0);
            for (double side : new double[]{-1, 1}) {
                box(out, id, of(ZINC), 8 + side * w * 0.36 - 0.4, 8 - 0.6, f + 0.5, 8 + side * w * 0.36 + 0.4, 8 + 0.6, end);
                box(out, id, of(ZINC), 8 - 0.6, 8 + side * w * 0.36 - 0.4, f + 0.5, 8 + 0.6, 8 + side * w * 0.36 + 0.4, end);
            }
        } else {
            // A small generator for the magnet of the rotor.
            octagon(out, id, of(ZINC), w * 0.6, end - 1, end, 99, 0, 0);
            octagon(out, id, of(shades(TEAL, 0, 4)), w * 0.52, f + 1, end - 1, 99, 0, 0);
            octagon(out, id, of(BRASS), w * 0.56, end - 2.7, end - 2, 99, 0, 0);
            octagon(out, id, of(IRON), w * 0.4, f, f + 1, 99, 0, 0);
        }
    }

    /** Other looks of the motors, see MotorStyle. They have the same size, and their terminals are at the same places. */
    static class MotorStyles {
        static final String[] NAMES = {"", "_cast", "_open", "_classic", "_heavy"};
        static final int[] STEEL = {0x4a5157, 0x5b636a, 0x6f7880, 0x838d95, 0x98a2a9, 0xadb6bb};
        static final int[] ANDESITE = {0x5a5d58, 0x6b6f69, 0x7d827a, 0x8b9088, 0x989d94, 0xa7aca2};
        static final int[] DARK = {0x1d1e21, 0x26272b, 0x303236, 0x3a3c41, 0x46494e, 0x54575d};
        static final int[] COPPERY = {0x8a4430, 0x9a4e36, 0xb25c40, 0xbf6848, 0xcd7050, 0xd87a58};
        static String tex;

        static void b(List<Gorunum.Part> o, Gorunum.Paint p, double x1, double y1, double z1, double x2, double y2, double z2) {
            Gorunum.box(o, tex, p, x1, y1, z1, x2, y2, z2);
        }

    static int noise(Gorunum.Spot s, int n) {
        return Math.floorMod((s.x() * 73856093 ^ s.y() * 19349663 ^ s.face().hashCode() * 83492791) >> 4, n);
    }

    /** Darker at its edges, with a few spots. */
    static Gorunum.Paint cast(int[] r) {
        return s -> r[Math.max(0, Math.min(r.length - 1, (s.edge() && s.w() > 2 && s.h() > 2 ? 1 : r.length / 2) + (noise(s, 6) == 0 ? 1 : noise(s, 7) == 0 ? -1 : 0)))];
    }

    static Gorunum.Paint flat(int c) { return s -> c; }

    /** Square, with one step at its corners. */
    static void round(List<Gorunum.Part> o, Gorunum.Paint p, double w, double z0, double z1) {
        double h = w / 2, c = w > 7 ? 1 : 0.6;
        b(o, p, 8 - h, 8 - h + c, z0, 8 + h, 8 + h - c, z1);
        b(o, p, 8 - h + c, 8 - h, z0 + 0.02, 8 + h - c, 8 + h, z1 - 0.02);
    }

    /** Straight fins: flat ones on both sides, upright ones above and below. @param step from one to the next */
    static void fins(List<Gorunum.Part> o, Gorunum.Paint p, double w, double thick, double z0, double z1, double step) {
        double h = w / 2;
        int n = (int) ((h - 1 - thick / 2) / step);
        for (int i = -n; i <= n; i++) {
            b(o, p, 8 - h, 8 + i * step - thick / 2, z0, 8 + h, 8 + i * step + thick / 2, z1);
            b(o, p, 8 + i * step - thick / 2, 8 - h, z0 + 0.02, 8 + i * step + thick / 2, 8 + h, z1 - 0.02);
        }
    }

    /** In the corners. @param eight also in the middle of the sides */
    static void bolts(List<Gorunum.Part> o, Gorunum.Paint p, double radius, double size, double z0, double z1, boolean eight) {
        for (int x = -1; x <= 1; x++)
            for (int y = -1; y <= 1; y++)
                if (x != 0 && y != 0 || eight && (x != 0 || y != 0))
                    b(o, p, 8 + x * radius - size, 8 + y * radius - size, z0, 8 + x * radius + size, 8 + y * radius + size, z1);
    }
    static Gorunum.Paint grille(int[] r) {
        return s -> s.face().equals("south") ? (s.x() + s.y()) % 2 == 0 ? 0x151517 : r[3] : cast(r).at(s);
    }

    /** The grille of a fan: bars in front of something dark */
    static void fan(List<Gorunum.Part> o, int[] r, double w, double z) {
        round(o, flat(0x151517), w - 1.6, z - 0.3, z + 0.05);
        double h = (w - 1.4) / 2;
        int n = Math.max(1, (int) (h / 1.7));
        for (int i = -n; i <= n; i++) {
            double c = 8 + i * h / (n + 0.4), reach = Math.abs(i) == n ? h - 0.8 : h;
            b(o, flat(r[3]), c - 0.25, 8 - reach, z, c + 0.25, 8 + reach, z + 0.25);
            b(o, flat(r[2]), 8 - reach, c - 0.25, z + 0.02, 8 + reach, c + 0.25, z + 0.3);
        }
        round(o, flat(r[1]), 2.6, z, z + 0.45);
    }

    static void rotorEnd(List<Gorunum.Part> o, String id, int[] ramp, double w, double f, int[] metal) {
        if (id.contains("slip_ring")) {
            round(o, cast(DARK), w * 0.5, f + 0.7, f + 5);
            for (int i = 0; i < 3; i++) round(o, s -> s.edge() ? 0xb25c40 : 0xd87a58, w * 0.64, f + 1.1 + 1.3 * i, f + 1.9 + 1.3 * i);
            round(o, cast(metal), w * 0.84, f, f + 0.8);
            bolts(o, cast(STEEL), w * 0.33, 0.35, f + 0.4, f + 5, false);
            // Brushes
            b(o, cast(Gorunum.BRASS), 7.2, 8 + w * 0.3, f + 1, 8.8, 8 + w * 0.42, f + 4.6);
        } else {
            round(o, cast(metal), w * 0.66, f + 4.1, f + 5);
            round(o, cast(ramp), w * 0.58, f + 0.9, f + 4.1);
            round(o, cast(Gorunum.BRASS), w * 0.61, f + 2.2, f + 2.9);
            round(o, cast(metal), w * 0.46, f, f + 0.9);
        }
    }


        /** Of the terminal box, and of its lid. */
        static int[] wall(int style) { return style == 1 ? COPPERY : style == 2 ? IRON : style == 3 ? ZINC : DARK; }

        static int[] lid(int style, int[] ramp) { return style == 1 ? ANDESITE : style == 2 ? BRASS : new int[]{ramp[2], ramp[3], ramp[4], ramp[5], ramp[6]}; }

        /** Everything but the terminal box. */
        static void body(String id, int style, double w, double f, double r, List<Gorunum.Part> o) {
            tex = id + NAMES[style];
            // The fan sticks out a bit.
            r -= 0.2;
            int[] ramp = motorColor(id);
            boolean single = id.startsWith("single"), special = id.contains("slip_ring") || id.contains("synchronous"), brake = id.contains("brake");
            if (special) {
                rotorEnd(o, id, ramp, w, f, style == 1 ? ANDESITE : style == 3 ? STEEL : IRON);
                f += 5;
            }
            double zb = f + 1.5, z1 = r - (r > 16 ? 4 : 2.6), h = w / 2, length = single ? 5 : 6;
            if (style == 1) {
            // As Create would build it: painted barrel between andesite rings, held by brass bands
            round(o, cast(Gorunum.BRASS), 6.4, f - 0.7, f);
            round(o, cast(ANDESITE), w, f, f + 1.5);
            bolts(o, cast(Gorunum.BRASS), h - 1.3, 0.45, f - 0.3, f, true);
            round(o, cast(ramp), w - 1.2, f + 1.5, z1);
            fins(o, s -> s.y() == 0 || s.x() == 0 ? ramp[6] : ramp[4], w - 0.1, 1, f + 2.4, z1 - 0.8, 2);
            round(o, cast(Gorunum.BRASS), w + 0.25, f + 1.5, f + 2.3);
            round(o, cast(Gorunum.BRASS), w + 0.25, z1 - 0.8, z1);
            round(o, cast(ANDESITE), w - 0.1, z1, r - 0.3);
            fan(o, ANDESITE, w, r - 0.3);
            for (double z : new double[]{f + 2.4, z1 - 3}) {
                b(o, cast(ANDESITE), 8 - h * 0.95, 0, z, 8 + h * 0.95, 1.4, z + 2.2);
                for (int s = -1; s <= 1; s += 2) b(o, cast(ANDESITE), 8 + s * h * 0.55 - 0.8, 1.4, z + 0.3, 8 + s * h * 0.55 + 0.8, 8 - h * 0.6, z + 1.9);
            }

            } else if (style == 2) {
                // Open: the windings can be seen between the bars of the frame
            round(o, cast(Gorunum.BRASS), 6.6, f - 0.8, f);
            round(o, cast(Gorunum.IRON), w, f, f + 1.8);
            bolts(o, cast(STEEL), h - 1.3, 0.45, f - 0.35, f, true);
            round(o, s -> {
                int along = s.w() > s.h() ? s.x() : s.y();
                return along % 2 == 0 ? 0xc56c4a : 0x8a4430;
            }, w - 2.4, f + 1.8, z1);
            round(o, cast(DARK), w - 2, (f + 1.8 + z1) / 2 - (z1 - f) * 0.22, (f + 1.8 + z1) / 2 + (z1 - f) * 0.22);
            fins(o, cast(ramp), w - 0.3, 1.2, f + 1.8, z1, w > 9 ? 3 : 2.4);
            for (double z : r > 16 ? new double[]{f + 1.8, (f + z1) / 2 + 0.6, z1 - 0.8} : new double[]{f + 1.8, z1 - 0.8}) round(o, cast(ramp), w + 0.15, z, z + 0.9);
            round(o, cast(Gorunum.IRON), w, z1, r - 0.3);
            round(o, cast(Gorunum.BRASS), w + 0.2, r - 1.3, r - 0.6);
            fan(o, Gorunum.IRON, w, r - 0.3);
            for (int s = -1; s <= 1; s += 2) {
                b(o, cast(Gorunum.IRON), 8 + s * h * 0.7 - 1.1, 0, f + 0.4, 8 + s * h * 0.7 + 1.1, 1.3, r - 1);
                for (double z : new double[]{f + 0.8, z1 - 0.2}) b(o, cast(ramp), 8 + s * h * 0.62 - 0.8, 1.3, z, 8 + s * h * 0.62 + 0.8, 8 - h * 0.5, z + 1.6);
            }

            } else if (style == 3) {
            // The motors as they were, with cleaner shapes and some brass
            round(o, cast(Gorunum.BRASS), 6.2, f - 0.6, f);
            b(o, cast(new int[]{ramp[2], ramp[3], ramp[4], ramp[5], ramp[6]}), 8 - h, 8 - h + 1.6, f, 8 + h, 8 + h - 1.6, f + 1.6);
            b(o, cast(new int[]{ramp[2], ramp[3], ramp[4], ramp[5], ramp[6]}), 8 - h + 1.6, 8 - h, f + 0.02, 8 + h - 1.6, 8 + h, f + 1.58);
            b(o, cast(ramp), 8 - h + 0.8, 8 - h + 0.8, f + 0.04, 8 + h - 0.8, 8 + h - 0.8, f + 1.56);
            bolts(o, cast(STEEL), h - 1.7, 0.5, f - 0.4, f + 0.1, false);
            round(o, flat(ramp[1]), w - 2, f + 1.6, z1);
            for (int i = -2; i <= 2; i++) {
                double c = 8 + i * w * 0.155;
                b(o, q -> q.y() == 0 && q.w() > q.h() ? ramp[6] : (q.x() + q.y()) % 5 == 0 ? ramp[3] : ramp[4], 8 - h, c - 0.55, f + 1.6, 8 + h, c + 0.55, z1);
                b(o, q -> (q.x() + q.y()) % 5 == 0 ? ramp[4] : ramp[5], c - 0.55, 8 - h, f + 1.62, c + 0.55, 8 + h, z1 - 0.02);
            }
            round(o, cast(Gorunum.BRASS), w + 0.1, z1 - 0.1, z1 + 0.7);
            round(o, cast(Gorunum.IRON), w - 0.3, z1 + 0.7, r - 0.5);
            b(o, grille(Gorunum.IRON), 8 - h + 1.3, 8 - h + 1.3, r - 0.6, 8 + h - 1.3, 8 + h - 1.3, r - 0.35);
            round(o, cast(Gorunum.IRON), 3, r - 0.4, r - 0.1);
            for (double z : new double[]{f + 1.9, z1 - 2.4}) {
                b(o, cast(Gorunum.IRON), 8 - h - 0.6, 0, z, 8 + h + 0.6, 1, z + 2);
                b(o, cast(ramp), 8 - h * 0.7, 1, z + 0.3, 8 + h * 0.7, 8 - h + 1.2, z + 1.7);
            }

            } else {
                // Heavy industry: dark below, painted above, with cooling ducts along both sides
            round(o, cast(STEEL), 6.4, f - 0.8, f);
            Gorunum.Paint hazard = q -> q.face().equals("north") || q.face().equals("south") ? cast(DARK).at(q) : (q.x() + q.y()) % 4 < 2 ? 0xe8b81c : 0x19191c;
            round(o, cast(DARK), w - 0.6, f, r - 0.5);
            round(o, hazard, w, f + 0.2, f + 1.7);
            bolts(o, cast(STEEL), h - 1.4, 0.55, f - 0.4, f + 0.1, true);
            double low = 8 - h * 0.35;
            b(o, cast(ramp), 8 - h + 0.8, low, f + 1.7, 8 + h - 0.8, 8 + h, z1);
            Gorunum.Paint louver = q -> q.face().equals("east") || q.face().equals("west") ? q.x() == 0 || q.x() == q.w() - 1 ? ramp[2] : q.y() % 2 == 0 ? ramp[5] : ramp[1] : ramp[5];
            for (int x = -1; x <= 1; x += 2)
                b(o, louver, Math.min(8 + x * (h + 0.35), 8 + x * (h - 1.5)), low + 0.6, f + 2.4, Math.max(8 + x * (h + 0.35), 8 + x * (h - 1.5)), 8 + h - 1.3, z1 - 0.7);
            if (zb + length + 4 < z1) {
                // Air goes over the back to the front.
                double top = Math.min(16, 8 + h + 1.6);
                b(o, cast(ramp), 8 - h * 0.45, 8 + h - 0.1, zb + length + 1.6, 8 + h * 0.45, top, r - 0.8);
                b(o, q -> q.y() % 2 == 0 ? ramp[1] : ramp[5], 8 - h * 0.45 - 0.15, 8 + h + 0.2, zb + length + 3, 8 + h * 0.45 + 0.15, top - 0.35, z1 - 1);
            }
            round(o, cast(ramp), w, z1, r - 0.6);
            fan(o, DARK, w - 0.6, r - 0.5);
            for (int x = -1; x <= 1; x += 2) b(o, cast(STEEL), 8 + x * (h - 1.2) - 1.2, 0, f + 0.6, 8 + x * (h - 1.2) + 1.2, Math.max(1.3, 8 - h + 0.4), r - 1);

            }
            if (id.contains("dahlander"))
                // Two bands for two speeds.
                for (double z : new double[]{z1 - 1.5, z1 - 3.2}) round(o, cast(ORANGE), w + 0.4, z, z + 0.8);
            // Name plate, with rows of text
        double pz = (f + 1.5 + z1) / 2, pl = Math.min(4.4, z1 - f - 3);
        for (int s : single ? new int[]{-1} : new int[]{-1, 1})
            b(o, q -> q.edge() ? 0x7d5230 : q.y() % 2 == 1 ? 0x8a6a38 : 0xdcb35c, 8 + s * h - 0.15, 6.6, pz - pl / 2, 8 + s * h + 0.15, 9.4, pz + pl / 2);
        if (single) {
            // Capacitor
            b(o, cast(DARK), 8 + h - 0.3, 7, f + 2, 8 + h + 2.3, 9.8, z1 - 0.3);
            b(o, cast(Gorunum.BRASS), 8 + h - 0.3, 6.9, f + 3, 8 + h + 2.4, 9.9, f + 3.6);
        }
        if (brake) {
            round(o, cast(Gorunum.RED), w + 0.3, r - 2.2, r - 1);
            b(o, cast(STEEL), 8 + h - 0.2, 8, r - 2, 8 + h + 0.7, 12, r - 1.2);
            b(o, cast(Gorunum.RED), 8 + h - 0.35, 12, r - 2.15, 8 + h + 0.85, 13.2, r - 1.05);
        }
        if (style != 4 && r > 16 && zb + length + 5 < z1) {
            // To lift it
            double z = zb + length + 3, y = 8 + h;
            b(o, cast(STEEL), 7.4, y - 0.4, z, 8.6, y + 0.3, z + 1.2);
            b(o, cast(STEEL), 6.8, y + 0.3, z + 0.35, 7.5, y + 1.9, z + 0.85);
            b(o, cast(STEEL), 8.5, y + 0.3, z + 0.35, 9.2, y + 1.9, z + 0.85);
            b(o, cast(STEEL), 6.8, y + 1.9, z + 0.35, 9.2, y + 2.5, z + 0.85);
        }

            carve(o, 8 - (single ? 3 : 4), 8 + (single ? 3 : 4), Math.min(8 + h, 13.6), zb, zb + length);
        }

        /** Makes room for the inside of the terminal box, which is sunk into the big ones. */
        static void carve(List<Gorunum.Part> parts, double x0, double x1, double floor, double z0, double z1) {
            for (Gorunum.Part p : List.copyOf(parts)) {
                double[] c = new double[6];
                for (int i = 0; i < 3; i++) {
                    c[i] = p.json.getAsJsonArray("from").get(i).getAsDouble();
                    c[i + 3] = p.json.getAsJsonArray("to").get(i).getAsDouble();
                }
                if (c[4] <= floor + 0.01 || c[3] <= x0 || c[0] >= x1 || c[5] <= z0 || c[2] >= z1)
                    continue;
                parts.remove(p);
                double[][] rest = {{c[0], c[1], c[2], c[3], Math.min(c[4], floor), c[5]}, {c[0], Math.max(c[1], floor), c[2], c[3], c[4], z0}, {c[0], Math.max(c[1], floor), z1, c[3], c[4], c[5]},
                        {c[0], Math.max(c[1], floor), Math.max(c[2], z0), x0, c[4], Math.min(c[5], z1)}, {x1, Math.max(c[1], floor), Math.max(c[2], z0), c[3], c[4], Math.min(c[5], z1)}};
                for (double[] n : rest)
                    if (n[3] - n[0] > 0.02 && n[4] - n[1] > 0.02 && n[5] - n[2] > 0.02)
                        Gorunum.box(parts, p.texture, p.paint, n);
            }
        }
    }
    static void motor(String id, double w, double f, double r, List<Part> out, List<Part> lid) {
        motor(id, w, f, r, out, lid, 0);
    }

    /** @param style see MotorStyles */
    static void motor(String id, double w, double f, double r, List<Part> out, List<Part> lid, int style) {
        String skin = id + MotorStyles.NAMES[style];
        boolean special = id.contains("slip_ring") || id.contains("synchronous");
        if (style > 0)
            MotorStyles.body(id, style, w, f, r, out);
        else if (special)
            rotorEnd(id, w, f, out);
        // See MotorKind, which puts the terminal box there too.
        if (special) f += 5;
        boolean single = id.startsWith("single");
        int[] ramp = motorColor(id);
        double h = w / 2, top = 8 + h, half = single ? 3 : 4, length = single ? 5 : 6;
        double floor = Math.min(top, 13.6), upper = Math.min(15.5, floor + 2.4), zb = f + 1.5, ze = zb + length;
        double z0 = f + 1.5, z1 = r - 2.5;
        double x0 = 8 - half, x1 = 8 + half;

        if (style == 0) {
        // Bearing cover, end shield with bolts, body, fan cover.
        octagon(out, id, of(IRON), 7, f - 1, f, 99, 0, 0);
        Paint shield = of(shades(ramp, 1, 6));
        octagon(out, id, shield, w, f, z0, floor, zb, ze);
        for (double x : new double[]{-1, 1}) for (double y : new double[]{-1, 1})
            box(out, id, of(ZINC), 8 + x * w * 0.36 - 0.5, 8 + y * w * 0.36 - 0.5, f - 0.4, 8 + x * w * 0.36 + 0.5, 8 + y * w * 0.36 + 0.5, f);
        octagon(out, id, of(shades(ramp, 0, 3)), w - 1.5, z0, z1, floor, zb, ze);
        Paint cover = s -> {
            if (s.face.equals("south")) return s.edge() ? 0x404543 : (s.x + s.y) % 2 == 0 ? 0x19191c : 0x505351;
            return solid(IRON, s);
        };
        octagon(out, id, cover, w - 0.3, z1, r, floor, zb, ze);

        if (id.contains("brake")) {
            // The brake, with a lever to open it by hand.
            octagon(out, id, of(RED), w + 0.1, r - 1.7, r - 0.6, floor, zb, ze);
            box(out, id, of(ZINC), 8 + h - 0.2, 8, r - 1.6, 8 + h + 0.8, 11.5, r - 0.7);
            box(out, id, of(RED), 8 + h - 0.3, 11.5, r - 1.8, 8 + h + 0.9, 12.7, r - 0.5);
        }

        if (id.contains("dahlander"))
            // Two bands for two speeds.
            for (double z : new double[]{z1 - 1.5, z1 - 3.2})
                octagon(out, id, of(ORANGE), w + 0.3, z, z + 0.8, floor, zb, ze);
        if (id.matches(".*motor_(75|110|160|690v_132|690v_200|690v_315)kw")) {
            // It is too heavy for feet alone: two beams, and eyes to lift it.
            for (double side : new double[]{-1, 1}) {
                double x = 8 + side * w * 0.36;
                box(out, id, of(IRON), x - 1.1, 0, z0 - 0.6, x + 1.1, 1.3, z1 + 0.6);
                box(out, id, of(BRASS), 8 + side * (h - 0.6) - 0.5, 8 + w * 0.3, z1 - 1.6, 8 + side * (h - 0.6) + 0.5, 8 + w * 0.3 + 2, z1 - 0.6);
            }
            octagon(out, id, r > 32 ? of(BRASS) : of(ORANGE), w + 0.2, z1 - 3.4, z1 - 2.4, floor, zb, ze);
            if (r > 32) octagon(out, id, of(BRASS), w + 0.2, 20, 21, floor, zb, ze);
        }

        // Cooling fins, long ones on the sides and upright ones above and below.
        Paint fin = s -> {
            boolean side = s.face.equals("north") || s.face.equals("south");
            int along = s.face.equals("up") || s.face.equals("down") ? s.y : s.x;
            return side ? ramp[2] : ramp[noise(along / 3, s.h, s.w) > 0.7 ? 6 : noise(along / 2, s.w, 3) < 0.25 ? 4 : 5];
        };
        for (int i = -2; i <= 2; i++) {
            double c = i * w * 0.145;
            box(out, id, fin, 8 - h, 8 + c - 0.4, z0, 8 + h, 8 + c + 0.4, z1);
            upright(out, id, fin, 8 + c - 0.4, 8 + c + 0.4, 8 - h, top, z0, z1, floor, zb, ze);
        }

        // Feet.
        for (double z : new double[]{z0 + 0.2, z1 - 2.2}) {
            box(out, id, of(IRON), 8 - h - 0.8, 0, z, 8 + h + 0.8, 1, z + 2);
            box(out, id, of(shades(ramp, 0, 5)), 8 - w * 0.36, 1, z + 0.3, 8 + w * 0.36, 8 - w * 0.36, z + 1.7);
        }

        // Name plate.
        Paint plate = s -> s.edge() ? BRASS[1] : s.y % 2 == 1 && s.x % 4 != 0 ? 0x7d5230 : BRASS[3];
        double pz = (z0 + z1) / 2, pl = Math.min(5, z1 - z0 - 0.6);
        for (double side : single ? new double[]{-1} : new double[]{-1, 1})
            box(out, id, plate, 8 + side * h - 0.1, 6.5, pz - pl / 2, 8 + side * h + 0.1, 9.5, pz + pl / 2);
        if (single)
            box(out, id, of(BAKELITE), top - 1.4, 8.6, z0 + 0.3, top + 1.4, 11.4, z1 - 0.3);
        if (ze + 4 < z1)
            box(out, id, of(BRASS), 7.3, top - 0.2, ze + 2.6, 8.7, Math.min(16, top + 1.2), ze + 3.6);

        }
        // Terminal box.
        Paint wall = style > 0 ? MotorStyles.cast(MotorStyles.wall(style)) : s -> s.y == 0 ? ZINC[6] : solid(ZINC, s);
        Paint inside = s -> 0x353438;
        box(out, skin, inside, x0, floor - 0.3, zb, x1, floor + 0.3, ze);
        box(out, skin, wall, x0, floor, zb, x1, upper, zb + 0.6);
        box(out, skin, wall, x0, floor, ze - 0.6, x1, upper, ze);
        box(out, skin, wall, x0, floor, zb + 0.6, x0 + 0.6, upper, ze - 0.6);
        box(out, skin, wall, x1 - 0.6, floor, zb + 0.6, x1, upper, ze - 0.6);
        double zs = zb + (single ? 1.8 : 2);
        double[] studs = single ? new double[]{6.6, 9.4} : new double[]{5.6, 8, 10.4};
        box(out, skin, of(WHITE), x0 + 0.7, floor + 0.3, zs - 0.9, x1 - 0.7, floor + 0.7, zs + 0.9);
        for (double x : studs)
            box(out, skin, s -> s.face.equals("up") ? COPPER[6] : COPPER[3], x - 0.5, floor + 0.7, zs - 0.5, x + 0.5, floor + 1.3, zs + 0.5);
        if (!single) {
            // The other ends of the windings.
            box(out, skin, of(WHITE), 6.5, floor + 0.3, ze - 2.3, x1 - 0.7, floor + 0.7, ze - 0.7);
            for (double x : id.contains("synchronous") ? new double[]{8.9, 10.6} : new double[]{7.2, 8.9, 10.6})
                box(out, skin, s -> s.face.equals("up") ? COPPER[6] : COPPER[3], x - 0.5, floor + 0.7, ze - 2, x + 0.5, floor + 1.3, ze - 1);
        }
        double px = x0 + 1.4, pz1 = ze - 1.5;
        box(out, skin, s -> (s.x + s.y) % 2 == 0 ? GREEN[6] : 0xd1c62c, px - 0.8, floor + 0.3, pz1 - 0.8, px + 0.8, floor + 0.7, pz1 + 0.8);
        box(out, skin, s -> s.face.equals("up") ? BRASS[4] : BRASS[2], px - 0.45, floor + 0.7, pz1 - 0.45, px + 0.45, floor + 1.3, pz1 + 0.45);

        // Gland for the cable at the back.
        double gy = Math.max(floor + 1, top + 0.4);
        box(out, skin, s -> s.face.equals("south") && !(s.x == 0 || s.x == s.w - 1) ? 0x0f0f11 : 0x353438,
                8 - half * 0.5, gy - 0.7, ze, 8 + half * 0.5, Math.min(upper, gy + 0.7), ze + 0.8);

        Paint cap = s -> {
            Paint plain = style > 0 ? MotorStyles.cast(MotorStyles.lid(style, ramp)) : null;
            if (!s.face.equals("up")) return s.face.equals("down") ? solid(IRON, s) : plain != null ? plain.at(s) : ZINC[s.x % 3 == 0 ? 4 : 5];
            boolean corner = (s.x <= 1 || s.x >= s.w - 2) && (s.y <= 1 || s.y >= s.h - 2) && !s.edge();
            if (corner) return 0x494848;
            // A small warning sign.
            int cx = s.x - s.w / 2, cy = s.y - s.h / 2;
            if (cy == 0 && cx >= -1 && cx <= 1) return cx == 0 ? 0x2b2b2e : 0xd1c62c;
            if (cy == -1 && cx == 0) return 0xd1c62c;
            if (cy == 1 && cx >= -1 && cx <= 1) return 0xd1c62c;
            return plain != null ? plain.at(s) : solid(ZINC, s);
        };
        box(lid, skin, cap, x0 - 0.2, upper, zb - 0.2, x1 + 0.2, upper + 0.5, ze + 0.2);
    }

    /** Where Electro Energetics has the terminals of a panel: the first three from the left, and the lower ends of both rows. */
    static final double[] POLES = {3.5, 6.5, 9.5}, ROWS = {2, 12};

    /** @return how many parts at the beginning are terminals, 0 for devices whose housing is low enough anyway */
    static int terminalParts(String id) {
        if (id.matches("contactor_(185|300|500)a|thermal_relay_big|soft_starter_big|inverter_big")) return 14;
        if (id.matches("shunt_reactor_.*|line_reactor_.*|harmonic_filter|rotor_resistor|spring_breaker_motor")) return 8;
        return id.equals("spring_breaker") ? 6 : 0;
    }

    /** Keeps the housing between the two rows of terminals, so that it does not cover them. The foot below may stay. */
    static void settle(List<Part> parts, int terminals) {
        for (int i = terminals; i < parts.size(); i++) {
            Part p = parts.get(i);
            JsonArray a = p.json.getAsJsonArray("from"), b = p.json.getAsJsonArray("to");
            double low = a.get(1).getAsDouble(), high = b.get(1).getAsDouble(), tall = high - low;
            if (high <= 2.05 || low >= 4 && high <= 12) continue;
            double y0 = Math.max(low, 4), y1 = Math.min(high, 12);
            if (tall < 1.5) {
                // Rims and edges move, everything else gets shorter.
                y0 = low < 4 ? 4 : 12 - tall;
                y1 = y0 + tall;
            }
            if (y1 - y0 < 0.05) continue;
            List<Part> one = new ArrayList<>();
            box(one, p.texture, p.paint, a.get(0).getAsDouble(), y0, a.get(2).getAsDouble(), b.get(0).getAsDouble(), y1, b.get(2).getAsDouble());
            parts.set(i, one.get(0));
        }
    }

    static JsonObject model(String id, List<Part> parts, JsonArray extra, boolean ao) {
        if (terminalParts(id) > 0) settle(parts, terminalParts(id));
        JsonObject names = new JsonObject();
        JsonArray elements = new JsonArray();
        for (Part p : parts) {
            for (var f : p.json.getAsJsonObject("faces").entrySet()) f.getValue().getAsJsonObject().addProperty("texture", "#" + p.texture);
            names.addProperty(p.texture, "switchgear:block/" + p.texture);
            elements.add(p.json);
            bake(id, p);
        }
        if (extra != null) {
            names.addProperty("shaft", "create:block/axis");
            names.addProperty("shaft_end", "create:block/axis_top");
            elements.addAll(extra);
        }
        names.addProperty("particle", "switchgear:block/" + parts.get(0).texture);
        JsonObject model = new JsonObject();
        if (!ao) model.addProperty("ambientocclusion", false);
        model.add("textures", names);
        model.add("elements", elements);
        return model;
    }

    /** What is between two planes, moved so that the first block behind the motor starts at 0 again. */
    static List<Part> cut(List<Part> parts, double from, double to) {
        List<Part> out = new ArrayList<>();
        double shift = from > 0 ? from : 0;
        for (Part p : parts) {
            JsonArray a = p.json.getAsJsonArray("from"), b = p.json.getAsJsonArray("to");
            double z0 = Math.max(from, a.get(2).getAsDouble()), z1 = Math.min(to, b.get(2).getAsDouble());
            if (z1 - z0 > 0.01)
                box(out, p.texture, p.paint, a.get(0).getAsDouble(), a.get(1).getAsDouble(), z0 - shift, b.get(0).getAsDouble(), b.get(1).getAsDouble(), z1 - shift);
        }
        return out;
    }

    static void motors(Path shapes, Map<Path, JsonObject> models) throws Exception {
        for (Object[] m : MOTORS) {
            StringBuilder looks = new StringBuilder();
            JsonArray overrides = new JsonArray();
            for (int style = 0; style < MotorStyles.NAMES.length; style++) {
                String name = m[0] + MotorStyles.NAMES[style], look = style == 0 ? "original" : MotorStyles.NAMES[style].substring(1);
                for (int i = 0; i < 6; i++)
                    looks.append(looks.length() == 0 ? "" : ",").append("\"facing=" + SIDES[i] + ",style=" + look + "\":{\"model\":\"switchgear:block/" + name + "\"" + TURNS[i] + "}");
                if (style > 0) overrides.add(JsonParser.parseString("{\"predicate\":{\"switchgear:style\":" + style + "},\"model\":\"switchgear:item/" + name + "\"}"));
            }
            state((String) m[0], "{\"variants\":{" + looks + "}}");
            for (int style = MotorStyles.NAMES.length - 1; style >= 0; style--) {
            String id = (String) m[0], name = id + MotorStyles.NAMES[style];
            double w = ((Number) m[1]).doubleValue(), f = ((Number) m[2]).doubleValue(), r = ((Number) m[3]).doubleValue();
            List<Part> body = new ArrayList<>(), lid = new ArrayList<>();
            motor(id, w, f, r, body, lid, style);
            // A model ends 32 pixels behind its block, so the third block has one of its own.
            if (r > 32) models.put(Path.of("block", name + "_tail.json"), model(id, cut(body, 32, 48), null, true));
            models.put(Path.of("block", name + ".json"), model(id, cut(body, -16, 32), null, r <= 16));
            models.put(Path.of("block", name + "_lid.json"), model(id, lid, null, true));

            // The item has a closed box, a shaft, and sits in the middle.
            List<Part> item = new ArrayList<>(), itemLid = new ArrayList<>();
            motor(id, w, f, r, item, itemLid, style);
            item.addAll(itemLid);
            double front = f - 4, shift = 8 - (front + r) / 2;
            box(item, id, of(ZINC), 6, 6, front, 10, 10, f);
            JsonObject shaft = item.remove(item.size() - 1).json;
            for (var face : shaft.getAsJsonObject("faces").entrySet()) {
                boolean end = face.getKey().equals("north") || face.getKey().equals("south");
                JsonObject o = face.getValue().getAsJsonObject();
                o.addProperty("texture", end ? "#shaft_end" : "#shaft");
                o.add("uv", JsonParser.parseString(end ? "[6,6,10,10]" : "[6,0,10,4]"));
                if (face.getKey().equals("east") || face.getKey().equals("west")) o.addProperty("rotation", 90);
            }
            JsonArray extra = new JsonArray();
            extra.add(shaft);
            JsonObject model = model(id, item, extra, true);
            for (JsonElement e : model.getAsJsonArray("elements"))
                for (String end : new String[]{"from", "to"}) {
                    JsonArray c = e.getAsJsonObject().getAsJsonArray(end);
                    c.set(2, new JsonPrimitive(Math.round((c.get(2).getAsDouble() + shift) * 1000) / 1000d));
                    // The longest ones are too long for an item model.
                    for (int i = 0; i < 3 && r > 32; i++)
                        c.set(i, new JsonPrimitive(Math.round((8 + (c.get(i).getAsDouble() - 8) * 0.9) * 1000) / 1000d));
                }
            JsonObject display = JsonParser.parseString(Files.readString(shapes.resolve("item").resolve(id.replace("brake_", "").replace("dahlander_", "").replaceAll("slip_ring_|synchronous_", "").replaceAll("motor_(75|110|160)kw", "motor_50kw").replaceAll("690v_(132|200|315)kw", "690v_90kw") + ".json"))).getAsJsonObject().getAsJsonObject("display");
            double scale = Math.round(680 * Math.min(1.15, 19 / (Math.max(w + 5, r - front) + 4))) / 1000d;
            display.getAsJsonObject("gui").add("scale", JsonParser.parseString("[" + scale + "," + scale + "," + scale + "]"));
            model.addProperty("gui_light", "side");
            model.add("display", display);
            if (style == 0) model.add("overrides", overrides);
            models.put(Path.of("item", name + ".json"), model);
            }
        }
        List<Part> core = new ArrayList<>();
        box(core, "parts", s -> s.face.equals("up") ? 0xffffff : 0xcececf, -0.4, -0.4, 0, 0.4, 0.4, 1);
        models.put(Path.of("block", "part", "motor_core.json"), model("motor_core", core, null, true));
        String[] tails = {"motor_rear", "three_phase_motor_690v_132kw_tail", "three_phase_motor_690v_200kw_tail", "three_phase_motor_690v_315kw_tail"};
        StringBuilder states = new StringBuilder();
        for (int style = 0; style < MotorStyles.NAMES.length; style++)
        for (int tail = 0; tail < 4; tail++)
            for (int i = 0; i < 6; i++)
                states.append(states.length() == 0 ? "" : ",").append("\"facing=" + SIDES[i] + ",style=" + (style == 0 ? "original" : MotorStyles.NAMES[style].substring(1)) + ",tail=" + tail + "\":{\"model\":\"switchgear:block/"
                        + (tail == 0 ? tails[0] : tails[tail].replace("_tail", MotorStyles.NAMES[style] + "_tail")) + "\"" + TURNS[i] + "}");
        state("motor_rear", "{\"variants\":{" + states + "}}");
    }

    // ---- contactors for the big motors

    /** @param step 3 to 5, the number of the size. The text of the client expects the front 0.3 pixels further out for each. */
    static void bigContactor(String id, int step, List<Part> out) {
        double front = 8.6 - 0.3 * step, half = 1.1 + 0.1 * (step - 2);
        for (double c : POLES)
            for (double y : ROWS) {
                seen(out, id, of(COPPER), c - half, y, 12, c + half, y + 2, 14.4);
                seen(out, id, of(ZINC), c - 0.6, y + 0.4, 11.5, c + 0.6, y + 1.6, 12);
            }
        // The coil is on the right.
        for (double y : ROWS)
            seen(out, id, terminal(ZINC), 11.6, y, 12, 13.4, y + 2, 14.4);
        seen(out, id, of(BAKELITE), 1.7, 3, 10, 14.3, 13, 14);
        seen(out, id, of(BAKELITE), 2.2, 3.7, front + 0.8, 13.8, 12.3, 10);
        // Arc chutes with their slots, one for each phase.
        for (double c : POLES)
            for (boolean top : new boolean[]{true, false})
                seen(out, id, s -> s.front() || s.face.equals("up") || s.face.equals("down") ? s.x % 2 == 0 ? BAKELITE[4] : 0x19191c : BAKELITE[2],
                        c - 1.35, top ? 10.9 : 3.4, front + 0.3, c + 1.35, top ? 12.7 : 5.1, 10.4);
        seen(out, id, of(ORANGE), 2, 5.3, front + 0.4, 14, 5.8, front + 1);
        seen(out, id, of(BAKELITE), 3.6, 5.8, front + 0.1, 12.4, 10.7, front + 1);
        seen(out, id, s -> s.edge() ? 0xc9c6bc : 0xe9e6dc, 5.6, 6, front, 10.4, 7.9, front + 0.4);
        // Shows when the armature is pulled in.
        seen(out, id, plain(0x5ad16a), 5.4, 9.9, front, 10.6, 10.5, front + 0.3);
        // Two more bolts for every size.
        for (int i = 0; i < step - 2; i++)
            for (double x : new double[]{4.1, 11.3})
                seen(out, id, of(BRASS), x, 6.4 + 1.3 * i, front - 0.1, x + 0.7, 7.1 + 1.3 * i, front + 0.3);
    }

    /** Its dial, button and flag are those of the small one, so they have the same places. */
    static void bigThermalRelay(List<Part> out) {
        String id = "thermal_relay_big";
        for (double c : POLES)
            for (double y : ROWS) {
                seen(out, id, of(COPPER), c - 1.3, y, 12, c + 1.3, y + 2, 14.4);
                seen(out, id, of(ZINC), c - 0.6, y + 0.4, 11.5, c + 0.6, y + 1.6, 12);
            }
        for (double y : ROWS)
            seen(out, id, terminal(ZINC), 11.6, y, 12, 13.4, y + 2, 14.4);
        seen(out, id, of(BAKELITE), 1.7, 3, 10, 14.3, 13, 14);
        seen(out, id, of(BAKELITE), 2.1, 3.7, 8.6, 13.9, 12.3, 10);
        seen(out, id, of(ORANGE), 1.9, 11.3, 8.4, 14.1, 11.9, 9);
        seen(out, id, of(ORANGE), 1.9, 4.1, 8.4, 14.1, 4.7, 9);
        // Three current transformers behind the front.
        for (double c : POLES)
            seen(out, id, of(IRON), c - 1.2, 12.3, 9.4, c + 1.2, 13.4, 11.8);
        seen(out, id, s -> s.edge() ? 0xc9c6bc : 0xe9e6dc, 3.4, 9.1, 8.585, 8.6, 10.8, 8.7);
        seen(out, id, plain(0x353438), 4.5, 5.1, 8.5, 8.1, 8.7, 8.7);
        for (double[] tick : new double[][]{{4.6, 5.2}, {4.4, 6.8}, {4.9, 8.4}, {6.2, 8.8}, {7.5, 8.4}, {8, 6.8}, {7.8, 5.2}})
            seen(out, id, plain(0xe9e6dc), tick[0] - 0.05, tick[1] - 0.15, 8.42, tick[0] + 0.25, tick[1] + 0.15, 8.6);
        seen(out, id, plain(0x353438), 9.8, 5.7, 8.5, 12.4, 8.1, 8.7);
        seen(out, id, HOLE, 9.3, 8.8, 8.55, 12.2, 10.7, 8.75);
    }

    /** Soft starter and converter for the big motors. The controls of the small ones fit on their front. */
    static void bigDrive(String id, int[] accent, List<Part> out) {
        for (double c : POLES)
            for (double y : ROWS) {
                seen(out, id, of(COPPER), c - 1.3, y, 12, c + 1.3, y + 2, 14.4);
                seen(out, id, of(ZINC), c - 0.6, y + 0.4, 11.5, c + 0.6, y + 1.6, 12);
            }
        for (double y : ROWS)
            seen(out, id, terminal(ZINC), 11.6, y, 12, 13.4, y + 2, 14.4);
        seen(out, id, of(IRON), 1.4, 2.4, 10, 14.6, 13.6, 14);
        seen(out, id, of(IRON), 1.8, 3, 8.6, 14.2, 13, 10);
        // Edges in the color of its kind
        for (double x : new double[]{1.5, 13.9})
            seen(out, id, of(accent), x, 2.7, 8.3, x + 0.6, 13.3, 10.2);
        // Heat sink above, the slots of the fans below
        for (int i = 0; i < 8; i++)
            seen(out, id, of(ZINC), 2.6 + 1.4 * i, 11.4, 8.1, 3.2 + 1.4 * i, 13.2, 10.4);
        seen(out, id, s -> s.edge() ? IRON[1] : s.x % 2 == 0 ? 0x19191c : IRON[3], 2.8, 3.3, 8.4, 13.2, 5.3, 8.7);
        if (id.startsWith("soft"))
            seen(out, id, s -> s.edge() ? 0xc9c6bc : 0xe9e6dc, 3.8, 9.1, 8.585, 8.2, 10.8, 8.7);
    }

    static void bigDrives(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) {
        for (String id : new String[]{"soft_starter_big", "inverter_big"}) {
            boolean soft = id.startsWith("soft");
            List<Part> block = new ArrayList<>(), item = new ArrayList<>();
            bigDrive(id, soft ? ORANGE : BLUE, block);
            foot(id, block, 8);
            put(models, id, block);
            bigDrive(id, soft ? ORANGE : BLUE, item);
            if (soft) {
                seen(item, id, of(ZINC), 5, 5.8, 7.9, 7.6, 8.4, 8.6);
                seen(item, id, plain(0x395ca1), 10, 6.2, 8.1, 12, 7.8, 8.6);
                seen(item, id, plain(0x5ad16a), 10.8, 9.3, 8.2, 11.8, 10.3, 8.6);
            } else {
                seen(item, id, DISPLAY, 3.4, 8.8, 8.3, 12.6, 10.9, 8.6);
                int[] colors = {0xdcda36, 0x676161, 0x50b85e, 0xa52c3c};
                double[] at = {3.6, 5.8, 9.5, 11.9};
                for (int i = 0; i < 4; i++)
                    seen(item, id, plain(colors[i]), at[i] - 0.9, 6, 8.1, at[i] + 0.9, 7.6, 8.6);
            }
            models.put(Path.of("item", id + ".json"), item(id, item, 0, 0, show.get()));
        }
    }

    // ---- reactors and the harmonic filter

    static final int[] RESIN = {0x4a1d1a, 0x5e2620, 0x7a3128, 0x923d31, 0xa84b3b, 0xb95d49, 0xc77561};

    static void reactorTerminals(String id, List<Part> out) {
        for (double y : ROWS) {
            for (double c : POLES)
                seen(out, id, terminal(COPPER), c - 1.3, y, 11.4, c + 1.3, y + 2, 14.4);
            seen(out, id, terminal(BRASS), 11.6, y, 12, 13.4, y + 2, 14.4);
        }
    }

    /** Cast in resin. Round by two boxes that cross. */
    static void resinCoil(String id, List<Part> out, double x, double y1, double y2, double z, double r) {
        Paint p = s -> s.face.equals("up") || s.face.equals("down") ? RESIN[4] : s.x == 0 ? RESIN[5] : s.x == s.w - 1 ? RESIN[2] : RESIN[4];
        seen(out, id, p, x - r, y1, z - r * 0.55, x + r, y2, z + r * 0.55);
        seen(out, id, p, x - r * 0.6, y1 + 0.02, z - r, x + r * 0.6, y2 - 0.02, z + r);
    }

    static final Paint PAPER = s -> s.edge() ? 0xb8b8b2 : 0xe6e6df;

    static void shuntReactor(String id, List<Part> out) {
        int[] band = id.contains("2_5") ? BLUE : id.contains("10") ? RED : ORANGE;
        reactorTerminals(id, out);
        seen(out, id, of(BAKELITE), 1.6, 2.6, 12.6, 14.4, 13, 14);
        seen(out, id, of(BAKELITE), 1.6, 11.2, 7.8, 14.4, 12.8, 12.6);
        seen(out, id, of(BAKELITE), 1.6, 2.8, 7.8, 14.4, 4.4, 12.6);
        for (double x : new double[]{4, 8, 12}) {
            resinCoil(id, out, x, 4.7, 10.9, 9.6, 1.85);
            for (double y : new double[]{4.4, 10.9})
                seen(out, id, of(band), x - 1.2, y, 8.4, x + 1.2, y + 0.3, 10.8);
            for (double y : new double[]{5.4, 9.2})
                seen(out, id, of(COPPER), x - 0.4, y, 7.4, x + 0.4, y + 0.8, 7.9);
        }
        seen(out, id, PAPER, 5.2, 3, 7.65, 10.8, 4.2, 7.85);
    }

    /** The little brother of the shunt reactor, with bars from the upper terminals to the lower ones. */
    static void lineReactor(String id, List<Part> out) {
        boolean big = id.contains("500");
        reactorTerminals(id, out);
        seen(out, id, of(ZINC), 1.8, 3, 12.4, 14.2, 13, 14);
        seen(out, id, of(BAKELITE), 1.9, 10.6, 8.4, 14.1, 11.9, 12.4);
        seen(out, id, of(BAKELITE), 1.9, 3.3, 8.4, 14.1, 4.7, 12.4);
        for (double x : new double[]{4.2, 8, 11.8}) {
            double r = big ? 1.65 : 1.35;
            resinCoil(id, out, x, 4.7, 10.6, 10, r);
            for (double y : new double[]{big ? 11.9 : 11.8, 2.6})
                seen(out, id, of(COPPER), x - (big ? 0.7 : 0.4), y, 9.4, x + (big ? 0.7 : 0.4), y + 0.8, 11);
            seen(out, id, of(COPPER), x - 0.4, 7.2, 10 - r - 0.4, x + 0.4, 8, 10 - r + 0.2);
        }
        seen(out, id, PAPER, 5.8, 3.5, 8.2, 10.2, 4.6, 8.4);
    }

    static void harmonicFilter(List<Part> out) {
        String id = "harmonic_filter";
        for (double y : ROWS) {
            for (double c : POLES)
                seen(out, id, terminal(COPPER), c - 1.3, y, 11.4, c + 1.3, y + 2, 14.4);
            seen(out, id, terminal(BRASS), 11.6, y, 12, 13.4, y + 2, 14.4);
        }
        seen(out, id, of(IRON), 1.4, 2.4, 10, 14.6, 13.2, 14);
        seen(out, id, of(IRON), 1.8, 2.9, 8.6, 14.2, 12.8, 10);
        for (double x : new double[]{1.5, 13.9})
            seen(out, id, of(GREEN), x, 2.6, 8.3, x + 0.6, 13, 10.2);
        for (int i = 0; i < 8; i++)
            seen(out, id, of(ZINC), 2.6 + 1.4 * i, 11.2, 8.1, 3.2 + 1.4 * i, 13, 10.4);
        seen(out, id, DISPLAY, 2.8, 6.3, 8.2, 8.8, 10.7, 8.7);
        for (double x : new double[]{9.5, 11.8}) {
            seen(out, id, of(BAKELITE), x, 8.2, 8.3, x + 2, 10.2, 8.7);
            seen(out, id, s -> (s.x + s.y) % 2 == 0 ? 0x19191c : 0x505351, x + 0.3, 8.5, 8.2, x + 1.7, 9.9, 8.5);
        }
        seen(out, id, plain(0x3f9a50), 9.6, 6.1, 8, 11, 7.5, 8.7);
        seen(out, id, plain(0xd8404a), 11.8, 6.1, 8, 13.2, 7.5, 8.7);
        seen(out, id, s -> s.edge() ? IRON[1] : s.x % 2 == 0 ? 0x19191c : IRON[3], 2.8, 3.4, 8.4, 11.2, 5.4, 8.7);
    }

    /** Grids of iron strips in a frame. */
    static void rotorResistor(List<Part> out) {
        String id = "rotor_resistor";
        reactorTerminals(id, out);
        seen(out, id, of(BAKELITE), 1.8, 3, 12.2, 14.2, 13, 14);
        for (double y : new double[]{11.8, 5.2})
            seen(out, id, of(IRON), 1.6, y, 8.2, 14.4, y + 0.9, 12.6);
        for (double x : new double[]{1.6, 13.6})
            seen(out, id, of(IRON), x, 3, 8.2, x + 0.8, 12.7, 12.6);
        for (int k = 0; k < 3; k++) {
            double x = 2.8 + 3.6 * k;
            for (int i = 0; i < 6; i++)
                seen(out, id, of(i % 2 == 0 ? ZINC : GRAY), x, 6.3 + 0.92 * i, 8.9, x + 3, 6.8 + 0.92 * i, 11.6);
            for (double side : new double[]{x - 0.1, x + 2.6})
                seen(out, id, of(WHITE), side, 6.1, 9.6, side + 0.5, 11.8, 10.6);
        }
        seen(out, id, of(IRON), 2.4, 3, 8.6, 13.6, 5.2, 12.4);
        seen(out, id, of(ORANGE), 2.4, 4.9, 8.5, 13.6, 5.25, 8.8);
    }

    static void rotorResistors(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) {
        List<Part> block = new ArrayList<>(), item = new ArrayList<>();
        rotorResistor(block);
        put(models, "rotor_resistor", block);
        rotorResistor(item);
        seen(item, "rotor_resistor", plain(0xdcda36), 7.1, 3.4, 8, 8.9, 5, 8.7);
        models.put(Path.of("item", "rotor_resistor.json"), item("rotor_resistor", item, 0, 0, show.get()));
        // The strips of one grid, a bit bigger, in red heat.
        for (boolean hot : new boolean[]{false, true}) {
            List<Part> grid = new ArrayList<>();
            int color = hot ? 0xff9a3c : 0xb8402a;
            for (int i = 0; i < 6; i++)
                box(grid, "parts", plain(color), 6.95, 6 + 0.92 * i - 0.5, 8.85, 9.05, 6.5 + 0.92 * i - 0.5 + 0.02, 11.65);
            glow(grid);
            put(models, "part/" + (hot ? "grid_hot" : "grid_warm"), grid);
        }
    }

    /** Behind the fan of a motor, from z = 0 on. */
    static void encoder(List<Part> out, double z) {
        String id = "encoder";
        box(out, id, of(ZINC), 5.6, 5.6, z, 10.4, 10.4, z + 0.5);
        for (double x : new double[]{5.9, 9.3})
            for (double y : new double[]{5.9, 9.3}) box(out, id, of(BAKELITE), x, y, z + 0.5, x + 0.8, y + 0.8, z + 0.8);
        box(out, id, of(BAKELITE), 6.2, 6.8, z + 0.5, 9.8, 9.2, z + 2.8);
        box(out, id, of(BAKELITE), 6.8, 6.2, z + 0.52, 9.2, 9.8, z + 2.78);
        box(out, id, s -> 0x3b65af, 6.15, 6.75, z + 1.5, 9.85, 9.25, z + 2.1);
        box(out, id, s -> 0x3b65af, 6.75, 6.15, z + 1.5, 9.25, 9.85, z + 2.1);
        box(out, id, s -> 0xdcda36, 7.4, 7.4, z + 2.8, 8.6, 8.6, z + 2.95);
    }

    /** The housing of a cooling fan in five looks, for a motor that is 12 pixels wide, from z = 0 on. */
    static void motorFan(List<Part> out, int style) {
        MotorStyles.tex = "motor_fan";
        MotorStyles.round(out, MotorStyles.flat(0x151517), 10.6, 0, 0.35);
        double z = 4.2;
        switch (style) {
            case 0 -> {
                hollow(out, of(IRON), 11.8, 0.9, 1.6, 0, z);
                for (int i = -2; i <= 2; i++) box(out, "motor_fan", of(MotorStyles.STEEL), 8 - 5.2 + Math.abs(i) * 0.5, 8 + i * 1.9 - 0.18, z - 0.3, 8 + 5.2 - Math.abs(i) * 0.5, 8 + i * 1.9 + 0.18, z);
            }
            case 1 -> {
                hollow(out, MotorStyles.cast(MotorStyles.ANDESITE), 12, 1.1, 1, 0, z);
                hollow(out, MotorStyles.cast(BRASS), 12.3, 0.5, 1, 0.5, 1.4);
                MotorStyles.bolts(out, MotorStyles.cast(BRASS), 4.7, 0.5, z - 0.4, z + 0.3, false);
                box(out, "motor_fan", MotorStyles.cast(BRASS), 7.7, 2.8, z - 0.3, 8.3, 13.2, z - 0.02);
                box(out, "motor_fan", MotorStyles.cast(BRASS), 2.8, 7.7, z - 0.28, 13.2, 8.3, z);
            }
            case 2 -> {
                // Open, like the motor
                hollow(out, MotorStyles.cast(IRON), 12, 1, 1, 0, 0.8);
                hollow(out, MotorStyles.cast(IRON), 12, 1, 1, z - 0.7, z);
                hollow(out, MotorStyles.cast(BRASS), 12.2, 0.4, 1, z - 0.5, z - 0.2);
                for (int x = -1; x <= 1; x += 2) for (int y = -1; y <= 1; y += 2)
                    box(out, "motor_fan", MotorStyles.cast(MotorStyles.STEEL), 8 + x * 4.8 - 0.5, 8 + y * 4.8 - 0.5, 0.8, 8 + x * 4.8 + 0.5, 8 + y * 4.8 + 0.5, z - 0.7);
                box(out, "motor_fan", MotorStyles.cast(MotorStyles.STEEL), 7.75, 2.8, z - 0.4, 8.25, 13.2, z - 0.15);
            }
            case 3 -> {
                hollow(out, MotorStyles.cast(IRON), 11.7, 0.9, 1, 0, z - 0.7);
                hollow(out, MotorStyles.cast(BRASS), 12.1, 1.2, 1, z - 0.7, z);
                for (int i = -2; i <= 2; i++) box(out, "motor_fan", MotorStyles.cast(IRON), 8 + i * 1.9 - 0.2, 3, z - 0.6, 8 + i * 1.9 + 0.2, 13, z - 0.3);
            }
            default -> {
                hollow(out, MotorStyles.cast(MotorStyles.DARK), 12.2, 1.4, 0.6, 0, z);
                hollow(out, MotorStyles.cast(MotorStyles.STEEL), 12.4, 0.6, 0.6, z - 0.9, z - 0.3);
                MotorStyles.bolts(out, MotorStyles.cast(MotorStyles.STEEL), 5, 0.6, z - 0.2, z + 0.4, true);
                for (int i = -1; i <= 1; i++) box(out, "motor_fan", MotorStyles.cast(MotorStyles.DARK), 2.8, 8 + i * 2.8 - 0.4, z - 0.6, 13.2, 8 + i * 2.8 + 0.4, z - 0.1);
            }
        }
    }

    /** Four walls around a square with steps at its corners. @param t how thick they are @param c how far the corners are cut */
    static void hollow(List<Part> out, Paint paint, double w, double t, double c, double z0, double z1) {
        double a = 8 - w / 2, b = 8 + w / 2;
        String id = "motor_fan";
        box(out, id, paint, a, a + c, z0, a + t, b - c, z1);
        box(out, id, paint, b - t, a + c, z0, b, b - c, z1);
        box(out, id, paint, a + c, a, z0, b - c, a + t, z1);
        box(out, id, paint, a + c, b - t, z0, b - c, b, z1);
        double s = c * 0.5, e = c + t * 0.6;
        for (int i = 0; i < 4; i++) {
            double x0 = i % 2 == 0 ? a + s : b - e, y0 = i < 2 ? a + s : b - e;
            box(out, id, paint, x0, y0, z0 + 0.01, x0 + e - s, y0 + e - s, z1 - 0.01);
        }
    }

    static void motorBlades(List<Part> out, double z) {
        String id = "motor_fan";
        double[][] blades = {{7, 8.6, 8.6, 12.8}, {7.4, 3.2, 9, 7.4}, {8.6, 7.4, 12.8, 9}, {3.2, 7, 7.4, 8.6}};
        for (int i = 0; i < 4; i++) {
            double[] q = blades[i];
            boolean upright = i < 2;
            for (int half = 0; half < 2; half++) {
                double lift = half * 0.35;
                double x0 = upright ? q[0] + half * 0.8 : q[0], x1 = upright ? q[0] + 0.8 + half * 0.8 : q[2], y0 = upright ? q[1] : q[1] + half * 0.8, y1 = upright ? q[3] : q[1] + 0.8 + half * 0.8;
                box(out, id, MotorStyles.cast(BRASS), x0, y0, z + lift, x1, y1, z + lift + 0.35);
            }
        }
        box(out, id, MotorStyles.cast(COPPER), 6.8, 6.8, z - 0.2, 9.2, 9.2, z + 1);
        box(out, id, MotorStyles.cast(BRASS), 7.4, 7.4, z + 1, 8.6, 8.6, z + 1.3);
    }

    /** The plug of the sensor in the winding, with its terminals to the front. */
    static void sensorPlug(List<Part> out, double x, double y, double z) {
        String id = "motor_sensor";
        box(out, id, of(BAKELITE), x - 0.7, y - 0.7, z + 0.2, x + 2.5, y + 0.7, z + 1.3);
        box(out, id, s -> 0xd06a24, x - 0.72, y + 0.25, z + 0.18, x + 2.52, y + 0.72, z + 0.9);
        for (double at : new double[]{0, 1.8}) box(out, id, of(COPPER), x + at - 0.45, y - 0.45, z - 0.3, x + at + 0.45, y + 0.2, z + 0.2);
    }

    static void cooling(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) {
        for (int style = 0; style < MotorStyles.NAMES.length; style++) {
            List<Part> housing = new ArrayList<>();
            motorFan(housing, style);
            put(models, "part/motor_fan" + MotorStyles.NAMES[style], housing);
        }
        List<Part> band = new ArrayList<>(), blades = new ArrayList<>(), plug = new ArrayList<>(), item = new ArrayList<>(), probe = new ArrayList<>();
        MotorStyles.tex = "motor_fan";
        hollow(band, s -> s.edge() ? 0xd0d0d0 : 0xf4f4f4, 12.35, 0.6, 1, 2, 2.8);
        put(models, "part/motor_fan_band", band);
        motorBlades(blades, 1.6);
        put(models, "part/motor_fan_blades", blades);
        motorFan(item, 3);
        motorBlades(item, 1.6);
        // Seen from behind the motor
        for (Part p : item) {
            JsonArray from = p.json.getAsJsonArray("from"), to = p.json.getAsJsonArray("to");
            double a = from.get(2).getAsDouble(), b = to.get(2).getAsDouble();
            from.set(2, new JsonPrimitive(10 - b));
            to.set(2, new JsonPrimitive(10 - a));
        }
        icon(models, "motor_fan", item, 8, 8, 8, 1.15, show.get());

        sensorPlug(plug, 0, 0, 0);
        put(models, "part/motor_sensor", plug);
        String id = "motor_sensor";
        sensorPlug(probe, 7.1, 11, 7.4);
        for (double x : new double[]{7.1, 8.9}) box(probe, id, s -> 0xb9bab8, x - 0.2, 5.4, 7.9, x + 0.2, 10.4, 8.3);
        box(probe, id, s -> 0x9c3137, 6.7, 3.4, 7.4, 9.3, 5.6, 8.8);
        box(probe, id, s -> 0xb9bab8, 7.3, 2.6, 7.7, 8.7, 3.4, 8.5);
        icon(models, id, probe, 8, 7.4, 8, 1.5, show.get());

        List<Part> relay = new ArrayList<>(), relayItem = new ArrayList<>();
        id = "thermistor_relay";
        for (List<Part> out : List.of(relay, relayItem)) {
            seen(out, id, of(BAKELITE), 2, 4, 10, 14, 12, 14);
            seen(out, id, of(BAKELITE), 2, 5, 8.3, 14, 11.6, 10);
            for (double x : new double[]{2.1, 5.1, 8.1, 11.1})
                for (double y : ROWS) seen(out, id, terminal(x > 10 ? BRASS : COPPER), x, y, 12, x + 2.8, y + 2, 14.4);
            seen(out, id, DISPLAY, 2.6, 6.2, 8, 8, 11, 8.6);
            seen(out, id, of(ORANGE), 2, 4.2, 8.2, 14, 5.2, 10);
        }
        foot(id, relay, 8);
        put(models, id, relay);
        // 82
        String[] rows = {"111 111", "101 001", "111 111", "101 100", "111 111"};
        for (int y = 0; y < 5; y++) for (int x = 0; x < 7; x++) if (rows[y].charAt(x) == '1') seen(relayItem, id, plain(0xffa040), 3 + x * 0.65, 9.6 - y * 0.6, 7.8, 3.65 + x * 0.65, 10.2 - y * 0.6, 8.05);
        seen(relayItem, id, of(RED), 9.3, 5.9, 7.4, 11.7, 8.2, 8.4);
        models.put(Path.of("item", id + ".json"), item(id, relayItem, 0, 0, show.get()));
    }

    static void encoders(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) {
        cooling(models, show);
        List<Part> block = new ArrayList<>(), plug = new ArrayList<>(), item = new ArrayList<>(), relay = new ArrayList<>(), relayItem = new ArrayList<>();
        encoder(block, 0);
        put(models, "part/encoder", block);
        box(plug, "encoder", of(BAKELITE), -0.7, -1.3, -0.9, 0.7, -0.2, 3.2);
        for (double z : new double[]{0, 2.2}) box(plug, "encoder", of(COPPER), -0.45, -0.2, z - 0.45, 0.45, 0.4, z + 0.45);
        put(models, "part/encoder_plug", plug);
        encoder(item, 6.6);
        // Seen from behind the motor
        for (Part p : item) {
            JsonArray from = p.json.getAsJsonArray("from"), to = p.json.getAsJsonArray("to");
            double a = from.get(2).getAsDouble(), b = to.get(2).getAsDouble();
            from.set(2, new JsonPrimitive(16 - b));
            to.set(2, new JsonPrimitive(16 - a));
        }
        icon(models, "encoder", item, 8, 8, 8, 2, show.get());

        String id = "speed_relay";
        for (List<Part> out : List.of(relay, relayItem)) {
            seen(out, id, of(ZINC), 2, 4, 10, 14, 12, 14);
            seen(out, id, of(ZINC), 2, 5, 8.3, 14, 11.4, 10);
            for (double x : new double[]{2.1, 5.1, 8.1, 11.1})
                for (double y : ROWS) seen(out, id, terminal(x > 10 ? BRASS : COPPER), x, y, 12, x + 2.8, y + 2, 14.4);
            seen(out, id, DISPLAY, 3.6, 8.7, 8, 10, 11, 8.6);
            seen(out, id, s -> s.edge() ? CREAM[1] : CREAM[2], 8.2, 5.6, 8, 12, 7.8, 8.6);
            seen(out, id, of(BLUE), 2, 4.2, 8.2, 14, 4.9, 10);
        }
        foot(id, relay, 8);
        put(models, id, relay);
        for (int i = 0; i < 3; i++) seen(relayItem, id, plain(0x8fe8ff), 4.4 + 1.8 * i, 9.3, 7.8, 5.6 + 1.8 * i, 10.5, 8.1);
        models.put(Path.of("item", id + ".json"), item(id, relayItem, 0, 0, show.get()));
    }

    static void harmonics(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) {
        encoders(models, show);
        rotorResistors(models, show);
        for (String id : new String[]{"shunt_reactor_2_5kvar", "shunt_reactor_5kvar", "shunt_reactor_10kvar", "line_reactor_120a", "line_reactor_500a", "harmonic_filter"}) {
            List<Part> block = new ArrayList<>(), item = new ArrayList<>();
            for (List<Part> list : List.of(block, item))
                if (id.startsWith("shunt")) shuntReactor(id, list);
                else if (id.startsWith("line")) lineReactor(id, list);
                else harmonicFilter(list);
            put(models, id, block);
            if (id.equals("harmonic_filter"))
                for (int i = 0; i < 5; i++)
                    seen(item, id, plain(i == 0 ? 0x5ad16a : i < 3 ? 0xffc040 : 0xff7060), 3.4 + 0.95 * i, 6.8, 8.05, 4 + 0.95 * i, 9.6 - 0.5 * i, 8.3);
            models.put(Path.of("item", id + ".json"), item(id, item, 0, 0, show.get()));
        }
        int[] colors = {0x5ad16a, 0xffc040, 0xff7060};
        String[] names = {"pixel_green", "pixel_yellow", "pixel_red"};
        for (int i = 0; i < 3; i++) {
            List<Part> pixel = new ArrayList<>();
            box(pixel, "parts", plain(colors[i]), 7.7, 7.8, 8.05, 8.3, 8.2, 8.3);
            put(models, "part/" + names[i], pixel);
        }
    }

    // ---- induction heaters, relatives of the heater of Electro Energetics

    static final int[] HEATER = {0x484848, 0x5f615d, 0x6f756c, 0x838884, 0x929a93, 0xa9b4ab, 0xb4c1b8};
    /** Of the iron: cold, warm, heated, superheated */
    static final int[][] HEATED = {{0x2e3034, 0x36383d, 0x404348, 0x4a4d52, 0x565a5f}, {0x3f2a2a, 0x5a302c, 0x74362c, 0x8c402e, 0xa04a30},
            {0xa83418, 0xd8541a, 0xf78a2a, 0xffb648, 0xffe28e}, {0x1f58b4, 0x2f86e0, 0x50b4fa, 0x92dcff, 0xe2f8ff}};

    static int speckle(Spot s, int n) {
        return Math.floorMod((s.x * 73856093 ^ s.y * 19349663 ^ s.face.length() * 83492791) >> 3, n);
    }

    static Paint heaterHousing() {
        return s -> {
            double middle = Math.abs(s.x - (s.w - 1) / 2d) / (s.w / 2d);
            if (s.face.equals("up"))
                return s.edge() ? middle < 0.4 || s.x == 0 || s.x == s.w - 1 ? HEATER[6] : HEATER[5] : middle < 0.4 && s.y > 3 ? HEATER[4] : speckle(s, 3) == 0 ? HEATER[2] : HEATER[3];
            if (s.face.equals("down")) return s.edge() ? HEATER[0] : HEATER[2];
            if (s.y == 0) return middle < 0.35 ? HEATER[6] : middle < 0.8 ? HEATER[5] : HEATER[3];
            if (s.y == s.h - 1) return HEATER[speckle(s, 2)];
            if (s.y == s.h - 2 && speckle(s, 2) == 0) return HEATER[1];
            return speckle(s, 7) == 0 ? HEATER[4] : speckle(s, 2) == 0 ? HEATER[2] : HEATER[3];
        };
    }

    /** A copper pipe: light above, dark below. */
    static Paint copperPipe() {
        return s -> {
            if (!s.face.equals("up") && !s.face.equals("down"))
                return s.y == 0 ? s.x % 5 == 1 ? 0xe08a66 : 0xcd7050 : 0x9a4e36;
            return s.face.equals("down") ? 0x8a4430 : (s.w > s.h ? s.y : s.x) == 0 ? 0xd87a58 : 0xbf6848;
        };
    }

    /** Iron that is hottest in the middle. */
    static Paint hotIron(int[] ramp) {
        return s -> {
            double d = Math.max(Math.abs(s.x - (s.w - 1) / 2d) / Math.max(1, s.w / 2d), Math.abs(s.y - (s.h - 1) / 2d) / Math.max(1, s.h / 2d));
            return ramp[Math.max(0, (d < 0.3 ? 4 : d < 0.55 ? 3 : d < 0.8 ? 2 : 1) - (speckle(s, 5) == 0 ? 1 : 0))];
        };
    }

    static void coilTurn(List<Part> o, double cx, double cz, double rx, double rz, double t, double y, double h) {
        String id = "induction_heater";
        seen(o, id, copperPipe(), cx - rx, y, cz - rz, cx + rx, y + h, cz - rz + t);
        seen(o, id, copperPipe(), cx - rx, y, cz + rz - t, cx + rx, y + h, cz + rz);
        seen(o, id, copperPipe(), cx - rx, y, cz - rz + t, cx - rx + t, y + h, cz + rz - t);
        seen(o, id, copperPipe(), cx + rx - t, y, cz - rz + t, cx + rx, y + h, cz + rz - t);
    }

    static List<Part> heater(boolean three, int heat) {
        String id = "induction_heater";
        List<Part> o = new ArrayList<>(), iron = new ArrayList<>();
        Paint clamp = s -> new int[]{0x3f3e44, 0x464644, 0x4f4f4c}[speckle(s, 3)];
        Paint terminal = s -> s.w == 4 && (s.x == 0 || s.x == 3) ? s.y < 2 ? 0x767070 : 0x545454
                : s.face.equals("north") && s.y == 1 && s.x == 2 ? 0xd87a58 : s.y == s.h - 1 && s.h > 2 ? 0x9a4e36 : 0xbf6848;
        if (three) seen(o, id, heaterHousing(), 1, 0, 2, 15, 9, 15);
        else seen(o, id, heaterHousing(), 2, 0, 2, 14, 9, 14);
        for (double x : three ? new double[]{1.4, 6, 10.6} : new double[]{3, 9}) seen(o, id, terminal, x, 2, 0, x + 4, 6, 2);
        if (three) {
            for (double x : new double[]{3.5, 8, 12.5}) {
                for (int i = 0; i < 3; i++) coilTurn(o, x, 8.5, 2.1, 5.8, 1, 9.7 + 2.1 * i, 1.4);
                seen(iron, id, hotIron(HEATED[heat]), x - 0.9, 9, 4, x + 0.9, 16, 13);
            }
            for (double z : new double[]{6.2, 9.8})
                for (double x : new double[]{1, 5.6, 10.1, 14.65}) seen(o, id, clamp, x, 9, z, x + (x == 1 || x > 14 ? 0.35 : 0.3), 15.6, z + 1);
        } else {
            for (int i = 0; i < 3; i++) coilTurn(o, 8, 8, 5, 5, 1.8, 9.7 + 2.2 * i, 1.6);
            for (double x : new double[]{2.4, 12.6}) seen(o, id, clamp, x, 9, 7, x + 1, 16, 9);
            for (double x : new double[]{4, 10}) seen(o, id, copperPipe(), x, 9, 2.2, x + 1.8, x < 8 ? 9.8 : 14.2, 3.1);
            seen(iron, id, hotIron(HEATED[heat]), 5.4, 9, 5.4, 10.6, 16, 10.6);
        }
        if (heat > 1) glow(iron);
        o.addAll(iron);
        return o;
    }

    /** Stand for colors with transparency, which the textures get when they are written. */
    static final int SMOKE = 0xff010204, GLINT = 0xff010206;
    static final int[] PLASTIC = {0xb9bab8, 0xcfd0ce, 0xdedfdd, 0xe7e8e6, 0xeeefed, 0xf4f5f3};
    static final int[] PALE = {0x8f9593, 0xa6acaa, 0xb6bcba, 0xc3c9c6, 0xcdd2cf, 0xd8dcda};
    static final int[] SHEET = {0x4b5054, 0x5c6266, 0x6b7176, 0x787f83, 0x848b8f, 0x92999c};

    /** Plastic is smooth: only its edges differ. */
    static Paint smooth(int[] r) {
        return s -> s.w <= 1 || s.h <= 1 ? r[3] : s.y == 0 ? r[5] : s.y == s.h - 1 ? r[1] : s.x == 0 || s.x == s.w - 1 ? r[2] : r[4];
    }

    static Paint one(int color) { return s -> color; }

    /** The panel without its walls, and the walls: left, right, top, bottom. */
    static void homeCase(String id, List<Part> out, int part) {
        boolean steel = id.equals("load_center");
        Paint wall = one(steel ? SHEET[3] : PLASTIC[4]);
        switch (part) {
            case 0 -> seen(out, id, one(steel ? SHEET[0] : PALE[2]), 0, 0, 15.9, 16, 16, 16);
            case 1 -> seen(out, id, wall, 0, 0, 6, 1.5, 16, 15.9);
            case 2 -> seen(out, id, wall, 14.5, 0, 6, 16, 16, 15.9);
            case 3 -> {
                seen(out, id, wall, 0, 14.5, 6, 16, 16, 15.9);
                if (steel) for (double x : new double[]{3.5, 9.7}) seen(out, id, s -> s.edge() ? ZINC[2] : ZINC[5], x, 16, 9, x + 2.8, 16.3, 11.8);
            }
            default -> seen(out, id, wall, 0, 0, 6, 16, 1.5, 15.9);
        }
    }

    static final String[] DOOR_PARTS = {"", "_left", "_right", "_top", "_bottom", "_latch", "_paper", "_sign"};

    static void homeDoor(String id, List<Part> out, String part) {
        boolean steel = id.equals("load_center"), clear = id.equals("apartment_panel");
        String texture = id + "_door";
        Paint edge = one(steel ? SHEET[2] : PLASTIC[5]);
        switch (part) {
            case "" -> seen(out, texture, clear ? s -> !s.front() || s.w < 8 || s.x + s.y != s.h - 3 && s.x + s.y != s.h - 4 || s.y < 2 || s.y > s.h - 4 ? SMOKE : GLINT
                    : one(steel ? SHEET[4] : PLASTIC[3]), 0, 0, clear ? 5.4 : 5.2, 16, 16, clear ? 5.8 : 6);
            case "_left" -> seen(out, texture, edge, 0, 0, 4.9, 1.2, 16, 6.02);
            case "_right" -> seen(out, texture, edge, 14.8, 0, 4.9, 16, 16, 6.02);
            case "_top" -> seen(out, texture, edge, 0, 14.8, 4.9, 16, 16, 6.02);
            case "_bottom" -> seen(out, texture, edge, 0, 0, 4.9, 16, 1.2, 6.02);
            case "_latch" -> seen(out, texture, of(steel || clear ? BAKELITE : PALE), 1.5, 6.4, 4.5, 2.9, 9.6, 5.2);
            case "_paper" -> seen(out, texture, s -> s.face.equals("south") ? s.y % 2 == 1 && s.x > 0 && s.x < s.w - 1 && s.x != s.w / 2 ? 0x8a8c90 : 0xf3efe0 : 0xe0dccd, 4, 3, 6, 12, 13, 6.1);
            default -> {
                seen(out, texture, one(0xf0c52e), 1.8, 1.8, 5, 4.6, 4.6, 5.4);
                seen(out, texture, one(0x2a2620), 3.2, 3.2, 4.95, 3.7, 4.3, 5);
                seen(out, texture, one(0x2a2620), 2.7, 3, 4.95, 3.7, 3.4, 5);
                seen(out, texture, one(0x2a2620), 2.7, 2.1, 4.95, 3.2, 3.2, 5);
            }
        }
    }

    // ---- sockets and plugs in the language of Electro Energetics: square, one pixel per texel, zinc and copper

    static final int[] S_ZINC = {0x3d3d3e, 0x595858, 0x707570, 0x828784, 0x9aa49d, 0xa8b3ab}, S_COPPER = {0x6b2f1e, 0x823f2a, 0x9c4f33, 0xb85f40, 0xcf7a58},
            S_ORANGE = {0x6b3d12, 0x9a5a22, 0xb87128, 0xd9912f, 0xeaa640}, S_RED = {0x4a101c, 0x6b1826, 0x861f30, 0xa02a3a, 0xb83c48},
            S_DARK = {0x1d1e20, 0x2a2b2e, 0x38393d, 0x4a4b4f}, S_BLUE = {0x17304d, 0x204467, 0x2a5680, 0x386a99, 0x4c80b0};
    static final int HOLLOW = 0x2a2b2e;
    /** Lower corners of the contacts of the big one, one pixel each */
    static final double[][] PINS = {{9, 8}, {6, 8}, {10, 6}, {5, 6}, {7.5, 4.5}};

    static void lump(List<Part> out, int[] r, double... c) {
        int n = r.length;
        box(out, "sockets", s -> s.y == 0 && s.h > 1 ? r[n - 1] : s.y == s.h - 1 && s.h > 1 ? r[0] : s.x == s.w - 1 && s.w > 1 ? r[1] : r[n - 2 - ((s.x * 7 + s.y * 5) % 4 == 0 && n > 4 ? 1 : 0)], c);
    }

    /** Zinc with a dark frame. @param holes pixels of the front, "x,y x,y" */
    static void framed(List<Part> out, String holes, double... c) {
        String all = " " + holes + " ";
        box(out, "sockets", s -> s.front() && all.contains(" " + s.x + "," + s.y + " ") ? HOLLOW : s.edge() ? S_ZINC[(s.x + s.y) % 5 == 0 ? 0 : 1] : s.y == 1 || s.x == 1 ? S_ZINC[5]
                : s.y == s.h - 2 ? S_ZINC[2] : (s.x * 3 + s.y * 5) % 7 == 0 ? S_ZINC[3] : S_ZINC[4], c);
    }

    static String square(int x1, int y1, int x2, int y2) {
        StringBuilder holes = new StringBuilder();
        for (int x = x1; x <= x2; x++) for (int y = y1; y <= y2; y++) holes.append(x).append(",").append(y).append(" ");
        return holes.toString().trim();
    }

    static void painted(List<Part> out, int[] r, String holes, double... c) {
        lump(out, r, c);
        Part p = out.removeLast();
        String all = " " + holes + " ";
        box(out, "sockets", s -> s.front() && all.contains(" " + s.x + "," + s.y + " ") ? HOLLOW : p.paint.at(s), c);
    }

    static boolean side(Spot s) { return s.face.equals("west") || s.face.equals("east"); }

    /** Three terminals: copper between dark cheeks, or bare. */
    static void posts(List<Part> out, boolean bare, double y, double z) {
        for (double x : new double[]{5.5, 8, 10.5})
            if (bare) lump(out, S_COPPER, x - 1, y - 1, z, x + 1, y + 1, z + 2);
            else box(out, "sockets", s -> side(s) || s.x != 1 ? S_ZINC[1] : S_COPPER[s.y == 0 ? 4 : 2], x - 1.2, y, z, x + 1.2, y + 1, z + 2);
    }

    static void pins(List<Part> out, double z1, double z2, boolean flat) {
        for (double[] p : PINS)
            if (flat) box(out, "sockets", one(S_COPPER[4]), p[0], p[1], z1, p[0] + 1, p[1] + 1, z2);
            else lump(out, S_COPPER, p[0], p[1], z1, p[0] + 1, p[1] + 1, z2);
    }

    static List<Part> plug(boolean three, boolean colored) {
        List<Part> o = new ArrayList<>();
        if (three) {
            if (colored) {
                lump(o, S_DARK, 5, 4, 5, 11, 10, 8);
                lump(o, S_RED, 4.5, 3.5, 8, 11.5, 10.5, 10);
                lump(o, S_COPPER, 7, 6, 4, 9, 8, 5);
            } else {
                framed(o, "", 5, 4, 6, 11, 10, 10);
                lump(o, S_COPPER, 4.5, 3.5, 8, 11.5, 10.5, 9);
                lump(o, S_DARK, 7, 6, 4, 9, 8, 6);
            }
            pins(o, 10, 12, false);
            return o;
        }
        double z = colored ? 11 : 12;
        if (colored) {
            lump(o, S_DARK, 6, 6, 8, 10, 10, 10);
            lump(o, S_BLUE, 5.5, 5.5, 10, 10.5, 10.5, 11);
        } else {
            framed(o, "", 6, 6, 9, 10, 10, 11);
            lump(o, S_DARK, 5.5, 5.5, 11, 10.5, 10.5, 12);
        }
        lump(o, S_COPPER, 7, 7, 7, 9, 9, colored ? 8 : 9);
        for (double x : new double[]{6, 9}) lump(o, S_COPPER, x, 7, z, x + 1, 9, z + 2);
        return o;
    }

    static List<Part> socket(String kind, boolean colored, boolean plugged, boolean tripped) {
        List<Part> o = new ArrayList<>();
        switch (kind) {
            case "single_phase" -> {
                if (colored) {
                    framed(o, "", 4, 4, 14, 12, 12, 16);
                    painted(o, S_BLUE, square(1, 1, 4, 4), 5, 5, 11, 11, 11, 14);
                    lump(o, S_BLUE, 5, 11, 8, 11, 12, 13);
                } else framed(o, square(2, 2, 5, 5), 4, 4, 12, 12, 12, 16);
                for (double x : new double[]{6, 9}) lump(o, S_COPPER, x, 7, colored ? 10.9 : 11.9, x + 1, 9, colored ? 11.1 : 12.1);
                posts(o, colored, 12, 13);
                lump(o, S_DARK, 7, 3, 13, 9, 4, 15);
            }
            case "three_phase" -> {
                if (colored) {
                    framed(o, "", 2, 2, 14, 14, 13, 16);
                    painted(o, S_RED, square(1, 1, 6, 6), 4, 3, 10, 12, 11, 14);
                    lump(o, S_RED, 4, 11, 6, 12, 12, 12);
                } else {
                    framed(o, "", 2, 2, 11, 14, 13, 16);
                    box(o, "sockets", s -> s.edge() ? S_ZINC[0] : HOLLOW, 4, 3, 10, 12, 11, 11);
                }
                pins(o, 9.8, 10.2, true);
                // Copper between dark cheeks, one piece each, so that the terminals can be measured.
                for (int i = 0; i < 11; i++) {
                    boolean copper = i % 2 == 1;
                    box(o, "sockets", s -> !copper ? S_ZINC[side(s) || s.y == 0 ? 1 : 0] : S_COPPER[s.y == 0 ? 4 : 3], 2.5 + i, 13, 12, 3.5 + i, 14, 14);
                }
                lump(o, S_DARK, 6, 1, 12, 10, 2, 14);
            }
            default -> {
                double z = colored ? 13 : 14;
                if (colored) {
                    framed(o, "", 4, 2, 14, 12, 14, 16);
                    painted(o, S_ORANGE, "1,1 1,2 4,1 4,2 1,7 1,8 4,7 4,8", 5, 3, 13, 11, 13, 14);
                } else framed(o, "2,2 2,3 5,2 5,3 2,8 2,9 5,8 5,9", 4, 2, 14, 12, 14, 16);
                // TEST is on the left, RESET on the right, and further out when it has tripped.
                lump(o, S_DARK, 8.5, 7, z - 1, 10.5, 9, z);
                lump(o, S_RED, 5.5, 7, tripped ? z - 2 : z - 1, 7.5, 9, z);
                posts(o, colored, 14, 14);
                for (double x : new double[]{5, 11}) lump(o, S_COPPER, x - 1, 1, 14, x + 1, 2, 16);
                lump(o, S_DARK, 7, 1, 14, 9, 2, 16);
            }
        }
        if (plugged) {
            List<Part> plug = plug(kind.equals("three_phase"), colored);
            // The upper outlet of the American one
            if (kind.equals("gfci")) shift(plug, 0, 3, 2);
            o.addAll(plug);
        }
        return o;
    }

    static void shift(List<Part> parts, double... by) {
        for (Part p : parts)
            for (String end : new String[]{"from", "to"}) {
                JsonArray a = p.json.getAsJsonArray(end);
                for (int i = 0; i < 3; i++) a.set(i, new JsonPrimitive(a.get(i).getAsDouble() + by[i]));
            }
    }

    static void sockets(Map<Path, JsonObject> models) throws Exception {
        for (String kind : new String[]{"single_phase", "three_phase", "gfci"}) {
            boolean three = kind.equals("three_phase"), outlet = kind.equals("gfci");
            StringBuilder state = new StringBuilder();
            for (boolean colored : new boolean[]{false, true}) {
                String look = "socket_" + kind + (colored ? "_colored" : "");
                for (int v = 0; v < (outlet ? 4 : 2); v++) {
                    boolean plugged = v % 2 == 1, tripped = v > 1;
                    String id = look + (plugged ? "_plugged" : "") + (tripped ? "_tripped" : "");
                    put(models, id, socket(kind, colored, plugged, tripped));
                    for (int side = 0; side < 4; side++)
                        state.append(state.isEmpty() ? "" : ",").append("\"facing=" + SIDES[side] + ",plugged=" + plugged + ",style=" + (colored ? "colored" : "zinc") + (outlet ? ",tripped=" + tripped : "")
                                + "\":{\"model\":\"switchgear:block/" + id + "\"" + TURNS[side] + "}");
                }
                icon(models, look, socket(kind, colored, false, false), 8, 8, colored && !outlet ? 12 : 14, three ? 1 : outlet ? 1.1 : 1.35, hand(205));
                if (!outlet) icon(models, "plug_" + kind + (colored ? "_colored" : ""), plug(three, colored), 8, three ? 7 : 8, three ? 8 : 10.5, three ? 1.3 : 1.8, hand(30));
            }
            state("socket_" + kind, "{\"variants\":{" + state + "}}");
            for (String item : outlet ? new String[]{"socket_"} : new String[]{"socket_", "plug_"})
                models.get(Path.of("item", item + kind + ".json")).add("overrides", JsonParser.parseString("[{\"predicate\":{\"switchgear:style\":1},\"model\":\"switchgear:item/" + item + kind + "_colored\"}]"));
        }
    }

    // ---- lamps and light switches for a house: modern, brass, wood

    static final String[] HOME = {"modern", "brass", "wood"};
    static final int[] H_BLACK = {0x141416, 0x202124, 0x2c2d31, 0x393b40, 0x4a4c52}, H_BRASS = {0x6a4526, 0x8f6233, 0xb88742, 0xd8ab57, 0xeccb78}, H_OAK = {0x5a3d22, 0x7a5531, 0x9a6f42, 0xb08453, 0xc49a68},
            H_WHITE = {0x8b8b8b, 0xb4b4b0, 0xd8d8d2, 0xebebe6, 0xf8f8f4}, H_ZINC = {0x4a4f4c, 0x6d7470, 0x8a918d, 0xa3aaa6, 0xbcc3bf};
    /** Dark, dimmed and bright */
    static final int[][] SHINE = {{0x8f8a7e, 0xa39d90, 0xb3ad9f, 0xbdb7a9, 0xc7c1b3}, {0xc08a45, 0xcf9a53, 0xdba862, 0xe4b572, 0xecc285}, {0xffd98a, 0xffe3a4, 0xffecc0, 0xfff3d6, 0xfffaea}};

    static int[] metal(int style) { return style == 0 ? H_BLACK : style == 1 ? H_BRASS : H_OAK; }

    static void bulb(List<Part> o, int lit, double... c) {
        List<Part> one = new ArrayList<>();
        int[] r = SHINE[lit];
        // Glass: no dark edges, only a little darker below
        box(one, "home_lamps", s -> s.y == 0 && s.h > 2 ? r[4] : s.y == s.h - 1 && s.h > 2 ? r[1] : r[(s.x * 7 + s.y * 5) % 4 == 0 ? 2 : 3], c);
        if (lit > 0) glow(one);
        o.addAll(one);
    }

    static void solid(List<Part> o, int[] ramp, double... c) { box(o, "home_lamps", shaded(ramp), c); }

    /** Round and upright. The three boxes differ a little in height, or their ends would flicker. @param lit -1 for something that never shines */
    static void barrel(List<Part> o, int[] ramp, int lit, double cx, double cz, double r, double y0, double y1) {
        double[][] s = {{1, 0.41}, {0.78, 0.78}, {0.41, 1}};
        for (int i = 0; i < 3; i++) {
            double d = 0.03 * i;
            double[] c = {cx - r * s[i][0], y0 + d, cz - r * s[i][1], cx + r * s[i][0], y1 - d, cz + r * s[i][1]};
            if (lit < 0) solid(o, ramp, c); else bulb(o, lit, c);
        }
    }

    static void globe(List<Part> o, int lit, double cx, double cy, double cz, double r) {
        barrel(o, null, lit, cx, cz, r * 0.7, cy - r, cy + r);
        barrel(o, null, lit, cx, cz, r, cy - r * 0.6, cy + r * 0.6);
    }

    /** From hanging below a ceiling to being mounted on the south side */
    static List<Part> onWall(List<Part> parts) {
        for (Part p : parts)
            for (String end : new String[]{"from", "to"}) {
                JsonArray a = p.json.getAsJsonArray(end);
                JsonElement y = a.get(1), z = a.get(2);
                a.set(1, z);
                a.set(2, y);
            }
        return parts;
    }

    static List<Part> lampParts(String kind, int s, int lit) {
        List<Part> o = new ArrayList<>();
        switch (kind) {
            case "ceiling_lamp" -> {
                if (s == 0) { barrel(o, H_WHITE, -1, 8, 8, 6, 14.6, 16); barrel(o, null, lit, 8, 8, 5.2, 14.2, 14.75); }
                if (s == 1) { barrel(o, H_BRASS, -1, 8, 8, 5, 15, 16); barrel(o, H_BRASS, -1, 8, 8, 3.4, 14, 15.1); globe(o, lit, 8, 11.6, 8, 3.4); }
                if (s == 2) {
                    bulb(o, lit, 3, 13.2, 3, 13, 15.6, 13);
                    for (double a : new double[]{2, 13}) { solid(o, H_OAK, a, 12.8, 2, a + 1, 16, 14); solid(o, H_OAK, 3, 12.8, a, 13, 16, a + 1); }
                    solid(o, H_OAK, 7.6, 12.85, 3, 8.4, 13.2, 13);
                    solid(o, H_OAK, 3, 12.8, 7.6, 13, 13.15, 8.4);
                }
                // The strap that carries it, with a terminal at each end
                solid(o, H_ZINC, 1, 15.5, 7.4, 15, 15.95, 8.6);
                for (double x : new double[]{1.6, 14.4}) solid(o, S_COPPER, x - 0.5, 14.8, 7.5, x + 0.5, 15.6, 8.5);
                onWall(o);
            }
            case "hanging_lamp" -> {
                barrel(o, metal(s), -1, 8, 8, 1.8, 15, 16);
                solid(o, H_BLACK, 7.75, 7.6, 7.75, 8.25, 15.2, 8.25);
                if (s == 0) { barrel(o, H_BLACK, -1, 8, 8, 1.4, 7.6, 9); barrel(o, H_BLACK, -1, 8, 8, 3.2, 6, 7.65); barrel(o, H_BLACK, -1, 8, 8, 5, 4.2, 6.05); barrel(o, null, lit, 8, 8, 4.2, 3.9, 4.4); }
                if (s == 1) { barrel(o, H_BRASS, -1, 8, 8, 1.3, 7, 9.4); barrel(o, H_BRASS, -1, 8, 8, 1.7, 6.6, 7.25); barrel(o, null, lit, 8, 8, 1.2, 5.4, 6.7); globe(o, lit, 8, 3.6, 8, 2.3); }
                if (s == 2) { barrel(o, H_OAK, -1, 8, 8, 1, 7.5, 8.6); barrel(o, null, lit, 8, 8, 3.2, 6.1, 7.6); barrel(o, null, lit, 8, 8, 4.3, 4.5, 6.2); barrel(o, null, lit, 8, 8, 5.4, 3, 4.6); barrel(o, H_OAK, -1, 8, 8, 5.7, 2.6, 3.1); barrel(o, null, lit, 8, 8, 4.8, 2.4, 2.75); }
                solid(o, H_ZINC, 4, 15.45, 7.4, 12, 15.95, 8.6);
                for (double x : new double[]{4.6, 11.4}) solid(o, S_COPPER, x - 0.5, 14.8, 7.5, x + 0.5, 15.55, 8.5);
            }
            case "wall_lamp" -> {
                if (s == 0) { solid(o, H_BLACK, 6, 4.6, 11, 10, 11.4, 16); bulb(o, lit, 6.6, 11.3, 11.6, 9.4, 11.8, 15.4); bulb(o, lit, 6.6, 4.2, 11.6, 9.4, 4.7, 15.4); }
                if (s == 1) { solid(o, H_BRASS, 6.4, 3.4, 15, 9.6, 9, 16); solid(o, H_BRASS, 7.5, 5.4, 11.6, 8.5, 6.4, 15.1); solid(o, H_BRASS, 7.5, 5.4, 10.6, 8.5, 7.6, 11.6); barrel(o, H_BRASS, -1, 8, 11.1, 1.8, 7.4, 8.2); globe(o, lit, 8, 10.9, 11.1, 2.8); }
                if (s == 2) { solid(o, H_OAK, 5.6, 3, 15, 10.4, 12, 16); solid(o, H_OAK, 7.5, 4.6, 12.5, 8.5, 5.6, 15.1); solid(o, H_OAK, 7.5, 4.6, 11.5, 8.5, 7, 12.5); barrel(o, null, lit, 8, 11.4, 3.4, 7, 9.4); barrel(o, null, lit, 8, 11.4, 2.7, 9.3, 11.8); barrel(o, H_OAK, -1, 8, 11.4, 3.55, 6.7, 7.1); }
                solid(o, H_ZINC, 4, 7.4, 15.45, 12, 8.6, 15.95);
                for (double x : new double[]{4.6, 11.4}) solid(o, S_COPPER, x - 0.5, 7.5, 14.8, x + 0.5, 8.5, 15.55);
            }
            default -> {
                // A small box behind the foot
                solid(o, H_BLACK, 6.2, 0, 11.4, 9.8, 0.9, 13.2);
                for (double x : new double[]{7, 9}) solid(o, S_COPPER, x - 0.5, 0.8, 11.9, x + 0.5, 1.5, 12.9);
                if (s == 0) { barrel(o, H_BLACK, -1, 8, 8, 3.4, 0, 0.8); solid(o, H_BLACK, 7.6, 0.7, 7.6, 8.4, 21, 8.4); barrel(o, null, lit, 8, 8, 3.8, 20.1, 26.9); barrel(o, H_BLACK, -1, 8, 8, 4, 26.8, 27.3); barrel(o, H_BLACK, -1, 8, 8, 4, 19.7, 20.2); }
                if (s == 1) { barrel(o, H_BRASS, -1, 8, 8, 3.6, 0, 0.9); barrel(o, H_BRASS, -1, 8, 8, 2.2, 0.8, 1.8); solid(o, H_BRASS, 7.5, 1.7, 7.5, 8.5, 20.1, 8.5); barrel(o, H_BRASS, -1, 8, 8, 1.1, 10, 11.4); barrel(o, H_BRASS, -1, 8, 8, 1.6, 20, 21); globe(o, lit, 8, 24.2, 8, 3.8); }
                if (s == 2) {
                    // Three legs that lean against each other, and the cord between them
                    for (int i = 0; i < 8; i++) {
                        double a = 4.6 - i * 0.55, y = i * 2.4;
                        solid(o, H_OAK, 7.5 - a, y, 7.5 + a * 0.5, 8.5 - a, y + 2.5, 8.5 + a * 0.5);
                        solid(o, H_OAK, 7.5 + a, y, 7.5 + a * 0.5, 8.5 + a, y + 2.5, 8.5 + a * 0.5);
                        solid(o, H_OAK, 7.5, y, 7.5 - a, 8.5, y + 2.5, 8.5 - a);
                    }
                    solid(o, H_BLACK, 7.8, 0.4, 7.8, 8.2, 18.7, 8.2);
                    solid(o, H_BLACK, 7.8, 0, 7.8, 8.2, 0.4, 11.5);
                    barrel(o, H_OAK, -1, 8, 8, 1.4, 18.6, 19.8); barrel(o, null, lit, 8, 8, 5.2, 19.8, 22.4); barrel(o, null, lit, 8, 8, 4.3, 22.3, 25); barrel(o, null, lit, 8, 8, 3.4, 24.9, 27.4); barrel(o, H_OAK, -1, 8, 8, 5.4, 19.5, 19.9);
                }
            }
        }
        return o;
    }

    /** What is between two heights, moved down to the block that it is in */
    static List<Part> storey(List<Part> parts, double from, double to) {
        List<Part> out = new ArrayList<>();
        for (Part p : parts) {
            JsonArray a = p.json.getAsJsonArray("from"), b = p.json.getAsJsonArray("to");
            double y0 = Math.max(from, a.get(1).getAsDouble()), y1 = Math.min(to, b.get(1).getAsDouble());
            if (y1 - y0 < 0.01) continue;
            List<Part> one = new ArrayList<>();
            box(one, p.texture, p.paint, a.get(0).getAsDouble(), y0 - from, a.get(2).getAsDouble(), b.get(0).getAsDouble(), y1 - from, b.get(2).getAsDouble());
            if (p.json.has("neoforge_data")) glow(one);
            out.addAll(one);
        }
        return out;
    }

    static void plate(List<Part> o, int[] ramp, double... c) { box(o, "home_switches", shaded(ramp), c); }

    /** @param position of the knob of a dimmer, 0 to 4 */
    static List<Part> switchParts(String kind, int s, boolean on, boolean second, int position) {
        List<Part> o = new ArrayList<>();
        int[] key = s == 1 ? H_BLACK : H_WHITE;
        plate(o, s == 0 ? H_WHITE : metal(s), 5, 5, 15.2, 11, 11, 16);
        for (double[] p : new double[][]{{8, 11.4}, {9.8, 4.6}, {6.2, 4.6}}) plate(o, S_COPPER, p[0] - 0.5, p[1] - 0.6, 14.8, p[0] + 0.5, p[1] + 0.6, 15.7);
        if (kind.equals("light_dimmer")) {
            plate(o, s == 0 ? H_ZINC : H_BLACK, 6.2, 6.2, 14.9, 9.8, 9.8, 15.2);
            plate(o, s == 1 ? H_BRASS : H_WHITE, 6.8, 6.8, 13.9, 9.2, 9.2, 14.9);
            double a = Math.toRadians(-120 + 60 * position), x = 8 - 0.75 * Math.sin(a), y = 8 + 0.75 * Math.cos(a);
            List<Part> mark = new ArrayList<>();
            box(mark, "home_switches", one(on ? 0xffb347 : 0x5a2a20), x - 0.25, y - 0.25, 13.8, x + 0.25, y + 0.25, 13.9);
            if (on) glow(mark);
            o.addAll(mark);
            return o;
        }
        boolean two = kind.startsWith("double");
        for (int i = 0; i < (two ? 2 : 1); i++) {
            double x = two ? 9.35 - 2.7 * i : 8, w = two ? 1.15 : 1.9;
            boolean lit = i == 0 ? on : second;
            if (s == 1) {
                plate(o, key, x - 0.7, 6.2, 15, x + 0.7, 9.8, 15.2);
                plate(o, H_WHITE, x - 0.4, lit ? 8 : 6.6, 13.8, x + 0.4, lit ? 9.4 : 8, 15);
            } else {
                plate(o, key, x - w, 5.9, 14.9, x + w, 10.1, 15.2);
                plate(o, key, x - w, lit ? 5.9 : 8, 14.5, x + w, lit ? 8 : 10.1, 14.9);
                box(o, "home_switches", one(lit ? 0x35a848 : 0x9a9a96), x - 0.25, 9.2, lit ? 14.85 : 14.45, x + 0.25, 9.6, lit ? 14.9 : 14.5);
            }
        }
        return o;
    }

    /** Which model a lamp has for its light */
    static int shine(int light) { return light == 0 ? 0 : light < 10 ? 1 : 2; }

    static void variant(StringBuilder state, String when, String model, String turn) {
        state.append(state.isEmpty() ? "" : ",").append("\"").append(when).append("\":{\"model\":\"switchgear:block/").append(model).append("\"").append(turn).append("}");
    }

    static void looks(Map<Path, JsonObject> models, String id) {
        models.get(Path.of("item", id + ".json")).add("overrides", JsonParser.parseString("[{\"predicate\":{\"switchgear:style\":1},\"model\":\"switchgear:item/" + id + "_brass\"},{\"predicate\":{\"switchgear:style\":2},\"model\":\"switchgear:item/" + id + "_wood\"}]"));
    }

    static void home(Map<Path, JsonObject> models) throws Exception {
        for (String kind : new String[]{"ceiling_lamp", "hanging_lamp", "wall_lamp", "floor_lamp"}) {
            boolean tall = kind.startsWith("floor"), turns = kind.startsWith("ceiling") || kind.startsWith("wall");
            StringBuilder state = new StringBuilder(), top = new StringBuilder();
            for (int s = 0; s < 3; s++) {
                for (int lit = 0; lit < 3; lit++) {
                    String id = kind + "_" + HOME[s] + "_" + lit;
                    List<Part> parts = lampParts(kind, s, lit);
                    // One sees them from below, where the game makes everything dark. The others keep their shade, because Ponder shows faces without it dark.
                    if (kind.startsWith("ceiling") || kind.startsWith("hanging"))
                        for (Part p : parts) if (p.json.has("neoforge_data")) p.json.addProperty("shade", false);
                    if (tall) {
                        put(models, kind + "_top_" + HOME[s] + "_" + lit, storey(parts, 16, 32));
                        // The foot never shines.
                        if (lit == 0) put(models, kind + "_" + HOME[s], storey(parts, 0, 16));
                    } else put(models, id, parts);
                }
                for (int light = 0; light < 16; light++) {
                    if (tall) variant(top, "light=" + light + ",style=" + HOME[s], kind + "_top_" + HOME[s] + "_" + shine(light), "");
                    else if (!turns) variant(state, "light=" + light + ",style=" + HOME[s], kind + "_" + HOME[s] + "_" + shine(light), "");
                    else for (int side = 0; side < 6; side++) variant(state, "facing=" + SIDES[side] + ",light=" + light + ",style=" + HOME[s], kind + "_" + HOME[s] + "_" + shine(light), TURNS[side]);
                }
                if (tall) variant(state, "style=" + HOME[s], kind + "_" + HOME[s], "");
                List<Part> shown = lampParts(kind, s, 2);
                String item = kind + (s == 0 ? "" : "_" + HOME[s]);
                if (tall) icon(models, item, shown, 8, 13.7, 8, 0.56, hand(205));
                else if (kind.startsWith("ceiling")) {
                    // As it hangs, so that one sees where the light comes from
                    onWall(shown);
                    icon(models, item, shown, 8, s == 1 ? 12 : 14.5, 8, s == 1 ? 1.25 : 1.05, lamp());
                } else icon(models, item, shown, 8, kind.startsWith("hanging") ? 9 : 8, kind.startsWith("hanging") ? 8 : 12.5, kind.startsWith("hanging") ? 1.05 : 1.4, hand(205));
            }
            looks(models, kind);
            state(kind, "{\"variants\":{" + state + "}}");
            if (tall) state(kind + "_top", "{\"variants\":{" + top + "}}");
        }
        for (String kind : new String[]{"light_switch", "double_light_switch", "light_dimmer"}) {
            boolean two = kind.startsWith("double"), dimmer = kind.endsWith("dimmer");
            StringBuilder state = new StringBuilder();
            for (int s = 0; s < 3; s++) {
                for (int v = 0; v < (two ? 4 : 2); v++) {
                    boolean on = v % 2 == 1, second = v > 1;
                    for (int position = 0; position < (dimmer ? 5 : 1); position++)
                        put(models, kind + "_" + HOME[s] + "_" + v + (dimmer ? "_" + position : ""), switchParts(kind, s, on, second, position));
                    for (int side = 0; side < 4; side++)
                        for (int level = 1; level <= (dimmer ? 10 : 1); level++)
                            variant(state, "facing=" + SIDES[side] + (dimmer ? ",level=" + level : "") + ",on=" + on + (two ? ",second=" + second : "") + ",style=" + HOME[s],
                                    kind + "_" + HOME[s] + "_" + v + (dimmer ? "_" + Math.round((level - 1) * 4 / 9f) : ""), TURNS[side]);
                }
                icon(models, kind + (s == 0 ? "" : "_" + HOME[s]), switchParts(kind, s, true, false, 3), 8, 8, 14.8, 1.8, hand(205));
            }
            looks(models, kind);
            state(kind, "{\"variants\":{" + state + "}}");
        }
    }

    /** Seen from below */
    static JsonObject lamp() {
        JsonObject display = hand(205);
        display.getAsJsonObject("gui").add("rotation", JsonParser.parseString("[-30,205,0]"));
        for (String hand : new String[]{"firstperson_righthand", "firstperson_lefthand"})
            display.getAsJsonObject(hand).add("scale", JsonParser.parseString("[0.32,0.32,0.32]"));
        return display;
    }

    // ---- the elevator pulley. Its belt, coil and foot come from Create while the game runs.

    static Paint beam() {
        return s -> {
            boolean tall = s.h > s.w;
            int a = tall ? s.x : s.y, across = tall ? s.w : s.h, along = tall ? s.y : s.x;
            return a == 0 ? S_ZINC[along % 7 == 1 && Math.max(s.w, s.h) > 8 ? 5 : 4] : a == across - 1 ? S_ZINC[along % 5 == 0 ? 0 : 1] : S_ZINC[2];
        };
    }

    static List<Part> pulleyFrame(boolean lit) {
        List<Part> o = new ArrayList<>();
        for (double x : new double[]{0, 14}) {
            for (double z : new double[]{0, 14}) box(o, "elevator_pulley", beam(), x, 0, z, x + 2, 16, z + 2);
            for (double y : new double[]{0, 14}) box(o, "elevator_pulley", beam(), x, y, 2, x + 2, y + 2, 14);
        }
        for (double x : new double[]{1, 13})
            box(o, "elevator_pulley", s -> {
                double far = Math.hypot(s.x - (s.w - 1) / 2d, s.y - (s.h - 1) / 2d);
                return far < 2.3 ? 0x232425 : far < 3.7 ? S_COPPER[s.y > s.h / 2 ? 2 : 3] : s.x == 0 || s.y == 0 ? S_ZINC[1] : s.x == s.w - 1 || s.y == s.h - 1 ? S_ZINC[0]
                        : (s.x * 3 + s.y * 7) % 9 == 0 ? S_ZINC[1] : S_ZINC[s.y < 3 ? 3 : 2];
            }, x, 2, 2, x + 2, 14, 14);
        box(o, "elevator_pulley", one(S_ZINC[1]), 2, 0, 2.5, 14, 2, 13.5);
        box(o, "elevator_pulley", beam(), 2, 14, 0, 14, 16, 2);
        // Terminal box with a lamp, which is lit while a controller drives the elevator
        box(o, "elevator_pulley", s -> s.edge() ? S_ZINC[1] : S_ZINC[4], 5, 13, -1, 11, 15.9, 0);
        box(o, "elevator_pulley", one(S_COPPER[4]), 6, 14, -1.3, 8, 15, -1);
        box(o, "elevator_pulley", one(lit ? 0x62e06f : 0x7a2a2a), 9, 14, -1.4, 10, 15, -1);
        if (lit) glow(List.of(o.getLast()));
        return o;
    }

    static void pulley(Map<Path, JsonObject> models) throws Exception {
        String id = "electric_elevator_pulley";
        StringBuilder state = new StringBuilder();
        for (boolean lit : new boolean[]{false, true}) {
            put(models, id + (lit ? "_lit" : ""), pulleyFrame(lit));
            for (int side = 0; side < 4; side++)
                state.append(state.isEmpty() ? "" : ",").append("\"facing=" + SIDES[side] + ",lit=" + lit + "\":{\"model\":\"switchgear:block/" + id + (lit ? "_lit" : "") + "\"" + TURNS[side] + "}");
        }
        state(id, "{\"variants\":{" + state + "}}");
        // An own coil with a belt around it for the item
        List<Part> item = pulleyFrame(false);
        box(item, "elevator_pulley", s -> s.x < 3 || s.x > 6 ? (s.x + s.y) % 5 == 0 ? 0x33302a : 0x2a2824 : s.y % 6 == 2 ? 0x7d827f : s.x == 3 || s.x == 6 ? 0x3b352b : 0x4d463a, 3, 2, 2.4, 13, 14, 13.6);
        lump(item, S_DARK, 3.5, -3, 3.5, 12.5, 0, 12.5);
        icon(models, id, item, 8, 7, 8, 0.9, JsonParser.parseString("{\"gui\":{\"rotation\":[25,215,0],\"scale\":[0.68,0.68,0.68]},\"ground\":{\"translation\":[0,3,0],\"scale\":[0.3,0.3,0.3]},"
                + "\"fixed\":{\"rotation\":[0,180,0],\"scale\":[0.6,0.6,0.6]},\"thirdperson_righthand\":{\"rotation\":[75,225,0],\"translation\":[0,2.5,0],\"scale\":[0.375,0.375,0.375]},"
                + "\"firstperson_righthand\":{\"rotation\":[0,215,0],\"scale\":[0.4,0.4,0.4]},\"firstperson_lefthand\":{\"rotation\":[0,215,0],\"scale\":[0.4,0.4,0.4]}}").getAsJsonObject());
        models.get(Path.of("item", id + ".json")).addProperty("gui_light", "side");
    }

    /** As small as a real one: a black block on a blue plate with a screw through the middle, and four tabs. */
    static List<Part> rectifierParts() {
        String id = "bridge_rectifier";
        List<Part> o = new ArrayList<>();
        for (double x : new double[]{3.5, 6.5})
            for (double y : new double[]{3, 13}) {
                box(o, id, s -> s.y == 0 ? S_COPPER[4] : S_COPPER[2], x - 0.8, y - 0.7, 12.6, x + 0.8, y + 0.7, 13.8);
                // Plus is red and minus blue. The two at the top are alike.
                int wire = y > 8 ? 0xb9b4a6 : x > 5 ? 0xa52c3c : 0x395ca1;
                box(o, id, one(wire), x - 0.3, y > 8 ? 10 : 3.7, 13, x + 0.3, y > 8 ? 12.3 : 6, 13.5);
            }
        box(o, id, s -> s.edge() ? S_BLUE[1] : S_BLUE[2], 2.5, 5.5, 13.2, 7.5, 10.5, 14.4);
        box(o, id, s -> !s.front() ? S_DARK[s.face.equals("up") ? 2 : 0] : s.x == 0 && s.y == s.h - 1 ? 0xd8d2c8 : s.y == 0 ? S_DARK[3] : s.edge() ? S_DARK[1] : S_DARK[2], 3, 6, 11.4, 7, 10, 13.2);
        box(o, id, s -> S_ZINC[s.front() ? 5 : 2], 4.5, 7.5, 11, 5.5, 8.5, 11.4);
        return o;
    }

    static void rectifier(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) {
        put(models, "bridge_rectifier", rectifierParts());
        icon(models, "bridge_rectifier", rectifierParts(), 5, 8, 12.8, 1.5, show.get());
    }

    static JsonObject hand(int turn) {
        return JsonParser.parseString(("{\"gui\":{\"rotation\":[16,T,0],\"scale\":[0.9,0.9,0.9]},\"ground\":{\"translation\":[0,3,0],\"scale\":[0.4,0.4,0.4]},"
                + "\"fixed\":{\"rotation\":[0,180,0],\"scale\":[0.8,0.8,0.8]},\"thirdperson_righthand\":{\"rotation\":[75,225,0],\"translation\":[0,2.5,0],\"scale\":[0.45,0.45,0.45]},"
                + "\"firstperson_righthand\":{\"rotation\":[0,T,0],\"scale\":[0.5,0.5,0.5]},\"firstperson_lefthand\":{\"rotation\":[0,T,0],\"scale\":[0.5,0.5,0.5]}}").replace("T", "" + turn)).getAsJsonObject();
    }

    static void homePanels(Map<Path, JsonObject> models) throws Exception {
        String[] sides = {"", "_left", "_right", "_top", "_bottom"};
        for (String id : new String[]{"consumer_unit", "apartment_panel", "load_center"}) {
            boolean clear = id.equals("apartment_panel");
            StringBuilder state = new StringBuilder();
            List<Part> item = new ArrayList<>();
            for (int i = 0; i < sides.length; i++) {
                List<Part> part = new ArrayList<>();
                homeCase(id, part, i);
                put(models, id + sides[i], part);
                homeCase(id, item, i);
                for (int side = 0; side < 4; side++)
                    state.append(state.isEmpty() ? "" : ",").append("{\"when\":{\"facing\":\"" + SIDES[side] + "\"" + (i == 0 ? "" : ",\"" + sides[i].substring(1) + "\":\"true\"")
                            + "},\"apply\":{\"model\":\"switchgear:block/" + id + sides[i] + "\"" + TURNS[side] + "}}");
            }
            state(id, "{\"multipart\":[" + state + "]}");
            for (String name : DOOR_PARTS) {
                if (name.equals(clear ? "_paper" : "_sign")) continue;
                List<Part> part = new ArrayList<>();
                homeDoor(id, part, name);
                // The edges of the glass would be lines between the panels.
                if (clear && name.isEmpty())
                    for (String side : new String[]{"east", "west", "up", "down"}) part.getFirst().json.getAsJsonObject("faces").remove(side);
                put(models, "part/" + id + "_door" + name, part);
                if (clear) homeDoor(id, item, name);
            }
            seen(item, id, s -> s.y == 0 || s.y == s.h - 1 ? ZINC[7] : ZINC[4], 1.5, 6.8, 14.4, 14.5, 9.2, 15.2);
            if (!clear) {
                // Three breakers behind the open door
                for (int i = 0; i < 3; i++) {
                    seen(item, id, smooth(PLASTIC), 2.1 + 4 * i, 4, 10, 5.9 + 4 * i, 12, 14.4);
                    seen(item, id, smooth(PLASTIC), 2.1 + 4 * i, 5.4, 8.6, 5.9 + 4 * i, 10.6, 10);
                    seen(item, id, one(0x26282c), 3.2 + 4 * i, 7, 7.4, 4.8 + 4 * i, 9, 8.6);
                }
                seen(item, id + "_door", one(id.equals("load_center") ? SHEET[4] : PLASTIC[3]), 15.2, 0, -8, 16, 16, 6);
            }
            icon(models, id, item, 8, 8, clear ? 10 : 6, clear ? 1 : 0.85, JsonParser.parseString("{\"gui\":{\"rotation\":[18,205,0],\"scale\":[0.72,0.72,0.72]},\"ground\":{\"translation\":[0,3,0],\"scale\":[0.3,0.3,0.3]},"
                    + "\"fixed\":{\"rotation\":[0,180,0],\"scale\":[0.6,0.6,0.6]},\"thirdperson_righthand\":{\"rotation\":[75,225,0],\"translation\":[0,2.5,0],\"scale\":[0.375,0.375,0.375]},"
                    + "\"firstperson_righthand\":{\"rotation\":[0,215,0],\"scale\":[0.4,0.4,0.4]},\"firstperson_lefthand\":{\"rotation\":[0,215,0],\"scale\":[0.4,0.4,0.4]}}").getAsJsonObject());
            if (clear) models.get(Path.of("item", id + ".json")).addProperty("render_type", "minecraft:translucent");
        }
    }

    static void heaters(Map<Path, JsonObject> models) throws Exception {
        String display = "{\"thirdperson_righthand\":{\"rotation\":[75,45,0],\"translation\":[0,2.5,0],\"scale\":[0.375,0.375,0.375]},\"thirdperson_lefthand\":{\"rotation\":[75,45,0],\"translation\":[0,2.5,0],\"scale\":[0.375,0.375,0.375]},"
                + "\"firstperson_righthand\":{\"rotation\":[0,45,0],\"scale\":[0.4,0.4,0.4]},\"firstperson_lefthand\":{\"rotation\":[0,-135,0],\"scale\":[0.4,0.4,0.4]},\"ground\":{\"translation\":[0,3,0],\"scale\":[0.25,0.25,0.25]},"
                + "\"gui\":{\"rotation\":[30,-135,0],\"scale\":[0.625,0.625,0.625]},\"fixed\":{\"scale\":[0.5,0.5,0.5]}}";
        String[] names = {"", "_warm", "_heated", "_superheated"}, levels = {"none", "smouldering", "fading", "kindled", "seething"}, facings = {"north", "east", "south", "west"};
        for (boolean three : new boolean[]{false, true}) {
            String id = three ? "induction_heater_3p" : "induction_heater";
            for (int heat = 0; heat < (three ? 4 : 3); heat++) put(models, id + names[heat], heater(three, heat));
            List<Part> parts = heater(three, three ? 3 : 2);
            for (Part p : parts) p.json.remove("neoforge_data");
            JsonObject item = model(id, parts, null, true);
            item.add("display", JsonParser.parseString(display));
            models.put(Path.of("item", id + ".json"), item);
            StringBuilder states = new StringBuilder();
            for (int l = 0; l < 5; l++)
                for (int f = 0; f < 4; f++)
                    states.append(states.length() == 0 ? "" : ",").append("\"blaze=").append(levels[l]).append(",facing=").append(facings[f]).append("\":{\"model\":\"switchgear:block/")
                            .append(id).append(names[l == 0 ? 0 : l == 1 ? 1 : l == 4 && three ? 3 : 2]).append("\"").append(f == 0 ? "" : ",\"y\":" + 90 * f).append("}");
            Files.writeString(assets.toPath().resolve("blockstates").resolve(id + ".json"), "{\"variants\":{" + states + "}}");
        }
    }

    static void bigContactors(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) {
        bigDrives(models, show);
        harmonics(models, show);
        List<Part> relay = new ArrayList<>(), relayItem = new ArrayList<>();
        bigThermalRelay(relay);
        foot("thermal_relay_big", relay, 8);
        put(models, "thermal_relay_big", relay);
        bigThermalRelay(relayItem);
        seen(relayItem, "thermal_relay_big", of(ORANGE), 5, 5.6, 7.9, 7.6, 8.2, 8.6);
        seen(relayItem, "thermal_relay_big", plain(0x395ca1), 10, 6, 8, 12.2, 7.8, 9.2);
        models.put(Path.of("item", "thermal_relay_big.json"), item("thermal_relay_big", relayItem, 0, 0, show.get()));
        int[] amps = {185, 300, 500};
        for (int i = 0; i < 3; i++) {
            String id = "contactor_" + amps[i] + "a";
            double front = 8.6 - 0.3 * (3 + i);
            List<Part> block = new ArrayList<>(), armature = new ArrayList<>(), item = new ArrayList<>();
            bigContactor(id, 3 + i, block);
            foot(id, block, 8);
            put(models, id, block);
            bigContactor(id, 3 + i, item);
            for (List<Part> list : List.of(armature, item)) {
                seen(list, id, of(ORANGE), 5.2, 9.2, front - 1, 10.8, 10.6, front + 0.4);
                seen(list, id, of(BAKELITE), 6.6, 9.5, front - 1.2, 9.4, 10.3, front - 1);
            }
            put(models, id + "_armature", armature);
            models.put(Path.of("item", id + ".json"), item(id, item, 0, 0, show.get()));
        }
    }

    // ---- breakers with a spring

    /** Seen from the front: x from left to right. */
    static void seen(List<Part> out, String id, Paint paint, double x1, double y1, double z1, double x2, double y2, double z2) {
        box(out, id, paint, 16 - x2, y1, z1, 16 - x1, y2, z2);
    }

    static Paint plain(int color) {
        int side = (int) ((color >> 16 & 255) * 0.65) << 16 | (int) ((color >> 8 & 255) * 0.65) << 8 | (int) ((color & 255) * 0.65);
        return s -> s.front() ? color : side;
    }

    static void springBreaker(String id, boolean motor, List<Part> out) {
        double[] columns = motor ? new double[]{2.1, 5.1, 8.1} : new double[]{2.6, 6.6, 10.6};
        for (double x : columns)
            for (double y : ROWS)
                seen(out, id, terminal(COPPER), x, y, 11.6, x + 2.8, y + 2, 14.4);
        if (motor) {
            // 24 V for the motor: plus above, minus below.
            seen(out, id, terminal(RED), 11.1, 12, 11.6, 13.9, 14, 14.4);
            seen(out, id, terminal(BLUE), 11.1, 2, 11.6, 13.9, 4, 14.4);
        }
        seen(out, id, of(BAKELITE), 1.6, 3, 9.2, 14.4, 13, 14);
        for (double y : new double[]{3, 12.2})
            seen(out, id, of(ORANGE), 1.4, y, 8.4, 14.6, y + 0.8, 10.4);
        seen(out, id, of(IRON), 2, 3.8, 8.6, 14, 12.2, 9.4);
        // Rims of the buttons and windows.
        for (double y : new double[]{9.1, 6.6})
            seen(out, id, of(BAKELITE), 2.2, y, 8.3, 4.8, y + 2.2, 8.6);
        for (double y : new double[]{7.7, 6.3})
            seen(out, id, of(BAKELITE), 4.9, y, 8.4, 6.9, y + 1.4, 8.6);
        seen(out, id, HOLE, 7.1, 4.3, 8.4, 8.9, 11.7, 8.6);
        seen(out, id, of(ORANGE), 7.6, 4.6, 8.1, 8.4, 11.4, 8.5);
        seen(out, id, DISPLAY, 10.6, 9.9, 8.2, 13.9, 11.6, 8.6);
        if (motor) {
            seen(out, id, s -> s.y % 2 == 0 ? ORANGE[5] : ORANGE[1], 2.5, 4.2, 6.8, 5.5, 6, 8.6);
            seen(out, id, of(BAKELITE), 2.1, 4.3, 7, 2.5, 5.9, 8.6);
            seen(out, id, of(BRASS), 5.7, 4.1, 7, 6.3, 6.1, 8.4);
            seen(out, id, of(BRASS), 5.8, 3.9, 7.3, 6.2, 6.3, 8.1);
        } else {
            seen(out, id, of(BAKELITE), 2.2, 4.2, 8.3, 6.6, 6, 8.6);
            for (double x : new double[]{2.5, 5.8})
                seen(out, id, plain(0x707570), x, 4.85, 8.15, x + 0.5, 5.35, 8.3);
        }
        foot(id, out, 8);
    }

    static void springBreakers(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) {
        for (boolean motor : new boolean[]{false, true}) {
            String id = motor ? "spring_breaker_motor" : "spring_breaker";
            List<Part> block = new ArrayList<>(), item = new ArrayList<>();
            springBreaker(id, motor, block);
            springBreaker(id, motor, item);
            put(models, id, block);
            seen(item, id, plain(0xa52c3c), 2.5, 9.4, 8, 4.5, 11, 8.6);
            seen(item, id, plain(0x50b85e), 2.5, 6.9, 8, 4.5, 8.5, 8.6);
            seen(item, id, of(BAKELITE), 5.6, 9.3, 5.4, 10.4, 11, 7.2);
            seen(item, id, of(ORANGE), 5.4, 9.5, 5.6, 5.8, 10.8, 7);
            seen(item, id, of(ORANGE), 10.2, 9.5, 5.6, 10.6, 10.8, 7);
            seen(item, id, plain(0xdcda36), 5.1, 6.5, 8.2, 6.7, 7.5, 8.6);
            seen(item, id, plain(0x5ad16a), 5.1, 7.9, 8.2, 6.7, 8.9, 8.6);
            for (int i = 0; i < 3; i++)
                seen(item, id, plain(new int[]{0x676161, 0xd08736, 0x395ca1}[i]), 11.2, 8 - 1.9 * i, 8.1, 13.2, 9.4 - 1.9 * i, 8.6);
            models.put(Path.of("item", id + ".json"), item(id, item, 0, 0, show.get()));
        }
        List<Part> handle = new ArrayList<>(), yellow = new ArrayList<>(), dark = new ArrayList<>(), bus = new ArrayList<>();
        seen(handle, "parts", of(BAKELITE), 6, 7.15, 5.8, 10, 8.85, 7.4);
        seen(handle, "parts", of(ORANGE), 5.8, 7.35, 6, 6.2, 8.65, 7.2);
        seen(handle, "parts", of(ORANGE), 9.8, 7.35, 6, 10.2, 8.65, 7.2);
        seen(handle, "parts", of(ORANGE), 7.4, 7.3, 7.2, 8.6, 8.7, 8.6);
        put(models, "part/spring_handle", handle);
        box(yellow, "parts", plain(0xf0c93a), 7.2, 7.5, 8.5, 8.8, 8.5, 8.9);
        put(models, "part/window_yellow", yellow);
        box(dark, "parts", plain(0x353438), 7.2, 7.5, 8.5, 8.8, 8.5, 8.9);
        put(models, "part/window_dark", dark);
        box(bus, "copper_bus", s -> s.x == 0 || s.y == 0 ? COPPER[5] : (s.x + s.y) % 5 == 0 ? COPPER[3] : COPPER[4], -1.5, -0.7, 0, 1.5, 0.7, 8);
        models.put(Path.of("block", "copper_bus_segment.json"), model("copper_bus_segment", bus, null, true));
    }

    // ---- fittings of the door, sensors, signals, and the devices for reactive power

    static final int[] SIGN = {0x8a7a20, 0xa99a28, 0xd1c62c, 0xdcda36};

    static void put(Map<Path, JsonObject> models, String id, List<Part> parts) {
        models.put(Path.of("block", id + ".json"), model(id, parts, null, true));
    }

    /** An item made of the parts of a block, moved to the middle and enlarged. */
    static void icon(Map<Path, JsonObject> models, String id, List<Part> parts, double cx, double cy, double cz, double scale, JsonObject display) {
        JsonObject model = model(id, parts, null, true);
        double[] c = {cx, cy, cz};
        for (JsonElement e : model.getAsJsonArray("elements"))
            for (String end : new String[]{"from", "to"}) {
                JsonArray a = e.getAsJsonObject().getAsJsonArray(end);
                for (int i = 0; i < 3; i++)
                    a.set(i, new JsonPrimitive(Math.round(((a.get(i).getAsDouble() - c[i]) * scale + 8) * 1000) / 1000d));
            }
        model.addProperty("gui_light", "front");
        model.add("display", display);
        models.put(Path.of("item", id + ".json"), model);
    }

    /** Shines in the dark. */
    static void glow(List<Part> parts) {
        for (Part p : parts)
            p.json.add("neoforge_data", JsonParser.parseString("{\"block_light\":15,\"sky_light\":15}"));
    }

    static final String[] CONTROLS = {"door_button_start", "door_button_stop", "door_emergency_stop", "door_button_mushroom", "door_selector", "door_potentiometer"};
    static final int[] LEAF = {0x1f4d2c, 0x285e39, 0x2d6f40, 0x3f9a50, 0x5ad16a};

    static void button(String id, List<Part> out) {
        boolean start = id.endsWith("start");
        if (id.endsWith("mushroom")) {
            box(out, "door_parts", s -> LEAF[1], 7, 4, 11.4, 9, 6, 12.6);
            box(out, "door_parts", s -> !s.front() ? LEAF[s.y == 0 ? 3 : 1] : s.edge() ? LEAF[2] : s.x == 1 && s.y == 1 ? 0xbdf5c4 : LEAF[4], 6, 3, 10.4, 10, 7, 11.4);
            return;
        }
        if (id.endsWith("selector")) {
            box(out, "door_parts", of(BAKELITE), 6.6, 3.6, 11.7, 9.4, 6.4, 12.4);
            box(out, "door_parts", s -> s.front() && s.y < 2 && s.x == s.w / 2 ? 0xffffff : BAKELITE[s.y == 0 ? 5 : 4], 7.3, 2.6, 10.7, 8.7, 7.8, 11.7);
            return;
        }
        if (id.endsWith("potentiometer")) {
            box(out, "door_parts", s -> BAKELITE[s.front() ? s.edge() ? 3 : 4 : 2], 6.4, 3.4, 11, 9.6, 6.6, 12.4);
            box(out, "door_parts", s -> BAKELITE[2], 6.9, 3, 11.3, 9.1, 7, 12.4);
            box(out, "door_parts", s -> BAKELITE[2], 6, 3.9, 11.3, 10, 6.1, 12.4);
            box(out, "door_parts", s -> 0xffffff, 7.7, 4.9, 10.8, 8.3, 7, 11.3);
            return;
        }
        if (id.endsWith("emergency_stop")) {
            box(out, "door_parts", of(RED), 7, 4, 11.4, 9, 6, 12.6);
            box(out, "door_parts", s -> !s.front() ? solid(RED, s) : s.edge() ? RED[2] : s.x == 1 && s.y == 1 ? 0xd8404a : RED[6], 6, 3, 10.4, 10, 7, 11.4);
        } else {
            int[] ramp = start ? new int[]{0x285e39, 0x2d6f40, 0x3f9a50, 0x5ad16a} : new int[]{0x772434, 0x902d36, 0xa52c3c, 0xd8404a};
            box(out, "door_parts", s -> !s.front() ? ramp[1] : s.x == 0 && s.y == 0 ? ramp[3] : start && s.x == s.w / 2 && s.y > 0 && s.y < s.h - 1 ? 0xffffff
                    : !start && s.x == s.w / 2 && s.y == s.h / 2 ? 0xffffff : ramp[2], 6.6, 3.6, 11.9, 9.4, 6.4, 12.6);
        }
    }

    static void buttonBase(String id, List<Part> out) {
        if (id.endsWith("potentiometer")) {
            box(out, "door_parts", s -> s.front() && s.edge() ? ZINC[1] : ZINC[4], 5.2, 2.2, 12.4, 10.8, 7.8, 13);
            // The scale from 0 to 100 %.
            double[][] marks = {{9.9, 2.6}, {10.2, 5}, {9.6, 7.1}, {8, 7.4}, {6.4, 7.1}, {5.8, 5}, {6.1, 2.6}};
            for (int i = 0; i < marks.length; i++) {
                int color = i < 4 ? 0x2b2e2d : 0xa52c3c;
                box(out, "door_parts", s -> color, marks[i][0] - 0.2, marks[i][1] - 0.2, 12.3, marks[i][0] + 0.2, marks[i][1] + 0.2, 12.5);
            }
        } else if (id.endsWith("selector")) {
            box(out, "door_parts", of(ZINC), 5.6, 2.6, 12.4, 10.4, 7.4, 13);
            for (double x : new double[]{9.8, 8, 6.2})
                box(out, "door_parts", s -> 0x2b2e2d, x - 0.2, 6.9, 12.3, x + 0.2, 7.3, 12.5);
        } else if (id.contains("emergency")) box(out, "door_parts", of(SIGN), 5.4, 2.4, 12.6, 10.6, 7.6, 13);
        else box(out, "door_parts", of(ZINC), 6, 3, 12.5, 10, 7, 13);
    }

    static void meter(List<Part> out) {
        box(out, "door_parts", of(BAKELITE), 3, 4, 12.3, 13, 13, 13);
        box(out, "door_parts", s -> s.edge() ? BAKELITE[0] : 0x16201f, 4, 6, 12.1, 12, 12, 12.3);
        for (double x : new double[]{4.5, 7, 9.5})
            box(out, "door_parts", light(0x676161, 0x595858, 0x3f3e42), x, 4.6, 12.1, x + 1.6, 5.6, 12.3);
    }

    static void lamp(boolean on, List<Part> out) {
        List<Part> tube = new ArrayList<>();
        box(out, "door_parts", of(ZINC), 3.6, 14.4, 14.4, 12.4, 15.4, 16);
        box(tube, "door_parts", s -> on ? 0xfff6d8 : s.x == 0 || s.x == s.w - 1 ? 0xa4a2a2 : 0xcececf, 4, 13.8, 14.8, 12, 14.4, 15.6);
        if (on) glow(tube);
        out.addAll(tube);
        for (double x : new double[]{2, 12.8})
            box(out, "door_parts", of(COPPER), x, 13.6, 14.6, x + 1.2, 14.8, 15.8);
    }

    // A cast frame that takes the whole door, with bars in front of wide blades.

    static void strongFan(List<Part> out) {
        Paint frame = s -> solid(shades(IRON, 0, 5), s);
        box(out, "door_parts", s -> s.edge() ? 0x19191c : 0x222227, 1.8, 1.8, 12.5, 14.2, 14.2, 13);
        for (double[] c : new double[][]{{0.8, 0.8, 2.4, 15.2}, {13.6, 0.8, 15.2, 15.2}, {2.4, 0.8, 13.6, 2.4}, {2.4, 13.6, 13.6, 15.2}})
            box(out, "door_parts", frame, c[0], c[1], 9.8, c[2], c[3], 13);
        // Rounds the opening off.
        for (double x : new double[]{2.4, 11.6}) for (double y : new double[]{2.4, 11.6}) {
            boolean left = x > 8, up = y > 8;
            box(out, "door_parts", of(BAKELITE), left ? 12.4 : 2.4, up ? 11.6 : 2.4, 10.1, left ? 13.6 : 3.6, up ? 13.6 : 4.4, 12.6);
            box(out, "door_parts", of(BAKELITE), left ? 11.6 : 3.6, up ? 12.4 : 2.4, 10.1, left ? 12.4 : 4.4, up ? 13.6 : 3.6, 12.6);
        }
        Paint wire = s -> ZINC[s.x == 0 || s.y == 0 ? 6 : 4];
        for (double half : new double[]{2.6, 4.4}) {
            double r = half, t = 0.4, z = 9.9, end = 10.15;
            box(out, "door_parts", wire, 8 - r, 8 + r - t, z, 8 + r, 8 + r, end);
            box(out, "door_parts", wire, 8 - r, 8 - r, z, 8 + r, 8 - r + t, end);
            box(out, "door_parts", wire, 8 - r, 8 - r + t, z, 8 - r + t, 8 + r - t, end);
            box(out, "door_parts", wire, 8 + r - t, 8 - r + t, z, 8 + r, 8 + r - t, end);
        }
        box(out, "door_parts", wire, 2.2, 7.8, 9.75, 13.8, 8.2, 10);
        box(out, "door_parts", wire, 7.8, 2.2, 9.7, 8.2, 13.8, 9.95);
    }

    static void strongFanCorners(int[] ramp, List<Part> out) {
        for (double x : new double[]{0.5, 12.5}) for (double y : new double[]{0.5, 12.5}) {
            double ox = x < 8 ? x : x + 2, oy = y < 8 ? y : y + 2;
            box(out, "door_parts", of(ramp), ox, y, 9.5, ox + 1, y + 3, 11.5);
            box(out, "door_parts", of(ramp), x < 8 ? x + 1 : x, oy, 9.5, x < 8 ? x + 3 : x + 2, oy + 1, 11.5);
        }
        box(out, "door_parts", of(ramp), 6.5, 6.5, 9.4, 9.5, 9.5, 9.9);
    }

    /** Where they turn on the door, around the middle of the block. */
    static void strongFanBlades(List<Part> out) {
        box(out, "door_parts", of(BAKELITE), 6.2, 6.2, 10.3, 9.8, 9.8, 12.2);
        for (int i = 0; i < 4; i++) {
            boolean lying = i % 2 == 0;
            double z = 11 + i * 0.1;
            box(out, "door_parts", s -> { int a = lying ? s.y : s.x; return BRASS[a == 0 ? 4 : a == 1 ? 3 : 1]; }, lying ? 2.9 : 7, lying ? 7 : 2.9, z, lying ? 13.1 : 9, lying ? 9 : 13.1, z + 0.3);
            if (i >= 2)
                out.get(out.size() - 1).json.add("rotation", JsonParser.parseString("{\"angle\":45,\"axis\":\"z\",\"origin\":[8,8,8]}"));
        }
    }

    // ---- looks of the doors. A leaf may be several blocks big, so every block needs to know where the leaf ends.

    static final String[] DOOR_STYLES = {"glass", "steel", "louvred", "hazard", "rusty", "black", "blue"};
    static final int[] DOOR_COLORS = {0xc9cdc8, 0xb9c0c4, 0xd3d5cd, 0x3b3f42, 0x4f6b52, 0x232629, 0x2f5d8c};
    static final int[] HANDLE_COLORS = {0x2b2e30, 0x24282b, 0x2b2e30, 0xe8bf1d, 0x9b6e3a, 0xb8c0c4, 0xc8ced2};

    /** @param by from -1, black, to 1, white */
    static int shade(int color, double by) {
        int out = 0;
        for (int s = 0; s < 24; s += 8)
            out |= (int) Math.round((color >> s & 255) * (1 - Math.abs(by)) + (by > 0 ? 255 * by : 0)) << s;
        return out;
    }

    /** A warning triangle, 7 pixels high. @return its color, or 0 beside it */
    static int triangle(int x, int y) {
        if (y < 0 || y > 6) return 0;
        int half = y == 0 ? 0 : (y + 1) / 2;
        if (Math.abs(x) > half) return 0;
        boolean bolt = y == 2 && x == 0 || y == 3 && x == 0 || y == 4 && x == -1 || y == 5 && x == 0;
        return y == 6 || Math.abs(x) == half && y > 0 || bolt ? 0x222222 : 0xf2c81e;
    }

    /** @param ends 1 left, 2 right, 4 top, 8 bottom, seen from the front, and 16 for the leaf with the sign */
    static int doorTexel(int style, int ends, int x, int y) {
        int c = DOOR_COLORS[style];
        boolean left = (ends & 1) != 0, right = (ends & 2) != 0, top = (ends & 4) != 0, bottom = (ends & 8) != 0;
        double rough = noise(x, y, 40 + style * 17 + (ends & 15));
        if (style == 3) {
            if (top && y < 4 || bottom && y > 11) return Math.floorMod(x + y, 8) < 4 ? 0xe8bf1d : 0x1f2022;
            int sign = top ? triangle(x - 8, y - 7) : 0;
            if (sign != 0) return sign;
        }
        if (style == 2) {
            boolean slots = x > 3 && x < 12;
            if (top && slots && y >= 2 && y < 8) return y % 2 == 0 ? 0x4a4f50 : shade(c, 0.3);
            if (bottom && slots && y >= 8 && y < 14) return y % 2 == 0 ? 0x4a4f50 : shade(c, 0.3);
            int sign = (ends & 16) != 0 && top && left && !bottom ? triangle(x - 7, y - 9) : 0;
            if (sign != 0) return sign;
        }
        if (style == 6 && (ends & 16) != 0 && top && left && x >= 4 && x < 12 && y >= 4 && y < 9)
            return y == 5 && x > 4 && x < 11 ? 0x555555 : y == 7 && x > 4 && x < 9 ? 0x888888 : 0xe9e9e9;
        if (left && x == 0) return shade(c, 0.18);
        if (right && x == 15) return shade(c, -0.3);
        if (top && y == 0) return shade(c, 0.25);
        if (bottom && y == 15) return shade(c, -0.38);
        switch (style) {
            // Brushed, with two reflections from top to bottom
            case 1: return shade(c, (noise(0, y + 16 * (ends >> 2 & 3), 5) - 0.5) * 0.16 + (x > 4 && x < 8 ? 0.22 : x > 8 && x < 11 ? 0.08 : 0));
            case 2: return left && x == 2 ? shade(c, -0.1) : right && x == 13 ? shade(c, 0.35) : c;
            case 4: {
                boolean rivets = left && x == 2 || right && x == 13;
                if (rivets && y % 7 == 3) return shade(c, 0.35);
                if (rivets && y % 7 == 4) return shade(c, -0.35);
                // It runs down from a few places, and gathers at the bottom.
                for (int k = 0; k < 5; k++) {
                    double start = noise(x / 2, y - k, 90 + ends);
                    if (start > (bottom && y > 7 ? 0.9 : 0.975)) return k == 0 ? 0x6a3a1e : k % 2 == 0 ? 0x84492a : 0x9a5a2c;
                }
                break;
            }
            case 5: {
                if (top && y == 9 || bottom && y == 6) return 0x15181a;
                if (top && y == 10 || bottom && y == 7) return 0x33383c;
                return c;
            }
            case 6: {
                int x0 = left ? 3 : -9, x1 = right ? 12 : 99, y0 = top ? 3 : -9, y1 = bottom ? 12 : 99;
                if (x >= x0 && x <= x1 && y >= y0 && y <= y1) {
                    if (x == x0 || y == y0) return shade(c, -0.28);
                    if (x == x1 || y == y1) return shade(c, 0.22);
                }
            }
        }
        return rough > 0.86 ? shade(c, 0.07) : rough < 0.12 ? shade(c, -0.07) : c;
    }

    static void styledDoor(int style, int ends, List<Part> out) {
        int c = DOOR_COLORS[style];
        if (style > 0) {
            box(out, "door_styles", s -> s.front() ? doorTexel(style, ends, s.x, s.y) : shade(c, s.face.equals("up") ? 0.1 : s.face.equals("south") ? -0.25 : -0.15), 0, 0, 13, 16, 16, 14.5);
            return;
        }
        // Only a frame, where the leaf ends, with a seal around the glass.
        boolean top = (ends & 4) != 0, bottom = (ends & 8) != 0;
        for (int side = 0; side < 2; side++)
            if ((ends & 1 << side) != 0) {
                boolean left = side == 0;
                box(out, "door_styles", s -> !s.front() ? shade(c, -0.15) : (left ? s.x == 2 : s.x == 0) && (!top || s.y > 1) && (!bottom || s.y < 14) ? 0x2b2e30
                        : (left ? s.x == 0 : s.x == 2) ? shade(c, left ? 0.18 : -0.3) : top && s.y == 0 ? shade(c, 0.25) : bottom && s.y == 15 ? shade(c, -0.38) : c, left ? 13 : 0, 0, 13, left ? 16 : 3, 16, 14.5);
            }
        double x0 = (ends & 2) != 0 ? 3 : 0, x1 = (ends & 1) != 0 ? 13 : 16;
        if (top) box(out, "door_styles", s -> !s.front() ? shade(c, 0.05) : s.y == 2 ? 0x2b2e30 : s.y == 0 ? shade(c, 0.25) : c, x0, 13, 13, x1, 16, 14.5);
        if (bottom) box(out, "door_styles", s -> !s.front() ? shade(c, -0.2) : s.y == 0 ? 0x3a3e40 : s.y == 2 ? shade(c, -0.38) : c, x0, 0, 13, x1, 3, 14.5);
        // Something has to be there in the middle of a big one, too.
        if (out.isEmpty()) box(out, "door_styles", s -> 0x2b2e30, 7.99, 7.99, 13.7, 8.01, 8.01, 13.72);
    }

    static void doorGlass(int ends, int clear, int glint, List<Part> out) {
        double x0 = (ends & 2) != 0 ? 3 : 0, x1 = (ends & 1) != 0 ? 13 : 16, y0 = (ends & 8) != 0 ? 3 : 0, y1 = (ends & 4) != 0 ? 13 : 16;
        int dx = (ends & 1) != 0 ? 3 : 0, dy = (ends & 4) != 0 ? 3 : 0;
        box(out, "door_styles", s -> s.front() && (ends & 4) != 0 && (s.x + dx + s.y + dy == 14 || s.x + dx + s.y + dy == 15 || s.x + dx + s.y + dy == 18) ? glint : clear, x0, y0, 13.6, x1, y1, 13.9);
    }

    static void styledHandle(int style, List<Part> out) {
        int c = HANDLE_COLORS[style];
        box(out, "door_styles", s -> s.y == 0 ? shade(c, 0.35) : s.y == s.h - 1 ? shade(c, -0.35) : s.front() ? c : shade(c, -0.2), 1, 2, 11.6, 2, 7, 12.2);
        for (double y : new double[]{2.5, 5.9}) box(out, "door_styles", s -> shade(c, -0.35), 1.2, y, 12.2, 1.8, y + 0.6, 13);
    }

    static void doorStyles(Map<Path, JsonObject> models) {
        JsonArray overrides = new JsonArray();
        Path plain = Path.of("item", "panel_door.json");
        for (int style = 0; style < DOOR_STYLES.length; style++) {
            String id = "door_" + DOOR_STYLES[style];
            for (int ends = 0; ends < 16; ends++) {
                List<Part> plate = new ArrayList<>();
                styledDoor(style, ends, plate);
                put(models, "part/" + id + "_" + ends, plate);
                if ((style == 2 || style == 6) && (ends & 5) == 5) {
                    List<Part> signed = new ArrayList<>();
                    styledDoor(style, ends | 16, signed);
                    put(models, "part/" + id + "_sign_" + ends, signed);
                }
            }
            List<Part> handle = new ArrayList<>(), item = new ArrayList<>();
            styledHandle(style, handle);
            put(models, "part/" + id + "_handle", handle);
            styledDoor(style, 31, item);
            if (style == 0) doorGlass(15, 0x2c3a42, 0x9fb6c0, item);
            if (style == 5) box(item, "door_styles", s -> 0xe07a26, 0, 0, 12.8, 1, 16, 14.4);
            styledHandle(style, item);
            JsonObject model = model(id, item, null, true);
            model.addProperty("gui_light", "front");
            model.add("display", models.get(plain).getAsJsonObject("display").deepCopy());
            models.put(Path.of("item", id + ".json"), model);
            overrides.add(JsonParser.parseString("{\"predicate\":{\"switchgear:style\":" + (style + 1) + "},\"model\":\"switchgear:item/" + id + "\"}"));
        }
        models.get(plain).add("overrides", overrides);
        for (int ends = 0; ends < 16; ends++) {
            List<Part> pane = new ArrayList<>();
            doorGlass(ends, SMOKE, GLINT, pane);
            put(models, "part/door_glass_pane_" + ends, pane);
        }
        List<Part> line = new ArrayList<>();
        box(line, "door_styles", s -> s.front() ? 0xe07a26 : 0xa85a1c, 0, 0, 12.8, 1, 16, 14.4);
        put(models, "part/door_black_line", line);
    }

    static void lock(List<Part> out) {
        box(out, "door_parts", s -> s.front() && s.x == s.w / 2 && s.y > 0 ? 0x19191c : solid(BRASS, s), 0.6, 8, 12.3, 2.4, 10, 13);
    }

    static void terminals(List<Part> out, double z, double y, double... xs) {
        for (double x : xs)
            box(out, "field", of(COPPER), x - 0.6, y - 0.9, z - 0.6, x + 0.6, y, z + 0.6);
    }

    /** Lamp of the tower between two heights. */
    static void segment(List<Part> out, String color, boolean on, double z0, double z1) {
        int[] bright = color.equals("red") ? new int[]{0xff7a78, 0xf04a50, 0xd8404a} : color.equals("yellow") ? new int[]{0xfff08a, 0xf6e04a, 0xdcda36} : new int[]{0xa8f0a8, 0x6ae07a, 0x5ad16a};
        int[] dull = color.equals("red") ? shades(RED, 0, 4) : color.equals("yellow") ? shades(SIGN, 0, 2) : shades(GREEN, 0, 4);
        List<Part> lens = new ArrayList<>();
        box(lens, "field", s -> on ? bright[(s.x + s.y) % 3] : solid(dull, s), 5.6, 5.6, z0, 10.4, 10.4, z1);
        if (on) glow(lens);
        out.addAll(lens);
    }

    static List<Part> field(String id, int signal) {
        List<Part> out = new ArrayList<>();
        boolean on = signal > 0;
        String f = "field";
        List<Part> lit = new ArrayList<>();
        switch (id) {
            case "float_switch" -> {
                box(out, f, of(ZINC), 5, 5, 11, 11, 10.4, 16);
                box(out, f, of(IRON), 5.5, 5.5, 10.6, 10.5, 9.9, 11);
                box(lit, f, light(on ? 0xa8f0a8 : 0x595858, on ? 0x5ad16a : 0x3f3e42, on ? 0x2d6f40 : 0x2b2b2e), 7.4, 8, 10.3, 8.6, 9.2, 10.6);
                box(out, f, of(BRASS), 7.6, 2.5, 13, 8.4, 5, 13.8);
                box(out, f, of(ORANGE), 6, 0.5, 11.4, 10, 3, 15.4);
                terminals(out, 13.5, 11.3, 10, 8, 6);
            }
            case "limit_switch" -> {
                box(out, f, of(BLUE), 5, 4, 11.6, 11, 11.4, 16);
                box(out, f, of(IRON), 6.4, 6.4, 11, 9.6, 9.6, 11.6);
                double z = on ? 10.4 : 9;
                box(out, f, of(ZINC), 7.5, 7.5, z + 0.8, 8.5, 8.5, 11.6);
                box(out, f, of(RED), 6.8, 7.2, z, 9.2, 8.8, z + 0.9);
                box(lit, f, light(on ? 0xa8f0a8 : 0x595858, on ? 0x5ad16a : 0x3f3e42, on ? 0x2d6f40 : 0x2b2b2e), 7.4, 4.8, 11.3, 8.6, 6, 11.6);
                terminals(out, 13.5, 12.3, 10, 8, 6);
            }
            case "light_sensor" -> {
                box(out, f, of(WHITE), 5, 5, 13, 11, 10.4, 16);
                box(lit, f, s -> on ? (s.x + s.y) % 3 == 0 ? 0xb8a0e8 : 0x8a78c0 : s.x == 0 || s.y == 0 ? 0xd8f0ff : (s.x + s.y) % 3 == 0 ? 0xa8d8f0 : 0x8fc0e0, 6, 6, 11, 10, 10, 13);
                box(out, f, of(COPPER), 7.4, 7.4, 10.8, 8.6, 8.6, 11);
                terminals(out, 14.5, 11.3, 10, 8, 6);
            }
            case "inductive_sensor" -> {
                box(out, f, of(ZINC), 5, 5, 13, 11, 10.4, 16);
                box(out, f, s -> s.front() ? solid(BRASS, s) : (s.face.equals("up") || s.face.equals("down") ? s.y : s.x) % 2 == 0 ? BRASS[3] : BRASS[1], 6, 6, 8.4, 10, 10, 13);
                box(out, f, of(IRON), 5.4, 5.4, 11.6, 10.6, 10.6, 12.4);
                box(out, f, of(ORANGE), 6.3, 6.3, 7, 9.7, 9.7, 8.4);
                box(lit, f, light(on ? 0xfff08a : 0x595858, on ? 0xf6e04a : 0x3f3e42, on ? 0xdcda36 : 0x2b2b2e), 5.4, 9, 12.7, 6.4, 10, 13);
                terminals(out, 14.5, 11.3, 10, 8, 6);
            }
            case "photo_sensor" -> {
                box(out, f, of(ZINC), 5, 4, 14, 11, 11, 16);
                box(out, f, of(BAKELITE), 5.4, 4.4, 10.4, 10.6, 10.6, 14);
                box(out, f, of(BRASS), 5.8, 4.8, 10, 10.2, 9.4, 10.4);
                box(out, f, light(0xff7a78, 0xc63f51, 0x772434), 6.4, 7.4, 9.6, 9.6, 9, 10);
                box(out, f, light(0x676161, 0x353438, 0x19191c), 6.4, 5.2, 9.6, 9.6, 6.8, 10);
                box(lit, f, light(on ? 0xa8f0a8 : 0x595858, on ? 0x5ad16a : 0x3f3e42, on ? 0x2d6f40 : 0x2b2b2e), 7.4, 9.7, 10.1, 8.6, 10.4, 10.4);
                terminals(out, 14.5, 11.9, 10, 8, 6);
            }
            case "temperature_sensor" -> {
                box(out, f, of(ZINC), 4, 4, 12.4, 12, 12, 16);
                box(out, f, s -> !s.front() ? COPPER[2] : s.edge() ? COPPER[4] : s.y == 1 && s.x > 1 && s.x < s.w - 2 ? s.x < s.w / 2 ? 0x395ca1 : 0xa52c3c : CREAM[2], 4.6, 4.6, 11.8, 11.4, 11.4, 12.4);
                if (on) box(out, f, s -> 0x2b2b2e, 5.6, 7.7, 11.5, 8.4, 8.3, 11.8);
                else box(out, f, s -> 0x2b2b2e, 7.6, 7.7, 11.5, 10.4, 8.3, 11.8);
                box(out, f, of(BRASS), 7.4, 7.4, 11.4, 8.6, 8.6, 11.8);
                box(lit, f, light(on ? 0xff7a78 : 0x595858, on ? 0xf04a50 : 0x3f3e42, on ? 0x902d36 : 0x2b2b2e), 7.4, 5, 11.5, 8.6, 6, 11.8);
                terminals(out, 14.5, 12.9, 10, 8, 6);
            }
            case "ground_bag" -> {
                String b = "ground_bag";
                Paint wire = s -> (s.w > s.h ? s.x : s.y) % 3 == 2 ? 0x3f9a50 : 0xdcda36;
                Paint soil = s -> {
                    int n = Math.floorMod((s.x * 31 + s.y * 17 + s.face.hashCode()) * 1103515245 >> 8, 7);
                    return new int[]{0x7a5636, 0x8a6340, 0x6b4a2e, 0x96704a, 0x7a5636, 0x5c4028, 0x8a6340}[n];
                };
                // The white box, and the wire that comes out of it on the left
                box(out, b, of(WHITE), 6, 8.8, 13.8, 10, 14.4, 16);
                box(out, b, of(WHITE), 6.4, 9.2, 13.5, 9.6, 14, 13.8);
                box(out, "field", of(COPPER), 7.4, 14.4, 14, 8.6, 15.3, 15.2);
                box(out, b, wire, 10, 12.2, 14.5, 12.6, 12.9, 15.2);
                box(out, b, wire, 12, 10.6, 14.5, 12.7, 12.2, 15.2);
                box(out, b, of(BAKELITE), 11.9, 10.9, 14.4, 12.8, 11.7, 15.3);
                box(out, b, of(ZINC), 11.8, 9.9, 14.3, 12.9, 10.6, 15.4);
                box(out, b, wire, 9.2, 8.2, 14.55, 12.7, 8.8, 15.15);
                box(out, b, wire, 12, 8.8, 14.5, 12.7, 9.9, 15.2);
                box(out, b, wire, 9.2, 4.2, 14.55, 9.9, 8.2, 15.15);
                // Soil that was poured in, not flat
                box(out, b, soil, 4.6, 1.3, 14.1, 11.4, 4, 15.7);
                box(out, b, soil, 5, 4, 14.2, 9, 4.7, 15.6);
                box(out, b, soil, 6, 4.7, 14.4, 8, 5.2, 15.5);
                // Two cable ties hold it.
                for (double x : new double[]{5.2, 10.4}) {
                    box(out, b, of(BAKELITE), x, 7.6, 13.6, x + 0.4, 9.6, 14);
                    box(out, b, of(BAKELITE), x - 0.3, 9.3, 13.4, x + 0.7, 9.9, 14.1);
                }
                box(out, b, of(BAKELITE), 5.2, 9.5, 13.6, 10.8, 9.8, 14);
                box(out, b, of(BAKELITE), 4.5, 9.9, 13.6, 4.9, 11.9, 13.9);
                // The sticker makes it official.
                box(out, b, s -> 0xf2ea4e, 6.2, 5.4, 13.6, 9, 8.4, 13.9);
                box(out, b, s -> 0xf2ea4e, 5.9, 5.8, 13.6, 9.3, 8, 13.9);
                box(out, b, s -> 0x19191c, 7.45, 6.9, 13.5, 7.75, 8, 13.6);
                box(out, b, s -> 0x19191c, 6.5, 6.65, 13.5, 8.7, 6.9, 13.6);
                box(out, b, s -> 0x19191c, 6.9, 6.2, 13.5, 8.3, 6.45, 13.6);
                box(out, b, s -> 0x19191c, 7.3, 5.75, 13.5, 7.9, 6, 13.6);
                // Last, so that everything else can be seen through it
                box(out, b, s -> s.edge() ? 0x90f0f4f6 : (s.x + 2 * s.y) % 7 == 0 ? 0x78ffffff : 0x40dfe8ec, 4.2, 1, 13.9, 11.8, 8.6, 15.9);
            }
            case "elevator_station" -> {
                box(out, f, of(ZINC), 4.6, 2, 14.8, 11.4, 14, 16);
                box(out, f, of(BRASS), 5, 2.4, 14.4, 11, 13.6, 14.8);
                box(out, f, DISPLAY, 5.4, 10, 14.2, 10.6, 13.2, 14.6);
                for (int b = 0; b < 2; b++) {
                    boolean up = b == 0, lamp = (signal >> b & 1) == 1;
                    List<Part> key = new ArrayList<>();
                    box(key, f, s -> lamp ? s.edge() ? 0xd08736 : 0xf6b04a : solid(BAKELITE, s), 6.4, up ? 6.4 : 3, 13.9, 9.6, up ? 9.2 : 5.8, 14.6);
                    if (lamp) glow(key);
                    out.addAll(key);
                }
                terminals(out, 15.2, 14.9, 9.6, 6.4);
            }
            case "siren" -> {
                box(out, f, of(ZINC), 4, 4, 13, 12, 11.4, 16);
                box(out, f, of(RED), 5, 5, 9, 11, 11, 13);
                box(lit, f, s -> !s.front() ? solid(RED, s) : s.edge() ? RED[2] : s.y % 2 == 1 ? 0x19191c : RED[4], 4.4, 4.4, 6, 11.6, 11.6, 9);
                terminals(out, 14.5, 12.3, 9.5, 6.5);
            }
            case "signal_tower" -> {
                box(out, f, of(ZINC), 5, 5, 14, 11, 10.4, 16);
                box(out, f, of(BAKELITE), 6.8, 6.8, 11.6, 9.2, 9.2, 14);
                String[] colors = {"red", "yellow", "green"};
                for (int i = 0; i < 3; i++) {
                    segment(out, colors[i], (signal >> i & 1) == 1, 3 + 3 * i, 5.6 + 3 * i);
                    box(out, f, of(BAKELITE), 5.9, 5.9, 5.6 + 3 * i, 10.1, 10.1, 6 + 3 * i);
                }
                box(out, f, of(BAKELITE), 5.4, 5.4, 2.2, 10.6, 10.6, 3);
                terminals(out, 15, 11.3, 11, 9, 7, 5);
            }
            case "transfer_switch" -> {
                box(out, f, of(ZINC), 1, 2.6, 11, 15, 13.4, 16);
                box(out, f, of(BAKELITE), 2, 4, 10, 14, 12, 11);
                box(out, f, s -> plate(s, 8 - s.w / 2d, 8 + s.w / 2d), 8.6, 10, 9.8, 13, 11.4, 10);
                box(out, f, s -> plate(s, 8 - s.w / 2d, 8 + s.w / 2d), 3, 10, 9.8, 7.4, 11.4, 10);
                box(lit, f, signal == 1 ? light(0xa8f0a8, 0x5ad16a, 0x2d6f40) : light(0x595858, 0x3f3e42, 0x2b2b2e), 9.8, 8, 9.6, 11.8, 9.4, 10);
                box(lit, f, signal == 2 ? light(0xf6ee7a, 0xdcda36, 0xa98f2a) : light(0x595858, 0x3f3e42, 0x2b2b2e), 4.2, 8, 9.6, 6.2, 9.4, 10);
                double lever = signal == 1 ? 9.4 : signal == 2 ? 5 : 7.2;
                box(out, f, HOLE, 4.6, 5, 9.8, 11.4, 6.6, 10);
                box(out, f, of(RED), lever, 4.6, 8.8, lever + 1.6, 7, 10);
                for (double x : new double[]{14.2, 12.6, 11, 9.4, 6.6, 5, 3.4, 1.8}) box(out, f, of(COPPER), x - 0.6, 13.4, 9.4, x + 0.6, 14.9, 13);
                for (double x : new double[]{14.2, 12.6, 11, 9.4, 4.6, 2.6}) box(out, f, of(COPPER), x - 0.6, 1.1, 9.4, x + 0.6, 2.6, 13);
            }
        }
        if (on && !id.equals("light_sensor")) glow(lit);
        out.addAll(lit);
        return out;
    }

    static void capacitor(String id, List<Part> out) {
        half(id, out);
        if (id.endsWith("detuned"))
            // Its reactor, under the cans.
            for (int i = 0; i < 6; i++)
                box(out, id, of(i % 2 == 0 ? COPPER : BAKELITE), 2.6 + 0.8 * i, 4.1, 8, 3.4 + 0.8 * i, 5, 8.6);
        // Two cans in front of the housing.
        int[] band = id.contains("2_5") ? BLUE : id.contains("10") ? RED : ORANGE;
        box(out, id, s -> s.y == 0 ? 0xb4c1b8 : s.y == s.h - 2 ? band[5] : s.x == 0 ? GRAY[6] : s.x == s.w - 1 ? GRAY[1] : GRAY[4], 2.3, 5, 8.3, 4.8, 9, 8.6);
        box(out, id, s -> s.y == 0 ? 0xb4c1b8 : s.y == s.h - 2 ? band[5] : s.x == 0 ? GRAY[6] : s.x == s.w - 1 ? GRAY[1] : GRAY[4], 5.2, 5, 8.3, 7.7, 9, 8.6);
    }

    static void factorRelay(List<Part> out) {
        String id = "power_factor_relay";
        box(out, id, of(ZINC), 2, 4, 10, 14, 12, 14);
        box(out, id, of(BAKELITE), 2, 5, 8.6, 14, 11, 10);
        for (double x : new double[]{2.1, 5.1, 8.1, 11.1})
            for (double y : new double[]{2, 12})
                box(out, id, terminal(COPPER), x, y, 12, x + 2.8, y + 2, 14.4);
        foot(id, out, 8);
    }

    static void transformers(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) {
        for (String type : new String[]{"dry", "radiator", "oil"}) {
            String id = "transformer_3p_400_690_" + type;
            boolean oil = type.equals("oil");
            int[] tank = {0x3f4a42, 0x4b584e, 0x57665a, 0x637466, 0x708273, 0x7d9080};
            List<Part> block = new ArrayList<>(), item = new ArrayList<>();
            for (List<Part> list : List.of(block, item)) {
                box(list, id, of(oil ? tank : ZINC), 2, 4, 10, 14, 12, 15);
                box(list, id, s -> !s.front() ? solid(oil ? tank : ZINC, s) : s.y < 2 ? plate(s, 8 - s.w / 2d, 8 + s.w / 2d)
                        : oil ? solid(tank, s) : laminated().at(s), 2, 5, 8.6, 14, 11, 10);
                for (double x : new double[]{2.1, 5.1, 8.1, 11.1})
                    for (double y : new double[]{2, 12})
                        box(list, id, terminal(COPPER), x, y, 12, x + 2.8, y + 2, 14.9);
                if (type.equals("radiator")) {
                    for (double x : new double[]{2, 2.8, 12.6, 13.4})
                        box(list, id, of(ZINC), x, 4.6, 7.4, x + 0.5, 9, 10);
                    for (double x = 2.4; x < 13.6; x += 1.4)
                        box(list, id, of(ZINC), x, 11, 8.4, x + 0.6, 12, 10);
                }
                if (oil) {
                    for (double x = 2.2; x < 13.6; x += 1.3)
                        box(list, id, of(tank), x, 4.4, 7.2, x + 0.7, 8.8, 8.6);
                    // Conservator with a gauge, and the oil in it.
                    box(list, id, of(tank), 3.4, 11.1, 8.2, 12.6, 12.6, 10.6);
                    box(list, id, s -> s.x < s.w / 2 ? 0xd9a441 : 0xe9e9e9, 7, 11.5, 8, 9, 12.2, 8.2);
                }
            }
            if (!oil)
                for (double x : new double[]{5.1, 8, 10.9}) {
                    box(item, id, winding(true), x - 1.2, 4.7, 7.6, x + 1.2, 8.9, 8.6);
                }
            put(models, id, block);
            models.put(Path.of("item", id + ".json"), item(id, item, 0, 0, show.get()));
        }
    }

    /** A square ring of bolts on a flange. */
    static void bolts(List<Part> out, String id, double half, double z) {
        for (double x : new double[]{-half, half}) for (double y : new double[]{-half, half})
            box(out, id, of(BRASS), 8 + x - 0.6, 8 + y - 0.6, z - 0.5, 8 + x + 0.6, 8 + y + 0.6, z);
    }

    static void servo(String style, List<Part> out) {
        String id = style;
        switch (style) {
            // Blue servo behind a big planetary gearbox.
            case "continuous_servo_motor" -> {
                octagon(out, id, of(IRON), 8, 0.8, 2, 99, 0, 0);
                octagon(out, id, s -> s.edge() ? ZINC[2] : (s.x + s.y) % 4 == 0 ? ZINC[4] : ZINC[6], 13, 2, 4, 99, 0, 0);
                octagon(out, id, of(ZINC), 11.6, 4, 7, 99, 0, 0);
                octagon(out, id, s -> s.x % 2 == 0 ? ZINC[2] : ZINC[6], 12.6, 7, 8.4, 99, 0, 0);
                bolts(out, id, 4.3, 2);
                box(out, id, of(BLUE), 4, 4, 8.4, 12, 12, 13.4);
                for (double y = 4.6; y < 11.5; y += 1.7)
                    box(out, id, of(shades(BLUE, 2, 7)), 3.4, y, 8.8, 12.6, y + 0.8, 13);
                box(out, id, of(BAKELITE), 4.6, 4.6, 13.4, 11.4, 11.4, 15.4);
                box(out, id, of(BAKELITE), 6.4, 12, 9.4, 9.6, 14.4, 12.4);
                box(out, id, of(BRASS), 7, 14.4, 10, 9, 15.2, 11.8);
                box(out, id, of(IRON), 2.5, 0, 3, 13.5, 1, 12.6);
                box(out, id, of(IRON), 5, 1, 8.8, 11, 4, 12.6);
            }
            // White joint of a robot arm with a glowing ring.
            default -> {
                octagon(out, id, of(ZINC), 9, 1.2, 2.4, 99, 0, 0);
                octagon(out, id, of(WHITE), 13.6, 2.4, 7, 99, 0, 0);
                List<Part> ring = new ArrayList<>();
                octagon(ring, id, s -> 0x4fb8ff, 14, 7, 8, 99, 0, 0);
                glow(ring);
                out.addAll(ring);
                octagon(out, id, of(WHITE), 13.6, 8, 12.6, 99, 0, 0);
                octagon(out, id, of(GRAY), 11, 12.6, 14.6, 99, 0, 0);
                box(out, id, of(WHITE), 4.6, 0.8, 4, 11.4, 3, 11.4);
                box(out, id, of(GRAY), 3, 0, 3, 13, 0.8, 12.4);
                box(out, id, of(BAKELITE), 6.4, 13.6, 9, 9.6, 15.4, 12);
            }
        }
    }

    static void servos(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) throws Exception {
        JsonObject turned = show.get();
        turned.add("gui", JsonParser.parseString("{\"rotation\":[22,-140,0],\"scale\":[0.75,0.75,0.75]}"));
        for (String id : new String[]{"servo_motor", "continuous_servo_motor"}) {
            List<Part> block = new ArrayList<>(), item = new ArrayList<>();
            for (List<Part> list : List.of(block, item)) {
                servo(id, list);
                // Terminals at the back.
                box(list, id, of(BAKELITE), 1, 0, 13, 15, 1.6, 15.6);
                for (int x = 2; x <= 14; x += 2)
                    box(list, id, s -> s.face.equals("up") ? COPPER[6] : COPPER[3], x - 0.5, 1.6, 13.8, x + 0.5, 2.2, 14.8);
                // Plug for the drive.
                for (double x : new double[]{6.6, 8, 9.4})
                    box(list, id, s -> s.face.equals("up") ? COPPER[6] : COPPER[3], x - 0.45, 15, 10.35, x + 0.45, 15.8, 11.25);
            }
            put(models, id, block);
            icon(models, id, item, 8, 8, 8, 1, turned);
            StringBuilder states = new StringBuilder();
            for (int i = 0; i < 6; i++)
                states.append(i == 0 ? "" : ",").append("\"facing=" + SIDES[i] + "\":{\"model\":\"switchgear:block/" + id + "\"" + TURNS[i] + "}");
            state(id, "{\"variants\":{" + states + "}}");
        }
        // Mark on the flange that shows the angle.
        List<Part> pointer = new ArrayList<>();
        box(pointer, "servo_motor", s -> 0xd8404a, 7.3, 10.6, 0.8, 8.7, 13.6, 1.3);
        put(models, "servo_pointer", pointer);
    }

    static void state(String id, String json) throws Exception {
        Files.writeString(assets.toPath().resolve("blockstates").resolve(id + ".json"), json);
    }

    static final String[] TURNS = {"", ",\"y\":90", ",\"y\":180", ",\"y\":270", ",\"x\":270", ",\"x\":90"};
    static final String[] SIDES = {"north", "east", "south", "west", "up", "down"};

    /** @param motor its numbers if the pump is flanged to one, otherwise null. The body then gets its paint and its width. */
    static void pump(String id, Object[] motor, List<Part> out) {
        pump(id, motor, 0, out);
    }

    /** @param type 0 for the small one, 1 for pools and 2 for the industry. They have a band in the color of their motors. */
    static void pump(String id, Object[] motor, int type, List<Part> out) {
        int[] ramp = motor == null ? type == 0 ? GRAY : type == 1 ? BLUE : GREEN : motorColor((String) motor[0]);
        if (type > 0) {
            box(out, id, of(type == 1 ? BLUE : GREEN), 1.7, 11.6, 3.7, 14.3, 13, 11.3);
            box(out, id, type == 1 ? of(BRASS) : s -> (s.x + s.y) / 2 % 2 == 0 ? 0xdcda36 : 0x222227, 5, 11.4, 3.5, 11, 13.2, 11.5);
        }
        double w = motor == null ? 0 : ((Number) motor[1]).doubleValue(), f = motor == null ? 0 : ((Number) motor[2]).doubleValue();
        Paint paint = of(shades(ramp, 1, 6));
        box(out, id, rim(), 3, 3, 0, 13, 13, 2);
        box(out, id, tube(true), 4, 4, 2, 12, 12, 4);
        // A square housing with the copper frame of the pipes, so that both belong together.
        box(out, id, s -> {
            int d = Math.min(Math.min(s.x, s.w - 1 - s.x), Math.min(s.y, s.h - 1 - s.y));
            boolean lit = s.x <= s.w - 1 - s.x && s.y <= s.h - 1 - s.y;
            return d == 0 ? (lit ? PIPE[4] : PIPE[1]) : d == 1 ? (lit ? 0x353438 : PIPE[2]) : noise(s.x / 2, s.y, 9) > 0.7 ? 0x676161 : 0x595858;
        }, 2, 1, 4, 14, 14, 11);
        // The paint of the motor on both sides, and a plug to drain it.
        box(out, id, paint, 1.4, 4, 5.4, 14.6, 11, 9.6);
        box(out, id, of(BRASS), 1.2, 6.8, 6.8, 14.8, 8.2, 8.2);
        for (double x : new double[]{2.6, 12.4}) for (double y : new double[]{1.6, 12.4})
            box(out, id, of(BRASS), x, y, 3.6, x + 1, y + 1, 4);
        box(out, id, rim(), 3, 14, 3, 13, 16, 13);
        if (motor == null) {
            box(out, id, of(IRON), 4.5, 4.5, 11, 11.5, 11.5, 13);
            box(out, id, of(ZINC), 7, 7, 13, 9, 9, 15);
            box(out, id, of(IRON), 3, 0, 3, 13, 1, 13);
            return;
        }
        // The bell between pump and motor. Behind its windows is the coupling.
        Paint bell = s -> {
            boolean ends = s.face.equals("north") || s.face.equals("south");
            int along = s.face.equals("up") || s.face.equals("down") ? s.y : s.x, across = s.face.equals("up") || s.face.equals("down") ? s.x : s.y;
            int length = s.face.equals("up") || s.face.equals("down") ? s.h : s.w, width = s.face.equals("up") || s.face.equals("down") ? s.w : s.h;
            if (!ends && width >= 5 && along > 1 && along < length - 2 && across > 0 && across < width - 1 && Math.abs(across - (width - 1) / 2d) < 1.6)
                return (along / 2) % 2 == 0 ? 0x19191c : 0x353438;
            return solid(shades(ramp, 1, 6), s);
        };
        octagon(out, id, bell, Math.min(w - 0.6, 12), 10.8, 16 + f - 1, 99, 0, 0);
        octagon(out, id, of(ZINC), w + 0.4, 16 + f - 1, 16 + f + 0.2, 99, 0, 0);
        // One base plate for both.
        double h = w / 2 + 0.8;
        box(out, id, of(IRON), 8 - h, 0, 3, 8 + h, 1.02, 16 + f + 2);
    }

    // Colors and proportions of the pipes and casings of Create: square, one texel per pixel, a light frame around a dark middle.
    static final int[] PIPE = {0x8a4632, 0xa1523a, 0xb45f43, 0xc46c4d, 0xd67c5c, 0xe0846c};
    static final int[] WOOD = {0x3f2c18, 0x553b1f, 0x6a4a26, 0x74542c, 0x80602f};

    /** End of a pipe on the front, bent copper on the sides. */
    static Paint rim() {
        return s -> {
            int d = Math.min(Math.min(s.x, s.w - 1 - s.x), Math.min(s.y, s.h - 1 - s.y));
            if (s.w == s.h && s.w >= 8)
                return d == 0 ? (s.x == 0 || s.y == 0 ? PIPE[4] : PIPE[3]) : d == 1 ? PIPE[1] : d == 2 ? 0x6b3a2a : 0x3f161e;
            boolean narrowX = s.w < s.h;
            return (narrowX ? s.x : s.y) == 0 ? PIPE[1] : (narrowX ? s.y : s.x) % 9 == 0 ? PIPE[3] : PIPE[4];
        };
    }

    /** Stripes along the pipe. */
    static Paint tube(boolean along) {
        return s -> {
            int across = along == (s.face.equals("up") || s.face.equals("down")) ? s.x : s.y, n = along == (s.face.equals("up") || s.face.equals("down")) ? s.w : s.h;
            return across == 0 || across == n - 1 ? PIPE[1] : across == 1 ? PIPE[5] : across == n / 2 ? PIPE[2] : PIPE[3 + (across + n) % 2];
        };
    }

    /** Frame of andesite alloy, like on every casing of Create. */
    static int frame(Spot s) {
        int d = Math.min(Math.min(s.x, s.w - 1 - s.x), Math.min(s.y, s.h - 1 - s.y));
        boolean light = s.x <= s.w - 1 - s.x && s.y <= s.h - 1 - s.y;
        return d == 0 ? (s.x == s.w - 1 || s.y == s.h - 1 ? 0x4f5150 : 0x646864) : light ? 0xa5b0a8 : 0x7f8782;
    }

    /** Built up from a frame, boards behind it, raised coils and a groove between them. */
    static void clutch(boolean on, List<Part> out) {
        String id = "electric_clutch";
        Paint boards = s -> {
            if (s.face.equals("north") || s.face.equals("south")) {
                // Where the shaft goes in.
                double dx = Math.abs(s.x - 6.5), dy = Math.abs(s.y - 6.5), r = Math.max(dx, dy);
                return r < 3 ? 0x000000 : r < 4 ? (dx > 2 && dy > 2 ? 0x2b2b2e : 0x494848) : r > 5 ? WOOD[0] : tone(WOOD, 0.3 + 0.7 * noise(s.x / 2, s.y, 5));
            }
            boolean flat = s.face.equals("up") || s.face.equals("down");
            int along = flat ? s.y : s.x, across = flat ? s.x : s.y;
            if (along == 6 || along == 7) return across % 3 == 0 ? 0x16283c : 0x1d3a5a;
            return across < 2 || across > 11 ? WOOD[0] : across % 4 == 1 ? WOOD[1] : tone(WOOD, 0.45 + 0.5 * noise(across, along, 7));
        };
        box(out, id, boards, 1, 1, 1, 15, 15, 15);

        // Frame of andesite alloy along all edges.
        Paint bar = s -> {
            if (s.w == s.h) return s.x + s.y == 0 ? 0xa5b0a8 : 0x646864;
            int across = s.w < s.h ? s.x : s.y, along = s.w < s.h ? s.y : s.x;
            return across == 0 ? 0xa5b0a8 : noise(along / 2, s.w, 13) > 0.6 ? 0x7f8782 : 0x646864;
        };
        for (double a : new double[]{0, 14})
            for (double b : new double[]{0, 14}) {
                box(out, id, bar, 0, a, b, 16, a + 2, b + 2);
                box(out, id, bar, a, 2, b, a + 2, 14, b + 2);
                box(out, id, bar, a, b, 2, a + 2, b + 2, 14);
            }

        // Two coils around it, held by dark plates.
        for (double z : new double[]{4, 10}) {
            Paint coil = s -> {
                boolean flat = s.face.equals("up") || s.face.equals("down");
                int across = flat ? s.x : s.y, along = flat ? s.y : s.x;
                return s.face.equals("north") || s.face.equals("south") ? COPPER[1] : COPPER[across % 2 == 0 ? (along == 0 ? 6 : 5) : 2];
            };
            box(out, id, coil, 2, 0.3, z, 14, 15.7, z + 2);
            box(out, id, coil, 0.3, 2, z, 15.7, 14, z + 2);
        }
        for (double z : new double[]{6, 9}) {
            box(out, id, of(BAKELITE), 2, 0.6, z, 14, 15.4, z + 1);
            box(out, id, of(BAKELITE), 0.6, 2, z, 15.4, 14, z + 1);
        }
        for (double x : new double[]{4.5, 9}) {
            box(out, id, of(BAKELITE), x, 15, 6.5, x + 2.5, 16.6, 9.5);
            box(out, id, of(COPPER), x + 0.7, 16.6, 7.4, x + 1.8, 17.2, 8.6);
        }
        if (!on)
            return;
        // The groove between the coils shines.
        List<Part> glow = new ArrayList<>();
        Paint light = s -> ((s.face.equals("up") || s.face.equals("down") ? s.x : s.y) % 3 == 0) ? 0x4fa8e8 : 0x8fd8ff;
        box(glow, id, light, 2, 0.9, 7, 14, 15.1, 9);
        box(glow, id, light, 0.9, 2, 7, 15.1, 14, 9);
        glow(glow);
        out.addAll(glow);
    }

    /** Cast housing with a window to its gears on every side, a small flange for the motor and a big one for the slow shaft. */
    static void reducer(List<Part> out) {
        String id = "gear_reducer";
        Paint shell = s -> {
            int d = Math.min(Math.min(s.x, s.w - 1 - s.x), Math.min(s.y, s.h - 1 - s.y));
            return s.w == s.h && s.w > 11 ? frame(s) : d == 0 ? (s.x == 0 || s.y == 0 ? 0xa5b0a8 : 0x646864) : 0x7f8782;
        };
        box(out, id, shell, 1.6, 1.6, 3.4, 14.4, 14.4, 13);
        Paint gears = s -> {
            if (s.edge()) return 0x3a3e3c;
            boolean flat = s.face.equals("up") || s.face.equals("down");
            // Along the shaft, from the big gear at the slow side to the small one at the motor.
            double along = flat ? s.y : s.face.equals("east") ? s.w - 1 - s.x : s.x, across = (flat ? s.x : s.y) - ((flat ? s.w : s.h) - 1) / 2d;
            int length = flat ? s.h : s.w;
            boolean big = along < length / 2d;
            double reach = big ? 4.6 : 2.6;
            if (Math.abs(across) > reach) return 0x19191c;
            return (int) Math.floor(across + 20) % 2 == 0 ? (big ? BRASS[4] : ZINC[7]) : big ? BRASS[1] : ZINC[2];
        };
        box(out, id, gears, 1.1, 3, 4.6, 14.9, 13, 11.8);
        box(out, id, gears, 3, 1.1, 4.6, 13, 14.9, 11.8);
        // Slow side, with an arrow of brass towards it on the edges
        box(out, id, of(IRON), 2.6, 2.6, 0.6, 13.4, 13.4, 3.4);
        for (double x : new double[]{3, 12}) for (double y : new double[]{3, 12})
            box(out, id, of(BRASS), x, y, 0.2, x + 1, y + 1, 0.6);
        box(out, id, of(ZINC), 4.4, 4.4, 13, 11.6, 11.6, 15.5);
    }

    static void valve(boolean open, List<Part> out) {
        String id = "electric_valve";
        for (double z : new double[]{0, 14})
            box(out, id, rim(), 3, 3, z, 13, 13, z + 2);
        box(out, id, tube(true), 4, 4, 2, 12, 12, 14);
        // Square body, framed like a casing.
        box(out, id, s -> {
            int d = Math.min(Math.min(s.x, s.w - 1 - s.x), Math.min(s.y, s.h - 1 - s.y));
            return d == 0 ? (s.x == 0 || s.y == 0 ? PIPE[4] : PIPE[1]) : d == 1 && (s.x == 1 || s.y == 1) ? 0x353438 : (s.x + s.y) % 5 == 0 ? 0x676161 : 0x595858;
        }, 2.5, 2.5, 4.5, 13.5, 13, 11.5);
        // Solenoid.
        box(out, id, s -> {
            int d = Math.min(Math.min(s.x, s.w - 1 - s.x), Math.min(s.y, s.h - 1 - s.y));
            if (s.face.equals("up") || s.face.equals("down")) return d < 2 ? frame(s) : 0x494848;
            return s.x == 0 || s.x == s.w - 1 ? 0x646864 : s.x == 1 ? 0xa5b0a8 : COPPER[s.x % 2 == 0 ? 6 : 2];
        }, 4, 13, 4, 12, 16, 12);
        for (double x : new double[]{2, 12}) {
            box(out, id, of(BAKELITE), x, 13, 6.5, x + 2, 14, 9.5);
            box(out, id, of(COPPER), x + 0.5, 14, 7.5, x + 1.5, 14.6, 8.5);
        }
        List<Part> lamp = new ArrayList<>();
        box(lamp, id, open ? light(0xa8f0a8, 0x5ad16a, 0x2d6f40) : light(0xd8404a, 0x902d36, 0x5b2135), 6.5, 15.8, 6.5, 9.5, 16.4, 9.5);
        if (open) glow(lamp);
        out.addAll(lamp);
    }

    static void drives(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) throws Exception {
        for (boolean on : new boolean[]{false, true}) {
            List<Part> clutch = new ArrayList<>(), valve = new ArrayList<>();
            clutch(on, clutch);
            valve(on, valve);
            put(models, on ? "electric_clutch_on" : "electric_clutch", clutch);
            put(models, on ? "electric_valve_open" : "electric_valve", valve);
        }
        StringBuilder clutches = new StringBuilder();
        for (int i = 0; i < 6; i++)
            for (boolean on : new boolean[]{false, true})
                clutches.append(clutches.length() == 0 ? "" : ",").append("\"facing=" + SIDES[i] + ",powered=" + on + "\":{\"model\":\"switchgear:block/electric_clutch" + (on ? "_on" : "") + "\"" + TURNS[i] + "}");
        state("electric_clutch", "{\"variants\":{" + clutches + "}}");
        StringBuilder valves = new StringBuilder();
        for (String[] axis : new String[][]{{"z", ""}, {"x", ",\"y\":90"}, {"y", ",\"x\":270"}})
            for (boolean open : new boolean[]{false, true})
                valves.append(valves.length() == 0 ? "" : ",").append("\"axis=" + axis[0] + ",open=" + open + "\":{\"model\":\"switchgear:block/electric_valve" + (open ? "_open" : "") + "\"" + axis[1] + "}");
        state("electric_valve", "{\"variants\":{" + valves + "}}");

        List<Part> bare = new ArrayList<>();
        pump("motor_pump", null, bare);
        put(models, "motor_pump", bare);
        StringBuilder pumps = new StringBuilder();
        for (int kind = 0; kind <= MOTORS.length; kind++) {
            String name = kind == 0 ? "motor_pump" : "motor_pump_" + MOTORS[kind - 1][0];
            if (kind > 0) {
                List<Part> flanged = new ArrayList<>();
                pump((String) MOTORS[kind - 1][0], MOTORS[kind - 1], flanged);
                models.put(Path.of("block", name + ".json"), model(name, flanged, null, true));
            }
            for (int i = 0; i < 4; i++)
                pumps.append(pumps.length() == 0 ? "" : ",").append("\"facing=" + SIDES[i] + ",motor=" + kind + "\":{\"model\":\"switchgear:block/" + name + "\"" + TURNS[i] + "}");
        }
        state("motor_pump", "{\"variants\":{" + pumps + "}}");
        for (int type = 1; type < 3; type++) {
            String own = type == 1 ? "pool_pump" : "industrial_pump";
            List<Part> alone = new ArrayList<>(), ownItem = new ArrayList<>();
            pump("motor_pump", null, type, alone);
            put(models, own, alone);
            StringBuilder states = new StringBuilder();
            for (int kind = 0; kind <= MOTORS.length; kind++) {
                int[] color = kind == 0 ? null : motorColor((String) MOTORS[kind - 1][0]);
                boolean fits = color == GREEN || color == RED || color == YELLOW || color == TEAL || type == 1 && color == BLUE;
                String name = fits ? own + "_" + MOTORS[kind - 1][0] : own;
                if (fits) {
                    List<Part> flanged = new ArrayList<>();
                    pump((String) MOTORS[kind - 1][0], MOTORS[kind - 1], type, flanged);
                    models.put(Path.of("block", name + ".json"), model(name, flanged, null, true));
                }
                for (int i = 0; i < 4; i++)
                    states.append(states.length() == 0 ? "" : ",").append("\"facing=" + SIDES[i] + ",motor=" + kind + "\":{\"model\":\"switchgear:block/" + name + "\"" + TURNS[i] + "}");
            }
            state(own, "{\"variants\":{" + states + "}}");
            pump("motor_pump", null, type, ownItem);
            JsonObject view = show.get();
            view.add("gui", JsonParser.parseString("{\"rotation\":[22,-140,0],\"scale\":[0.75,0.75,0.75]}"));
            icon(models, own, ownItem, 8, 8, 8, 1, view);
        }

        List<Part> reducer = new ArrayList<>(), reducerItem = new ArrayList<>();
        reducer(reducer);
        put(models, "gear_reducer", reducer);
        StringBuilder reducers = new StringBuilder();
        for (int i = 0; i < 6; i++)
            reducers.append(i == 0 ? "" : ",").append("\"facing=" + SIDES[i] + "\":{\"model\":\"switchgear:block/gear_reducer\"" + TURNS[i] + "}");
        state("gear_reducer", "{\"variants\":{" + reducers + "}}");
        reducer(reducerItem);
        box(reducerItem, "gear_reducer", of(ZINC), 6, 6, -1, 10, 10, 0.6);
        box(reducerItem, "gear_reducer", of(ZINC), 6, 6, 15.5, 10, 10, 17);
        JsonObject reducerView = show.get();
        reducerView.add("gui", JsonParser.parseString("{\"rotation\":[22,-140,0],\"scale\":[0.7,0.7,0.7]}"));
        icon(models, "gear_reducer", reducerItem, 8, 8, 8, 0.95, reducerView);

        List<Part> clutchItem = new ArrayList<>(), valveItem = new ArrayList<>(), pumpItem = new ArrayList<>();
        clutch(false, clutchItem);
        valve(false, valveItem);
        pump("motor_pump", null, pumpItem);
        JsonObject turned = show.get();
        turned.add("gui", JsonParser.parseString("{\"rotation\":[22,-140,0],\"scale\":[0.75,0.75,0.75]}"));
        icon(models, "electric_clutch", clutchItem, 8, 8, 8, 1, turned);
        icon(models, "electric_valve", valveItem, 8, 8, 8, 1, turned);
        icon(models, "motor_pump", pumpItem, 8, 8, 8, 1, turned);

        // Marker with the colors of the phases.
        BufferedImage pen = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        String[] rows = {"................", "............aa..", "...........aaa..", "..........bba...", ".........bbb....", "........ccb.....", ".......ccc......", "......ddc.......",
                ".....ddd........", "....eed.........", "...eee..........", "...ke...........", "..kk............", "..k.............", "................", "................"};
        Map<Character, Integer> inks = Map.of((char) 97, 0x8a5a34, (char) 98, 0x2b2b2e, (char) 99, 0xa4a2a2, (char) 100, 0x395ca1, (char) 101, 0x8fae2c, (char) 107, 0xe9e9e9);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++)
            if (rows[y].charAt(x) != (char) 46) pen.setRGB(x, y, 0xff000000 | inks.get(rows[y].charAt(x)));
        ImageIO.write(pen, "png", new File(assets, "textures/item/phase_marker.png"));

        // Folded plan with a circuit on it.
        BufferedImage plan = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 1; y < 15; y++) for (int x = 2; x < 14; x++) {
            boolean edge = x == 2 || x == 13 || y == 1 || y == 14;
            plan.setRGB(x, y, 0xff000000 | (edge ? 0x223a78 : x == 6 || x == 10 ? 0x3458a8 : 0x3f68bd));
        }
        int[][] lines = {{4, 3}, {4, 4}, {4, 5}, {5, 5}, {6, 5}, {7, 5}, {8, 5}, {8, 6}, {8, 7}, {8, 10}, {8, 11}, {11, 3}, {11, 4}, {11, 5}, {11, 6}, {11, 7}, {11, 8}, {10, 8}, {4, 7}, {4, 8}, {4, 9}, {4, 10}, {4, 11}, {5, 11}, {6, 11}, {7, 11}};
        for (int[] l : lines) plan.setRGB(l[0], l[1], 0xffe6eefc);
        for (int[] l : new int[][]{{7, 8}, {8, 8}, {9, 8}, {7, 9}, {9, 9}, {8, 9}}) plan.setRGB(l[0], l[1], 0xfff2c84a);
        for (int[] l : new int[][]{{4, 3}, {11, 3}, {4, 7}}) plan.setRGB(l[0], l[1], 0xffe0744a);
        ImageIO.write(plan, "png", new File(assets, "textures/item/wiring_guide.png"));
    }

    static void cabinet(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) throws Exception {
        String id = "cabinet";
        Paint louvres = s -> s.front() && s.y > 2 && s.y < s.h - 2 && s.x > 1 && s.x < s.w - 2 ? s.y % 2 == 0 ? 0x353438 : ZINC[6] : solid(ZINC, s);
        List<Part> middle = new ArrayList<>(), left = new ArrayList<>(), right = new ArrayList<>(), item = new ArrayList<>();
        box(middle, id, of(IRON), 0, 1.6, -2, 16, 3, 15);
        box(middle, id, louvres, 0, 3, -3, 16, 16, 16);
        for (boolean high : new boolean[]{true, false}) {
            List<Part> end = high ? left : right;
            double x = high ? 13 : 0.6;
            for (double z : new double[]{-2, 12.4})
                box(end, id, of(IRON), x, 0, z, x + 2.4, 1.6, z + 2.4);
            // The frame goes on below the doors.
            box(end, id, of(ZINC), high ? 15 : 0, 3, -3.2, high ? 16 : 1, 16, -3);
        }
        put(models, "cabinet_base", middle);
        put(models, "cabinet_base_left", left);
        put(models, "cabinet_base_right", right);
        StringBuilder states = new StringBuilder();
        for (int i = 0; i < 4; i++)
            for (String part : new String[]{"", "left", "right"})
                states.append(states.length() == 0 ? "" : ",").append("{\"when\":{\"facing\":\"" + SIDES[i] + "\"" + (part.isEmpty() ? "" : ",\"" + part + "\":\"true\"")
                        + "},\"apply\":{\"model\":\"switchgear:block/cabinet_base" + (part.isEmpty() ? "" : "_" + part) + "\"" + TURNS[i] + "}}");
        state("cabinet_base", "{\"multipart\":[" + states + "]}");

        // A small cabinet.
        for (double x : new double[]{4, 10.6}) for (double z : new double[]{5, 10})
            box(item, id, of(IRON), x, 0, z, x + 1.4, 1, z + 1.4);
        box(item, id, louvres, 3.6, 1, 4.6, 12.4, 5, 12);
        box(item, id, s -> doorPlate(ZINC, s), 3.6, 5, 4.6, 12.4, 15.6, 12);
        box(item, id, of(BRASS), 4.4, 8.6, 4, 5.2, 11.6, 4.6);
        box(item, id, light(0xa8f0a8, 0x5ad16a, 0x2d6f40), 7.4, 12, 4.3, 8.6, 13.2, 4.6);
        icon(models, "cabinet_module", item, 8, 7.8, 8.4, 1, show.get());
    }

    /** Miniature circuit breaker, modelled at the right end of the panel. */
    static void breaker(String id, int poles, int width, List<Part> out) {
        double pitch = (double) width / poles;
        box(out, id, of(WHITE), 2, 4, 10, 2 + width, 12, 14);
        box(out, id, s -> {
            if (!s.front()) return solid(WHITE, s);
            // Where the levers move, and where one pole ends.
            double x = (s.x + 0.5) * width / s.w;
            double own = x % pitch;
            if (s.y >= 2 && s.y <= 4 && Math.abs(own - pitch / 2) < 1) return 0x353438;
            if (s.x > 0 && s.x < s.w - 1 && own < (double) width / s.w && poles > 1) return WHITE[1];
            return solid(WHITE, s);
        }, 2, 5, 8.6, 2 + width, 11, 10);
        for (int i = 0; i < poles; i++) {
            double x = 2 + pitch * (i + 0.5);
            for (double y : new double[]{2, 12})
                box(out, id, terminal(COPPER), x - 1.4, y, 12, x + 1.4, y + 2, 14.4);
        }
        foot(id, out, 2 + width / 2d);
    }

    static void ducts(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) throws Exception {
        String id = "cable_duct";
        int[] plastic = {0x6d6d69, 0x80807b, 0x94948b, 0xa8a89f, 0xb8b8ae};
        Paint slots = s -> s.x % 2 == 1 && s.y > 0 && s.y < s.h - 1 ? 0x353438 : solid(plastic, s);
        List<Part> block = new ArrayList<>(), item = new ArrayList<>(), cover = new ArrayList<>(), wires = new ArrayList<>();
        for (List<Part> list : List.of(block, item)) {
            box(list, id, of(plastic), 0.5, 4.5, 12.5, 15.5, 11.5, 14);
            box(list, id, slots, 0.5, 4.5, 9.4, 15.5, 5.3, 12.5);
            box(list, id, slots, 0.5, 10.7, 9.4, 15.5, 11.5, 12.5);
            for (double x : new double[]{2.1, 5.1, 8.1, 11.1})
                for (double y : new double[]{2, 12})
                    box(list, id, terminal(COPPER), x, y, 12, x + 2.8, y + 2, 14.4);
        }
        box(cover, id, s -> s.front() && (s.y == 1 || s.y == s.h - 2) ? plastic[1] : solid(plastic, s), 0.4, 4.4, 8.6, 15.6, 11.6, 9.4);
        box(item, id, s -> s.front() && (s.y == 1 || s.y == s.h - 2) ? plastic[1] : solid(plastic, s), 0.4, 4.4, 8.6, 15.6, 11.6, 9.4);
        int[] colors = {0x6b4329, 0x222227, 0xa4a2a2, 0x395ca1};
        for (int i = 0; i < 4; i++) {
            int c = colors[i];
            box(wires, id, s -> s.y == 0 ? c + 0x101010 : c, 0.5, 9.4 - 1.2 * i, 11, 15.5, 10.3 - 1.2 * i, 12);
        }
        put(models, id, block);
        models.put(Path.of("block", "part", "duct_cover.json"), model("duct_cover", cover, null, true));
        models.put(Path.of("block", "part", "duct_wires.json"), model("duct_wires", wires, null, true));
        models.put(Path.of("item", id + ".json"), item(id, item, 0, 0, show.get()));
    }

    static final int[] P_BLACK = {0x141416, 0x202124, 0x2c2d31, 0x393b40, 0x4a4c52}, P_YELLOW = {0x8a6212, 0xb5831a, 0xd9a321, 0xf0bd2e, 0xffd454}, P_RED = {0x5a1218, 0x851a22, 0xb0242e, 0xcf3440, 0xe65a62};

    /** Lit from above, dark at its lower edge */
    static Paint shaded(int[] r) {
        return s -> s.y == 0 && s.h > 1 ? r[4] : s.y == s.h - 1 && s.h > 1 ? r[0] : s.x == s.w - 1 && s.w > 1 ? r[1] : r[(s.x * 7 + s.y * 5) % 4 == 0 ? 2 : 3];
    }

    /** @param way 0 up, 1 down, 2 left, 3 right, seen from the front, where x grows to the left */
    static void pendantButton(List<Part> o, double x, double y, int way) {
        String id = "pendant_control";
        box(o, id, shaded(P_YELLOW), x - 1.25, y - 1.25, 5.5, x + 1.25, y + 1.25, 6);
        box(o, id, s -> s.edge() && s.y == s.h - 1 ? 0xb4b4b0 : 0xebebe6, x - 0.9, y - 0.9, 5, x + 0.9, y + 0.9, 5.5);
        for (int i = 0; i < 4; i++) {
            double along = i < 3 ? 0.6 - 0.3 * i : -0.3, half = i < 3 ? 0.15 + 0.2 * i : 0.17, thick = i < 3 ? 0.3 : 0.6, sign = way == 0 || way == 2 ? 1 : -1;
            double from = sign > 0 ? along - thick : -along, to = sign > 0 ? along : -along + thick;
            if (way < 2)
                box(o, id, plain(0x1c1c1e), x - half, y + from, 4.96, x + half, y + to, 5);
            else
                box(o, id, plain(0x1c1c1e), x + from, y - half, 4.96, x + to, y + half, 5);
        }
    }

    static void pendantBody(List<Part> o) {
        String id = "pendant_control";
        box(o, id, shaded(P_BLACK), 4.6, 1, 6, 11.4, 13, 10);
        box(o, id, shaded(P_BLACK), 5.2, 0, 6.4, 10.8, 1, 9.6);
        for (double x : new double[]{4.1, 11.2})
            box(o, id, shaded(P_YELLOW), x, 2, 5.8, x + 0.7, 12, 10.2);
        box(o, id, shaded(P_BLACK), 7, 13, 7, 9, 15, 9);
        box(o, id, shaded(P_YELLOW), 6.3, 9.7, 5.6, 9.7, 12.7, 6);
        box(o, id, shaded(P_BLACK), 7.2, 10.4, 4.9, 8.8, 12, 5.6);
        box(o, id, shaded(P_RED), 6.7, 9.9, 4, 9.3, 12.5, 4.9);
        pendantButton(o, 8, 8.2, 0);
        pendantButton(o, 8, 3.2, 1);
        pendantButton(o, 9.75, 5.7, 2);
        pendantButton(o, 6.25, 5.7, 3);
    }

    static void pendant(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) throws Exception {
        String id = "pendant_control";
        for (boolean top : new boolean[]{false, true}) {
            String end = top ? "_top" : "";
            List<Part> body = new ArrayList<>(), hook = new ArrayList<>(), cable = new ArrayList<>();
            pendantBody(body);
            box(body, id, plain(0x1c1c1e), 7.5, 15, 7.5, 8.5, 16, 8.5);
            box(hook, id, plain(0x1c1c1e), 7.5, 11.6, 7.5, 8.5, 16, 8.5);
            box(hook, id, shaded(P_BLACK), 6.9, 10.6, 6.9, 9.1, 11.8, 9.1);
            box(hook, id, of(ZINC), 7.6, 9.4, 7.8, 8.4, 10.6, 8.2);
            box(cable, id, plain(0x1c1c1e), 7.5, 0, 7.5, 8.5, 16, 8.5);
            for (List<Part> list : top ? List.of(body, hook, cable) : List.<List<Part>>of())
                box(list, id, of(ZINC), 5, 15, 5, 11, 16, 11);
            put(models, id + end, body);
            put(models, "pendant_hook" + end, hook);
            put(models, "pendant_cable" + end, cable);
        }
        StringBuilder states = new StringBuilder("{\"variants\":{");
        String[] sides = {"north", "east", "south", "west"};
        for (int i = 0; i < 4; i++)
            for (boolean taken : new boolean[]{false, true})
                for (boolean top : new boolean[]{false, true})
                    states.append(states.charAt(states.length() - 1) == '{' ? "" : ",").append("\"facing=").append(sides[i]).append(",taken=").append(taken).append(",top=").append(top).append("\":{\"model\":\"switchgear:block/")
                            .append(taken ? "pendant_hook" : id).append(top ? "_top" : "").append("\"").append(i == 0 ? "" : ",\"y\":" + 90 * i).append("}");
        state(id, states + "}}");
        state("pendant_cable", "{\"variants\":{\"top=false\":{\"model\":\"switchgear:block/pendant_cable\"},\"top=true\":{\"model\":\"switchgear:block/pendant_cable_top\"}}}");
        List<Part> item = new ArrayList<>(), remote = new ArrayList<>();
        pendantBody(item);
        box(item, id, plain(0x1c1c1e), 7.5, 15, 7.5, 8.5, 17, 8.5);
        icon(models, id, item, 8, 8.5, 7.5, 0.95, show.get());
        pendantBody(remote);
        JsonObject held = model("pendant_remote", remote, null, true);
        held.addProperty("gui_light", "front");
        held.add("display", JsonParser.parseString("{\"gui\":{\"rotation\":[10,200,0],\"scale\":[1.05,1.05,1.05]},\"ground\":{\"translation\":[0,3,0],\"scale\":[0.5,0.5,0.5]},"
                + "\"fixed\":{\"rotation\":[0,180,0]},\"thirdperson_righthand\":{\"rotation\":[60,180,0],\"translation\":[0,3,1],\"scale\":[0.55,0.55,0.55]},\"thirdperson_lefthand\":{\"rotation\":[60,180,0],\"translation\":[0,3,1],\"scale\":[0.55,0.55,0.55]},"
                + "\"firstperson_righthand\":{\"rotation\":[8,196,0],\"translation\":[-1.5,3.5,0],\"scale\":[0.36,0.36,0.36]},\"firstperson_lefthand\":{\"rotation\":[8,196,0],\"translation\":[-1.5,3.5,0],\"scale\":[0.36,0.36,0.36]}}"));
        models.put(Path.of("item", "pendant_remote.json"), held);

        String card = "pendant_card";
        List<Part> block = new ArrayList<>(), cardItem = new ArrayList<>();
        for (List<Part> list : List.of(block, cardItem)) {
            box(list, card, shaded(P_BLACK), 2, 4, 10, 14, 12, 14);
            box(list, card, shaded(P_BLACK), 2, 5, 8.6, 14, 11, 10);
            box(list, card, shaded(P_YELLOW), 2, 10, 8.25, 14, 11.2, 9);
            for (int i = 0; i < 4; i++)
                box(list, card, of(ZINC), 11.2 - 2.86 * i, 5.4, 8.15, 13.4 - 2.86 * i, 8.2, 8.6);
            for (double x : new double[]{2.1, 5.1, 8.1, 11.1})
                for (double y : new double[]{2, 12})
                    box(list, card, terminal(COPPER), x, y, 12, x + 2.8, y + 2, 14.4);
            foot(card, list, 8);
        }
        put(models, card, block);
        models.put(Path.of("item", card + ".json"), item(card, cardItem, 0, 0, show.get()));

        for (String color : new String[]{"white", "yellow"}) {
            String name = "wire_tag_" + color;
            int[] ramp = color.equals("white") ? new int[]{0xa9a9a4, 0xc8c8c2, 0xe2e2dc, 0xf0f0ea, 0xfafaf6} : P_YELLOW;
            List<Part> tag = new ArrayList<>(), tagItem = new ArrayList<>();
            box(tag, name, s -> s.edge() && s.front() ? ramp[2] : ramp[3], 0, 0, 0, 16, 16, 16);
            put(models, "part/" + name, tag);
            for (int i = 0; i < 3; i++) {
                double y = 11.5 - 4 * i;
                box(tagItem, name, shaded(new int[]{0x3a1f10, 0x5a3219, 0x7a4a2a, 0x8f5a36, 0xa87048}), 1, y - 0.6, 7.6, 15, y + 0.6, 8.8);
                box(tagItem, name, shaded(ramp), 3.5 + 1.5 * i, y - 1.5, 7, 8.5 + 1.5 * i, y + 1.5, 9.4);
                for (int k = 0; k <= i; k++)
                    box(tagItem, name, plain(0x18181a), 5.6 + 1.5 * i + 0.9 * (k - i / 2d), y - 0.8, 6.95, 6 + 1.5 * i + 0.9 * (k - i / 2d), y + 0.8, 7);
            }
            models.put(Path.of("item", name + ".json"), item(name, tagItem, 0, 0, show.get()));
        }
    }

    /** The plate of a motor, as large as a block. It is made smaller when it is drawn. */
    static void namePlate(Map<Path, JsonObject> models) {
        List<Part> plate = new ArrayList<>();
        box(plate, "name_plate", s -> s.edge() ? 0x5f6663 : 0xd3d8d4, 0, 0, 0, 16, 16, 16);
        put(models, "part/name_plate", plate);
    }

    /** Half of a slotted duct of zinc, for the upper edge of a panel. The other half belongs to the panel above. */
    static void wireDuct(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) {
        String id = "wire_duct";
        // The front ones lie on the wall of a panel, which begins at 11 and must not hold a part of them.
        double[][] pieces = {{2, 14}, {0, 2}, {14, 16}};
        String[] ends = {"main", "low", "high"};
        for (int i = 0; i < 3; i++) {
            double x0 = pieces[i][0], x1 = pieces[i][1];
            boolean main = i == 0;
            for (boolean front : new boolean[]{false, true}) {
                String kind = front ? "front_" : "";
                List<Part> side = new ArrayList<>(), rim = new ArrayList<>(), cap = new ArrayList<>();
                double back = front ? 10.98 : 14;
                if (!front) {
                    box(side, id, of(ZINC), x0, 14, 14, x1, 16, 15);
                    box(side, id, of(ZINC), x0, 14, 12.6, x1, 14.5, 14);
                }
                for (double x = x0; x < x1; x += 2)
                    box(side, id, of(ZINC), x + 0.5, 14, 9.4, x + 1.5, 14.5, front ? back : 12.6);
                box(rim, id, of(ZINC), x0, 15.6, 9.4, x1, 15.95, back);
                put(models, "part/wire_duct_side_" + kind + ends[i], side);
                put(models, "part/wire_duct_rim_" + kind + ends[i], rim);
                if (main)
                    continue;
                // It ends before the wall, not in it.
                box(cap, id, of(ZINC), i == 1 ? 2 : 13.6, 14, 8.75, i == 1 ? 2.4 : 14, 15.95, front ? back : 14.95);
                put(models, "part/wire_duct_cap_" + kind + ends[i], cap);
            }
            // The holes are the same from both ends, because the other half is turned.
            List<Part> cover = new ArrayList<>(), plate = new ArrayList<>(), cross = new ArrayList<>();
            box(cover, id, s -> !s.front() ? ZINC[s.face.equals("down") ? 1 : 4] : s.y == s.h - 1 ? ZINC[3] : main && s.x % 3 == 1 ? 0x353438 : ZINC[(s.x * 3) % 7 == 0 ? 4 : 5], x0, 14, 8.7, x1, 16, 9.4);
            put(models, "part/wire_duct_cover_" + ends[i], cover);
            if (main)
                continue;
            box(plate, id, of(ZINC), x0, 14, 14, x1, 16, 15);
            box(cross, id, s -> ZINC[s.front() ? 5 : 1], x0, 14, 8.7, x1, 16, 9.4);
            put(models, "part/wire_duct_plate_" + ends[i], plate);
            put(models, "part/wire_duct_cover_cross_" + ends[i], cross);
        }
        List<Part> item = new ArrayList<>();
        box(item, id, of(ZINC), 0, 5, 14, 16, 11, 15);
        for (double y : new double[]{5, 10.4}) {
            box(item, id, of(ZINC), 0, y, 12.6, 16, y + 0.6, 14);
            for (int x = 0; x < 16; x += 2)
                box(item, id, of(ZINC), x + 0.5, y, 9.4, x + 1.5, y + 0.6, 12.6);
        }
        box(item, id, s -> !s.front() ? ZINC[s.face.equals("up") ? 6 : 1] : s.y == 0 ? ZINC[7] : s.y == s.h - 1 ? ZINC[0] : s.x % 4 == 1 && (s.y == 2 || s.y == 3) ? 0x353438 : ZINC[(s.x * 3 + s.y * 5) % 7 == 0 ? 4 : 5], 0, 4.8, 8.7, 16, 11.2, 9.4);
        models.put(Path.of("item", id + ".json"), item(id, item, 0, 0, show.get()));
    }
    /** Dark blocks with copper terminals, in half the height. */
    static void slim(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) {
        Paint screw = s -> S_COPPER[s.y == 0 ? 4 : s.front() ? 3 : 2];
        for (String id : new String[]{"terminal_block_slim", "busbar_slim", "cable_entry_slim"}) {
            List<Part> o = new ArrayList<>();
            boolean entry = id.startsWith("cable"), bar = id.startsWith("busbar");
            double[] columns = entry ? new double[]{4, 6, 8, 10, 12} : new double[]{3, 5, 7, 9, 11, 13};
            for (double x : columns) {
                box(o, id, screw, x - 0.7, 9.4, 12, x + 0.7, 10.6, 13.6);
                if (!entry)
                    box(o, id, screw, x - 0.7, 5.4, 12, x + 0.7, 6.6, 13.6);
            }
            if (bar) {
                box(o, id, s -> s.y == 0 ? S_COPPER[4] : S_COPPER[s.x % 2 == 0 ? 3 : 2], 2, 6.6, 12, 14, 9.4, 14);
            } else {
                box(o, id, s -> s.y == 0 ? 0x7c4d34 : s.y == s.h - 1 ? 0x2a1710 : s.x == s.w - 1 ? 0x3d2317 : (s.x * 7 + s.y * 5) % 4 == 0 ? 0x52301f : 0x673e29, 2, 6.6, 11, 14, 9.4, 14.2);
                int[] cores = {0x6fae2a, 0x2f6fd0, 0x8d9298, 0x1c1c1e, 0x7a4a22};
                for (int i = 0; i < columns.length; i++) {
                    int color = entry ? cores[i] : 0xd8cfa8;
                    box(o, id, s -> color, columns[i] - 0.6, 7.3, 10.7, columns[i] + 0.6, 8.7, 11);
                }
                if (entry)
                    box(o, id, of(CABLE), 6.6, 5.4, 11.8, 9.4, 6.6, 14);
            }
            put(models, id, o);
            List<Part> shown = new ArrayList<>(o);
            if (bar) {
                for (String color : new String[]{"n", "pe"}) {
                    int[] ramp = color.equals("n") ? S_BLUE : GREEN;
                    int light = ramp[ramp.length - 1], dark = ramp[1];
                    List<Part> holders = new ArrayList<>();
                    for (List<Part> list : color.equals("n") ? List.of(holders, shown) : List.of(holders))
                        for (double x : new double[]{3, 9})
                            box(list, id, s -> s.y == s.h - 1 ? dark : light, x, 7, 11.2, x + 4, 9, 12);
                    models.put(Path.of("block", "part", "busbar_slim_" + color + ".json"), model("busbar_slim_" + color, holders, null, true));
                }
            }
            // Moving the icon must not move the block.
            shown = shown.stream().map(part -> new Part(part.json.deepCopy(), part.texture, part.paint)).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
            icon(models, id, shown, 8, 8, 12.4, 1.15, show.get());
        }
    }

    /** @param side 0 up, 1 east, 2 down, 3 west, for a box given for the upper side */
    static void sided(List<Part> out, Paint paint, int side, double x0, double y0, double z0, double x1, double y1, double z1) {
        switch (side) {
            case 0 -> box(out, "tray", paint, x0, y0, z0, x1, y1, z1);
            case 1 -> box(out, "tray", paint, y0, x0, z0, y1, x1, z1);
            case 2 -> box(out, "tray", paint, x0, 16 - y1, z0, x1, 16 - y0, z1);
            default -> box(out, "tray", paint, 16 - y1, x0, z0, 16 - y0, x1, z1);
        }
    }

    static void tray(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) throws Exception {
        Paint sheet = s -> s.front() && s.x % 3 == 1 && s.y % 3 == 1 ? 0x353438 : solid(ZINC, s);
        String[] names = {"up", "east", "down", "west"};
        List<Part> center = new ArrayList<>(), item = new ArrayList<>(), front = new ArrayList<>();
        for (List<Part> list : List.of(center, item)) {
            box(list, "tray", sheet, 3, 3, 14.8, 13, 13, 15.6);
            box(list, "tray", of(CABLE), 6.5, 6.5, 12.6, 9.5, 9.5, 14.8);
        }
        put(models, "cable_tray", center);
        for (int side = 0; side < 4; side++) {
            List<Part> open = new ArrayList<>(), closed = new ArrayList<>();
            boolean through = side == 1 || side == 3;
            for (List<Part> list : through ? List.of(open, item) : List.of(open)) {
                sided(list, sheet, side, 3, 13, 14.8, 13, 16, 15.6);
                sided(list, of(ZINC), side, 3, 13, 12, 3.7, 16, 14.8);
                sided(list, of(ZINC), side, 12.3, 13, 12, 13, 16, 14.8);
                sided(list, of(CABLE), side, 6.5, 9.5, 12.6, 9.5, 16, 14.8);
            }
            for (List<Part> list : through ? List.of(closed) : List.of(closed, item))
                sided(list, of(ZINC), side, 3, 12.3, 12, 13, 13, 14.8);
            put(models, "cable_tray_" + names[side], open);
            put(models, "cable_tray_" + names[side] + "_closed", closed);
        }
        // Around an inner corner.
        box(front, "tray", of(ZINC), 4, 4, 0, 12, 12, 12.6);
        put(models, "cable_tray_north", front);
        models.put(Path.of("item", "cable_tray.json"), item("cable_tray", item, 0, -5, show.get()));

        StringBuilder states = new StringBuilder();
        String[] facings = {"north", "east", "south", "west", "up", "down"};
        String[] turns = {"", ",\"y\":90", ",\"y\":180", ",\"y\":270", ",\"x\":270", ",\"x\":90"};
        for (int i = 0; i < 6; i++) {
            String[][] parts = new String[10][];
            parts[0] = new String[]{"", "cable_tray"};
            for (int side = 0; side < 4; side++) {
                parts[1 + side * 2] = new String[]{",\"arm_" + names[side] + "\":\"true\"", "cable_tray_" + names[side]};
                parts[2 + side * 2] = new String[]{",\"arm_" + names[side] + "\":\"false\"", "cable_tray_" + names[side] + "_closed"};
            }
            parts[9] = new String[]{",\"arm_north\":\"true\"", "cable_tray_north"};
            for (String[] part : parts)
                states.append(states.length() == 0 ? "" : ",").append("{\"when\":{\"facing\":\"").append(facings[i]).append("\"").append(part[0])
                        .append("},\"apply\":{\"model\":\"switchgear:block/").append(part[1]).append("\"").append(turns[i]).append("}}");
        }
        Files.writeString(assets.toPath().resolve("blockstates").resolve("cable_tray.json"), "{\"multipart\":[" + states + "]}");
    }

    static void extras(Path shapes, Map<Path, JsonObject> models) throws Exception {
        String display = Files.readString(shapes.resolve("item").resolve("plc.json"));
        java.util.function.Supplier<JsonObject> show = () -> JsonParser.parseString(display).getAsJsonObject().getAsJsonObject("display");
        for (String id : CONTROLS) {
            List<Part> cap = new ArrayList<>(), whole = new ArrayList<>();
            button(id, cap);
            put(models, id, cap);
            buttonBase(id, whole);
            button(id, whole);
            // The same on a rail: around the middle of the block, a bit smaller, on the front of a housing.
            for (String part : new String[]{"base_", "head_"}) {
                List<Part> small = new ArrayList<>();
                if (part.equals("base_")) buttonBase(id, small);
                else button(id, small);
                double scale = id.equals("door_selector") || id.equals("door_potentiometer") ? 0.8 : 0.72;
                for (Part p : small)
                    for (String end : new String[]{"from", "to"}) {
                        JsonArray a = p.json.getAsJsonArray(end);
                        double[] c = {8, 5, 13}, to = {8, 8, 8.6};
                        for (int i = 0; i < 3; i++)
                            a.set(i, new JsonPrimitive(Math.round(((a.get(i).getAsDouble() - c[i]) * scale + to[i]) * 1000) / 1000d));
                    }
                put(models, "part/" + part + id, small);
            }
            icon(models, id, whole, 8, 5, 12, 2, show.get());
        }
        for (String[] base : new String[][]{{"door_button_start", "door_button_base"}, {"door_emergency_stop", "door_emergency_base"},
                {"door_selector", "door_knob_base"}, {"door_potentiometer", "door_dial_base"}}) {
            List<Part> parts = new ArrayList<>();
            buttonBase(base[0], parts);
            put(models, base[1], parts);
        }
        List<Part> third = new ArrayList<>();
        box(third, "door_parts", of(BAKELITE), 7, 1.2, 14.7, 9, 1.5, 16);
        box(third, "door_parts", s -> COPPER[5], 7.4, 1.4, 14.9, 8.6, 1.8, 15.9);
        put(models, "door_third_terminal", third);
        for (int width : new int[]{4, 6}) {
            String id = width == 4 ? "rail_control" : "rail_control_wide";
            List<Part> housing = new ArrayList<>();
            box(housing, id, of(ZINC), 2, 4, 10, 2 + width, 12, 14);
            box(housing, id, of(BAKELITE), 2, 5, 8.6, 2 + width, 11, 10);
            for (double x : width == 4 ? new double[]{4} : new double[]{3.5, 6.5})
                for (double y : new double[]{2, 12})
                    box(housing, id, terminal(COPPER), x - 1.4, y, 12, x + 1.4, y + 2, 14.4);
            foot(id, housing, 2 + width / 2d);
            put(models, id, housing);
        }
        List<Part> meter = new ArrayList<>(), meterItem = new ArrayList<>(), strip = new ArrayList<>(), label = new ArrayList<>(), lock = new ArrayList<>();
        meter(meter);
        put(models, "door_meter", meter);
        meter(meterItem);
        box(meterItem, "door_parts", s -> 0x8fe8ff, 6, 9.5, 12, 10, 10.3, 12.1);
        box(meterItem, "door_parts", s -> 0x8fe8ff, 7, 7.6, 12, 10, 8.4, 12.1);
        icon(models, "door_meter", meterItem, 8, 8.5, 12.5, 1.2, show.get());
        box(strip, "door_parts", of(BAKELITE), 1, 1.2, 14.8, 15, 1.5, 16);
        for (int x = 2; x <= 14; x += 2) box(strip, "door_parts", s -> COPPER[5], x - 0.5, 1.4, 14.9, x + 0.5, 1.7, 15.9);
        put(models, "door_meter_terminals", strip);
        box(label, "door_parts", s -> s.edge() ? CREAM[1] : CREAM[2], 2, 13.7, 12.75, 14, 15.4, 13);
        put(models, "door_label", label);
        List<Part> hmi = new ArrayList<>(), hmiItem = new ArrayList<>(), hmiStrip = new ArrayList<>(), touchKey = new ArrayList<>(), dot = new ArrayList<>();
        for (List<Part> list : List.of(hmi, hmiItem)) {
            box(list, "door_parts", of(ZINC), 3, 3.4, 12.4, 13, 13.2, 13);
            box(list, "door_parts", s -> s.edge() ? BAKELITE[0] : 0x10202a, 3.4, 3.8, 12.1, 12.6, 12.8, 12.4);
        }
        put(models, "door_hmi", hmi);
        int[][] colors = {{0x2f9e4c, 0x7af09a}, {0xc23b3b, 0xff8a80}, {0x3a72c4, 0x8ab8ff}, {0xc48a2a, 0xffd27a}};
        for (int i = 0; i < 4; i++) {
            int n = i;
            double kx = i % 2 == 0 ? 10.2 : 5.8, ky = i < 2 ? 8.1 : 5.4;
            box(hmiItem, "door_parts", s -> s.y == 0 ? colors[n][1] : colors[n][0], kx - 2, ky - 1.1, 11.9, kx + 2, ky + 1.1, 12.1);
        }
        box(hmiItem, "door_parts", s -> 0xe6f4fa, 6.6, 11.2, 12, 12, 11.9, 12.1);
        icon(models, "door_hmi", hmiItem, 8, 8.3, 12.5, 1.2, show.get());
        box(hmiStrip, "door_parts", of(BAKELITE), 4, 1.2, 14.8, 12, 1.5, 16);
        for (int x : new int[]{6, 10}) box(hmiStrip, "door_parts", s -> COPPER[5], x - 0.6, 1.4, 14.9, x + 0.6, 1.7, 15.9);
        put(models, "door_hmi_terminals", hmiStrip);
        List<Part> strongFan = new ArrayList<>(), corners = new ArrayList<>(), strongBlades = new ArrayList<>();
        strongFan(strongFan);
        put(models, "door_strong_fan", strongFan);
        strongFanCorners(TINT, corners);
        put(models, "door_strong_fan_corners", corners);
        strongFanBlades(strongBlades);
        put(models, "part/fan_strong", strongBlades);
        Map.of("dc_24v", BLUE, "ac_120v", WHITE, "ac_230v", BRASS, "ac_400v", RED).entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e -> {
            List<Part> whole = new ArrayList<>();
            strongFan(whole);
            strongFanCorners(e.getValue(), whole);
            strongFanBlades(whole);
            icon(models, "strong_fan_" + e.getKey(), whole, 8, 8, 11.2, 1.06, show.get());
        });
        box(touchKey, "door_parts", s -> s.y == 0 ? 0xffffff : 0xe9e9e9, 6, 6.9, 11.9, 10, 9.1, 12.1);
        put(models, "part/hmi_key", touchKey);
        box(dot, "door_parts", s -> 0xffffff, 7.55, 7.55, 11.9, 8.45, 8.45, 12.1);
        put(models, "part/hmi_lamp", dot);
        lock(lock);
        put(models, "door_lock", lock);
        doorStyles(models);
        for (boolean on : new boolean[]{false, true}) {
            List<Part> lamp = new ArrayList<>();
            lamp(on, lamp);
            put(models, on ? "cabinet_lamp_on" : "cabinet_lamp", lamp);
        }
        List<Part> lampItem = new ArrayList<>();
        lamp(false, lampItem);
        icon(models, "cabinet_lamp", lampItem, 8, 14.5, 15.2, 1.2, show.get());

        Map<String, Integer> fields = new HashMap<>(Map.of("float_switch", 2, "limit_switch", 2, "light_sensor", 2, "inductive_sensor", 2, "photo_sensor", 2, "temperature_sensor", 2, "siren", 1, "signal_tower", 8, "transfer_switch", 3, "elevator_station", 4));
        fields.put("ground_bag", 1);
        for (var kind : fields.entrySet()) {
            String id = kind.getKey();
            StringBuilder states = new StringBuilder();
            String[] facings = {"north", "east", "south", "west", "up", "down"};
            String[] turns = {"", ",\"y\":90", ",\"y\":180", ",\"y\":270", ",\"x\":270", ",\"x\":90"};
            for (int signal = 0; signal < 8; signal++) {
                int shown = Math.min(signal, kind.getValue() - 1);
                if (signal == shown) put(models, signal == 0 ? id : id + "_" + signal, field(id, signal));
                for (int i = 0; i < 6; i++)
                    states.append(states.length() == 0 ? "" : ",").append("\"facing=").append(facings[i]).append(",signal=").append(signal)
                            .append("\":{\"model\":\"switchgear:block/").append(shown == 0 ? id : id + "_" + shown).append("\"").append(turns[i]).append("}");
            }
            Files.writeString(assets.toPath().resolve("blockstates").resolve(id + ".json"), "{\"variants\":{" + states + "}}");
            List<Part> item = field(id, id.equals("signal_tower") ? 7 : 0);
            for (Part p : item) p.json.remove("neoforge_data");
            icon(models, id, item, 8, id.equals("float_switch") ? 6 : 8, id.equals("signal_tower") ? 9 : id.equals("siren") ? 11 : 13, id.equals("transfer_switch") ? 0.95 : id.equals("ground_bag") ? 1.1 : 1.3, show.get());
            if (id.equals("ground_bag"))
                for (String folder : new String[]{"block", "item"}) models.get(Path.of(folder, id + ".json")).addProperty("render_type", "minecraft:translucent");
        }

        for (String id : new String[]{"capacitor_2_5kvar", "capacitor_5kvar", "capacitor_10kvar", "capacitor_2_5kvar_detuned", "capacitor_5kvar_detuned", "capacitor_10kvar_detuned", "thermostat"}) {
            List<Part> block = new ArrayList<>(), item = new ArrayList<>();
            for (List<Part> list : List.of(block, item)) {
                if (id.startsWith("cap")) capacitor(id, list);
                else half(id, list);
            }
            put(models, id, block);
            if (id.equals("thermostat"))
                box(item, id, s -> s.x == s.w / 2 && s.y == 0 ? 0xa52c3c : solid(WHITE, s), 3.5, 5.5, 8, 6.5, 8.5, 8.6);
            models.put(Path.of("item", id + ".json"), item(id, item, 3, 0, show.get()));
        }
        List<Part> relay = new ArrayList<>(), relayItem = new ArrayList<>();
        factorRelay(relay);
        put(models, "power_factor_relay", relay);
        factorRelay(relayItem);
        box(relayItem, "power_factor_relay", DISPLAY, 4, 8, 8.4, 12, 10.6, 8.6);
        for (double x : new double[]{5, 7.5, 10}) box(relayItem, "power_factor_relay", light(0xa8f0a8, 0x5ad16a, 0x2d6f40), x, 6, 8.3, x + 1.2, 7.2, 8.6);
        models.put(Path.of("item", "power_factor_relay.json"), item("power_factor_relay", relayItem, 0, 0, show.get()));

        for (Object[] ups : new Object[][]{{"ups", BLUE}}) {
            String id = (String) ups[0];
            int[] band = (int[]) ups[1];
            List<Part> block = new ArrayList<>(), item = new ArrayList<>();
            for (List<Part> list : List.of(block, item)) {
                box(list, id, of(IRON), 2, 4, 10, 14, 12, 14);
                box(list, id, of(BAKELITE), 2, 5, 8.6, 14, 11, 10);
                box(list, id, of(band), 2, 11, 9, 14, 11.8, 10);
                // Poles of the battery on the sides.
                for (double x : new double[]{2.4, 12.4})
                    box(list, id, of(x < 8 ? RED : BLUE), x, 9, 8.2, x + 1.2, 10.4, 8.6);
                for (double x : new double[]{2.1, 5.1, 8.1, 11.1})
                    for (double y : new double[]{2, 12})
                        box(list, id, terminal(COPPER), x, y, 12, x + 2.8, y + 2, 14.4);
                foot(id, list, 8);
            }
            put(models, id, block);
            box(item, id, DISPLAY, 4, 8, 8.4, 12, 10.6, 8.6);
            for (int i = 0; i < 4; i++) box(item, id, s -> 0x5ad16a, 5 + 1.6 * i, 8.7, 8.3, 6.2 + 1.6 * i, 9.9, 8.4);
            box(item, id, of(GREEN), 3.6, 5.8, 8.1, 5.6, 7.4, 8.6);
            box(item, id, of(BLUE), 8, 5.8, 8.1, 10.6, 7.4, 8.6);
            box(item, id, of(GRAY), 11.2, 5.9, 8.1, 12.8, 7.3, 8.6);
            models.put(Path.of("item", id + ".json"), item(id, item, 0, 0, show.get()));
        }

        transformers(models, show);
        servos(models, show);
        heaters(models);
        homePanels(models);
        sockets(models);
        home(models);
        rectifier(models, show);
        pulley(models);
        drives(models, show);
        cabinet(models, show);
        ducts(models, show);
        wireDuct(models, show);
        namePlate(models);
        pendant(models, show);
        slim(models, show);
        tray(models, show);

        // Servo drive: a slim box with fins at the top and the colors of the servos.
        List<Part> drive = new ArrayList<>(), driveItem = new ArrayList<>();
        for (List<Part> list : List.of(drive, driveItem)) {
            String id = "servo_drive";
            box(list, id, of(IRON), 2, 4, 10, 14, 12, 14);
            box(list, id, of(BAKELITE), 2, 5, 8.6, 14, 11, 10);
            box(list, id, of(WHITE), 2, 5, 8.3, 14, 5.6, 8.6);
            box(list, id, s -> 0x4fb8ff, 2, 11, 9.2, 14, 11.5, 10);
            for (double x = 2.6; x < 13.4; x += 1.5)
                box(list, id, of(ZINC), x, 11.5, 9.4, x + 0.8, 12.4, 12);
            for (double x : new double[]{2.1, 5.1, 8.1, 11.1})
                for (double y : new double[]{2, 12})
                    box(list, id, terminal(COPPER), x, y, 12, x + 2.8, y + 2, 14.4);
            foot(id, list, 8);
        }
        put(models, "servo_drive", drive);
        box(driveItem, "servo_drive", DISPLAY, 4, 8, 8.4, 12, 10.6, 8.6);
        box(driveItem, "servo_drive", s -> 0x8fe8ff, 6, 9, 8.3, 10, 9.7, 8.4);
        int[] keyColors = {0x595858, 0x395ca1, 0xd08736};
        for (int i = 0; i < 3; i++) {
            int c = keyColors[i];
            box(driveItem, "servo_drive", s -> c, 10.2 - 3 * i, 6.1, 8.1, 11.8 - 3 * i, 7.5, 8.6);
        }
        models.put(Path.of("item", "servo_drive.json"), item("servo_drive", driveItem, 0, 0, show.get()));

        springBreakers(models, show);
        bigContactors(models, show);

        // Elevator controller: the same slim box in brass.
        List<Part> lift = new ArrayList<>(), liftItem = new ArrayList<>();
        for (List<Part> list : List.of(lift, liftItem)) {
            String id = "elevator_controller";
            box(list, id, of(IRON), 2, 4, 10, 14, 12, 14);
            box(list, id, of(BAKELITE), 2, 5, 8.6, 14, 11, 10);
            box(list, id, of(BRASS), 2, 11, 9.2, 14, 11.8, 10);
            box(list, id, of(BRASS), 2, 5, 8.3, 14, 5.6, 8.6);
            for (double x : new double[]{2.1, 5.1, 8.1, 11.1})
                for (double y : new double[]{2, 12})
                    box(list, id, terminal(COPPER), x, y, 12, x + 2.8, y + 2, 14.4);
            foot(id, list, 8);
        }
        put(models, "elevator_controller", lift);
        box(liftItem, "elevator_controller", DISPLAY, 4, 8, 8.4, 12, 10.6, 8.6);
        for (int i = 0; i < 4; i++) {
            int half = i;
            box(liftItem, "elevator_controller", s -> 0xffc040, 8 - 0.5 - half * 0.5, 10 - half * 0.45, 8.3, 8 + 0.5 + half * 0.5, 10.4 - half * 0.45, 8.4);
        }
        models.put(Path.of("item", "elevator_controller.json"), item("elevator_controller", liftItem, 0, 0, show.get()));

        for (Object[] mcb : new Object[][]{{"mcb_1p", 1, 4}, {"mcb_2p", 2, 6}, {"mcb_4p", 4, 12}}) {
            List<Part> block = new ArrayList<>(), item = new ArrayList<>();
            breaker((String) mcb[0], (int) mcb[1], (int) mcb[2], block);
            breaker((String) mcb[0], (int) mcb[1], (int) mcb[2], item);
            double pitch = (double) (int) mcb[2] / (int) mcb[1];
            for (int i = 0; i < (int) mcb[1]; i++)
                box(item, (String) mcb[0], s -> !s.front() ? 0x222227 : s.y == s.h - 1 ? 0x50b85e : BAKELITE[4], 2 + pitch * (i + 0.5) - 1.2, 6.8, 7.4, 2 + pitch * (i + 0.5) + 1.2, 8.2, 8.7);
            put(models, (String) mcb[0], block);
            models.put(Path.of("item", mcb[0] + ".json"), item((String) mcb[0], item, 6 - (int) mcb[2] / 2d, 0, show.get()));
        }

        for (boolean asItem : new boolean[]{false, true}) {
            List<Part> io = new ArrayList<>();
            String id = "plc_expansion";
            box(io, id, of(ZINC), 2, 4, 10, 14, 12, 14);
            box(io, id, s -> !s.front() ? solid(BAKELITE, s) : s.y == 1 ? 0x8a5aff : s.y == s.h - 2 && s.x % 2 == 1 ? BAKELITE[0] : solid(BAKELITE, s), 2, 5, 8.6, 14, 11, 10);
            // The plug for its neighbour.
            box(io, id, of(ORANGE), 14, 7, 10.4, 15.6, 9, 12);
            for (double x : new double[]{3.5, 6.5, 9.5, 12.5})
                for (double y : new double[]{2, 12})
                    box(io, id, terminal(COPPER), x - 1.4, y, 12, x + 1.4, y + 2, 14.4);
            foot(id, io, 8);
            if (!asItem) {
                put(models, id, io);
                continue;
            }
            box(io, id, s -> 0x16201f, 4, 8.6, 8.3, 12, 10.4, 8.7);
            for (int i = 0; i < 6; i++) {
                int color = i == 5 ? 0x5ad16a : i == 1 ? 0xd8404a : 0x353438;
                box(io, id, s -> color, 3.7 + i * 1.5 + (i > 2 ? 0.3 : 0), 6.5, 8.3, 4.6 + i * 1.5 + (i > 2 ? 0.3 : 0), 7.4, 8.7);
            }
            models.put(Path.of("item", id + ".json"), item(id, io, 0, 0, show.get()));
        }

        // The key is a flat picture.
        BufferedImage key = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        String[] rows = {"................", "..####..........", ".#++++#.........", "#+#..#+#........", "#+#..#+#........", ".#++++#.........", "..#++#..........",
                "...#++#.........", "....#++#........", ".....#++#.......", "......#++#......", ".......#++#.....", "........#+++#...", ".........#+#+#..", "..........#.#...", "................"};
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++)
            if (rows[y].charAt(x) != (char) 46) key.setRGB(x, y, 0xff000000 | (rows[y].charAt(x) == (char) 35 ? ZINC[1] : (x + y) % 3 == 0 ? ZINC[7] : ZINC[5]));
        ImageIO.write(key, "png", new File(assets, "textures/item/cabinet_key.png"));
    }

    // ---- packing

    static class Part {
        final JsonObject json;
        final String texture;
        final Paint paint;
        Part(JsonObject json, String texture, Paint paint) { this.json = json; this.texture = texture; this.paint = paint; }
    }

    record Tile(int w, int h, int[] pixels, List<Object[]> users) { }

    static final Map<String, LinkedHashMap<String, Tile>> SHEETS = new TreeMap<>();
    static final Map<String, Integer> SIZES = new HashMap<>();
    static File assets;

    /** Colors are opaque, unless they say something else. */
    static int opaque(int color) {
        return color >>> 24 == 0 ? 0xff000000 | color : color;
    }

    static void bake(String id, Part part) {
        JsonArray a = part.json.getAsJsonArray("from"), b = part.json.getAsJsonArray("to");
        double[] size = new double[3];
        for (int i = 0; i < 3; i++) size[i] = Math.abs(b.get(i).getAsDouble() - a.get(i).getAsDouble());
        for (var entry : part.json.getAsJsonObject("faces").entrySet()) {
            String face = entry.getKey();
            double w = face.equals("east") || face.equals("west") ? size[2] : size[0];
            double h = face.equals("up") || face.equals("down") ? size[2] : size[1];
            // Nearly whole sizes should not get an extra row.
            int tw = Math.max(1, (int) Math.ceil(w - 0.15)), th = Math.max(1, (int) Math.ceil(h - 0.15));
            int[] pixels = new int[tw * th];
            for (int y = 0; y < th; y++)
                for (int x = 0; x < tw; x++)
                    pixels[y * tw + x] = opaque(part.paint.at(new Spot(id, face, x, y, tw, th)));
            Tile tile = SHEETS.computeIfAbsent(part.texture, k -> new LinkedHashMap<>())
                    .computeIfAbsent(tw + "x" + th + Arrays.hashCode(pixels), k -> new Tile(tw, th, pixels, new ArrayList<>()));
            tile.users.add(new Object[]{entry.getValue().getAsJsonObject(), Math.min(w, tw), Math.min(h, th)});
        }
    }

    static void pack(String texture, Collection<Tile> tiles) throws Exception {
        List<Tile> sorted = new ArrayList<>(tiles);
        sorted.sort(Comparator.<Tile>comparingInt(t -> -t.h).thenComparingInt(t -> -t.w));
        for (int size = 16; ; size *= 2) {
            if (size > 256) throw new IllegalStateException(texture + " is too big");
            int[][] at = new int[sorted.size()][];
            int x = 0, y = 0, row = 0;
            boolean fits = true;
            for (int i = 0; i < at.length && fits; i++) {
                Tile t = sorted.get(i);
                if (x + t.w > size) { x = 0; y += row; row = 0; }
                fits = t.w <= size && y + t.h <= size;
                at[i] = new int[]{x, y};
                x += t.w;
                row = Math.max(row, t.h);
            }
            if (!fits) continue;
            BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            // Unused space gets a color of the texture, because distant blocks blur into it.
            for (int px = 0; px < size; px++) for (int py = 0; py < size; py++) image.setRGB(px, py, sorted.get(0).pixels[sorted.get(0).pixels.length / 2]);
            double unit = 16d / size;
            for (int i = 0; i < at.length; i++) {
                Tile t = sorted.get(i);
                image.setRGB(at[i][0], at[i][1], t.w, t.h, t.pixels, 0, t.w);
                for (Object[] user : t.users) {
                    // A single pixel is always shown whole. With a part of it, rounding in other renderers lets the next one shine through.
                    double w = t.w == 1 ? 1 : (double) user[1], h = t.h == 1 ? 1 : (double) user[2];
                    double u = at[i][0] + (t.w - w) / 2, v = at[i][1] + (t.h - h) / 2;
                    JsonArray uv = new JsonArray();
                    for (double c : new double[]{u, v, u + w, v + h}) uv.add(Math.round(c * unit * 10000) / 10000d);
                    ((JsonObject) user[0]).add("uv", uv);
                }
            }
            for (int px = 0; px < size; px++) for (int py = 0; py < size; py++) {
                int c = image.getRGB(px, py);
                if (c == SMOKE || c == GLINT) image.setRGB(px, py, c == SMOKE ? 0x8a2a3036 : 0xa0d4e2ea);
            }
            ImageIO.write(image, "png", new File(assets, "textures/block/" + texture + ".png"));
            SIZES.put(texture, size);
            return;
        }
    }

    static String trim(double d) { return d == Math.rint(d) ? "" + (long) d : "" + d; }

    static String key(JsonObject faces) {
        JsonObject f = faces.has("north") ? faces.getAsJsonObject("north") : faces.entrySet().iterator().next().getValue().getAsJsonObject();
        JsonArray uv = f.getAsJsonArray("uv");
        return trim(uv.get(0).getAsDouble()) + "," + trim(uv.get(1).getAsDouble());
    }

    public static void main(String[] args) throws Exception {
        assets = new File(args[0], "src/main/resources/assets/switchgear");
        Path shapes = Path.of(args[0], "tools", "govde");
        Map<Path, JsonObject> models = new LinkedHashMap<>();
        List<Path> files;
        try (var walk = Files.walk(shapes)) { files = walk.filter(p -> p.toString().endsWith(".json")).sorted().toList(); }
        for (Path file : files) {
            JsonObject model = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            String id = file.getFileName().toString().replace(".json", "");
            if (!model.has("elements") || id.contains("phase_motor") || id.matches("transformer_\\d\\d\\d_.*|smps_.*|coil|grille")) continue;
            JsonObject textures = model.getAsJsonObject("textures");
            List<Part> parts = new ArrayList<>();
            JsonArray result = new JsonArray();
            for (JsonElement el : model.getAsJsonArray("elements")) {
                JsonObject e = el.getAsJsonObject(), faces = e.getAsJsonObject("faces");
                String ref = faces.entrySet().iterator().next().getValue().getAsJsonObject().get("texture").getAsString().substring(1);
                String texture = textures.get(ref).getAsString().replace("switchgear:block/", "");
                String key = key(faces);
                if (texture.equals(id)) makeRoom(id, key, e);
                result.add(e);
                Paint paint = material(id, texture, key, e);
                parts.add(new Part(e, texture, paint));
            }
            List<Part> more = new ArrayList<>();
            details(id, more);
            for (Part p : more) result.add(p.json);
            parts.addAll(more);
            JsonObject names = new JsonObject();
            for (Part p : parts) {
                for (var f : p.json.getAsJsonObject("faces").entrySet()) f.getValue().getAsJsonObject().addProperty("texture", "#" + p.texture);
                names.addProperty(p.texture, "switchgear:block/" + p.texture);
                bake(id, p);
            }
            names.add("particle", textures.get("particle"));
            model.add("textures", names);
            model.add("elements", result);
            models.put(shapes.relativize(file), model);
        }
        motors(shapes, models);
        rails(shapes, models);
        extras(shapes, models);
        for (var sheet : SHEETS.entrySet()) pack(sheet.getKey(), sheet.getValue().values());
        for (var m : models.entrySet())
            Files.writeString(assets.toPath().resolve("models").resolve(m.getKey()), new Gson().toJson(m.getValue()), StandardCharsets.UTF_8);

        Files.deleteIfExists(assets.toPath().resolve("textures/block/earth_terminal.png"));
        items(new File(args[1], "assets/electroenergetics/textures/item"));
        System.out.println(models.size() + " models, " + SHEETS.size() + " textures " + new TreeMap<>(SIZES));
    }

    // ---- flat items

    static void items(File theirs) throws Exception {
        // The cables and their spools are the heavily insulated wire of Electro Energetics (MIT) with other cores in it.
        Map<String, int[]> kinds = Map.of("two", new int[]{0x6b4329, 0x395ca1}, "three", new int[]{0x6b4329, 0x395ca1, 0xd1c62c}, "four", new int[]{0x6b4329, 0x353438, 0xa4a2a2, 0xd1c62c}, "five", new int[]{0x6b4329, 0x353438, 0xa4a2a2, 0x395ca1, 0xd1c62c});
        for (String kind : kinds.keySet()) for (String[] pair : new String[][]{{"heavily_insulated_wire", kind + "_core_cable"}, {"heavily_insulated_wire_spool", kind + "_core_cable_spool"}}) {
            int[] cores = kinds.get(kind);
            BufferedImage in = ImageIO.read(new File(theirs, pair[0] + ".png"));
            BufferedImage out = new BufferedImage(in.getWidth(), in.getHeight(), BufferedImage.TYPE_INT_ARGB);
            int n = 0;
            for (int y = 0; y < in.getHeight(); y++)
                for (int x = 0; x < in.getWidth(); x++) {
                    int c = in.getRGB(x, y), r = c >> 16 & 255, g = c >> 8 & 255;
                    boolean tip = pair[0].endsWith("spool") ? x < 5 && y < 5 : x > 8 && y < 6;
                    out.setRGB(x, y, c >>> 24 > 0 && tip && r > g * 1.35 && r > 70 ? 0xff000000 | cores[n++ % cores.length] : c);
                }
            ImageIO.write(out, "png", new File(assets, "textures/item/" + pair[1] + ".png"));
        }
        // The spool of the copper bus is that of the iron one, and its bare metal is copper.
        BufferedImage iron = ImageIO.read(new File(theirs, "iron_bus_spool.png")), bus = new BufferedImage(iron.getWidth(), iron.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < iron.getHeight(); y++)
            for (int x = 0; x < iron.getWidth(); x++) {
                int c = iron.getRGB(x, y), r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
                boolean metal = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) < 26;
                bus.setRGB(x, y, c >>> 24 > 0 && metal ? 0xff000000 | tone(COPPER, Math.min(1, (r + g + b) / 600d)) : c);
            }
        ImageIO.write(bus, "png", new File(assets, "textures/item/copper_bus_spool.png"));
        // The three phase source is the creative battery with other signs.
        File blocks = new File(theirs.getParentFile(), "block");
        BufferedImage side = ImageIO.read(new File(blocks, "creative_battery_side.png"));
        BufferedImage frame = ImageIO.read(new File(blocks, "creative_battery_positive.png"));
        BufferedImage sign = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), top = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        // "3~"
        String[] glyphs = {"###........", "..#........", "###..##...#", "..#.#..#..#", "###.#...##."};
        for (int y = 0; y < 16; y++)
            for (int x = 0; x < 16; x++) {
                int c = side.getRGB(x, y);
                // Without the plate in the middle, so that the sign is readable.
                if (x >= 5 && x <= 10 && y >= 5 && y <= 10) c = side.getRGB(x < 8 ? 2 + (x - 5) % 2 : 12 + (x - 8) % 2, y);
                int gx = x - 3, gy = y - 5;
                if (gy >= 0 && gy < 5 && gx >= 0 && gx < 11 && glyphs[gy].charAt(gx) == (char) 35) c = 0xff2e1430;
                sign.setRGB(x, y, c);
                boolean inside = x >= 2 && x < 14 && y >= 2 && y < 14;
                top.setRGB(x, y, !inside ? frame.getRGB(x, y) : (x + y) % 2 == 0 ? 0xff10101c : 0xff1c1c2c);
            }
        // Seen from above with north at the top, x grows to the right.
        int[][] studs = {{12, 5}, {8, 5}, {4, 5}, {10, 11}, {6, 11}};
        int[] rings = {0xff7a4a30, 0xff5c5c64, 0xffa4a2a2, 0xff395ca1, 0xff5f9a34};
        for (int i = 0; i < 5; i++)
            for (int dx = -2; dx < 2; dx++)
                for (int dy = -2; dy < 2; dy++) {
                    boolean middle = dx >= -1 && dx < 1 && dy >= -1 && dy < 1;
                    if (!middle && (dx == -2 || dx == 1) && (dy == -2 || dy == 1)) continue;
                    top.setRGB(studs[i][0] + dx, studs[i][1] + dy, !middle ? rings[i] : dx == -1 && dy == -1 ? 0xffe0e0e0 : dx + dy == -1 ? 0xffb4b4b4 : 0xff808080);
                }
        ImageIO.write(sign, "png", new File(assets, "textures/block/creative_three_phase_source_side.png"));
        ImageIO.write(top, "png", new File(assets, "textures/block/creative_three_phase_source_top.png"));

        Object[][] links = {{"fuse_link_63a", BLUE}, {"fuse_link_100a", ORANGE}, {"fuse_link_160a", RED}};
        for (Object[] link : links) {
            int[] band = (int[]) link[1];
            BufferedImage out = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            for (int y = 1; y < 15; y++)
                for (int x = 4; x < 12; x++) {
                    boolean blade = y < 3 || y > 12;
                    if (blade && (x < 6 || x > 9)) continue;
                    if ((y == 3 || y == 12) && (x == 4 || x == 11)) continue;
                    double t = x == 4 || x == 11 || blade && (x == 6 || x == 9) ? 0.1 : x < 7 ? 1 : x < 9 ? 0.75 : 0.5;
                    int[] ramp = blade || y < 5 || y > 10 ? COPPER : y == 7 || y == 8 ? band : WHITE;
                    out.setRGB(x, y, 0xff000000 | tone(ramp, y == 12 ? t - 0.25 : t));
                }
            ImageIO.write(out, "png", new File(assets, "textures/block/" + link[0] + ".png"));
        }
    }
}
