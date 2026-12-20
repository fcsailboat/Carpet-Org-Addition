package boat.carpetorgaddition.mixin.rule;

import boat.carpetorgaddition.CarpetOrgAdditionSettings;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// 猪灵快速交易
@Mixin(PiglinAi.class)
public abstract class PiglinBrainMixin {
    @WrapOperation(method = "admireGoldItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/Brain;setMemoryWithExpiry(Lnet/minecraft/world/entity/ai/memory/MemoryModuleType;Ljava/lang/Object;J)V"))
    private static <U> void setAdmiringItem(Brain<? extends LivingEntity> instance, MemoryModuleType<U> type, U value, long timeToLive, Operation<Void> original) {
        long time = CarpetOrgAdditionSettings.CUSTOM_PIGLIN_BARTERING_TIME.value();
        original.call(instance, type, value, time == -1L ? timeToLive : time);
    }
}
