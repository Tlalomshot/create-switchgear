package com.switchgear.device;

import com.switchgear.Switchgear;
import com.switchgear.thermal.ThermalModel;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Base for three knife blade fuse links. Every link melts on its own and has to be replaced. */
public class FuseBaseDevice extends PanelDevice {
    private static final double MELTING_HEAT = 1.6 * 1.6;
    /** Centers of the links, L1 first. */
    private static final double[] COLUMNS = {11.2, 8, 4.8};

    public final Pole[] poles = {new Pole(2, 5), new Pole(1, 4), new Pole(0, 3)};
    private final ThermalModel[] elements = new ThermalModel[3];
    /** Rating of the inserted links, 0 if empty. */
    public final int[] links = new int[3];
    public final boolean[] blown = new boolean[3];

    public FuseBaseDevice(PanelAttachmentType type) {
        super(type, "fuse_base", BreakerDevice.NODES, new int[0], new int[0], 3);
        for (int i = 0; i < 3; i++)
            elements[i] = new ThermalModel(200, 1000);
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        for (Pole pole : poles)
            pole.connect(this, bridges, 0.001);
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        for (int i = 0; i < 3; i++) {
            poles[i].measure(this, results);
            boolean conducts = links[i] > 0 && !blown[i];
            elements[i].tick(poles[i].current(), Math.max(1, links[i]));
            if (conducts && elements[i].heat() >= MELTING_HEAT) {
                blown[i] = true;
                conducts = false;
                markChanged();
                play(CEESoundEvents.SHORT_ARC.get(), 0.7f, 1.2f);
            }
            poles[i].set(this, conducts);
        }
        sync(poles[0].rms(), poles[1].rms(), poles[2].rms());
    }

    @Override
    protected void onClick(Player player, ItemStack stack, double x, double y) {
        int column = x > 9.6 ? 0 : x > 6.4 ? 1 : 2;
        if (stack.getItem() instanceof FuseLinkItem link) {
            if (links[column] > 0 && !blown[column]) {
                message(player, "fuse.occupied", ChatFormatting.GRAY);
                return;
            }
            links[column] = link.amps;
            blown[column] = false;
            elements[column].coolDown();
            if (!player.isCreative())
                stack.shrink(1);
            play(CEESoundEvents.CONTACT_CLOSE.get(), 0.8f, 0.8f);
        } else if (stack.isEmpty() && links[column] > 0) {
            if (!blown[column])
                player.getInventory().placeItemBackInInventory(linkStack(column));
            links[column] = 0;
            blown[column] = false;
            play(CEESoundEvents.CONTACT_OPEN.get(), 0.8f, 0.8f);
        }
    }

    private ItemStack linkStack(int column) {
        return Switchgear.FUSE_LINKS.get(links[column]).toStack();
    }

    @Override
    public List<ItemStack> getDrops() {
        List<ItemStack> drops = new ArrayList<>(super.getDrops());
        for (int i = 0; i < 3; i++)
            if (links[i] > 0 && !blown[i])
                drops.add(linkStack(i));
        return drops;
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putIntArray("Links", links);
        for (int i = 0; i < 3; i++) {
            tag.putBoolean("Blown" + i, blown[i]);
            poles[i].write(tag, "Pole" + i);
            elements[i].write(tag, "Heat" + i);
        }
    }

    @Override
    protected void load(CompoundTag tag) {
        int[] saved = tag.getIntArray("Links");
        for (int i = 0; i < 3; i++) {
            links[i] = i < saved.length && Switchgear.FUSE_LINKS.containsKey(saved[i]) ? saved[i] : 0;
            blown[i] = tag.getBoolean("Blown" + i);
            poles[i].read(tag, "Pole" + i);
            elements[i].read(tag, "Heat" + i);
        }
    }

    @Override
    public void draw(PanelVisuals v) {
        for (int i = 0; i < 3; i++)
            if (links[i] > 0) {
                v.part(blown[i] ? "fuse_blown" : "fuse", COLUMNS[i], 8);
                v.text(Integer.toString(links[i]), COLUMNS[i], 8.4, 1, 0xff26282b, 1.4);
            }
    }

    @Override
    protected void describe(List<Component> tooltip) {
        for (int i = 0; i < 3; i++) {
            Component state = links[i] == 0 ? Component.translatable("switchgear.state.empty").withStyle(ChatFormatting.GOLD)
                    : blown[i] ? Component.translatable("switchgear.state.blown").withStyle(ChatFormatting.RED)
                    : Component.literal(links[i] + "A: " + number(Math.round(shown[i] * 10) / 10d) + "A").withStyle(ChatFormatting.AQUA);
            addLine(tooltip, "fuse_" + (i + 1), state);
        }
        if (blown[0] || blown[1] || blown[2])
            addHint(tooltip, "fuse_hint");
    }
}