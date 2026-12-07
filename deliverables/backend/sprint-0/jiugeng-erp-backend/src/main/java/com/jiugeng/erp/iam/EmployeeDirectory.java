package com.jiugeng.erp.iam;

import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Public identity-only lookup; never exposes account credentials or administration fields. */
@Service
public class EmployeeDirectory {
    private final JdbcClient jdbc;
    public EmployeeDirectory(JdbcClient jdbc) { this.jdbc = jdbc; }
    public record Employee(String id, String name) {}
    public List<Employee> active() {
        return jdbc.sql("SELECT id,display_name FROM iam_user WHERE status='ENABLED' AND deleted_at IS NULL ORDER BY display_name,id")
            .query((r,n)->new Employee(r.getString(1),r.getString(2))).list();
    }
    public boolean active(String id) { return active().stream().anyMatch(e->e.id().equals(id)); }
    public String name(String id) { return jdbc.sql("SELECT display_name FROM iam_user WHERE id=:id").param("id",id).query(String.class).optional().orElse("已停用员工"); }
}
