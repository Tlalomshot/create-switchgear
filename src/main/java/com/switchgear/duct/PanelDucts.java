package com.switchgear.duct;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.simibubi.create.AllItems;
import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.switchgear.Switchgear;
import com.switchgear.home.HomePanelBlock;
import com.switchgear.rail.PanelAim;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiPredicate;

/**
 * The ducts between the devices. They belong to the block entity like the rail, so they take no place from a device. One between
 * two panels is written down in both of them, and each of them draws its half.
 */
public class PanelDucts {
    private static final double COVER = 8.7 / 16;

    /** An edge of a panel */
    public record Place(BlockPos pos, Edge edge) {
    }

    private PanelDucts() {
    }

    public static ElectricalPanelBlockEntity panel(BlockGetter level, BlockPos pos) {
        return level.getBlockState(pos).getBlock() instanceof ElectricalPanelBlock block && !(block instanceof HomePanelBlock)
                && level.getBlockEntity(pos) instanceof ElectricalPanelBlockEntity panel ? panel : null;
    }

    /** @return the bits of {@link Edge} */
    public static int get(ElectricalPanelBlockEntity panel) {
        return panel == null || !panel.hasData(Switchgear.WIRE_DUCTS) ? 0 : panel.getData(Switchgear.WIRE_DUCTS);
    }

    public static void set(ElectricalPanelBlockEntity panel, int ducts) {
        panel.setData(Switchgear.WIRE_DUCTS, ducts);
        panel.setChanged();
        panel.sendData();
    }

    private static Direction facing(ElectricalPanelBlockEntity panel) {
        return panel.getBlockState().getValue(ElectricalPanelBlock.FACING);
    }

    /** @return the panel on the other side of an edge, or null */
    private static ElectricalPanelBlockEntity beyond(ElectricalPanelBlockEntity panel, Edge edge) {
        ElectricalPanelBlockEntity other = panel(panel.getLevel(), panel.getBlockPos().relative(edge.direction(facing(panel))));
        return other != null && facing(other) == facing(panel) ? other : null;
    }

    /** @param walled whether there is a wall between a panel and the one on its left */
    public static Duct duct(ElectricalPanelBlockEntity panel, Edge edge, BiPredicate<ElectricalPanelBlockEntity, Edge> walled) {
        ElectricalPanelBlockEntity other = beyond(panel, edge);
        boolean wide = (get(other) & edge.opposite().bit()) != 0;
        if (wide && !edge.isHigh())
            return duct(other, edge.opposite(), walled);
        if (edge.stands())
            return new Duct(panel.getBlockPos(), facing(panel), edge, wide, !wide || walled.test(panel, edge));
        // Of one between two panels, both can have walls.
        boolean low = walled.test(panel, Edge.RIGHT) || wide && walled.test(other, Edge.RIGHT), high = walled.test(panel, Edge.LEFT) || wide && walled.test(other, Edge.LEFT);
        return new Duct(panel.getBlockPos(), facing(panel), edge, wide, false, low, high);
    }
    /** @return whether there was none before */
    public static boolean put(ElectricalPanelBlockEntity panel, Edge edge) {
        ElectricalPanelBlockEntity other = beyond(panel, edge);
        boolean fresh = (get(panel) & edge.bit()) == 0 && (get(other) & edge.opposite().bit()) == 0;
        if ((get(panel) & edge.bit()) == 0)
            set(panel, get(panel) | edge.bit());
        if (other != null && (get(other) & edge.opposite().bit()) == 0)
            set(other, get(other) | edge.opposite().bit());
        return fresh;
    }

    public static void remove(ElectricalPanelBlockEntity panel, Edge edge) {
        set(panel, get(panel) & ~edge.bit() & ~edge.openBit());
        ElectricalPanelBlockEntity other = beyond(panel, edge);
        if ((get(other) & edge.opposite().bit()) != 0)
            set(other, get(other) & ~edge.opposite().bit() & ~edge.opposite().openBit());
    }

    /** Takes the cover off or puts it back. @param all of the ones that hang together with it, too */
    public static void cover(ElectricalPanelBlockEntity panel, Edge edge, boolean off, boolean all) {
        List<Place> places = new ArrayList<>(List.of(new Place(panel.getBlockPos(), edge)));
        if (all)
            places.addAll(joined(panel, edge));
        for (Place place : places) {
            ElectricalPanelBlockEntity at = panel(panel.getLevel(), place.pos);
            open(at, place.edge, off);
            ElectricalPanelBlockEntity other = beyond(at, place.edge);
            if ((get(other) & place.edge.opposite().bit()) != 0)
                open(other, place.edge.opposite(), off);
        }
    }

    private static void open(ElectricalPanelBlockEntity panel, Edge edge, boolean off) {
        int now = off ? get(panel) | edge.openBit() : get(panel) & ~edge.openBit();
        if (now != get(panel))
            set(panel, now);
    }

    /** Panels that lie next to each other and have ducts. Not more than anybody builds. */
    public static List<ElectricalPanelBlockEntity> around(ElectricalPanelBlockEntity first) {
        List<ElectricalPanelBlockEntity> found = new ArrayList<>(List.of(first));
        for (int i = 0; i < found.size() && found.size() < 1024; i++)
            for (Edge edge : Edge.values()) {
                ElectricalPanelBlockEntity next = beyond(found.get(i), edge);
                if (next != null && (get(next) & 15) != 0 && !found.contains(next))
                    found.add(next);
            }
        return found;
    }

    private static List<Place> joined(ElectricalPanelBlockEntity panel, Edge edge) {
        List<Place> places = new ArrayList<>();
        List<Duct> ducts = new ArrayList<>();
        for (ElectricalPanelBlockEntity at : around(panel))
            for (Edge side : Edge.values())
                if ((get(at) & side.bit()) != 0) {
                    places.add(new Place(at.getBlockPos(), side));
                    ducts.add(duct(at, side, (a, b) -> false));
                }
        var connected = new DuctNetwork(ducts).connected(duct(panel, edge, (a, b) -> false));
        List<Place> found = new ArrayList<>();
        for (int i = 0; i < places.size(); i++)
            if (connected.contains(ducts.get(i)))
                found.add(places.get(i));
        return found;
    }

    // ---- interaction

    /** @return what the player looks at in the plane of the covers, with x and y in the panel that is there, or null */
    private static Vec3[] aim(Level level, Player player, BlockHitResult result) {
        ElectricalPanelBlockEntity panel = panel(level, result.getBlockPos());
        if (panel == null || result.getDirection() != facing(panel))
            return null;
        Direction facing = facing(panel);
        BlockPos pos = result.getBlockPos();
        Vec3 hit = PanelAim.toModel(result.getLocation(), pos, facing), eye = PanelAim.toModel(player.getEyePosition(), pos, facing);
        Vec3 front = eye.z >= COVER || hit.z <= COVER ? hit : eye.lerp(hit, (COVER - eye.z) / (hit.z - eye.z));
        int left = (int) Math.floor(front.x), up = (int) Math.floor(front.y);
        BlockPos at = pos.relative(facing.getClockWise(), left).above(up);
        ElectricalPanelBlockEntity aimed = panel(level, at);
        // From the side, one may look past the edge of the cabinet.
        if (aimed == null || facing(aimed) != facing)
            return new Vec3[]{Vec3.atLowerCornerOf(pos), new Vec3(Math.clamp(front.x, 0, 1), Math.clamp(front.y, 0, 1), 0)};
        return new Vec3[]{Vec3.atLowerCornerOf(at), new Vec3(front.x - left, front.y - up, 0)};
    }

    private static double distance(Edge edge, Vec3 at) {
        double along = edge.stands() ? at.x : at.y;
        return edge.isHigh() ? 1 - along : along;
    }

    /** @return where a new duct goes */
    public static Place closest(Level level, Player player, BlockHitResult result) {
        Vec3[] aim = aim(level, player, result);
        if (aim == null)
            return null;
        Edge best = Edge.TOP;
        for (Edge edge : Edge.values())
            if (distance(edge, aim[1]) < distance(best, aim[1]) - 1e-6)
                best = edge;
        return new Place(BlockPos.containing(aim[0]), best);
    }

    /** @return the duct the player looks at, or null */
    public static Place aimed(Level level, Player player, BlockHitResult result) {
        Vec3[] aim = aim(level, player, result);
        if (aim == null)
            return null;
        BlockPos pos = BlockPos.containing(aim[0]);
        int ducts = get(panel(level, pos));
        for (Edge edge : new Edge[]{Edge.TOP, Edge.BOTTOM, Edge.LEFT, Edge.RIGHT})
            if ((ducts & edge.bit()) != 0 && distance(edge, aim[1]) <= Duct.ROOM)
                return new Place(pos, edge);
        return null;
    }

    /** Runs before the panel and its devices see the click. */
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        Player player = event.getEntity();
        ItemStack stack = event.getItemStack();
        boolean place = stack.is(Switchgear.WIRE_DUCT.get()), wrench = AllItems.WRENCH.isIn(stack);
        if (!place && !wrench && !(stack.isEmpty() && event.getHand() == InteractionHand.MAIN_HAND))
            return;
        Place at = place ? closest(level, player, event.getHitVec()) : aimed(level, player, event.getHitVec());
        if (at == null)
            return;
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide()));
        event.setCanceled(true);
        if (level.isClientSide())
            return;
        ElectricalPanelBlockEntity panel = panel(level, at.pos);
        if (place) {
            if ((get(panel) & at.edge.bit()) != 0) {
                AllSoundEvents.DENY.playOnServer(level, at.pos);
            } else {
                if (put(panel, at.edge) && !player.isCreative())
                    stack.shrink(1);
                level.playSound(null, at.pos, SoundEvents.NETHERITE_BLOCK_PLACE, SoundSource.BLOCKS, 0.7f, 1.6f);
            }
        } else if (wrench) {
            remove(panel, at.edge);
            if (!player.isCreative())
                player.getInventory().placeItemBackInInventory(Switchgear.WIRE_DUCT.toStack());
            IWrenchable.playRemoveSound(level, at.pos);
        } else {
            boolean off = (get(panel) & at.edge.openBit()) == 0;
            cover(panel, at.edge, off, player.isShiftKeyDown());
            AllSoundEvents.WRENCH_ROTATE.playOnServer(level, at.pos, 0.4f, off ? 1.6f : 1.2f);
        }
    }

    /** What another panel shares stays there. */
    public static void onDrops(BlockDropsEvent event) {
        if (!(event.getBlockEntity() instanceof ElectricalPanelBlockEntity panel) || get(panel) == 0 || event.getBreaker() instanceof Player player && player.isCreative())
            return;
        BlockState state = event.getState();
        int count = 0;
        for (Edge edge : Edge.values()) {
            ElectricalPanelBlockEntity other = panel(event.getLevel(), event.getPos().relative(edge.direction(state.getValue(ElectricalPanelBlock.FACING))));
            boolean shared = other != null && facing(other) == state.getValue(ElectricalPanelBlock.FACING) && (get(other) & edge.opposite().bit()) != 0;
            if ((get(panel) & edge.bit()) != 0 && !shared)
                count++;
        }
        BlockPos pos = event.getPos();
        if (count > 0)
            event.getDrops().add(new ItemEntity(Objects.requireNonNull(event.getLevel()), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, new ItemStack(Switchgear.WIRE_DUCT.get(), count)));
    }
}