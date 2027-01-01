package tt;

import eu.pb4.placeholders.api.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

final class BridgeChecks {
    static void verify(Titles mod,ServerPlayer p)throws Exception{
        var ctx=ServerPlaceholderContext.of(p);
        for(String key:new String[]{"title","label","rarity","count"}){
            var result=Placeholders.parseServerPlaceholder(Identifier.parse("tabandtitles:"+key),null,ctx);
            String value=result.component().getString();
            Probe.expect(result.isValid() && switch(key){
                case "count" -> value.equals("1");
                case "rarity" -> !value.isEmpty();
                default -> value.contains("Rapid");
            },"placeholder "+key);
        }
        if(net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("styledchat")){
            mod.config.styledChatOwnsMessages=true;
            var original=Component.literal("StressTT");
            Probe.expect(mod.message(p,"chat",original)==original,"external chat bypasses TT decoration");
            var data=Class.forName("eu.pb4.styledchat.config.data.ChatStyleData");
            Object style=data.getMethod("createDefault").invoke(null);
            data.getField("displayName").set(style,"%tabandtitles:title%${default}");
            var renderer=Class.forName("eu.pb4.styledchat.config.ChatStyle");
            Object format=renderer.getConstructor(data).newInstance(style);
            String shown=((Component)renderer.getMethod("getDisplayName",ServerPlayer.class,Component.class)
                .invoke(format,p,original)).getString();
            Probe.expect(shown.contains("Rapid")&&shown.indexOf("Rapid")==shown.lastIndexOf("Rapid")&&shown.endsWith("StressTT"),"Styled Chat renders title once");
            mod.config.styledChatOwnsMessages=false;
        }
    }
}
