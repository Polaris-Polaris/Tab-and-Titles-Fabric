package probe.test;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(net.minecraft.server.Main.class)
class RunProbe {
 @Inject(method="main",at=@At(value="INVOKE",target="Lnet/minecraft/util/Util;startTimerHackThread()V",shift=At.Shift.AFTER))
 private static void run(CallbackInfo ci){
     if (Boolean.getBoolean("tt.runProbe")) new tt.Probe().onInitializeServer();
 }
}
