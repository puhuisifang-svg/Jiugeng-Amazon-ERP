package com.jiugeng.erp.development;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jiugeng.erp.iam.AuthenticatedActor;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest(properties={"app.development.storage-dir=${java.io.tmpdir}/jiugeng-erp117-tests",
        "spring.datasource.url=jdbc:h2:mem:visual-development-test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class FactorySamplingTest {
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired VisualDevelopment work;
    @Autowired DevelopmentWorklist home;
    private final String project=uuid(), owner=uuid(), shared=uuid(), special=uuid(), reference=uuid();
    private String design;
    private final AuthenticatedActor actor=new AuthenticatedActor(){
        public String userId(){return owner;}
        public String displayName(){return "合成测试员";}
        public String loginName(){return "factory-test";}
    };

    private static String uuid(){return UUID.randomUUID().toString();}
    private ObjectNode data(){return json.createObjectNode();}
    private void file(String id,String category,String style){
        jdbc.update("INSERT INTO development_file(id,project_id,actor_id,name,category,style_id,media_type,size_bytes,state) VALUES(?,?,?,?,?,?,'image/png',100,'READY')",
                id,project,owner,id+".png",category,style);
    }
    @BeforeEach void prepare(){
        var doc=data();
        doc.putArray("styles").addObject().put("id","a").put("name","合成款 A");
        doc.withArray("styles").addObject().put("id","b").put("name","合成款 B");
        doc.putArray("requirements").addObject().put("id","req").put("name","检查缝线");
        doc.putArray("specifications");
        jdbc.update("INSERT INTO development_project(id,title,owner_id,state,stage,revision,document_json) VALUES(?,?,?,'ACTIVE','SAMPLE',1,?)",
                project,"合成任务",owner,doc.toString());
        file(shared,"DESIGN","");file(special,"DESIGN","a");file(reference,"REFERENCE","");
        doc.putArray("previewIds").add(shared).add(special).add(reference);
        doc.set("files",json.valueToTree(work.files(project)));
        design=work.insert(project,"DESIGN","CONFIRMED",doc);
    }
    private VisualDevelopment.Command command(String action,ObjectNode input){
        return new VisualDevelopment.Command(uuid(),work.project(project,false).revision(),action,input);
    }
    private void run(String action,ObjectNode input){work.command(project,command(action,input),actor,true);}
    private List<DevelopmentWorklist.FactoryItem> queue(){
        return home.factory().stream().filter(r->r.projectId().equals(project)).toList();
    }
    private ObjectNode issue(String... styles){
        var input=data().put("designId",design).put("workNote","改用双线");
        input.set("styleIds",json.valueToTree(styles));return input;
    }

    @Test void selectsOnlyIssuedStylesAndApplicableDrawings(){
        assertThat(queue()).isEmpty();
        var request=command("ISSUE_SAMPLES",issue("a","b"));
        work.command(project,request,actor,true);
        work.command(project,request,actor,true);
        assertThat(queue()).hasSize(2);
        var samples=work.records(project,"SAMPLE");
        assertThat(samples).hasSize(2);
        for(var s:samples){
            assertThat(s.document().path("workNote").asText()).isEqualTo("改用双线");
            var ids=VisualDevelopment.strings(s.document().path("previewIds"));
            if("a".equals(s.document().path("styleId").asText()))assertThat(ids).containsExactly(shared,special);
            else assertThat(ids).containsExactly(shared);
        }
        jdbc.update("UPDATE development_project SET state='PAUSED' WHERE id=?",project);
        assertThat(queue()).isEmpty();
    }
    @Test void duplicateOrForgedOrderCannotOverwriteAnIssuedJob(){
        run("ISSUE_SAMPLES",issue("a"));
        var order=work.records(project,"SAMPLE").getFirst();
        assertThatThrownBy(()->run("ISSUE_SAMPLES",issue("a"))).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->run("ISSUE_SAMPLES",issue("z"))).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->run("SAVE_SAMPLE",order.document().deepCopy().put("id",order.id()))).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->run("SAVE_SAMPLE",order.document())).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->run("ANNOTATE",data().put("sampleId",order.id()))).isInstanceOf(ResponseStatusException.class);
        assertThat(work.records(project,"SAMPLE")).hasSize(1);
    }
    @Test void questionsBlockReturnUntilAnsweredAndAcknowledgedAndPhotosAreScoped(){
        run("ISSUE_SAMPLES",issue("b"));
        String sample=queue().getFirst().id();
        var input=data().put("sampleId",sample);
        run("START_SAMPLE",input);
        assertThat(queue().getFirst().remark()).isEqualTo("制作中");
        var question=input.deepCopy().put("x",0.2).put("y",0.8).put("description","此处改双线吗").put("fileId",special);
        assertThatThrownBy(()->run("SAMPLE_QUESTION",question)).isInstanceOf(ResponseStatusException.class);
        run("SAMPLE_QUESTION",question.put("fileId",shared));
        var ticket=work.records(project,"ANNOTATION").getFirst();
        assertThat(ticket.document().path("x").asDouble()).isEqualTo(0.2);
        assertThat(queue().getFirst().remark()).isEqualTo("等设计答复");
        String photo=uuid(),other=uuid();file(photo,"SAMPLE","b");file(other,"SAMPLE","a");
        var send=input.deepCopy();send.putArray("photoIds").add(photo);
        assertThatThrownBy(()->run("RETURN_SAMPLE",send)).isInstanceOf(ResponseStatusException.class);
        run("RESOLVE_ANNOTATION",data().put("id",ticket.id()).put("reply","是，请用双线"));
        assertThat(queue().getFirst().remark()).isEqualTo("答复待确认");
        assertThatThrownBy(()->run("RETURN_SAMPLE",send)).isInstanceOf(ResponseStatusException.class);
        run("ACK_SAMPLE_REPLY",input.deepCopy().put("id",ticket.id()));
        var wrong=input.deepCopy();wrong.putArray("photoIds").add(other);
        assertThatThrownBy(()->run("RETURN_SAMPLE",wrong)).isInstanceOf(ResponseStatusException.class);
        run("RETURN_SAMPLE",send);
        assertThat(queue()).isEmpty();
        var returned=work.entry(project,sample,"SAMPLE");
        assertThat(returned.state()).isEqualTo("RECEIVED");
        assertThat(returned.document().at("/results/0/photoIds/0").asText()).isEqualTo(photo);
        var review=data().put("id",sample);
        var result=review.putArray("results").addObject().put("styleId","b").put("conclusion","PASS").put("evidence","双线正确").put("final",true);
        result.putArray("checks").addObject().put("requirementId","req").put("result","PASS");
        result.putArray("photoIds").add(other);
        assertThatThrownBy(()->run("REVIEW_SAMPLE",review)).isInstanceOf(ResponseStatusException.class);
        result.putArray("photoIds").add(photo);
        assertThatThrownBy(()->work.command(project,command("REVIEW_SAMPLE",review),actor,false))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("403");
        run("REVIEW_SAMPLE",review);
        assertThat(work.project(project,false).document().at("/finalSamples/b").asText()).isEqualTo(sample);
    }

    private String confirmNext() {
        var drawing=work.entry(project,design,"DESIGN").document().deepCopy()
                .put("noSourceReason","新版尺寸已确认");
        drawing.putArray("requirements").addObject().put("id","new-req").put("name","检查新版规格");
        drawing.putArray("dimensionIds").add(shared);
        String next=work.insert(project,"DESIGN","PENDING",drawing);
        run("CONFIRM_DESIGN",data().put("id",next));
        return next;
    }

    private VisualDevelopment.Entry order(String style){
        return work.records(project,"SAMPLE").stream()
                .filter(e->style.equals(e.document().path("styleId").asText())).findFirst().orElseThrow();
    }

    private ObjectNode returnedReview(String id,String key,String conclusion){
        String photo=uuid();
        file(photo,"SAMPLE",key);
        var start=data().put("sampleId",id);
        run("START_SAMPLE",start);
        start.putArray("photoIds").add(photo);
        run("RETURN_SAMPLE",start);
        var review=data().put("id",id);
        var result=review.putArray("results").addObject().put("styleId",key)
                .put("final","PASS".equals(conclusion)).put("conclusion",conclusion)
                .put("evidence","核对原版规格").put("reason","调整车线");
        result.putArray("checks").addObject().put("requirementId","req").put("result",conclusion.equals("PASS")?"PASS":"FAIL");
        result.putArray("photoIds").add(photo);
        return review;
    }

    @Test void newTemplateAndPartialDispatchDoNotChangeAnotherStylesPendingReview(){
        run("ISSUE_SAMPLES",issue("a","b"));
        String originalA=order("a").id(),originalB=order("b").id();
        var review=returnedReview(originalB,"b","PASS");
        String next=confirmNext();
        assertThat(queue()).extracting(DevelopmentWorklist.FactoryItem::id).containsExactly(originalA);
        assertThatThrownBy(()->run("ISSUE_SAMPLES",issue("a").put("designId",next)))
                .isInstanceOf(ResponseStatusException.class);
        run("ISSUE_SAMPLES",issue("a").put("designId",next).put("replaceEarlier",true));
        assertThat(work.entry(project,originalA,"SAMPLE").state()).isEqualTo("SUPERSEDED");
        assertThat(order("a").document().path("designId").asText()).isEqualTo(next);
        assertThat(order("b").state()).isEqualTo("RECEIVED");
        run("REVIEW_SAMPLE",review);
        var p=work.project(project,false);
        assertThat(p.document().at("/finalSamples/b").asText()).isEqualTo(originalB);
        assertThat(p.document().at("/styleDesignIds/b").asText()).isEqualTo(design);
        assertThat(work.readiness(p)).allMatch(s->!s.contains("款 B"));
        assertThatThrownBy(()->run("ISSUE_SAMPLES",issue("b").put("designId",next).put("replaceEarlier",true)))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test void ticketCorrectionAndReworkUseOnlyItsOwnIssuedVersion(){
        run("ISSUE_SAMPLES",issue("a","b"));
        String b=order("b").id();
        run("SAMPLE_QUESTION",data().put("sampleId",b).put("fileId",shared).put("x",0.4).put("y",0.6)
                .put("description","确认加固位置"));
        String ticket=work.records(project,"ANNOTATION").getFirst().id();
        String next=confirmNext();
        assertThat(queue()).hasSize(2);
        var reply=data().put("id",ticket).put("reply","向内移 2 cm").put("reviseInstruction",true);
        assertThatThrownBy(()->work.command(project,command("RESOLVE_ANNOTATION",reply),actor,false))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("403");
        run("RESOLVE_ANNOTATION",reply);
        String revised=order("b").document().path("designId").asText();
        assertThat(revised).isNotIn(design,next);
        assertThat(order("a").document().path("designId").asText()).isEqualTo(design);
        assertThat(work.current(project).id()).isEqualTo(next);
        assertThat(work.entry(project,revised,"DESIGN").document().path("parentDesignId").asText()).isEqualTo(design);
        assertThat(queue()).filteredOn(row->row.id().equals(b)).extracting(DevelopmentWorklist.FactoryItem::remark)
                .containsExactly("答复待确认");
        run("ACK_SAMPLE_REPLY",data().put("sampleId",b).put("id",ticket));
        var retry=command("REVIEW_SAMPLE",returnedReview(b,"b","FIX").put("reissue",true));
        work.command(project,retry,actor,true);
        work.command(project,retry,actor,true);
        assertThat(queue()).hasSize(2);
        assertThat(order("b").document().path("round").asInt()).isEqualTo(2);
        assertThat(order("b").document().path("designId").asText()).isEqualTo(revised);
        assertThat(order("b").document().path("workNote").asText()).isEqualTo("调整车线");
        assertThat(work.entry(project,b,"SAMPLE").state()).isEqualTo("REVIEWED");
    }

    @Test void referenceAndWrongStyleCannotStandInForDimensionDrawing(){
        var draft=data();
        draft.putArray("previewIds").add(shared).add(reference);
        draft.putArray("dimensionIds").add(reference);
        assertThatThrownBy(()->run("SAVE_DESIGN",draft)).isInstanceOf(ResponseStatusException.class);
        var proposed=work.entry(project,design,"DESIGN").document().deepCopy();
        proposed.putArray("dimensionIds").add(special);
        work.update(work.entry(project,design,"DESIGN"),"CONFIRMED",proposed);
        assertThatThrownBy(()->run("ISSUE_SAMPLES",issue("b"))).isInstanceOf(ResponseStatusException.class);
        assertThat(queue()).isEmpty();
    }
}
