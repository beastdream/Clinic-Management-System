package com.clinicmanagement.common.controller;

import com.clinicmanagement.admin.service.SystemSettingService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * /api/v1/health không cần đăng nhập, nên không được để lộ địa chỉ hay tài khoản database.
 */
class HealthControllerTest {

    private static final String DB_HOST = "db.noi-bo.example";

    private final DataSource dataSource = mock(DataSource.class);
    private final HealthController controller = new HealthController(dataSource, mock(SystemSettingService.class));

    @Test
    @DisplayName("Kết nối được: báo CONNECTED nhưng không trả địa chỉ database")
    void connectedResponseHidesDatabaseAddress() throws Exception {
        Connection connection = mock(Connection.class);
        DatabaseMetaData metaData = mock(DatabaseMetaData.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getMetaData()).thenReturn(metaData);
        when(metaData.getDatabaseProductName()).thenReturn("MySQL");
        when(metaData.getURL()).thenReturn("jdbc:mysql://" + DB_HOST + ":3306/clinic_management");

        Map<String, Object> data = controller.checkHealth().getBody().getData();

        assertThat(data).containsEntry("status", "UP");
        assertThat(data.get("database").toString()).contains("CONNECTED", "MySQL");
        assertThat(data.toString()).doesNotContain(DB_HOST, "jdbc:", "clinic_management");
    }

    @Test
    @DisplayName("Mất kết nối: báo DEGRADED nhưng không trả nguyên văn lỗi của MySQL")
    void disconnectedResponseHidesDriverError() throws Exception {
        when(dataSource.getConnection())
                .thenThrow(new SQLException("Access denied for user 'clinic_app'@'" + DB_HOST + "'"));

        Map<String, Object> data = controller.checkHealth().getBody().getData();

        assertThat(data).containsEntry("status", "DEGRADED");
        assertThat(data.get("database").toString()).contains("DISCONNECTED");
        assertThat(data.toString()).doesNotContain(DB_HOST, "clinic_app", "Access denied");
    }
}
