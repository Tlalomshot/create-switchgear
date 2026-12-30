package com.switchgear.pendant;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachment;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.CEELang;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.switchgear.Switchgear;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/** Knows who has the control in the hand and which buttons are held, and tells its card. The item in the hand is only a picture of it. */
public class PendantBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    public enum State {
        NO_CARD, NO_POWER, READY
    }

    /** [blocks] Length of the cable from here to the hand */
    public static final double REACH = 24;
    /** [ticks] The player sends the buttons again before that. */
    private static final int HOLD = 10;

    private BlockPos card;
    private UUID holder;
    private int buttons;
    private long until;
    private boolean stop;
    private State state = State.NO_CARD;

    public PendantBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** @return the pendant that this control belongs to, or null */
    public static PendantBlockEntity of(Level level, ItemStack remote) {
        BlockPos pos = remote.get(Switchgear.PENDANT_HOME.get());
        return pos != null && level.isLoaded(pos) && level.getBlockEntity(pos) instanceof PendantBlockEntity pendant ? pendant : null;
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
    }

    public BlockPos card() {
        return card;
    }

    public UUID holder() {
        return holder;
    }

    public int buttons() {
        return buttons;
    }

    public boolean isStopped() {
        return stop;
    }

    public State state() {
        return state;
    }

    private void changed() {
        setChanged();
        sendData();
    }

    private PendantCardDevice device() {
        if (card == null || !(level instanceof ServerLevel server))
            return null;
        ElectricalPanelDevice panel = DevicesSavedData.load(server).getDevice(card, ElectricalPanelDevice.class);
        if (panel != null)
            for (PanelAttachment attachment : panel.attachments)
                if (attachment instanceof PendantCardDevice device)
                    return device;
        return null;
    }

    public void link(BlockPos panel) {
        PendantCardDevice before = device();
        if (before != null)
            before.forget(worldPosition);
        card = panel;
        changed();
    }

    // ---- in the hand

    private boolean isOwn(ItemStack stack) {
        return stack.is(Switchgear.PENDANT_REMOTE.get()) && worldPosition.equals(stack.get(Switchgear.PENDANT_HOME.get()));
    }

    private boolean has(Player player) {
        return player.getInventory().contains(this::isOwn) || isOwn(player.containerMenu.getCarried());
    }

    /** A click on the hook */
    public void use(ServerPlayer player) {
        if (holder == null) {
            take(player);
        } else if (holder.equals(player.getUUID())) {
            hangUp(player, null);
        } else {
            player.displayClientMessage(Component.translatable("switchgear.pendant.in_use").withStyle(ChatFormatting.RED), true);
        }
    }

    private void take(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        int slot = player.getMainHandItem().isEmpty() ? inventory.selected : inventory.getFreeSlot();
        if (!Inventory.isHotbarSlot(slot)) {
            player.displayClientMessage(Component.translatable("switchgear.pendant.no_hand").withStyle(ChatFormatting.RED), true);
            return;
        }
        ItemStack remote = new ItemStack(Switchgear.PENDANT_REMOTE.get());
        remote.set(Switchgear.PENDANT_HOME.get(), worldPosition);
        inventory.setItem(slot, remote);
        if (slot != inventory.selected) {
            inventory.selected = slot;
            player.connection.send(new ClientboundSetCarriedItemPacket(slot));
        }
        holder = player.getUUID();
        level.setBlockAndUpdate(worldPosition, getBlockState().setValue(PendantBlock.TAKEN, true));
        level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.7f, 0.9f);
        player.displayClientMessage(Component.translatable("switchgear.pendant.taken"), true);
        changed();
    }

    /** @param reason key of a text for the player, or null */
    private void hangUp(Player player, String reason) {
        holder = null;
        buttons = 0;
        if (player != null) {
            player.getInventory().clearOrCountMatchingItems(this::isOwn, -1, player.inventoryMenu.getCraftSlots());
            if (isOwn(player.containerMenu.getCarried()))
                player.containerMenu.setCarried(ItemStack.EMPTY);
            if (reason != null)
                player.displayClientMessage(Component.translatable("switchgear.pendant." + reason).withStyle(ChatFormatting.GOLD), true);
        }
        level.setBlockAndUpdate(worldPosition, getBlockState().setValue(PendantBlock.TAKEN, false));
        level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.7f, 0.9f);
        changed();
    }

    /** @param toggle the mushroom button, which stays pushed in until it is pushed again */
    public void press(int pressed, boolean toggle) {
        until = level.getGameTime() + HOLD;
        if (pressed != buttons) {
            level.playSound(null, sound(), Integer.bitCount(pressed) > Integer.bitCount(buttons) ? SoundEvents.STONE_BUTTON_CLICK_ON : SoundEvents.STONE_BUTTON_CLICK_OFF, SoundSource.PLAYERS, 0.4f, 1.5f);
            buttons = pressed;
            changed();
        }
        if (toggle) {
            stop = !stop;
            level.playSound(null, sound(), stop ? SoundEvents.STONE_BUTTON_CLICK_ON : SoundEvents.STONE_BUTTON_CLICK_OFF, SoundSource.PLAYERS, 0.6f, 0.8f);
            changed();
        }
    }

    private BlockPos sound() {
        Player player = holder == null ? null : level.getPlayerByUUID(holder);
        return player == null ? worldPosition : player.blockPosition();
    }

    @Override
    public void tick() {
        super.tick();
        if (level.isClientSide())
            return;
        if (holder != null) {
            Player player = level.getPlayerByUUID(holder);
            if (player == null || !player.isAlive() || !has(player))
                hangUp(player, null);
            else if (player.position().distanceTo(Vec3.atCenterOf(worldPosition)) > REACH)
                hangUp(player, "too_far");
        }
        if (buttons != 0 && level.getGameTime() > until) {
            buttons = 0;
            changed();
        }
        PendantCardDevice device = device();
        if (device != null)
            device.report(worldPosition, buttons, stop);
        State now = device == null ? State.NO_CARD : device.powered ? State.READY : State.NO_POWER;
        if (now != state) {
            state = now;
            changed();
        }
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (card != null)
            tag.putLong("Card", card.asLong());
        if (holder != null)
            tag.putUUID("Holder", holder);
        tag.putBoolean("Stop", stop);
        tag.putInt("State", state.ordinal());
        if (clientPacket)
            tag.putInt("Buttons", buttons);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        card = tag.contains("Card") ? BlockPos.of(tag.getLong("Card")) : null;
        holder = tag.hasUUID("Holder") ? tag.getUUID("Holder") : null;
        stop = tag.getBoolean("Stop");
        state = State.values()[Math.clamp(tag.getInt("State"), 0, State.values().length - 1)];
        buttons = tag.getInt("Buttons");
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        CEELang.builder().add(getBlockState().getBlock().getName()).forGoggles(tooltip);
        String text = stop ? "stopped" : state.name().toLowerCase(java.util.Locale.ROOT);
        CEELang.builder().add(Component.translatable("switchgear.pendant.state." + text).withStyle(stop ? ChatFormatting.RED : state == State.READY ? ChatFormatting.GREEN : ChatFormatting.GOLD)).forGoggles(tooltip, 1);
        return true;
    }
}