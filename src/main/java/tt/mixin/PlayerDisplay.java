package tt.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import net.minecraft.network.chat.*;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import tt.Titles;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class PlayerDisplay {
    @ModifyExpressionValue(method="broadcastChatMessage",at=@At(value="INVOKE",
        target="Lnet/minecraft/network/chat/ChatType;bind(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/network/chat/ChatType$Bound;"))
    private ChatType.Bound chatName(ChatType.Bound bound) {
        if (Titles.active==null) return bound;
        var player=((ServerGamePacketListenerImpl)(Object)this).getPlayer();
        return new ChatType.Bound(bound.chatType(),Titles.active.message(player,"chat",bound.name()),bound.targetName());
    }

    @WrapOperation(method="removePlayerFromWorld",at=@At(value="INVOKE",
        target="Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    private void leave(PlayerList list,Component message,boolean overlay,Operation<Void> original) {
        var player=((ServerGamePacketListenerImpl)(Object)this).getPlayer();
        if (Titles.active==null) original.call(list,message,overlay);
        else if (Titles.active.announce(player)) original.call(list,Titles.active.message(player,"leave",message),overlay);
    }
}

