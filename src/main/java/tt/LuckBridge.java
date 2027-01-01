package tt;

import java.util.UUID;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.user.User;
import net.minecraft.network.chat.Component;

final class LuckBridge {
    static Boolean permission(UUID id,String node){
        return check(LuckPermsProvider.get().getUserManager().getUser(id),node);
    }
    static Boolean check(User user,String node){
        if(user==null)return null;
        return switch(user.getCachedData().getPermissionData().checkPermission(node)){
            case TRUE -> Boolean.TRUE;
            case FALSE -> Boolean.FALSE;
            case UNDEFINED -> null;
        };
    }
    static Compatibility.Meta read(UUID id){
        // Observe the existing online cache only. Never load a user or grant permissions.
        try{return from(LuckPermsProvider.get().getUserManager().getUser(id));}
        catch(IllegalStateException notReady){return Compatibility.Meta.EMPTY;}
    }
    static Compatibility.Meta from(User user){
        if(user==null)return Compatibility.Meta.EMPTY;
        var data=user.getCachedData().getMetaData();
        return new Compatibility.Meta(Component.literal(user.getPrimaryGroup()),text(data.getPrefix()),text(data.getSuffix()));
    }
    private static Component text(String s){
        return s==null?Component.empty():tt.legacy.Text.of(s.replace('§','&'));
    }
}
