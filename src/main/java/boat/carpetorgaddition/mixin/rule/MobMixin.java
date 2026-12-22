package boat.carpetorgaddition.mixin.rule;

import boat.carpetorgaddition.CarpetOrgAdditionSettings;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
public class MobMixin {
    @Inject(method = "asValidTarget", at = @At("HEAD"), cancellable = true)
    private void asValidTarget(LivingEntity target, CallbackInfoReturnable<LivingEntity> cir) {
        if (CarpetOrgAdditionSettings.TRUE_PEACEFUL_MODE.value() && target instanceof Player) {
            cir.setReturnValue(null);
        }
    }
}
