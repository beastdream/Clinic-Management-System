package com.clinicmanagement.admin.service;

import com.clinicmanagement.audit.entity.AuditLog;
import com.clinicmanagement.audit.repository.AuditLogRepository;
import com.clinicmanagement.security.SecurityContextHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Tiện ích ghi nhận nhật ký kiểm toán chuẩn cho phân hệ Quản trị (ROLE_ADMIN).
 * Tự động thu thập userId, IP, User-Agent và tuần tự hóa oldValues/newValues an toàn bằng Jackson.
 */
@Component
public class AdminAuditHelper {

    private static final Logger log = LoggerFactory.getLogger(AdminAuditHelper.class);

    private final AuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    public AdminAuditHelper(AuditLogRepository auditLogRepository, ObjectMapper objectMapper) {
        this.auditLogRepository = auditLogRepository;
        this.objectMapper = objectMapper;
    }

    public void record(String adminUserId, String adminUsername, String action,
                       String entityName, String entityId, Object oldValues, Object newValues) {
        try {
            AuditLog audit = new AuditLog();
            String resolvedUserId = adminUserId != null
                    ? adminUserId
                    : SecurityContextHelper.getCurrentUserId().orElse(null);
            String resolvedUsername = (adminUsername != null && !adminUsername.isBlank())
                    ? adminUsername
                    : SecurityContextHelper.getCurrentUsername().orElse("admin");

            audit.setUserId(resolvedUserId);
            audit.setUsername(truncate(resolvedUsername, 50));
            audit.setRoleName("ROLE_ADMIN");
            audit.setAction(truncate(action, 50));
            audit.setEntityName(truncate(entityName, 50));
            audit.setEntityId(entityId);
            audit.setOldValues(toJson(oldValues));
            audit.setNewValues(toJson(newValues));

            if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
                HttpServletRequest http = attrs.getRequest();
                String forwarded = http.getHeader("X-Forwarded-For");
                String ip = forwarded != null && !forwarded.isBlank()
                        ? forwarded.split(",")[0].trim()
                        : http.getRemoteAddr();
                audit.setIpAddress(truncate(ip, 45));
                String ua = http.getHeader("User-Agent");
                audit.setUserAgent(truncate(ua, 255));
            }

            auditLogRepository.save(audit);
        } catch (Exception ex) {
            log.warn("Không thể lưu audit log [{}] cho {}:{}: {}", action, entityName, entityId, ex.getMessage());
        }
    }

    private String toJson(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof String s) {
            return s;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            return value.toString();
        }
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
