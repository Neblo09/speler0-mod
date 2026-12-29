package nl.neblo09.halfhp.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import nl.neblo09.halfhp.HalfHP;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Schade gaat gewoon door, alleen het leven zakt niet onder 1 (= een half hartje). */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @ModifyVariable(method = "setHealth", at = @At("HEAD"), argsOnly = true)
    private float halfhp$keepHalfHeart(float health) {
        if ((Object) this instanceof ServerPlayer player && HalfHP.PROTECTED.contains(player.getUUID())) {
            return Math.max(health, 1.0F);
        }
        return health;
    }
}
