package tt.mixin;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundTabListPacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import tt.Titles;

@Mixin(ServerCommonPacketListenerImpl.class)
abstract class HudMerge {
    @ModifyVariable(method="send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V",
        at=@At("HEAD"),argsOnly=true,ordinal=0)
    private Packet<?> combineHeader(Packet<?> packet) {
        var mod=Titles.active;
        if(mod!=null && (Object)this instanceof ServerGamePacketListenerImpl handler && mod.tabEnabled()){
            if(packet instanceof ClientboundTabListPacket hud)return mod.combine(handler.getPlayer(),hud);
            if(packet instanceof net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket rows)
                return mod.forViewer(handler.getPlayer(),rows);
        }
        return packet;
    }
}
