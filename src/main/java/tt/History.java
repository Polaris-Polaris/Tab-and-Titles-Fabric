package tt;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.advancements.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.LevelResource;

/** Reconstruct only titles determined by one dated advancement. */
final class History {
    private record Rule(Config.Title title,AdvancementHolder entry) {}

    static int importFirsts(Titles mod) throws IOException {
        if (!mod.config.first) return 0;
        List<Rule> rules=new ArrayList<>();
        for (var title:mod.config.titles.values()) {
            if (!title.first || Boolean.FALSE.equals(mod.config.rarities.get(title.rarity).first())
                    || !title.parent.isEmpty() || title.conditions.size()!=1 || mod.store.firsts.containsKey(title.id)) continue;
            var condition=title.conditions.getFirst();
            if (!condition.type().equals("ADVANCEMENT") || condition.goal()!=1) continue;
            var entry=mod.server.getAdvancements().get(Identifier.parse(condition.id()));
            if (entry!=null) rules.add(new Rule(title,entry));
        }
        Path directory=mod.server.getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR);
        if (rules.isEmpty() || !Files.isDirectory(directory)) return 0;
        Map<String,Store.First> earliest=new HashMap<>();
        Set<String> uncertain=new HashSet<>();
        try (var files=Files.list(directory)) {
            for (Path file:files.filter(p -> p.getFileName().toString().matches("[a-fA-F0-9-]{36}[.]json")).toList()) {
                UUID id=UUID.fromString(file.getFileName().toString().substring(0,36));
                var player=mod.server.getPlayerList().getPlayer(id);
                if (player!=null && Titles.bot(player)) continue;
                String name=player==null ? id.toString() : player.getScoreboardName();
                var data=JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                for (Rule rule:rules) {
                    var element=data.get(rule.entry.id().toString());
                    if (element==null) continue;
                    var progress=AdvancementProgress.CODEC.parse(JsonOps.INSTANCE,element).getOrThrow();
                    progress.update(rule.entry.value().requirements());
                    if (!progress.isDone()) continue;
                    long time=completionTime(progress,rule.entry.value().requirements());
                    Config.Title t=rule.title;
                    if (time<=0 || time<t.startAt || time>=Math.min(t.endAt,t.expireAt)) continue;
                    Store.First best=earliest.get(t.id);
                    if (best==null || time<best.time()) {
                        earliest.put(t.id,new Store.First(id,name,time,"advancement"));
                        uncertain.remove(t.id);
                    } else if (time==best.time()) uncertain.add(t.id);
                }
            }
        }
        uncertain.forEach(earliest::remove);
        mod.store.firsts.putAll(earliest);
        if (!earliest.isEmpty()) mod.store.saveFirsts();
        return earliest.size();
    }

    private static long completionTime(AdvancementProgress progress,AdvancementRequirements requirements) {
        long finished=0;
        for (var group:requirements.requirements()) {
            long earliest=Long.MAX_VALUE;
            for (String key:group) {
                var criterion=progress.getCriterion(key);
                if (criterion!=null && criterion.getObtained()!=null)
                    earliest=Math.min(earliest,criterion.getObtained().toEpochMilli());
            }
            if (earliest==Long.MAX_VALUE) return 0;
            finished=Math.max(finished,earliest);
        }
        return finished;
    }
}
