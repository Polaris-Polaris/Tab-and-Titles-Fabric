package tt;

import java.net.URI;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

final class Sponsor {
    static final URI URL=URI.create("https://ifdian.net/a/polaris_");
    static final String OFF="/tt sponsor off";

    static Component message(boolean zh) {
        var link=Component.literal("【"+URL+"】").withStyle(s->s.withColor(0x72DFFF)
                .withUnderlined(true).withClickEvent(new ClickEvent.OpenUrl(URL)));
        var hide=Component.literal(zh?"【永久关闭】":"[Don't show again]").withStyle(s->s
                .withColor(0xFFCC77).withClickEvent(new ClickEvent.RunCommand(OFF)));
        return Component.literal("[TAB & Titles] ").withColor(0x82EBD2)
                .append(Component.literal(zh?"如果感到本 MOD 实用，可以点击此网址进行赞助":"If you find this mod useful, you can support its creator at ").withColor(0xFFFFFF))
                .append(link)
                .append(Component.literal(zh?"。输入【"+OFF+"】可以永久关闭此提示。":" Type "+OFF+" to hide this reminder. ").withColor(0xDDDDDD))
                .append(hide);
    }

    static int set(CommandSourceStack source,boolean enabled) {
        var mod=Titles.active;
        var p=source.getPlayer();
        if(mod==null || p==null || Titles.bot(p))return 0;
        var profile=mod.profile(p);
        boolean hidden=!enabled;
        if(profile.sponsorHidden!=hidden){
            profile.sponsorHidden=hidden;
            mod.store.save(p.getUUID());
        }
        boolean zh=mod.chinese(p);
        return CommandsTT.reply(source,enabled
                ?(zh?"已恢复赞助提示，下次进服时显示。":"Sponsor reminders will resume next login.")
                :(zh?"已永久关闭赞助提示。输入 /tt sponsor on 可恢复。":"Sponsor reminders disabled. Use /tt sponsor on to restore."));
    }
}
