package tt.wire;

import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.network.codec.ByteBufCodecs;

/** One bounded integer in each direction. No player id, commands or admin action on the wire. */
public final class DisplayWire {
    public static final List<String> KEYS=List.of("header","footer","tab","head","actionbar","bossbar","notices");
    public static final int QUERY=0, RESET=1;
    public static int change(int index,boolean enabled){return 2+index*2+(enabled?1:0);}
    public record Request(int code) implements CustomPacketPayload {
        public static final Type<Request> TYPE=new Type<>(Identifier.parse("tabandtitles:display_request_v1"));
        public Type<Request> type(){return TYPE;}
    }
    public record State(int bits) implements CustomPacketPayload {
        public static final Type<State> TYPE=new Type<>(Identifier.parse("tabandtitles:display_state_v1"));
        public Type<State> type(){return TYPE;}
        public boolean visible(int i){return (bits & (1<<i))!=0;}
        public boolean locked(int i){return (bits & (256<<i))!=0;}
        public boolean unavailable(int i){return (bits & (65536<<i))!=0;}
        public boolean custom(int i){return (bits & (16777216<<i))!=0;}
    }
    public static void register(){
        PayloadTypeRegistry.serverboundPlay().register(Request.TYPE,ByteBufCodecs.VAR_INT.map(Request::new,Request::code));
        PayloadTypeRegistry.clientboundPlay().register(State.TYPE,ByteBufCodecs.VAR_INT.map(State::new,State::bits));
    }
    private DisplayWire(){}
}
