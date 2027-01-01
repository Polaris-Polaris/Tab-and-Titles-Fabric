package tt.mixin;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import tt.Titles;

@Mixin(PlayerAdvancements.class)
abstract class AdvancementAccess {
    @Shadow private ServerPlayer player;

    @Inject(method="award",at=@At(value="INVOKE",
        target="Lnet/minecraft/advancements/AdvancementRewards;grant(Lnet/minecraft/server/level/ServerPlayer;)V"))
    private void onAward(AdvancementHolder entry,String criterion,CallbackInfoReturnable<Boolean> result) {
        if (Titles.active!=null && player!=null)
            Titles.active.advancement(player,entry.id());
    }
}
