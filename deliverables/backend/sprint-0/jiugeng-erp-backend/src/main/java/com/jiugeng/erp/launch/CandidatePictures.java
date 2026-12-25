package com.jiugeng.erp.launch;

import com.jiugeng.erp.objectstorage.ImagePreviews;
import com.jiugeng.erp.objectstorage.PrivateObjectStorage;
import java.io.IOException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** Original bytes remain in the existing backup set. Object keys are immutable attachment IDs. */
@Service @Profile("!mock")
public class CandidatePictures {
    private final JdbcClient db;
    private final PrivateObjectStorage objects;
    private final ImagePreviews previews;
    private static final String BUCKET="candidate-images";
    public record File(String owner,String id,String name,String type) {}
    CandidatePictures(JdbcClient db,PrivateObjectStorage objects,ImagePreviews previews){
        this.db=db;this.objects=objects;this.previews=previews;
    }
    public File image(String candidate,String attachment){
        File f=attachment(candidate,attachment);
        if(!f.type().equals("image/jpeg")&&!f.type().equals("image/png"))throw missing();
        return f;
    }
    File attachment(String candidate,String attachment){
        return db.sql("""
            SELECT a.entity_id,a.id,a.file_name,a.media_type FROM launch_attachment a
            JOIN selection_candidate c ON c.id=a.entity_id AND c.deleted_at IS NULL
            WHERE a.kind='CANDIDATE' AND a.entity_id=:owner AND a.id=:file
            """).param("owner",candidate).param("file",attachment)
            .query((r,n)->new File(r.getString(1),r.getString(2),r.getString(3),r.getString(4)))
            .optional().orElseThrow(CandidatePictures::missing);
    }
    private static ResponseStatusException missing(){
        return new ResponseStatusException(HttpStatus.NOT_FOUND,"候选附件不存在或已移除");
    }
    private byte[] legacy(File f){
        return db.sql("SELECT file_data FROM launch_attachment WHERE kind='CANDIDATE' AND entity_id=:owner AND id=:file")
            .param("owner",f.owner()).param("file",f.id()).query((r,n)->r.getBytes(1)).optional().orElseThrow(CandidatePictures::missing);
    }
    private static ResponseStatusException unavailable(){
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"候选图片存储暂不可用，请稍后再试");
    }
    public byte[] original(File f){
        if(!f.type().startsWith("image/")||!objects.enabled())return legacy(f);
        try{
            var stored=objects.read(BUCKET,f.id());
            if(stored.isPresent())return stored.get();
            byte[] data=legacy(f);
            objects.put(BUCKET,f.id(),data);
            return data;
        }catch(IOException e){throw unavailable();}
    }
    private static byte[] resize(byte[] data){
        try{return ImagePreviews.jpeg(data);}
        catch(IOException e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"请使用有效的 JPEG 或 PNG 参考图，最大 6000 万像素");}
    }
    private static String key(String id){return "candidate:"+id+":800-v1";}
    private static String thumb(String id){return id+"-800-v1.jpg";}
    void store(String id,byte[] source){
        byte[] preview=resize(source);
        boolean managed=TransactionSynchronizationManager.isSynchronizationActive();
        if(managed)TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){
            @Override public void afterCommit(){warm(id,preview);}
            @Override public void afterCompletion(int status){
                if(status==STATUS_ROLLED_BACK)discardNewUpload(id);
            }
        });
        try{
            if(objects.enabled()){
                objects.put(BUCKET,id,source);
                objects.put(BUCKET,thumb(id),preview);
            }
            if(!managed)warm(id,preview);
        }catch(IOException e){
            if(!managed)discardNewUpload(id);
            throw unavailable();
        }
    }
    private void warm(String id,byte[] preview){
        try{previews.get(key(id),()->preview);}
        catch(IOException ignored){ /* The immutable original can repopulate this optional cache. */ }
    }
    private void discardNewUpload(String id){
        if(!objects.enabled())return;
        for(String object:new String[]{id,thumb(id)}){
            try{objects.delete(BUCKET,object);}
            catch(IOException e){
                org.slf4j.LoggerFactory.getLogger(CandidatePictures.class).warn("候选图片回滚清理失败，需检查私有存储");
            }
        }
    }
    public byte[] preview(File f){
        try{
            return previews.get(key(f.id()),()->{
                if(objects.enabled()){
                    var saved=objects.read(BUCKET,thumb(f.id()));
                    if(saved.isPresent())return saved.get();
                }
                byte[] data=original(f);
                byte[] image=resize(data);
                if(objects.enabled())objects.put(BUCKET,thumb(f.id()),image);
                return image;
            });
        }catch(IOException e){throw unavailable();}
    }
}
