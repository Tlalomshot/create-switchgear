package com.switchgear.mixin;

import com.simibubi.create.content.contraptions.elevator.ElevatorPulleyBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** For the own pulley, which moves its car in its own way. */
@Mixin(value = ElevatorPulleyBlockEntity.class, remap = false)
public interface ElevatorPulleyAccessor {
    @Invoker("getTargetOffset")
    int switchgear$targetOffset();

    @Accessor("clientOffsetTarget")
    int switchgear$sentTarget();

    @Accessor("clientOffsetTarget")
    void switchgear$setSentTarget(int target);

    @Accessor("arrived")
    void switchgear$setArrived(boolean arrived);
}