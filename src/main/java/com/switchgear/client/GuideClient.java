package com.switchgear.client;

import com.george_vi.electroenergetics.client.WireRenderer;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.switchgear.guide.Guide;
import com.switchgear.guide.GuideItem;
import com.switchgear.guide.GuidePayload;
import com.switchgear.guide.GuideScheme;
import com.switchgear.guide.GuideState;
import net.createmod.catnip.data.Pair;
import net.createmod.catnip.outliner.Outliner;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** What a guide in one of the hands shows: marks on the terminals, and a line of text. */
public class GuideClient {
    private static final int INTERVAL = 4;
    private static Guide.Next next;
    private static GuideState shown;
    private static int ticks;

    public static void open(ItemStack stack) {
        GuideState state = GuideState.of(stack);
        Minecraft.getInstance().setScreen(new Choice(state == null ? null : state.circuit()));
    }

    /** What is shown now, or null. */
    public static Guide.Next shown() {
        return next;
    }

    private static ItemStack guide(Minecraft mc) {
        ItemStack main = mc.player.getMainHandItem();
        return main.getItem() instanceof GuideItem ? main : mc.player.getOffhandItem();
    }

    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        GuideState state = mc.level == null || mc.player == null ? null : guide(mc).getItem() instanceof GuideItem ? GuideState.of(guide(mc)) : null;
        if (state == null) {
            next = null;
            shown = null;
            return;
        }
        ticks++;
        if (!state.equals(shown) || ticks % INTERVAL == 0) {
            shown = state;
            next = Guide.next(mc.level, state, WireRenderer.getAllConnections().stream().map(Pair::getFirst).toList());
        }
        boolean bright = ticks / 6 % 2 == 0;
        for (int i = 0; i < state.targets().size() && next.kind() == Guide.Kind.PICK; i++)
            mark(mc, "part" + i, box(mc, state.targets().get(i)), 0x5ad16a, 1 / 48f);
        if (next.from() != null) {
            int color = next.kind() == Guide.Kind.WRONG ? bright ? 0xff4040 : 0x902020 : bright ? 0xffe040 : 0xd08020;
            Vec3 from = position(mc, next.from()), to = position(mc, next.to());
            if (from != null && to != null) {
                mark(mc, "from", around(from, bright), color, 1 / 40f);
                mark(mc, "to", around(to, bright), color, 1 / 40f);
                Outliner.getInstance().showLine("switchgear_guide_line", from, to).colored(color).lineWidth(1 / 64f);
            }
        }
        if (mc.screen == null)
            mc.gui.setOverlayMessage(text(state, next), false);
    }

    private static void mark(Minecraft mc, String key, AABB box, int color, float width) {
        if (box != null)
            Outliner.getInstance().showAABB("switchgear_guide_" + key, box).colored(color).lineWidth(width).disableLineNormals();
    }

    private static AABB around(Vec3 at, boolean bright) {
        double size = bright ? 3 / 16d : 2.4 / 16d;
        return AABB.ofSize(at, size, size, size);
    }

    private static AABB box(Minecraft mc, GuideState.Target target) {
        BlockState state = mc.level.getBlockState(target.pos());
        if (target.slot() < 0) {
            var shape = state.getShape(mc.level, target.pos());
            return shape.isEmpty() ? null : shape.bounds().move(target.pos());
        }
        return new AABB(target.pos()).deflate(0.06);
    }

    /** Where the terminal is clicked. */
    private static Vec3 position(Minecraft mc, InWorldNode node) {
        BlockState state = mc.level.getBlockState(node.sourcePos());
        Vec3 at = state.getBlock() instanceof ElectricalDeviceBlock<?> block ? block.getNodePositions(mc.level, node.sourcePos(), state).get(node.id()) : null;
        return at == null ? null : at.add(Vec3.atLowerCornerOf(node.sourcePos()));
    }

    static MutableComponent text(GuideState state, Guide.Next next) {
        GuideScheme scheme = state.circuit();
        return switch (next.kind()) {
            case PICK -> Component.translatable("switchgear.guide.pick", next.done() + 1, next.all(), scheme.parts.get(next.part()).label()).withStyle(ChatFormatting.YELLOW);
            case WIRE -> Component.translatable("switchgear.guide.wire", next.done() + 1, next.all(), next.fromName(), next.toName(),
                    Component.translatable("switchgear.guide." + (next.power() ? "power" : "control")).withStyle(ChatFormatting.GRAY)).withStyle(ChatFormatting.YELLOW);
            case WRONG -> Component.translatable("switchgear.guide.wrong", next.fromName(), next.toName()).withStyle(ChatFormatting.RED);
            case MISSING -> Component.translatable(scheme == GuideScheme.SLIP_RING_SPEED && scheme.parts.get(next.part()).name().equals("M") ? "switchgear.guide.no_encoder" : "switchgear.guide.missing",
                    scheme.parts.get(next.part()).label()).withStyle(ChatFormatting.RED);
            case DONE -> Component.translatable("switchgear.guide.done", scheme.note()).withStyle(ChatFormatting.GREEN);
        };
    }

    /** All circuits, with their parts as tooltips. */
    public static class Choice extends Screen {
        private final GuideScheme before;

        Choice(GuideScheme before) {
            super(Component.translatable("switchgear.guide.title"));
            this.before = before;
        }

        @Override
        protected void init() {
            GuideScheme[] all = GuideScheme.values();
            int rows = (all.length + 1) / 2, wide = Math.min(200, width / 2 - 12), top = Math.max(30, height / 2 - rows * 12);
            for (GuideScheme scheme : all) {
                int i = scheme.ordinal();
                MutableComponent parts = Component.translatable("switchgear.guide.parts").withStyle(ChatFormatting.GOLD);
                for (GuideScheme.Part part : scheme.parts)
                    parts.append("\n").append(Component.literal("- ").append(part.label()).withStyle(ChatFormatting.WHITE));
                MutableComponent label = scheme.title().copy();
                addRenderableWidget(Button.builder(scheme == before ? label.withStyle(ChatFormatting.YELLOW) : label, button -> {
                    PacketDistributor.sendToServer(new GuidePayload(i));
                    onClose();
                }).bounds(width / 2 + (i % 2 == 0 ? -wide - 4 : 4), top + i / 2 * 24, wide, 20).tooltip(Tooltip.create(parts)).build());
            }
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
            super.render(graphics, mouseX, mouseY, partialTicks);
            graphics.drawCenteredString(font, title, width / 2, Math.max(12, height / 2 - (GuideScheme.values().length + 1) / 2 * 12 - 18), 0xfbdc7d);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
