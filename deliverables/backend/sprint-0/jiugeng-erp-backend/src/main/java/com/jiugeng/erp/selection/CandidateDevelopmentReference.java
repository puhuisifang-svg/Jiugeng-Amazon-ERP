package com.jiugeng.erp.selection;

import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
@Component @Profile("!mock")
class CandidateDevelopmentReference {
    final JdbcClient jdbc;
    CandidateDevelopmentReference(JdbcClient jdbc){this.jdbc=jdbc;}
    @EventListener @Transactional
    public void linked(DevelopmentLinked event){jdbc.sql("UPDATE selection_candidate SET development_project_id=:p WHERE id=:id").param("p",event.projectId()).param("id",event.candidateId()).update();}
}
