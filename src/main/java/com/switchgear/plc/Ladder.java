package com.switchgear.plc;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A program as a ladder diagram. The text stays the program itself: every line of it is a rung, the comments above it belong to it,
 * and a rung that nobody changes keeps its line exactly as it was written.
 */
public final class Ladder {
    public static final int NAME_LENGTH = 24;
    public static final int TITLE_LENGTH = 40;
    /** More contacts than that in one line stay text. */
    private static final int MAX_CONTACTS = 48;
    private static final Pattern NAME = Pattern.compile("\\b([IQMTCH][1-9])\\s*:\\s*([^,;]*)");
    private static final Pattern NAME_LINE = Pattern.compile("\\s*#\\s*[IQMTCH][1-9]\\s*:.*");

    public sealed interface Node permits Contact, Parallel {
    }

    public static final class Contact implements Node {
        /** One of I, Q, M, T, C and H. */
        public char group;
        public int number;
        public boolean negated;
        /** R for a rising edge, F for a falling one, otherwise 0. */
        public char edge;

        public Contact(char group, int number) {
            this.group = group;
            this.number = number;
        }

        public String address() {
            return "" + group + number;
        }
    }

    /** One after the other. Without any it is just a wire. */
    public static final class Series {
        public final List<Node> parts = new ArrayList<>();
    }

    public static final class Parallel implements Node {
        public final List<Series> branches = new ArrayList<>();
    }

    public enum Output {
        COIL, TON, TOF, TP, CTU;

        public boolean isTimer() {
            return this == TON || this == TOF || this == TP;
        }
    }

    public static final class Rung {
        /** Comments and empty lines above it. */
        final List<String> head = new ArrayList<>();
        /** The line as it was written, until the rung is changed. */
        private String raw;
        /** The comment behind it. */
        private String suffix = "";
        public Output output = Output.COIL;
        public char group = 'Q';
        public int number = 1;
        /** Null if it can only be shown as text. */
        public Series logic;
        /** Of a counter. */
        public Series reset;
        /** Seconds or items. */
        public double limit = 1;

        public String address() {
            return "" + group + number;
        }

        public boolean isText() {
            return logic == null;
        }

        /** Has to be called after every change. */
        public void changed() {
            raw = null;
        }

        /** The first comment that does not only name an address. */
        public String title() {
            for (String line : head)
                if (isTitle(line))
                    return line.substring(line.indexOf('#') + 1).strip();
            return "";
        }

        private static boolean isTitle(String line) {
            return line.contains("#") && !NAME_LINE.matcher(line).matches();
        }

        public void setTitle(String title) {
            title = clean(title);
            for (int i = 0; i < head.size(); i++)
                if (isTitle(head.get(i))) {
                    if (title.isEmpty())
                        head.remove(i);
                    else
                        head.set(i, "# " + title);
                    return;
                }
            if (!title.isEmpty())
                head.add("# " + title);
        }

        /** The line of the program. */
        public String line(Words words) {
            if (raw != null)
                return raw;
            String value = switch (output) {
                case COIL -> write(logic, words);
                case CTU -> "CTU(" + write(logic, words) + ", " + write(reset, words) + ", " + (long) limit + ")";
                default -> output + "(" + write(logic, words) + ", " + number(limit) + ")";
            };
            return address() + " = " + value + suffix;
        }
    }

    /** The operators as they are written. */
    public record Words(String and, String or, String not) {
        public static final Words ENGLISH = new Words("AND", "OR", "NOT");
    }

    public final List<Rung> rungs = new ArrayList<>();
    /** Everything below the last rung. */
    private final List<String> tail = new ArrayList<>();

    private Ladder() {
    }

    // Text to ladder.

    /** Thrown for what has no place in a ladder. */
    private static final class NoLadder extends Exception {
        NoLadder() {
            super(null, null, false, false);
        }
    }

    public static Ladder read(String source) {
        Ladder ladder = new Ladder();
        List<String> head = new ArrayList<>();
        for (String line : source.split("\n", -1)) {
            String code = PlcProgram.normalize(line);
            if (code.isEmpty()) {
                head.add(line);
                continue;
            }
            Rung rung = new Rung();
            rung.head.addAll(head);
            head.clear();
            rung.raw = line;
            int comment = line.indexOf('#');
            rung.suffix = comment < 0 ? "" : "  " + line.substring(comment);
            try {
                PlcProgram.compile(code);
                new Reader(code).read(rung);
            } catch (PlcException | NoLadder e) {
                rung.logic = null;
            }
            ladder.rungs.add(rung);
        }
        ladder.tail.addAll(head);
        return ladder;
    }

    /** What a line says, before the negations have been moved to the contacts. */
    private record Term(char kind, Term a, Term b, char group, int number) {
        Term(char kind, Term a, Term b) {
            this(kind, a, b, ' ', 0);
        }
    }

    /** Only gets lines that the program has accepted. */
    private static final class Reader {
        private final List<String> tokens = new ArrayList<>();
        private int position;
        private int contacts;

        Reader(String code) {
            Matcher matcher = PlcProgram.TOKEN.matcher(code);
            while (matcher.find())
                tokens.add(matcher.group(1));
        }

        void read(Rung rung) throws NoLadder {
            String target = tokens.get(position++);
            rung.group = target.charAt(0);
            rung.number = target.charAt(1) - '0';
            position++; // =
            if (rung.group != 'T' && rung.group != 'C') {
                rung.logic = build(or(), false);
                return;
            }
            rung.output = Output.valueOf(tokens.get(position++));
            position++; // (
            Series logic = build(or(), false);
            position++; // ,
            if (rung.output == Output.CTU) {
                rung.reset = build(or(), false);
                position++; // ,
            }
            rung.limit = Double.parseDouble(tokens.get(position));
            rung.logic = logic;
        }

        private boolean accept(String... names) {
            for (String name : names)
                if (position < tokens.size() && tokens.get(position).equals(name)) {
                    position++;
                    return true;
                }
            return false;
        }

        private Term or() {
            Term left = xor();
            while (accept("OR", "VEYA", "|"))
                left = new Term('|', left, xor());
            return left;
        }

        private Term xor() {
            Term left = and();
            while (accept("XOR", "^"))
                left = new Term('^', left, and());
            return left;
        }

        private Term and() {
            Term left = unary();
            while (accept("AND", "VE", "&"))
                left = new Term('&', left, unary());
            return left;
        }

        private Term unary() {
            if (accept("NOT", "DEGIL", "!"))
                return new Term('!', unary(), null);
            String token = tokens.get(position++);
            switch (token) {
                case "(" -> {
                    Term value = or();
                    position++;
                    return value;
                }
                case "0", "1" -> {
                    return new Term(token.charAt(0), null, null);
                }
                case "RISE", "FALL" -> {
                    position++;
                    Term value = or();
                    position++;
                    return new Term(token.charAt(0), value, null);
                }
                default -> {
                    return new Term('v', null, null, token.charAt(0), token.charAt(1) - '0');
                }
            }
        }

        private Series build(Term term, boolean negated) throws NoLadder {
            Series out = new Series();
            switch (term.kind) {
                case 'v' -> out.parts.add(contact(term, negated));
                case 'R', 'F' -> {
                    if (term.a.kind != 'v')
                        throw new NoLadder();
                    Contact contact = contact(term.a, negated);
                    contact.edge = term.kind;
                    out.parts.add(contact);
                }
                case '0', '1' -> {
                    if (term.kind == '1' == negated)
                        throw new NoLadder();
                }
                case '!' -> {
                    return build(term.a, !negated);
                }
                case '^' -> {
                    Series both = series(build(term.a, false), build(term.b, !negated));
                    return parallel(both, series(build(term.a, true), build(term.b, negated)));
                }
                default -> {
                    Series a = build(term.a, negated);
                    Series b = build(term.b, negated);
                    return term.kind == '&' != negated ? series(a, b) : parallel(a, b);
                }
            }
            return out;
        }

        private Contact contact(Term term, boolean negated) throws NoLadder {
            if (++contacts > MAX_CONTACTS)
                throw new NoLadder();
            Contact contact = new Contact(term.group, term.number);
            contact.negated = negated;
            return contact;
        }

        private static Series series(Series a, Series b) {
            a.parts.addAll(b.parts);
            return a;
        }

        private static Series parallel(Series a, Series b) {
            Parallel parallel = new Parallel();
            for (Series side : List.of(a, b))
                if (side.parts.size() == 1 && side.parts.getFirst() instanceof Parallel inner)
                    parallel.branches.addAll(inner.branches);
                else
                    parallel.branches.add(side);
            Series out = new Series();
            out.parts.add(parallel);
            return out;
        }
    }

    // Ladder to text.

    public String text(Words words) {
        List<String> lines = new ArrayList<>();
        for (Rung rung : rungs) {
            lines.addAll(rung.head);
            lines.add(rung.line(words));
        }
        lines.addAll(tail);
        return String.join("\n", lines);
    }

    private static String write(Series series, Words words) {
        if (series.parts.isEmpty())
            return "1";
        List<String> parts = new ArrayList<>();
        for (Node node : series.parts)
            if (node instanceof Contact contact) {
                String value = contact.edge == 'R' ? "RISE(" + contact.address() + ")" : contact.edge == 'F' ? "FALL(" + contact.address() + ")" : contact.address();
                parts.add(contact.negated ? words.not + " " + value : value);
            } else {
                List<String> branches = new ArrayList<>();
                for (Series branch : ((Parallel) node).branches)
                    branches.add(branch.parts.size() > 1 ? "(" + write(branch, words) + ")" : write(branch, words));
                String text = String.join(" " + words.or + " ", branches);
                parts.add(series.parts.size() > 1 ? "(" + text + ")" : text);
            }
        return String.join(" " + words.and + " ", parts);
    }

    /** Without needless zeros. */
    public static String number(double value) {
        BigDecimal number = BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros();
        return (number.scale() < 0 ? number.setScale(0) : number).toPlainString();
    }

    private static String clean(String text) {
        return text.replace("\n", " ").replace("#", "").strip();
    }

    // Names, which are comments like "# I1: START, I2: STOP".

    /** Goes through all comments. The function returns what to write instead. */
    private void comments(java.util.function.UnaryOperator<String> change) {
        for (Rung rung : rungs) {
            comments(rung.head, change);
            int comment = rung.suffix.indexOf('#');
            if (comment >= 0) {
                String now = change.apply(rung.suffix);
                if (!now.equals(rung.suffix)) {
                    if (rung.raw != null)
                        rung.raw = rung.raw.substring(0, rung.raw.indexOf('#')).stripTrailing() + now;
                    rung.suffix = now;
                }
            }
        }
        comments(tail, change);
    }

    private static void comments(List<String> lines, java.util.function.UnaryOperator<String> change) {
        for (int i = lines.size() - 1; i >= 0; i--)
            if (lines.get(i).contains("#")) {
                String now = change.apply(lines.get(i));
                if (now.equals(lines.get(i)))
                    continue;
                if (now.strip().equals("#"))
                    lines.remove(i);
                else
                    lines.set(i, now);
            }
    }

    /** @return an empty text if it has none */
    public String name(String address) {
        String[] name = {""};
        comments(line -> {
            Matcher matcher = NAME.matcher(line);
            while (matcher.find())
                if (matcher.group(1).equals(address))
                    name[0] = matcher.group(2).strip();
            return line;
        });
        return name[0];
    }

    /** Puts all of them into a map. */
    public void names(java.util.Map<String, String> out) {
        comments(line -> {
            Matcher matcher = NAME.matcher(line);
            while (matcher.find())
                out.put(matcher.group(1), matcher.group(2).strip());
            return line;
        });
    }

    public void setName(String address, String text) {
        String name = clean(text.replaceAll("[,;:]", " "));
        boolean[] found = {false};
        comments(line -> {
            Matcher matcher = Pattern.compile("\\b" + address + "\\s*:\\s*[^,;]*([,;]\\s*)?").matcher(line);
            if (!matcher.find())
                return line;
            found[0] = true;
            String before = line.substring(0, matcher.start());
            String after = line.substring(matcher.end());
            if (!name.isEmpty())
                return before + address + ": " + name + (matcher.group(1) != null ? matcher.group(1) : "") + after;
            return (before + after).replaceAll("[,;]?\\s*$", "");
        });
        if (found[0] || name.isEmpty() || rungs.isEmpty())
            return;
        List<String> head = rungs.getFirst().head;
        int at = 0;
        for (int i = 0; i < head.size(); i++)
            if (NAME_LINE.matcher(head.get(i)).matches())
                at = i + 1;
        head.add(at, "# " + address + ": " + name);
    }

    // Changes.

    public static void forEach(Series series, Consumer<Contact> action) {
        if (series != null)
            for (Node node : series.parts)
                if (node instanceof Contact contact)
                    action.accept(contact);
                else
                    ((Parallel) node).branches.forEach(branch -> forEach(branch, action));
    }

    private boolean isUsed(char group, int number) {
        boolean[] used = {false};
        for (Rung rung : rungs) {
            used[0] |= !rung.isText() && rung.group == group && rung.number == number;
            for (Series side : new Series[]{rung.logic, rung.reset})
                forEach(side, contact -> used[0] |= contact.group == group && contact.number == number);
        }
        return used[0];
    }

    /** @return the first one that the program does not use yet, or 1 */
    public int unused(char group) {
        for (int i = 1; i <= PlcProgram.size(group); i++)
            if (!isUsed(group, i))
                return i;
        return 1;
    }

    /** An output that more than one rung writes: only the last one counts. Null if there is none. */
    public String doubleOutput() {
        List<String> seen = new ArrayList<>();
        for (Rung rung : rungs)
            if (!rung.isText()) {
                if (seen.contains(rung.address()))
                    return rung.address();
                seen.add(rung.address());
            }
        return null;
    }

    /** A new rung with one contact, so that it does nothing by itself. */
    public Rung add(Output output) {
        Rung rung = new Rung();
        rung.logic = new Series();
        rung.logic.parts.add(new Contact('I', unused('I')));
        rungs.add(rung);
        rung.number = unusedOutput(rung, 'Q');
        setOutput(rung, output);
        // What was below the last one, but not the end of the text, now belongs to it.
        while (!tail.isEmpty() && tail.stream().anyMatch(line -> line.contains("#")))
            rung.head.add(tail.removeFirst());
        return rung;
    }

    public void setOutput(Rung rung, Output output) {
        char group = output == Output.COIL ? 'Q' : output == Output.CTU ? 'C' : 'T';
        if (rung.output == output)
            return;
        if (rung.group != group) {
            rung.group = group;
            rung.number = unusedOutput(rung, group);
            rung.limit = output == Output.CTU ? 5 : 3;
        }
        rung.output = output;
        if (output != Output.CTU)
            rung.reset = null;
        else if (rung.reset == null) {
            rung.reset = new Series();
            rung.reset.parts.add(new Contact('I', unused('I')));
        }
        rung.changed();
    }

    private int unusedOutput(Rung rung, char group) {
        for (int i = 1; i <= PlcProgram.size(group); i++) {
            int number = i;
            if (rungs.stream().noneMatch(other -> other != rung && !other.isText() && other.group == group && other.number == number))
                return i;
        }
        return 1;
    }

    private record Step(Series series, int index) {
    }

    /** The way from the start of a rung to a contact, or null. */
    private static List<Step> path(Series series, Contact contact) {
        if (series == null)
            return null;
        for (int i = 0; i < series.parts.size(); i++) {
            Node node = series.parts.get(i);
            if (node == contact)
                return new ArrayList<>(List.of(new Step(series, i)));
            if (node instanceof Parallel parallel)
                for (Series branch : parallel.branches) {
                    List<Step> path = path(branch, contact);
                    if (path != null) {
                        path.addFirst(new Step(series, i));
                        return path;
                    }
                }
        }
        return null;
    }

    private static List<Step> path(Rung rung, Contact contact) {
        List<Step> path = path(rung.logic, contact);
        return path != null ? path : path(rung.reset, contact);
    }

    /** Puts a contact next to another one. */
    public static void insert(Rung rung, Contact at, boolean after, Contact contact) {
        Step step = path(rung, at).getLast();
        step.series.parts.add(step.index + (after ? 1 : 0), contact);
        rung.changed();
    }

    /** Puts a contact around everything between two others, in parallel to it. @return false if they are not in one row */
    public static boolean branch(Rung rung, Contact from, Contact to, Contact contact) {
        List<Step> a = path(rung, from);
        List<Step> b = path(rung, to);
        if (a == null || b == null || a.getFirst().series != b.getFirst().series)
            return false;
        int depth = 0;
        while (depth + 1 < Math.min(a.size(), b.size()) && a.get(depth + 1).series == b.get(depth + 1).series)
            depth++;
        Series series = a.get(depth).series;
        int first = Math.min(a.get(depth).index, b.get(depth).index);
        int last = Math.max(a.get(depth).index, b.get(depth).index);
        Series branch = new Series();
        branch.parts.add(contact);
        rung.changed();
        if (first == last && series.parts.get(first) instanceof Parallel parallel) {
            parallel.branches.add(branch);
            return true;
        }
        // A whole branch gets a sister instead of a branch of its own.
        if (depth > 0 && first == 0 && last == series.parts.size() - 1) {
            Step above = a.get(depth - 1);
            List<Series> branches = ((Parallel) above.series.parts.get(above.index)).branches;
            branches.add(branches.indexOf(series) + 1, branch);
            return true;
        }
        Parallel parallel = new Parallel();
        Series inner = new Series();
        List<Node> range = series.parts.subList(first, last + 1);
        inner.parts.addAll(range);
        range.clear();
        parallel.branches.add(inner);
        parallel.branches.add(branch);
        series.parts.add(first, parallel);
        return true;
    }

    public static void remove(Rung rung, Contact contact) {
        List<Step> path = path(rung, contact);
        Step step = path.getLast();
        step.series.parts.remove(step.index);
        rung.changed();
        // An empty branch would be a wire around the others.
        for (int i = path.size() - 1; i > 0 && path.get(i).series.parts.isEmpty(); i--) {
            Step above = path.get(i - 1);
            Series empty = path.get(i).series;
            Parallel parallel = (Parallel) above.series.parts.get(above.index);
            parallel.branches.removeIf(branch -> branch == empty);
            if (parallel.branches.size() == 1) {
                above.series.parts.remove(above.index);
                above.series.parts.addAll(above.index, parallel.branches.getFirst().parts);
            } else if (parallel.branches.isEmpty())
                above.series.parts.remove(above.index);
        }
    }

    /** Its names stay, because others may use the same addresses. */
    public void remove(Rung rung) {
        int index = rungs.indexOf(rung);
        rungs.remove(index);
        List<String> names = rung.head.stream().filter(line -> NAME_LINE.matcher(line).matches()).toList();
        if (index < rungs.size())
            rungs.get(index).head.addAll(0, names);
        else
            tail.addAll(0, names);
    }

    public void move(Rung rung, int by) {
        int index = rungs.indexOf(rung);
        int to = index + by;
        if (to < 0 || to >= rungs.size())
            return;
        rungs.remove(index);
        rungs.add(to, rung);
    }
}
