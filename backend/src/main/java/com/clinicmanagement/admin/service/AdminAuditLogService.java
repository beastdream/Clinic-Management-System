package com.clinicmanagement.admin.service;

import com.clinicmanagement.admin.dto.AdminAuditLogDto;
import com.clinicmanagement.audit.entity.AuditLog;
import com.clinicmanagement.audit.repository.AuditLogRepository;
import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class AdminAuditLogService {

    private final AuditLogRepository auditLogRepository;

    public AdminAuditLogService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional(readOnly = true)
    public List<AdminAuditLogDto> getAuditLogs(String action, String search, int limit) {
        List<AuditLog> allLogs = auditLogRepository.findAllByOrderByCreatedAtDesc();

        return allLogs.stream()
                .filter(l -> matchesActionFilter(l.getAction(), action))
                .filter(l -> {
                    if (search == null || search.isBlank()) return true;
                    String kw = search.trim().toLowerCase();
                    boolean userMatch = l.getUsername() != null && l.getUsername().toLowerCase().contains(kw);
                    boolean roleMatch = l.getRoleName() != null && l.getRoleName().toLowerCase().contains(kw);
                    boolean entityMatch = l.getEntityName() != null && l.getEntityName().toLowerCase().contains(kw);
                    boolean actionMatch = l.getAction() != null && l.getAction().toLowerCase().contains(kw);
                    boolean newValMatch = l.getNewValues() != null && l.getNewValues().toLowerCase().contains(kw);
                    boolean oldValMatch = l.getOldValues() != null && l.getOldValues().toLowerCase().contains(kw);
                    return userMatch || roleMatch || entityMatch || actionMatch || newValMatch || oldValMatch;
                })
                .limit(limit > 0 ? limit : 100)
                .map(this::mapToDto)
                .collect(Collectors.toList());
    }

    private boolean matchesActionFilter(String actualAction, String filter) {
        if (filter == null || filter.isBlank()) return true;
        if (actualAction == null) return false;
        String f = filter.trim().toUpperCase();
        String a = actualAction.trim().toUpperCase();
        if ("SECURITY_ALERT".equals(f)) {
            return a.equals("LOGIN_FAILED") || a.equals("ACCOUNT_LOCKED") || a.equals("SECURITY_ALERT");
        }
        if ("USER_SECURITY".equals(f)) {
            return a.equals("UNLOCK_USER") || a.equals("UPDATE_USER_STATUS") || a.equals("ADMIN_RESET_PASSWORD") || a.equals("UPDATE_SYSTEM_SETTINGS");
        }
        return a.equals(f);
    }

    @Transactional(readOnly = true)
    public AdminAuditLogDto getAuditLogById(String id) {
        AuditLog log = auditLogRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy nhật ký kiểm toán"));
        return mapToDto(log);
    }

    private AdminAuditLogDto mapToDto(AuditLog l) {
        return new AdminAuditLogDto(
                l.getId(),
                l.getUserId(),
                l.getUsername(),
                l.getRoleName(),
                l.getAction(),
                l.getEntityName(),
                l.getEntityId(),
                l.getOldValues(),
                l.getNewValues(),
                l.getIpAddress(),
                l.getUserAgent(),
                l.getCreatedAt()
        );
    }
}

