package tt.legacy;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.ServerStatsCounter;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;

import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.entity.EntityType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 从原版统计里折算进度值（不自己累计，历史数据天然带着）。 */
public final class StatsReader {

    private static final Map<UUID, long[]> CACHE = new HashMap<>();   // [stamp, miner, harvest, builder, lumber, bow, mobs, villagers, walk, play]
    private static final long TTL = java.util.concurrent.TimeUnit.SECONDS.toNanos(3);

    private StatsReader() {}

    public static long value(ServerPlayer player, String stat) {
        long[] v = snapshot(player);
        if (v == null) return 0;
        switch (stat == null ? "" : stat) {
            case "MINE_BLOCK": return v[1];
            case "HARVEST_BLOCK": return v[2];
            case "PLACE_BLOCK": return v[3];
            case "WOOD_MINE": return v[4];
            case "BOW_SHOT": return v[5];
            case "MOB_KILLS": return v[6];
            case "VILLAGER_KILLS": return v[7];
            case "WALK_CM": return v[8];
            case "PLAY_TICKS": return v[9];
            default: return 0;
        }
    }

    private static long[] snapshot(ServerPlayer player) {
        UUID id = player.getUUID();
        long now = System.nanoTime();
        long[] cached = CACHE.get(id);
        if (cached != null && now - cached[0] < TTL) return cached;

        ServerStatsCounter stats = player.getStats();
        long miner = 0, harvest = 0, builder = 0, lumber = 0;
        for (Block b : BuiltInRegistries.BLOCK) {
            int n = stats.getValue(Stats.BLOCK_MINED, b);
            if (n <= 0) continue;
            miner += n;
            if (isLog(b)) lumber += n;
            if (isHarvest(b)) harvest += n;
        }
        for (Item it : BuiltInRegistries.ITEM) {
            int n = stats.getValue(Stats.ITEM_USED, it);
            if (n <= 0) continue;
            if (it instanceof BlockItem) builder += n;
        }
        long bow = (long)stats.getValue(Stats.ITEM_USED, Items.BOW) + stats.getValue(Stats.ITEM_USED, Items.CROSSBOW);
        long mobs = 0, villagers = 0;
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            int n = stats.getValue(Stats.ENTITY_KILLED, type);
            if (n <= 0) continue;
            mobs += n;
            if (isVillager(type)) villagers += n;
        }
        long walk = stats.getValue(Stats.CUSTOM, (Identifier) Stats.WALK_ONE_CM);
        long play = stats.getValue(Stats.CUSTOM, (Identifier) Stats.PLAY_TIME);
        long[] v = new long[] {now, miner, harvest, builder, lumber, bow, mobs, villagers, walk, play};
        CACHE.put(id, v);
        return v;
    }

    public static void invalidate(UUID id) {
        if (id == null) CACHE.clear(); else CACHE.remove(id);
    }

    private static boolean isVillager(EntityType<?> type) {
        Identifier key = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        return key != null && key.getPath().equals("villager");
    }

    private static boolean isLog(Block b) {
        try {
            return BuiltInRegistries.BLOCK.wrapAsHolder(b).is(BlockTags.LOGS);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isHarvest(Block b) {
        return b instanceof CropBlock || b instanceof SugarCaneBlock || b instanceof CactusBlock
                || b instanceof CocoaBlock || b instanceof NetherWartBlock || b instanceof SweetBerryBushBlock
                || b instanceof BambooStalkBlock;
    }
}
