package tt;

import com.google.gson.*;
import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import java.nio.charset.StandardCharsets;

final class Store implements AutoCloseable {
    static class Run {
        String cycle="";
        int stage;
        Map<String,Long> baseline=new HashMap<>();
    }
    static class Profile {
        String name="", menu="default";
        boolean simulated;
        boolean sponsorHidden;
        int displaySet,displayOn;
        transient int lastDisplayRequest,displayRequests;
        transient boolean requestedDisplay;
        Map<String,Run> runs=new HashMap<>();
        Map<String,Long> scores=new HashMap<>();
        String equipped = "", tracked = "", language = "default";
        transient long menuRevision;
        Set<String> owned = new HashSet<>(), favorites = new HashSet<>(), blocked = new HashSet<>();
        Map<String,Long> botStats = new HashMap<>();
        Map<String,Long> events = new HashMap<>(), unlocked = new HashMap<>();
    }
    record First(UUID player, String name, long time, String method) {
        First(UUID player,String name,long time) { this(player,name,time,"automatic"); }
    }
    private record Snapshot(int version, Map<UUID,JsonObject> users, Map<String,First> firsts) {}
    final Map<UUID,Profile> users = new HashMap<>();
    final Map<String,First> firsts = new HashMap<>();
    private final Map<UUID,JsonObject> frozen = new HashMap<>();
    private final Path file, backup;
    private final Archives archives;
    private final java.util.concurrent.atomic.AtomicBoolean busy=new java.util.concurrent.atomic.AtomicBoolean();
    private final ScheduledExecutorService writer = Executors.newSingleThreadScheduledExecutor();
    // The server queues detached rows. Only the writer owns frozen after startup.
    private final Object queueLock=new Object();
    private Map<UUID,JsonObject> queued=new HashMap<>();
    private Map<String,First> queuedFirsts;
    private byte[] lastGood;
    private volatile Exception failure;
    private volatile boolean writing;
    private static final Gson JSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();

    Store(Path legacy) throws Exception {
        file = legacy.toAbsolutePath().normalize().resolveSibling("tabandtitles.json");
        backup = file.resolveSibling("tabandtitles.json.bak");
        archives=new Archives(file);
        archives.applyPending();
        if (Files.exists(file) || Files.exists(backup)) {
            Snapshot data;
            try {
                data = read(file);
            } catch (IOException | JsonParseException e) {
                Titles.LOG.warn("Unreadable {}. Checking backup",file,e);
                data = read(backup);
                if (Files.exists(file)) Files.copy(file,file.resolveSibling("tabandtitles.corrupt-"+System.currentTimeMillis()));
                atomicWrite(file,lastGood);
            }
            frozen.putAll(data.users);
            frozen.forEach((id,value) -> users.put(id,JSON.fromJson(value,Profile.class)));
            firsts.putAll(data.firsts);
        } else if (Files.exists(legacy)) {
            migrate(legacy);
            users.forEach((id,user) -> frozen.put(id,JSON.toJsonTree(user).getAsJsonObject()));
            Snapshot imported = new Snapshot(1,frozen,Map.copyOf(firsts));
            persist(imported);
            Titles.LOG.info("Migrated {} profiles; original SQLite database retained",users.size());
        }
        writer.scheduleWithFixedDelay(this::flush,1,1,TimeUnit.SECONDS);
    }

    private Snapshot read(Path path) throws IOException {
        String contents=Files.readString(path);
        Snapshot data=verify(contents,path);
        lastGood=contents.getBytes(StandardCharsets.UTF_8);
        return data;
    }

    static Snapshot verify(String contents,Path path) throws IOException {
        Snapshot data = JSON.fromJson(contents,Snapshot.class);
        if (data == null || data.users == null || data.firsts == null) throw new IOException("Incomplete "+path);
        if (data.version != 1) throw new IllegalStateException("Unsupported data version: "+data.version);
        for (var entry : data.users.entrySet()) {
            JsonObject row = entry.getValue();
            if (entry.getKey()==null || row==null || !row.keySet().containsAll(
                    List.of("equipped","owned","favorites","blocked","events","unlocked")))
                throw new IOException("Incomplete profile in "+path);
            var p = JSON.fromJson(row,Profile.class);
            if (p.menu==null || p.name==null || p.runs==null || p.scores==null
                    || p.runs.values().stream().anyMatch(r->r==null||r.cycle==null||r.stage<0||r.baseline==null||r.baseline.containsValue(null))
                    || p.scores.containsValue(null)) throw new IOException("Invalid campaign data in "+path);
            if (p.tracked==null || p.botStats==null || p.equipped==null || p.owned==null || p.favorites==null || p.blocked==null || p.events==null || p.unlocked==null)
                throw new IOException("Invalid profile in "+path);
            for (var ids:List.of(p.owned,p.favorites,p.blocked))
                if (ids.contains(null)) throw new IOException("Invalid title in "+path);
            for (var values:List.of(p.events,p.unlocked,p.botStats))
                if (values.containsValue(null) || values.keySet().stream().anyMatch(Objects::isNull))
                    throw new IOException("Invalid counter in "+path);
        }
        for (First first : data.firsts.values())
            if (first==null || first.player==null || first.name==null) throw new IOException("Invalid first in "+path);
        return data;
    }

    private void migrate(Path legacy) throws Exception {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new IOException("检测到旧版存档，请先使用 migration 版启动一次 / Use migration build for "+legacy,e);
        }
        try (Connection db = DriverManager.getConnection("jdbc:sqlite:"+legacy.toUri()+"?mode=ro");
             Statement sql = db.createStatement()) {
            try (ResultSet rows = sql.executeQuery("SELECT id,data FROM profiles")) {
                while (rows.next()) users.put(UUID.fromString(rows.getString(1)),JSON.fromJson(rows.getString(2),Profile.class));
            }
            try (ResultSet rows = sql.executeQuery("SELECT id,data FROM firsts")) {
                while (rows.next()) firsts.put(rows.getString(1),JSON.fromJson(rows.getString(2),First.class));
            }
        }
    }

    // Only the server thread touches live profiles. The writer receives detached values.
    void audit(String actor,UUID target,String action,String title) {
        String line=JSON.toJson(Map.of("time",java.time.Instant.now().toString(),"actor",actor,
            "player",target.toString(),"action",action,"title",title))+System.lineSeparator();
        writer.execute(()->{
            try {Files.writeString(file.resolveSibling("tabandtitles-audit.jsonl"),line,StandardOpenOption.CREATE,StandardOpenOption.APPEND);}
            catch(IOException ex){Titles.LOG.error("Title audit write failed",ex);}
        });
    }

    void saveFirsts() { enqueue(Map.of()); }

    // Immediate saves follow changes to ownership, favorites, tracking or equipment.
    // Periodic counter snapshots do not change which titles are listed.
    long profileRevision;
    void save(UUID id) {
        profileRevision++;
        users.get(id).menuRevision++;
        saveAll(Set.of(id));
    }

    void saveAll(Set<UUID> changed) {
        if (changed.isEmpty()) return;
        Map<UUID,JsonObject> rows=new HashMap<>();
        for (UUID id : changed) rows.put(id,JSON.toJsonTree(users.get(id)).getAsJsonObject());
        enqueue(rows);
    }

    private void enqueue(Map<UUID,JsonObject> rows){
        var firstSnapshot=Map.copyOf(firsts);
        synchronized(queueLock){
            queued.putAll(rows);
            queuedFirsts=firstSnapshot;
        }
    }

    String status() {
        synchronized(queueLock){
            return failure!=null ? "保存失败，正在重试 / Retrying" : (writing||queuedFirsts!=null) ?
                "等待写入 / Pending" : "写入队列为空 / Queue empty";
        }
    }

    private void flush() {
        Map<UUID,JsonObject> rows;
        Map<String,First> firstSnapshot;
        synchronized(queueLock){
            if(queuedFirsts==null)return;
            writing=true;
            rows=queued;
            queued=new HashMap<>();
            firstSnapshot=queuedFirsts;
            queuedFirsts=null;
        }
        try {
            frozen.putAll(rows);
            persist(new Snapshot(1,frozen,firstSnapshot));
            failure = null;
        } catch (Exception e) {
            // frozen already holds this generation. Newer queued rows win on retry.
            synchronized(queueLock){
                if(queuedFirsts==null)queuedFirsts=firstSnapshot;
            }
            if (failure==null) Titles.LOG.error("Save failed, retrying {}",file,e);
            failure = e;
        } finally {writing=false;}
    }

    private void persist(Snapshot next) throws IOException {
        byte[] bytes=JSON.toJson(next).getBytes(StandardCharsets.UTF_8);
        atomicWrite(backup,lastGood==null?bytes:lastGood);
        atomicWrite(file,bytes);
        lastGood=bytes;
    }

    static void atomicWrite(Path path,byte[] bytes) throws IOException {
        Path temp = Files.createTempFile(path.getParent(),"tt-", ".tmp");
        try {
            Files.write(temp,bytes);
            try (FileChannel channel = FileChannel.open(temp,StandardOpenOption.WRITE)) {
                channel.force(true);
            }
            Files.move(temp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    // Only detached state crosses onto the same sequential writer as regular saves.
    CompletableFuture<String> archive(String operation,String id,int keep){
        if(!busy.compareAndSet(false,true))
            return CompletableFuture.failedFuture(new IOException("备份任务进行中 / Busy"));
        var result=new CompletableFuture<String>();
        try{
            if(operation.equals("create") || operation.equals("auto"))saveFirsts();
            writer.execute(()->{
                try{
                    String message=switch(operation){
                        case "create","auto" -> {
                            flush();
                            if(failure!=null || lastGood==null)throw new IOException("Save failed",failure);
                            yield archives.create(operation,lastGood,keep);
                        }
                        case "list" -> archives.list(id);
                        case "restore" -> archives.stage(id);
                        case "cancel" -> archives.cancel();
                        default -> throw new IllegalArgumentException(operation);
                    };
                    busy.set(false);
                    result.complete(message);
                }catch(Exception e){busy.set(false);result.completeExceptionally(e);}
            });
        }catch(RuntimeException e){busy.set(false);result.completeExceptionally(e);}
        return result;
    }

    public void close() throws IOException {
        writer.shutdown();
        writer.close();
        flush();
        if (failure!=null) throw new IOException("Final save failed",failure);
    }
}
