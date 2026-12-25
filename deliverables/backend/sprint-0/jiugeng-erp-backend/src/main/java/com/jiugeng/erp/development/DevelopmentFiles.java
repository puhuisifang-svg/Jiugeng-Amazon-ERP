package com.jiugeng.erp.development;

import static com.jiugeng.erp.development.VisualDevelopment.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jiugeng.erp.iam.AuthenticatedActor;
import com.jiugeng.erp.objectstorage.PrivateObjectStorage;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service @Profile("!mock") @Transactional
class DevelopmentFiles {
    final VisualDevelopment work; final Path root; final PrivateObjectStorage objects;
    private final Object[] fetchLocks=java.util.stream.IntStream.range(0,32).mapToObj(i->new Object()).toArray();
    DevelopmentFiles(VisualDevelopment work,PrivateObjectStorage objects,@Value("${app.development.storage-dir:${user.home}/.jiugeng/development-files}") String directory) throws IOException {
        this.work=work;this.objects=objects;root=Path.of(directory).toAbsolutePath().normalize();Files.createDirectories(root);
        check(!Files.isSymbolicLink(root),"开发文件目录不可为符号链接");
    }
    record Upload(String id,String name,long size,String category,String styleId) {}
    record FileInfo(String id,String name,String category,String styleId,String mediaType,long size,long offset,String state,String actorId) {}
    Path path(String id,String suffix) throws IOException {check(id.matches("[a-fA-F0-9-]{36}"),"文件标识无效");Path p=root.resolve(id+suffix);if(Files.isSymbolicLink(p))throw new IOException("Invalid file location");return p;}
    FileInfo file(String project,String id) {return work.database().sql("SELECT * FROM development_file WHERE id=:id AND project_id=:p").param("id",id).param("p",project).query((r,n)->new FileInfo(r.getString("id"),r.getString("name"),r.getString("category"),r.getString("style_id"),r.getString("media_type"),r.getLong("size_bytes"),r.getLong("uploaded_bytes"),r.getString("state"),r.getString("actor_id"))).optional().orElseThrow(()->new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,"文件不存在"));}
    static String media(String name,long size){
        String ext=name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);long mb=1024L*1024;
        check(size>0&&size<=200*mb,"单个源文件不能超过200MB");
        if(Set.of("jpg","jpeg","png","webp").contains(ext)){check(size<=20*mb,"图片不能超过20MB");return "image/"+(ext.equals("jpg")?"jpeg":ext);}
        if(ext.equals("mp4"))return "video/mp4";
        if(ext.equals("pdf")){check(size<=50*mb,"PDF不能超过50MB");return "application/pdf";}
        check(Set.of("psd","psb","ai","eps","svg","dwg","dxf","step","stp","zip","doc","docx","xls","xlsx","ppt","pptx").contains(ext),"不支持此文件类型");return "application/octet-stream";
    }
    FileInfo begin(String project,Upload input,AuthenticatedActor actor) throws IOException {
        var p=work.project(project,true);work.editable(p);check(input.id()!=null&&input.id().matches("[a-fA-F0-9-]{36}"),"上传标识无效");
        check(input.name()!=null&&!input.name().isBlank()&&input.name().length()<=240&&!input.name().matches(".*[\\p{Cntrl}/\\\\].*"),"文件名无效");
        check(Set.of("REFERENCE","PRODUCT","DESIGN","SOURCE","SAMPLE","HANDOVER").contains(input.category()),"文件分类无效");
        String mime=media(input.name(),input.size());
        if(work.database().sql("SELECT COUNT(*) FROM development_file WHERE id=:id").param("id",input.id()).query(Long.class).single()>0){var prior=file(project,input.id());check(prior.actorId().equals(actor.userId())&&prior.name().equals(input.name())&&prior.size()==input.size()&&prior.category().equals(input.category()),"上传标识冲突");return prior;}
        if(input.styleId()!=null&&!input.styleId().isBlank())check(p.document().path("styles").findValuesAsText("id").contains(input.styleId()),"款式不属于此项目");
        long used=work.database().sql("SELECT COALESCE(SUM(size_bytes),0) FROM development_file WHERE project_id=:p AND state IN ('UPLOADING','READY')").param("p",project).query(Long.class).single();check(used+input.size()<=2L*1024*1024*1024,"项目附件已达到2GB，请整理未引用文件");
        work.database().sql("INSERT INTO development_file(id,project_id,actor_id,name,category,style_id,media_type,size_bytes,state) VALUES(:id,:p,:a,:n,:c,:s,:m,:b,'UPLOADING')").param("id",input.id()).param("p",project).param("a",actor.userId()).param("n",input.name()).param("c",input.category()).param("s",input.styleId()).param("m",mime).param("b",input.size()).update();return file(project,input.id());
    }
    FileInfo chunk(String project,String id,long offset,byte[] bytes,AuthenticatedActor actor) throws IOException {
        work.editable(work.project(project,true));var f=file(project,id);check(f.actorId().equals(actor.userId()),"只能续传自己上传的文件");check(f.state().equals("UPLOADING"),"此上传已经结束");check(bytes.length>0&&bytes.length<=4*1024*1024&&offset>=0&&offset+bytes.length<=f.size(),"上传分块大小无效");
        Path target=path(id,".part");try(var output=new RandomAccessFile(target.toFile(),"rw")){
            if(offset<f.offset()){check(offset+bytes.length<=f.offset(),"上传偏移冲突");byte[] old=new byte[bytes.length];output.seek(offset);output.readFully(old);check(Arrays.equals(old,bytes),"已上传分块内容不一致");return f;}
            check(offset==f.offset(),"上传进度已变化，请恢复上传");output.setLength(offset);output.seek(offset);output.write(bytes);output.getFD().sync();
        }
        work.database().sql("UPDATE development_file SET uploaded_bytes=:b,updated_at=CURRENT_TIMESTAMP WHERE id=:id").param("b",offset+bytes.length).param("id",id).update();return file(project,id);
    }
    FileInfo finish(String project,String id,AuthenticatedActor actor) throws IOException {
        work.editable(work.project(project,true));var f=file(project,id);check(f.actorId().equals(actor.userId()),"不能完成其他人的上传");if(f.state().equals("READY"))return f;check(f.state().equals("UPLOADING")&&f.offset()==f.size(),"文件尚未上传完成");
        Path temp=path(id,".part"),target=path(id,".bin");check(Files.size(temp)==f.size(),"文件长度不一致，请重新上传");
        byte[] signature;try(var in=Files.newInputStream(temp)){signature=in.readNBytes(16);}
        if(f.mediaType().equals("video/mp4"))verifyVideo(signature);
        if(f.mediaType().equals("application/pdf")){check(new String(signature,java.nio.charset.StandardCharsets.ISO_8859_1).startsWith("%PDF-"),"文件不是有效PDF");try(var pdf=org.apache.pdfbox.Loader.loadPDF(temp.toFile())){check(!pdf.isEncrypted()&&pdf.getNumberOfPages()>0,"PDF不可加密且至少包含一页");var box=pdf.getPage(0).getCropBox();check(box.getWidth()>0&&box.getHeight()>0,"PDF页面尺寸无效");float scale=640f/Math.max(box.getWidth(),box.getHeight());var rendered=new org.apache.pdfbox.rendering.PDFRenderer(pdf).renderImage(0,Math.min(scale,1),org.apache.pdfbox.rendering.ImageType.RGB);ImageIO.write(rendered,"jpg",path(id,".jpg").toFile());}}
        if(f.mediaType().startsWith("image/")){String magic=HexFormat.of().formatHex(signature);check((f.mediaType().equals("image/png")&&magic.startsWith("89504e470d0a1a0a"))||(f.mediaType().equals("image/jpeg")&&magic.startsWith("ffd8ff"))||(f.mediaType().equals("image/webp")&&magic.startsWith("52494646")&&magic.substring(16,24).equals("57454250")),"图片内容与扩展名不一致");thumbnail(temp,path(id,".jpg"));}
        String digest;try(var stream=new DigestInputStream(Files.newInputStream(temp),MessageDigest.getInstance("SHA-256"))){stream.transferTo(OutputStream.nullOutputStream());digest=HexFormat.of().formatHex(stream.getMessageDigest().digest());}catch(NoSuchAlgorithmException ex){throw new IllegalStateException(ex);}
        Files.copy(temp,target,StandardCopyOption.REPLACE_EXISTING);objects.putFile("development",id,target);if(Files.exists(path(id,".jpg")))objects.putFile("development",id+"-thumb",path(id,".jpg"));
        work.database().sql("UPDATE development_file SET state='READY',sha256=:h,updated_at=CURRENT_TIMESTAMP WHERE id=:id").param("h",digest).param("id",id).update();
        work.database().sql("UPDATE development_project SET revision=revision+1,updated_at=CURRENT_TIMESTAMP WHERE id=:id").param("id",project).update();var current=work.project(project,false);if(f.mediaType().startsWith("image/")&&text(current.document(),"coverId").isBlank()){var doc=current.document().deepCopy().put("coverId",id);work.database().sql("UPDATE development_project SET document_json=:d WHERE id=:id").param("d",doc.toString()).param("id",project).update();}work.history(project,"上传"+f.name(),actor,f.category());return file(project,id);
    }
    private static void verifyVideo(byte[] bytes) {
        check(bytes.length>=12&&bytes[4]=='f'&&bytes[5]=='t'&&bytes[6]=='y'&&bytes[7]=='p',"视频不是有效 MP4");
    }
    void storeLibrary(String id,Path source,String media) throws IOException {
        if(media.startsWith("image/")){
            try(var input=ImageIO.createImageInputStream(source.toFile())){
                var readers=ImageIO.getImageReaders(input);check(readers.hasNext(),"无法读取图片");var reader=readers.next();
                try{check(media.equalsIgnoreCase("image/"+reader.getFormatName()),"图片格式与扩展名不符");}finally{reader.dispose();}
            }
            Path preview=path(id,".library-thumb");thumbnail(source,preview);objects.putFile("product-library",id+"-thumb",preview);
        }else if(media.equals("video/mp4")){try(var in=Files.newInputStream(source)){verifyVideo(in.readNBytes(16));}}
        else if(media.equals("application/pdf")){try(var pdf=org.apache.pdfbox.Loader.loadPDF(source.toFile())){check(!pdf.isEncrypted()&&pdf.getNumberOfPages()>0,"请提供未加密的 PDF");}}
        objects.putFile("product-library",id,source);
    }
    Path libraryPath(String id,boolean thumbnail) throws IOException {
        Path result=path(id,thumbnail?".library-thumb":".library");
        if(!Files.exists(result)){
            var temp=path(id,".library-fetch-"+uuid());
            try{check(objects.copyTo("product-library",id+(thumbnail?"-thumb":""),temp),"资料暂不可用");Files.move(temp,result,StandardCopyOption.REPLACE_EXISTING);}
            finally{Files.deleteIfExists(temp);}
        }
        return result;
    }
    void thumbnail(Path source,Path target) throws IOException {
        try(var input=ImageIO.createImageInputStream(source.toFile())) {
            var readers=ImageIO.getImageReaders(input);check(readers.hasNext(),"无法读取图片，请转换为JPG或PNG后重试");var reader=readers.next();
            try{reader.setInput(input);int w=reader.getWidth(0),h=reader.getHeight(0);check(w>0&&h>0&&(long)w*h<=60_000_000,"图片尺寸过大，请缩小到6000万像素以内");var param=reader.getDefaultReadParam();int sample=Math.max(1,Math.max(w,h)/800);param.setSourceSubsampling(sample,sample,0,0);var original=reader.read(0,param);double scale=Math.min(1,640d/Math.max(original.getWidth(),original.getHeight()));var thumb=new java.awt.image.BufferedImage(Math.max(1,(int)(original.getWidth()*scale)),Math.max(1,(int)(original.getHeight()*scale)),java.awt.image.BufferedImage.TYPE_INT_RGB);var g=thumb.createGraphics();g.setColor(java.awt.Color.WHITE);g.fillRect(0,0,thumb.getWidth(),thumb.getHeight());g.drawImage(original,0,0,thumb.getWidth(),thumb.getHeight(),null);g.dispose();ImageIO.write(thumb,"jpg",target.toFile());}finally{reader.dispose();}
        }
    }
    Path ready(String project,String id,boolean thumb) throws IOException {
        work.project(project,false);return retained(project,id,thumb);
    }
    private void checkReady(String project,String id,boolean thumb){
        var f=file(project,id);
        check(f.state().equals("READY"),"文件尚未上传完成或已移除");
        check(!thumb||f.mediaType().startsWith("image/")||f.mediaType().equals("application/pdf"),"此源文件不支持图片预览");
    }
    Path thumbnail(String project,String id,String etag,org.springframework.web.context.request.WebRequest request)throws IOException{
        work.project(project,false);
        checkReady(project,id,true);
        return request.checkNotModified(etag)?null:materialize(id,true);
    }
    // Library access is authorized against a frozen file reference, independent of project visibility.
    Path retained(String project,String id,boolean thumb) throws IOException {
        checkReady(project,id,thumb);
        return materialize(id,thumb);
    }
    private Path materialize(String id,boolean thumb)throws IOException{
        Path p=path(id,thumb?".jpg":".bin");
        if(!Files.exists(p))synchronized(fetchLocks[Math.floorMod(p.hashCode(),fetchLocks.length)]){
            if(!Files.exists(p)){
                Path incoming=path(id,".fetch-"+UUID.randomUUID());
                try{
                    check(objects.copyTo("development",id+(thumb?"-thumb":""),incoming),"文件暂时不可用");
                    Files.move(incoming,p,StandardCopyOption.REPLACE_EXISTING);
                }finally{Files.deleteIfExists(incoming);}
            }
        }
        return p;
    }
    boolean referenced(String project,String id) {return work.database().sql("SELECT COUNT(*) FROM product_library WHERE document_json LIKE :key").param("key","%\""+id+"\"%").query(Long.class).single()>0 || work.database().sql("SELECT COUNT(*) FROM development_file WHERE project_id=:p AND preview_id=:id AND state='READY'").param("p",project).param("id",id).query(Long.class).single()>0 || work.records(project,"").stream().filter(e->!Set.of("HISTORY","EXPORT").contains(e.kind())).anyMatch(e->e.document().toString().contains("\""+id+"\""));}
    void metadata(String project,String id,ObjectNode input,AuthenticatedActor actor) {
        var p=work.project(project,true);work.editable(p);file(project,id);
        String request=required(input,"requestId",36),fingerprint=hash(project+":"+id+":"+input);check(request.matches("[a-fA-F0-9-]{36}"),"请求标识无效");
        var prior=work.database().sql("SELECT actor_id,fingerprint FROM development_command WHERE request_id=:id").param("id",request).query().listOfRows();
        if(!prior.isEmpty()){check(actor.userId().equals(prior.get(0).get("actor_id"))&&fingerprint.equals(prior.get(0).get("fingerprint")),"请求标识冲突");return;}
        if(p.revision()!=input.path("revision").asLong(-1))throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"资料已更新，请保留输入并刷新后重试");
        check(!referenced(project,id),"文件已被方案、样品或交接引用，不可修改；请上传新文件");
        if(input.path("remove").asBoolean()){check(!text(p.document(),"coverId").equals(id),"请先更换项目封面");work.database().sql("UPDATE development_file SET state='REMOVED' WHERE id=:id").param("id",id).update();}
        else{String preview=text(input,"previewId");if(!preview.isBlank()){check(!preview.equals(id),"不能将文件本身设为预览");work.assertFiles(project,List.of(preview),false);var v=file(project,preview);check(v.mediaType().startsWith("image/")||v.mediaType().equals("application/pdf"),"预览必须为图片或PDF");}work.database().sql("UPDATE development_file SET preview_id=:v,sort_order=:n WHERE id=:id").param("v",preview).param("n",input.path("sortOrder").asInt()).param("id",id).update();}
        work.remember(request,actor,project,fingerprint);work.history(project,input.path("remove").asBoolean()?"移除未引用文件":"调整文件展示",actor,file(project,id).name());work.database().sql("UPDATE development_project SET revision=revision+1,updated_at=CURRENT_TIMESTAMP WHERE id=:id").param("id",project).update();
    }
    @org.springframework.scheduling.annotation.Scheduled(fixedDelay=3600000)
    public void expireUploads() throws IOException {
        var cutoff=java.sql.Timestamp.from(java.time.Instant.now().minus(java.time.Duration.ofHours(24)));
        var rows=work.database().sql("SELECT project_id,id FROM development_file WHERE state='UPLOADING' AND updated_at<:cutoff").param("cutoff",cutoff).query().listOfRows();
        for(var row:rows){String project=(String)row.get("project_id"),id=(String)row.get("id");work.database().sql("SELECT id FROM development_project WHERE id=:id FOR UPDATE").param("id",project).query(String.class).single();int changed=work.database().sql("UPDATE development_file SET state='EXPIRED' WHERE id=:id AND state='UPLOADING' AND updated_at<:cutoff").param("id",id).param("cutoff",cutoff).update();if(changed>0)Files.deleteIfExists(path(id,".part"));}
        // Completed staging copies are no longer needed; originals are untouched.
        for(String id:work.database().sql("SELECT id FROM development_file WHERE state='READY' AND updated_at<:cutoff").param("cutoff",cutoff).query(String.class).list())Files.deleteIfExists(path(id,".part"));
    }

}
