package tt;

import eu.pb4.placeholders.api.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

final class PlaceholderBridge {
    static void register(){
        for(String key:new String[]{"title","label","rarity","count"}){
            var id=Identifier.parse("tabandtitles:"+key);
            Placeholders.registerServer(id,(context,arg)->{
                var mod=Titles.active;
                if(mod==null || !context.hasServerPlayer())return PlaceholderResult.value(Component.empty());
                return PlaceholderResult.value(mod.compat.resolve(mod,context.serverPlayer(),key));
            });
        }
    }
}
