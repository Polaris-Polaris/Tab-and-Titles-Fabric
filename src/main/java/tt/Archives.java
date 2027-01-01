package tt;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** World-local generations, separate from the rolling .bak used for crash recovery. */
final class Archives {
    private static final Pattern VALID=Pattern.compile("[0-9]{13}-(auto|create|before)-[a-f0-9]{12}");
    private final Path file,dir,pending;

    Archives(Path file){
        this.file=file;
        dir=file.resolveSibling("tabandtitles-backups");
        pending=file.resolveSibling("tabandtitles.restore.json");
    }
    private void ensure() throws IOException {
        if(Files.notExists(dir,NOFOLLOW_LINKS))Files.createDirectory(dir);
        if(!Files.isDirectory(dir,NOFOLLOW_LINKS))throw new IOException("Unsafe backup directory");
    }
    private List<String> ids() throws IOException {
        ensure();
        try(var files=Files.list(dir)){
            return files.filter(f->Files.isRegularFile(f,NOFOLLOW_LINKS))
                .map(p->p.getFileName().toString()).filter(n->n.endsWith(".json"))
                .map(n->n.substring(0,n.length()-5)).filter(n->VALID.matcher(n).matches())
                .sorted(Comparator.reverseOrder()).toList();
        }
    }
    String list(String number) throws IOException {
        var names=ids();
        int pages=Math.max(1,(names.size()+7)/8);
        int page=number.isEmpty()?1:Math.clamp(Integer.parseInt(number),1,pages);
        return page+"/"+pages+(Files.exists(pending,NOFOLLOW_LINKS)?" · 待恢复 / pending":"")+
            "\n"+String.join("\n",names.subList((page-1)*8,Math.min(page*8,names.size())));
    }
    String create(String kind,byte[] bytes,int keep) throws IOException {
        ensure();
        String id=System.currentTimeMillis()+"-"+kind+"-"+UUID.randomUUID().toString().substring(24);
        Store.atomicWrite(dir.resolve(id+".json"),bytes);
        if(kind.equals("auto")){
            var older=ids().stream().filter(n->n.contains("-auto-") && !id.equals(n)).skip(keep-1).toList();
            for(String name:older)Files.deleteIfExists(dir.resolve(name+".json"));
        }
        return id;
    }
    private byte[] checked(Path path) throws IOException{
        if(!Files.isRegularFile(path,NOFOLLOW_LINKS))throw new IOException("快照不存在 / Missing snapshot");
        String text=Files.readString(path);
        Store.verify(text,path);
        return text.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }
    String stage(String id) throws IOException {
        ensure();
        if(!VALID.matcher(id).matches())throw new IOException("Invalid backup ID");
        if(Files.exists(pending,NOFOLLOW_LINKS))throw new IOException("已有待恢复任务，请先取消 / Already pending");
        Store.atomicWrite(pending,checked(dir.resolve(id+".json")));
        return id+" · 下次启动恢复全部称号档案 / Restore on next start";
    }
    String cancel() throws IOException {
        return Files.deleteIfExists(pending)?"已取消 / Cancelled":"无待恢复任务 / Nothing pending";
    }
    void applyPending() throws IOException {
        if(Files.notExists(pending,NOFOLLOW_LINKS))return;
        byte[] replacement=checked(pending);
        if(Files.exists(file,NOFOLLOW_LINKS)){
            if(!Files.isRegularFile(file,NOFOLLOW_LINKS))throw new IOException("Unsafe save file");
            String before=create("before",Files.readAllBytes(file),0);
            Titles.LOG.info("Pre-restore copy: {}",before);
        }
        // Promote the validated pending file exactly once, including after a crash.
        Store.atomicWrite(file.resolveSibling("tabandtitles.json.bak"),replacement);
        Files.move(pending,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        Titles.LOG.info("Restored TAB & Titles player data");
    }
}
