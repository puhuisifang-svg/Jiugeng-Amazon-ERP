package com.jiugeng.erp.customer;

import static org.assertj.core.api.Assertions.assertThat;
import java.sql.DriverManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

class CustomerOrderMigrationTest {
    @Test void confirmsOnlyLiveDraftsAndPreservesTheirContents() throws Exception {
        String url="jdbc:h2:mem:order-confirm-migration;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        Flyway.configure().dataSource(url,"sa","").locations("classpath:db/migration").target("112").load().migrate();
        try(var c=DriverManager.getConnection(url,"sa","");var s=c.createStatement()) {
            s.executeUpdate("INSERT INTO customer(id,name,status,created_by,updated_by) VALUES('synthetic-c','合成客户','ACTIVE','test','test')");
            for(String id:new String[]{"live","deleted","confirmed","cancelled"}) {
                s.executeUpdate("INSERT INTO customer_order(id,order_number,customer_id,customer_name,source,invoice_required,order_date,delivery_date,payload,invoice_title_snapshot,net_amount,tax_amount,total_amount,version) VALUES('"+id+"','SYN-"+id+"','synthetic-c','合成客户','OFFLINE',FALSE,CURRENT_DATE,CURRENT_DATE,'{\"remark\":\"保留备注\"}','{}',10,0,10,7)");
            }
            s.executeUpdate("UPDATE customer_order SET deleted=TRUE WHERE id='deleted'");
            s.executeUpdate("UPDATE customer_order SET status='CONFIRMED' WHERE id='confirmed'");
            s.executeUpdate("UPDATE customer_order SET status='CANCELLED' WHERE id='cancelled'");
        }
        Flyway.configure().dataSource(url,"sa","").locations("classpath:db/migration").load().migrate();
        try(var c=DriverManager.getConnection(url,"sa","");var s=c.createStatement()) {
            try(var r=s.executeQuery("SELECT status,version,payload,total_amount FROM customer_order WHERE id='live'")) {
                assertThat(r.next()).isTrue();assertThat(r.getString(1)).isEqualTo("CONFIRMED");assertThat(r.getLong(2)).isEqualTo(8);
                assertThat(r.getString(3)).isEqualTo("{\"remark\":\"保留备注\"}");assertThat(r.getBigDecimal(4)).isEqualByComparingTo("10");
            }
            try(var r=s.executeQuery("SELECT COUNT(*) FROM customer_order WHERE version=7 AND ((id='deleted' AND status='DRAFT' AND deleted=TRUE) OR (id='confirmed' AND status='CONFIRMED') OR (id='cancelled' AND status='CANCELLED'))")) {
                r.next();assertThat(r.getInt(1)).isEqualTo(3);
            }
            s.executeUpdate("INSERT INTO customer_order(id,order_number,customer_id,customer_name,source,invoice_required,order_date,delivery_date,payload,invoice_title_snapshot,net_amount,tax_amount,total_amount) VALUES('new','SYN-NEW','synthetic-c','合成客户','OFFLINE',FALSE,CURRENT_DATE,CURRENT_DATE,'{}','{}',10,0,10)");
            try(var r=s.executeQuery("SELECT status FROM customer_order WHERE id='new'")) {r.next();assertThat(r.getString(1)).isEqualTo("CONFIRMED");}
        }
        assertThat(Flyway.configure().dataSource(url,"sa","").locations("classpath:db/migration").load().migrate().migrationsExecuted).isZero();
    }
    @Test void addingDecimalQuantitiesPreservesExistingIntRangeAndUnits() throws Exception {
        String url="jdbc:h2:mem:order-precision-migration;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        Flyway.configure().dataSource(url,"sa","").locations("classpath:db/migration").target("41").load().migrate();
        try(var c=DriverManager.getConnection(url,"sa","");var s=c.createStatement()) {
            s.executeUpdate("INSERT INTO product(id,product_code,product_code_normalized,name_zh,status,created_by,updated_by) VALUES('synthetic-p','SYN-P','SYN-P','合成产品','ACTIVE','test','test')");
            s.executeUpdate("INSERT INTO dashboard_today_shipment(id,ship_date,product_id,product_code_snapshot,product_name_snapshot,quantity,quantity_unit,box_count,latest_ship_at,status,created_by,updated_by) VALUES('synthetic-t',CURRENT_DATE,'synthetic-p','SYN-P','合成产品',2147483647,'SET',1,CURRENT_TIMESTAMP,'ACTIVE','test','test')");
        }
        Flyway.configure().dataSource(url,"sa","").locations("classpath:db/migration").load().migrate();
        try(var c=DriverManager.getConnection(url,"sa","");var s=c.createStatement()) {
            try(var r=s.executeQuery("SELECT quantity,quantity_unit,order_allocation_id FROM dashboard_today_shipment WHERE id='synthetic-t'")) {
                assertThat(r.next()).isTrue();assertThat(r.getBigDecimal(1)).isEqualByComparingTo("2147483647");assertThat(r.getString(2)).isEqualTo("SET");assertThat(r.getString(3)).isNull();
            }
            s.executeUpdate("UPDATE dashboard_today_shipment SET quantity=1.125,quantity_unit='米' WHERE id='synthetic-t'");
            try(var r=s.executeQuery("SELECT quantity FROM dashboard_today_shipment WHERE id='synthetic-t'")){r.next();assertThat(r.getBigDecimal(1)).isEqualByComparingTo("1.125");}
        }
        assertThat(Flyway.configure().dataSource(url,"sa","").locations("classpath:db/migration").load().migrate().migrationsExecuted).isZero();
    }
}
