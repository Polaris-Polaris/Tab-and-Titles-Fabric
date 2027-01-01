package tt.mixin;
import tt.Titles;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(value=ServerPlayer.class, priority=1100)
abstract class PlayerHooks {
    // CustomName hides the vanilla name tag and draws its own text display.
    // Decorate that renderer only, leaving persistent nicknames and chat untouched.
    @org.spongepowered.asm.mixin.Dynamic
    @Inject(method="customName$computePlayerNameForDisplay()Lnet/minecraft/network/chat/Component;",
        at=@At("RETURN"),cancellable=true,require=0,remap=false)
    private void ttBotLine(CallbackInfoReturnable<Component> result) {
        var mod=Titles.active;
        var p=(ServerPlayer)(Object)this;
        if(mod!=null && Titles.bot(p))result.setReturnValue(mod.botLine(p,result.getReturnValue()));
    }

    @Inject(method="getTabListOrder", at=@At("RETURN"), cancellable=true)
    private void order(CallbackInfoReturnable<Integer> result) {
        if (Titles.active != null && Titles.active.tabEnabled())
            result.setReturnValue(Titles.active.order.getOrDefault(((ServerPlayer)(Object)this).getUUID(),0));
    }
    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method="die", at=@At(value="INVOKE",
        target="Lnet/minecraft/world/damagesource/CombatTracker;getDeathMessage()Lnet/minecraft/network/chat/Component;"))
    private Component deathMessage(Component original) {
        return Titles.active==null ? original : Titles.active.message((ServerPlayer)(Object)this,"death",original);
    }

    @Inject(method="die", at=@At("HEAD"))
    private void death(DamageSource source, CallbackInfo ci) {
        if (Titles.active != null) Titles.active.event((ServerPlayer)(Object)this,"DEATH:"+source.getMsgId());
    }
}

