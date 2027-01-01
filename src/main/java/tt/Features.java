package tt;

import java.util.*;
import net.minecraft.resources.Identifier;

/** Server-only preferences. Missing fields always have safe defaults. */
final class Features {
    Action actionBar=new Action();
    Boss bossBar=new Boss();
    Map<String,String> display=Map.of();
    Rank ranking=new Rank();
    Backup backup=new Backup();
    Permissions permissions=new Permissions();

    static class Action {
        String mode="off", color="#80EF99";
        int interval=20, width=10;
        String format="%title%  %bar%  %current%/%goal%  %percent%%  %state%";
        String waiting="等待新成就", waitingEn="Waiting for a new advancement";
        String filled="▰", empty="▱";
        Map<String,String> formats=Map.of();
        List<String> exclude=List.of();
        final transient Map<String,TrackingBar.Template> compiled=new HashMap<>();
    }
    static final class Boss extends Action {
        int duration=80,segments=0,threshold=80;
        Map<String,String> colors=Map.of();
        Boss(){color="rarity";format="%title%  ·  %current%/%goal%  %percent%%  %state%";}
    }
    static final class Rank {
        boolean enabled=false;
        int size=54, limit=100, refreshTicks=60;
        String row="#%rank%  %name%  ·  %score%", heading="%type%  %page%/%pages%";
        List<String> icons=List.of("gold_block","iron_block","copper_block","paper");
        List<String> colors=List.of("#FFD55C","#E0EBFF","#EE9866","#FFFFFF");
        String filler="gray_stained_glass_pane";
        List<String> boards=List.of("collection","rarity","progress");
    }
    static final class Backup {
        boolean enabled=false;
        int minutes=60, keep=24;
    }
    static final class Permissions {
        boolean enabled=false, opFallback=true;
        String prefix="tabandtitles";
    }
    void validate(){
        DisplayRules.validate(display);
        Boss b=bossBar;
        if("false".equals(b.mode))b.mode="off";
        if(!Set.of("off","changes","always","near").contains(b.mode) || b.interval<2 || b.interval>1200 ||
                b.duration<1 || b.duration>72000 || b.threshold<0 || b.threshold>100 ||
                !Set.of(0,6,10,12,20).contains(b.segments) || b.width<1 || b.width>64 ||
                b.format.isBlank() || b.formats.values().stream().anyMatch(String::isBlank) ||
                b.exclude.stream().anyMatch(Objects::isNull) || !BossProgress.valid(b.color) ||
                b.colors.values().stream().anyMatch(c->!BossProgress.valid(c)) ||
                List.of(b.filled,b.empty,b.waiting,b.waitingEn).stream().anyMatch(s->s.length()>128))
            throw new IllegalArgumentException("Invalid features.bossBar");
        Action a=actionBar;
        Rank r=ranking;
        if("false".equals(a.mode))a.mode="off"; // YAML 1.1 parses unquoted off as false.
        if(!Set.of("off","changes","always").contains(a.mode) || a.interval<2 || a.interval>1200 ||
                a.width<1 || a.width>64 || !a.color.matches("#[0-9a-fA-F]{6}") ||
                a.format.isBlank() || a.formats.values().stream().anyMatch(String::isBlank) ||
                a.exclude.stream().anyMatch(Objects::isNull) ||
                List.of(a.filled,a.empty,a.waiting,a.waitingEn).stream().anyMatch(s->s.length()>128))
            throw new IllegalArgumentException("Invalid features.actionBar");
        if((r.size!=27 && r.size!=54) || r.limit<1 || r.limit>10000 || r.refreshTicks<10 || r.refreshTicks>72000 ||
                r.row.isBlank() || r.heading.isBlank() || r.icons.size()!=4 || r.colors.size()!=4 ||
                r.colors.stream().anyMatch(s->!s.matches("#[0-9a-fA-F]{6}")) ||
                r.boards.isEmpty() || !Set.of("collection","rarity","progress").containsAll(r.boards))
            throw new IllegalArgumentException("Invalid features.ranking");
        r.icons.forEach(Identifier::parse);
        if(!r.filler.isEmpty())Identifier.parse(r.filler);
        if(backup.minutes<0 || backup.minutes>525600 || backup.keep<1 || backup.keep>10000)
            throw new IllegalArgumentException("Invalid features.backup");
        if(!permissions.prefix.matches("[a-z0-9_-]+([.][a-z0-9_-]+)*"))
            throw new IllegalArgumentException("Invalid features.permissions.prefix");
    }
}
