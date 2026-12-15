package com.jiugeng.erp.development;

import static org.assertj.core.api.Assertions.assertThat;
import java.nio.file.Files;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:development-export-recovery;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "app.development.storage-dir=${java.io.tmpdir}/jiugeng-export-recovery-tests"
})
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class DevelopmentExportsTest {
    @Autowired DevelopmentExports exports;
    @Autowired DevelopmentFiles files;
    @Autowired VisualDevelopment work;
    @Autowired JdbcTemplate jdbc;
    DevelopmentExports worker;

    @BeforeEach void pauseTimer() throws Exception {
        worker = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(exports);
        for (int i = 0; i < 100; i++) {
            if (worker.running.compareAndSet(false, true)) return;
            Thread.sleep(50);
        }
        throw new AssertionError("Export worker did not become idle");
    }

    @Test void persistsFailureAfterRollbackAndProcessesTheNextJob() throws Exception {
        var broken = queue(true);
        processOnce();
        assertThat(state(broken.job())).isEqualTo("FAILED");
        assertThat(work.entry(broken.project(), broken.job(), "EXPORT").document().path("error").asText()).isNotBlank();
        var healthy = queue(false);
        processOnce();
        assertThat(state(healthy.job())).isEqualTo("READY");
        assertThat(Files.size(files.path(healthy.job(), ".zip"))).isPositive();
        assertThat(state(broken.job())).isEqualTo("FAILED");
    }

    @Test void doesNotExportAProjectDeletedWhileItsJobWasQueued() throws Exception {
        var queued = queue(false);
        jdbc.update("UPDATE development_project SET deleted_at=CURRENT_TIMESTAMP WHERE id=?", queued.project());
        processOnce();
        assertThat(state(queued.job())).isEqualTo("FAILED");
        assertThat(Files.exists(files.path(queued.job(), ".zip"))).isFalse();
        assertThat(work.records(queued.project(), "HANDOVER")).hasSize(1);
    }

    private record Job(String project, String job) {}
    private Job queue(boolean missingFile) {
        String project = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO development_project(id,title,owner_id,state,stage,revision,document_json) VALUES(?,?,?,'COMPLETED','HANDOVER',1,'{}')",
            project, "合成导出恢复项目", "synthetic-owner");
        var snapshot = work.mapper().createObjectNode();
        snapshot.putObject("project").put("title", "合成导出恢复项目");
        var attachments = snapshot.putArray("files");
        if (missingFile) attachments.addObject().put("id", UUID.randomUUID().toString()).put("name", "synthetic-missing.png");
        work.insert(project, "HANDOVER", "COMPLETED", snapshot);
        return new Job(project, work.insert(project, "EXPORT", "QUEUED", work.mapper().createObjectNode()));
    }
    private String state(String job) {
        return jdbc.queryForObject("SELECT state FROM development_record WHERE id=?", String.class, job);
    }
    private void processOnce() throws Exception {
        worker.running.set(false);
        exports.poll();
        for (int i = 0; i < 200 && worker.running.get(); i++) Thread.sleep(50);
        assertThat(worker.running.get()).isFalse();
    }
}
