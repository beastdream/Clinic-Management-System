package com.clinicmanagement.inventory.service;

import com.clinicmanagement.audit.entity.AuditLog;
import com.clinicmanagement.audit.repository.AuditLogRepository;
import com.clinicmanagement.security.SecurityContextHelper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Ghi nhật ký kiểm toán cho các thao tác nhạy cảm của kho dược (nhập kho, hủy phiếu, điều chỉnh kiểm kê...).
 * Được gọi bên trong transaction nghiệp vụ: nếu ghi audit thất bại thì nghiệp vụ cũng rollback.
 */
@Service
public class PharmacyAuditService {

    private final AuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    public PharmacyAuditService(AuditLogRepository auditLogRepository, ObjectMapper objectMapper) {
        this.auditLogRepository = auditLogRepository;
        this.objectMapper = objectMapper;
    }

    public void record(String action, String entityName, String entityId, Object oldValues, Object newValues) {
        AuditLog audit = new AuditLog();
        SecurityContextHelper.getCurrentUser().ifPresentOrElse(user -> {
            audit.setUserId(user.getId());
            audit.setUsername(user.getUsername());
            audit.setRoleName(truncate(String.join(",", user.getRoles()), 50));
        }, () -> {
            audit.setUsername("SYSTEM");
            audit.setRoleName("SYSTEM");
        });
        audit.setAction(truncate(action, 30));
        audit.setEntityName(truncate(entityName, 50));
        audit.setEntityId(entityId);
        audit.setOldValues(toJson(oldValues));
        audit.setNewValues(toJson(newValues));

        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            HttpServletRequest request = attributes.getRequest();
            String forwarded = request.getHeader("X-Forwarded-For");
            String ip = forwarded != null && !forwarded.isBlank() ? forwarded.split(",")[0].trim() : request.getRemoteAddr();
            audit.setIpAddress(truncate(ip, 45));
            audit.setUserAgent(truncate(request.getHeader("User-Agent"), 255));
        }

        auditLogRepository.save(audit);
    }

    private String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
