package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.switchgear.Switchgear;
import com.switchgear.home.HomePanelKind;
import com.switchgear.rcd.RcdAttachment;
import com.switchgear.rcd.RcdType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/** After their world was saved and loaded, devices still know what is clicked on, whichever way their panel looks. */
@GameTestHolder(TestMod.FIRST)
@PrefixGameTestTemplate(false)
public class PanelFacingTests {
    private static final List<Direction> SIDES = List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST);

    private static BlockPos place(int i) {
        return new BlockPos(1 + 2 * (i % 4), 2 + 2 * (i / 4), 4);
    }

    private static RcdAttachment rcd(Kit kit, BlockPos pos) {
        return (RcdAttachment) Arrays.stream(kit.device(pos, ElectricalPanelDevice.class).attachments).filter(Objects::nonNull).findFirst().orElseThrow();
    }

    /** On a point of the front, in pixels of the model, where x grows to the left. */
    private static void click(Kit kit, BlockPos pos, Direction facing, double x, double y, ItemStack stack) {
        BlockPos abs = kit.helper.absolutePos(pos);
        Vec3 left = Vec3.atLowerCornerOf(facing.getClockWise().getNormal()), front = Vec3.atLowerCornerOf(facing.getNormal());
        Vec3 at = Vec3.atCenterOf(abs).add(left.scale(x / 16 - 0.5)).add(0, y / 16 - 0.5, 0).add(front.scale(-3 / 16d));
        Vec3 eye = at.add(front.scale(1.5));
        kit.player.setPos(eye.x, eye.y - kit.player.getEyeHeight(), eye.z);
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        kit.helper.getLevel().getBlockState(abs).useItemOn(stack, kit.helper.getLevel(), kit.player, InteractionHand.MAIN_HAND, new BlockHitResult(at, facing, abs, false));
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void clicksFitAfterLoading(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        for (int i = 0; i < 8; i++) {
            BlockState state = (i < 4 ? CEEBlocks.ELECTRICAL_PANEL.getDefaultState() : Switchgear.HOME_PANELS.get(HomePanelKind.CONSUMER_UNIT).get().defaultBlockState());
            helper.setBlock(place(i), state.setValue(ElectricalPanelBlock.FACING, SIDES.get(i % 4)));
            click(kit, place(i), SIDES.get(i % 4), 7.2, 8, Switchgear.RCDS.get(RcdType.LIFE).toStack());
        }
        DevicesSavedData devices = DevicesSavedData.load(helper.getLevel());
        helper.startSequence()
                .thenExecuteAfter(5, () -> {
                    for (int i = 0; i < 8; i++) {
                        // As if the world was saved and loaded, with what was written until now.
                        ElectricalPanelDevice old = kit.device(place(i), ElectricalPanelDevice.class);
                        CompoundTag tag = new CompoundTag();
                        old.write(tag);
                        tag.putString("Facing", "north");
                        ElectricalPanelDevice loaded = new ElectricalPanelDevice(old.level, old.pos, devices, old.type);
                        loaded.read(tag);
                        replace(devices, old, loaded);
                        helper.assertTrue(kit.device(place(i), ElectricalPanelDevice.class) == loaded, "the test could not replace the device");
                    }
                })
                .thenExecuteAfter(5, () -> {
                    for (int i = 0; i < 8; i++)
                        click(kit, place(i), SIDES.get(i % 4), 9.8, 7.5, ItemStack.EMPTY);
                })
                .thenExecuteAfter(5, () -> {
                    for (int i = 0; i < 8; i++) {
                        helper.assertTrue(rcd(kit, place(i)).panelFacing == SIDES.get(i % 4), "a panel to the " + SIDES.get(i % 4) + " thinks that it looks to the " + rcd(kit, place(i)).panelFacing);
                        helper.assertTrue(rcd(kit, place(i)).closed, "the lever does not move in a panel to the " + SIDES.get(i % 4));
                    }
                })
                .thenSucceed();
    }

    /** In whatever maps the devices are kept. */
    @SuppressWarnings("unchecked")
    private static void replace(DevicesSavedData devices, Object old, Object loaded) {
        try {
            for (var field : DevicesSavedData.class.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(field.getModifiers()))
                    continue;
                field.setAccessible(true);
                Object value = field.get(devices);
                if (value instanceof java.util.Map<?, ?> map)
                    ((java.util.Map<Object, Object>) map).replaceAll((k, v) -> v == old ? loaded : v);
                else if (value instanceof List<?>[] lists) {
                    for (List<?> one : lists)
                        if (one != null)
                            ((List<Object>) one).replaceAll(v -> v == old ? loaded : v);
                } else if (value instanceof List<?> list && list.contains(old))
                    ((List<Object>) list).replaceAll(v -> v == old ? loaded : v);
                else if (value instanceof java.util.Collection<?> set && set.remove(old))
                    ((java.util.Collection<Object>) set).add(loaded);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}