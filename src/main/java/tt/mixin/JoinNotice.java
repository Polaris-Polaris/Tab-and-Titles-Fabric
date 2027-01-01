package tt.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import net.minecraft.server.players.PlayerList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import tt.Titles;

@Mixin(PlayerList.class)
abstract class JoinNotice {
    @WrapOperation(method="placeNewPlayer",at=@At(value="INVOKE",
        target="Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    private void join(PlayerList list,Component message,boolean overlay,Operation<Void> original,Connection connection,ServerPlayer p) {
        if (Titles.active==null) original.call(list,message,overlay);
        else if (Titles.active.announce(p)) original.call(list,Titles.active.message(p,"join",message),overlay);
    }
}
