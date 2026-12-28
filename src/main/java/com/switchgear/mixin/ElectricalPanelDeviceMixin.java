package com.switchgear.mixin;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachment;
import com.george_vi.electroenergetics.devices.device.SimulatedDevice;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A panel forgets where it looks when its world is loaded, and saves "north" the next time. From then on a click on the lever of a
 * device in a panel that looks elsewhere was taken for one on its other side, for example on the TEST button.
 */
@Mixin(value = ElectricalPanelDevice.class, remap = false)
public class ElectricalPanelDeviceMixin {
    @Shadow
    public PanelAttachment[] attachments;
    @Shadow
    Direction panelFacing;
    @Unique
    private boolean switchgear$checked;

    @Inject(method = "preTick", at = @At("HEAD"), require = 0)
    private void switchgear$look(CallbackInfo ci) {
        SimulatedDevice self = (SimulatedDevice) (Object) this;
        if (switchgear$checked || !self.level.isLoaded(self.pos))
            return;
        BlockState state = self.level.getBlockState(self.pos);
        if (!(state.getBlock() instanceof ElectricalPanelBlock))
            return;
        switchgear$checked = true;
        panelFacing = state.getValue(ElectricalPanelBlock.FACING);
        for (PanelAttachment attachment : attachments)
            if (attachment != null)
                attachment.panelFacing = panelFacing;
    }
}