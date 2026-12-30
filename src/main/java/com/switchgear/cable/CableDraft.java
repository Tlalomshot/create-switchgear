package com.switchgear.cable;

import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A cable that is being connected, core by core. The first terminal at one end belongs to the first one at the other.
 *
 * @param gland       the cable terminal of an entry or a socket, if the first end is one
 * @param first       terminals of the first end
 * @param firstCores  what they are, as an index into {@link #NAMES}
 * @param ready       whether the first end is finished
 * @param kind        what cable it is
 */
public record CableDraft(Optional<InWorldNode> gland, List<InWorldNode> first, List<Integer> firstCores, boolean ready, List<InWorldNode> second, List<Integer> secondCores, CableKind kind) {
    public static final String[] NAMES = {"L1", "L2", "L3", "N", "PE"};
    public static final int NEUTRAL = 3;
    public static final int EARTH = 4;
    public static final int FEWEST = 2;

    public static final Codec<CableDraft> CODEC = RecordCodecBuilder.create(i -> i.group(
            InWorldNode.CODEC.optionalFieldOf("gland").forGetter(CableDraft::gland),
            InWorldNode.CODEC.listOf().fieldOf("first").forGetter(CableDraft::first),
            Codec.INT.listOf().fieldOf("first_cores").forGetter(CableDraft::firstCores),
            Codec.BOOL.fieldOf("ready").forGetter(CableDraft::ready),
            InWorldNode.CODEC.listOf().fieldOf("second").forGetter(CableDraft::second),
            Codec.INT.listOf().fieldOf("second_cores").forGetter(CableDraft::secondCores),
            CableKind.CODEC.optionalFieldOf("kind", CableKind.FIVE).forGetter(CableDraft::kind)).apply(i, CableDraft::new));

    public static CableDraft start(CableKind kind) {
        return new CableDraft(Optional.empty(), List.of(), List.of(), false, List.of(), List.of(), kind);
    }

    static CableDraft from(CableKind kind, InWorldNode gland, InWorldNode[] cores) {
        List<InWorldNode> nodes = new ArrayList<>();
        List<Integer> numbers = new ArrayList<>();
        for (int i : kind.cores)
            if (cores[i] != null) {
                nodes.add(cores[i]);
                numbers.add(i);
            }
        return new CableDraft(Optional.of(gland), nodes, numbers, true, List.of(), List.of(), kind);
    }

    /** Neutral and earth have their own cores when the terminal says so. @return -1 for all others */
    static int named(Level level, InWorldNode node) {
        BlockState state = level.getBlockState(node.sourcePos());
        if (!(state.getBlock() instanceof ElectricalDeviceBlock<?> block) || !(block.getNodeLabel(level, node.sourcePos(), state, node.id()) instanceof Component label)
                || !(label.getContents() instanceof TranslatableContents text) || !text.getKey().startsWith("switchgear.node."))
            return -1;
        String name = text.getKey().substring("switchgear.node.".length());
        return name.equals("pe") ? EARTH : name.matches("(mains_|gen_|ups_)?n(_in|_out|_opt)?") ? NEUTRAL : -1;
    }

    /** @return the core that the next terminal gets, or -1 if there is none left */
    public int next() {
        List<Integer> used = ready ? secondCores : firstCores;
        if (!ready && used.size() >= kind.cores.size())
            return -1;
        return (ready ? firstCores : kind.cores).stream().filter(core -> !used.contains(core)).findFirst().orElse(-1);
    }

    public CableDraft with(InWorldNode node, int named) {
        List<Integer> used = ready ? secondCores : firstCores;
        int core = named >= 0 && !used.contains(named) && (ready ? firstCores.contains(named) : kind.fits(named)) ? named : next();
        return ready ? new CableDraft(gland, first, firstCores, true, plus(second, node), plus(secondCores, core), kind)
                : new CableDraft(gland, plus(first, node), plus(firstCores, core), false, second, secondCores, kind);
    }

    CableDraft finished() {
        return new CableDraft(gland, first, firstCores, true, second, secondCores, kind);
    }

    /** Nothing comes after the earth, and nothing after the last core of the other end. */
    boolean isEndFull() {
        List<Integer> used = ready ? secondCores : firstCores;
        return next() < 0 || (ready ? gland.isPresent() : kind == CableKind.FIVE) && used.size() >= FEWEST && used.getLast() == EARTH;
    }

    public List<InWorldNode> current() {
        return ready ? second : first;
    }

    private static <T> List<T> plus(List<T> list, T more) {
        List<T> longer = new ArrayList<>(list);
        longer.add(more);
        return List.copyOf(longer);
    }
}