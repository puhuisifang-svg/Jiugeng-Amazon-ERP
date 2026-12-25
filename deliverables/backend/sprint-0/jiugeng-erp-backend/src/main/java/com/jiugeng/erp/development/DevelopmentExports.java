package com.jiugeng.erp.development;

import static com.jiugeng.erp.development.VisualDevelopment.*;
import com.jiugeng.erp.iam.AuthenticatedActor;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service @Profile("!mock")
class DevelopmentExports {
    private static final org.slf4j.Logger log=org.slf4j.LoggerFactory.getLogger(DevelopmentExports.class);
    final VisualDevelopment work;final DevelopmentFiles files;final org.springframework.transaction.support.TransactionTemplate transactions;
    final java.util.concurrent.ExecutorService executor=java.util.concurrent.Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"development-export");t.setDaemon(true);return t;});final java.util.concurrent.atomic.AtomicBoolean running=new java.util.concurrent.atomic.AtomicBoolean();
    DevelopmentExports(VisualDevelopment work,DevelopmentFiles files,org.springframework.transaction.PlatformTransactionManager manager){this.work=work;this.files=files;this.transactions=new org.springframework.transaction.support.TransactionTemplate(manager);}
    @jakarta.annotation.PreDestroy void close(){executor.shutdownNow();}
    @Transactional
    String queue(String project,AuthenticatedActor actor) throws IOException {
        var p=work.project(project,true);check(p.state().equals("COMPLETED"),"完成定型交接后才能生成正式交接包");
        var existing=work.records(project,"EXPORT").stream().filter(e->Set.of("QUEUED","READY").contains(e.state())).findFirst();if(existing.isPresent()){var job=existing.get();if(job.state().equals("READY")&&!Files.isRegularFile(files.path(job.id(),".zip")))work.update(job,"QUEUED",job.document());return job.id();}
        return work.insert(project,"EXPORT","QUEUED",work.mapper().createObjectNode().put("actor",actor.userId()));
    }
    @Scheduled(fixedDelay=5000)
    public void poll(){if(running.compareAndSet(false,true))executor.execute(()->{try{process();}catch(RuntimeException ex){log.error("开发交接包后台任务执行失败，将在下次轮询重试",ex);}finally{running.set(false);}});}
    void process() {
        try{transactions.executeWithoutResult(s->generateNext());}
        catch(ExportFailure failure){
            // File/project validation can mark the generation transaction rollback-only.
            // Persist failure after that rollback, without overwriting another worker's result.
            transactions.executeWithoutResult(s->work.database().sql("UPDATE development_record SET state='FAILED',document_json=:d WHERE id=:id AND state='QUEUED'")
                .param("id",failure.job.id()).param("d",failure.job.document().deepCopy().put("error","交接包生成失败，请检查文件是否可用后重试").toString()).update());
        }
    }
    private static final class ExportFailure extends RuntimeException {
        final VisualDevelopment.Entry job;
        ExportFailure(VisualDevelopment.Entry job,Exception cause){super("交接包生成失败",cause);this.job=job;}
    }
    private void generateNext() {
        var ids=work.database().sql("SELECT project_id,id FROM development_record WHERE kind='EXPORT' AND state='QUEUED' ORDER BY created_at LIMIT 1 FOR UPDATE").query().listOfRows();
        for(var row:ids){String project=(String)row.get("project_id"),id=(String)row.get("id");var job=work.entry(project,id,"EXPORT");
            try{
                work.project(project,false);
                var handover=work.records(project,"HANDOVER").get(0);Path destination=files.path(id,".zip"),temporary=files.path(id,".zip.part");
                try(var zip=new ZipOutputStream(Files.newOutputStream(temporary),StandardCharsets.UTF_8)) {
                    zip.putNextEntry(new ZipEntry("交接资料.json"));zip.write(work.mapper().writerWithDefaultPrettyPrinter().writeValueAsBytes(handover.document()));zip.closeEntry();
                    zip.putNextEntry(new ZipEntry("交接摘要.pdf"));pdf(zip,handover);zip.closeEntry();
                    for(var file:handover.document().path("files")){String fileId=text(file,"id"),name=text(file,"name");zip.putNextEntry(new ZipEntry("文件/"+fileId+"-"+name.replaceAll("[\\p{Cntrl}/\\\\]","_")));Files.copy(files.ready(project,fileId,false),zip);zip.closeEntry();}
                }
                Files.move(temporary,destination,StandardCopyOption.REPLACE_EXISTING);work.update(job,"READY",job.document().deepCopy().put("size",Files.size(destination)));
            }catch(Exception ex){throw new ExportFailure(job,ex);}
        }
    }
    private void pdf(OutputStream output,VisualDevelopment.Entry handover) throws IOException {
        try(var document=new PDDocument();var fontStream=getClass().getResourceAsStream("/fonts/NotoSansSC-Regular.ttf")){
            var font=PDType0Font.load(document,fontStream);var d=handover.document();List<String> lines=new ArrayList<>();
            lines.add("九更 · 新品开发交接");lines.add(d.path("project").path("title").asText());lines.add("接收人："+text(d,"receiver"));lines.add("完成时间："+text(d,"completedAt"));lines.add("关联产品："+text(d,"productName"));
            lines.add("开发目标："+d.path("project").path("document").path("goal").asText());
            for(var record:d.path("records"))if("DESIGN".equals(text(record,"kind"))){
                var names=new ArrayList<String>();
                for(var mapping:d.path("skuMappings"))
                    if(text(record,"id").equals(text(mapping,"designId")))names.add(text(mapping,"styleName"));
                if(names.isEmpty())continue;
                lines.add("设计方案 V"+record.path("sequence").asInt()+" · "+String.join("、",names));
                var drawing=record.path("document");
                if(!text(drawing,"description").isBlank())lines.add("制作说明："+text(drawing,"description"));
                for(var requirement:drawing.path("requirements"))lines.add("要求："+text(requirement,"name"));
                for(var spec:drawing.path("specifications"))lines.add(text(spec,"name")+"："+text(spec,"value"));
            }
            for(var mapping:d.path("skuMappings"))lines.add("款式 / SKU："+text(mapping,"styleName")+" / "+text(mapping,"skuName")+"（"+text(mapping,"skuCode")+"）");
            for(var record:d.path("records"))if(text(record,"kind").equals("SAMPLE")&&text(record,"state").equals("REVIEWED")){var sample=record.path("document");lines.add("第"+record.path("sequence").asInt()+"轮样品 · "+text(sample,"supplier"));for(var result:sample.path("results")){String label=switch(text(result,"conclusion")){case "PASS"->"合格";case "FIX"->"需改进";default->"不合格";};lines.add(label+"："+text(result,"evidence"));if(!text(result,"reason").isBlank())lines.add("问题："+text(result,"reason"));}}
            lines.add("详细验收记录与文件校验摘要见同包交接资料.json。");
            PDPageContentStream stream=null;float y=0;
            try{for(String raw:lines)for(int offset=0;offset<Math.max(1,raw.length());offset+=36){String line=raw.substring(Math.min(offset,raw.length()),Math.min(offset+36,raw.length())).replaceAll("[\\p{Cntrl}]"," ");if(stream==null||y<55){if(stream!=null)stream.close();var page=new PDPage();document.addPage(page);stream=new PDPageContentStream(document,page);y=780;}stream.beginText();stream.setFont(font,12);stream.newLineAtOffset(42,y);StringBuilder safe=new StringBuilder();for(int cp:line.codePoints().toArray())safe.appendCodePoint(font.hasGlyph(cp)?cp:0x25a1);stream.showText(safe.toString());stream.endText();y-=24;}}finally{if(stream!=null)stream.close();}document.save(output);
        }
    }
}
