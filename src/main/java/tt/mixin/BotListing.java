package tt.mixin;

import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import tt.Titles;
import net.minecraft.network.chat.Component;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

@Mixin(ClientboundPlayerInfoUpdatePacket.Entry.class)
abstract class BotListing {
    // CustomName can return early from getTabListDisplayName. Choose the final
    // row at packet construction without changing the player's global nickname.
    @WrapOperation(method="<init>(Lnet/minecraft/server/level/ServerPlayer;)V",
        at=@At(value="INVOKE",target="Lnet/minecraft/server/level/ServerPlayer;getTabListDisplayName()Lnet/minecraft/network/chat/Component;"))
    private static Component ttRow(ServerPlayer p,Operation<Component> original){
        var mod=Titles.active;
        return mod!=null && mod.tabEnabled()?mod.row(p):original.call(p);
    }

    @ModifyConstant(method="<init>(Lnet/minecraft/server/level/ServerPlayer;)V",constant=@Constant(intValue=1))
    private static int listed(int value,ServerPlayer player) {
        return Titles.active!=null && !Titles.active.listed(player) ? 0 : value;
    }
}
