package tt;

import net.minecraft.commands.CommandSourceStack;
import static net.minecraft.commands.Commands.*;

final class Access {
    static boolean admin(CommandSourceStack source,String action){
        return allowed(source,"admin."+action,true);
    }
    static boolean player(CommandSourceStack source,String action){
        return allowed(source,"player."+action,false);
    }
    static boolean resolve(Boolean permission,boolean admin,boolean op,boolean opFallback){
        return permission!=null ? permission : !admin || op && opFallback;
    }
    private static boolean allowed(CommandSourceStack source,String key,boolean admin){
        var mod=Titles.active;
        boolean vanilla=!admin || hasPermission(LEVEL_ADMINS).test(source);
        var player=source.getPlayer();
        if(mod==null || player==null || !Compatibility.luckInstalled())return vanilla;
        var cfg=mod.config.features.permissions;
        if(!cfg.enabled)return vanilla;
        Boolean value=null;
        try{value=LuckBridge.permission(player.getUUID(),cfg.prefix+"."+key);}
        catch(RuntimeException | LinkageError unavailable){
            if(!warned){warned=true;Titles.LOG.warn("LuckPerms permission check failed",unavailable);}
            if(admin)return false;
        }
        return resolve(value,admin,vanilla,cfg.opFallback);
    }
    private static boolean warned;
}
