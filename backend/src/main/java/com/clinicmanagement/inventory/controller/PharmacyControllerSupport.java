package com.clinicmanagement.inventory.controller;

import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.security.SecurityContextHelper;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Tiện ích dùng chung cho các controller của phân hệ Dược.
 */
final class PharmacyControllerSupport {

    /** Dược sĩ thao tác nghiệp vụ; Admin chỉ được xem (theo ma trận RBAC MEDICINE:MANAGE). */
    static final String CAN_READ = "hasAnyRole('PHARMACIST', 'ADMIN')";
    static final String CAN_WRITE = "hasRole('PHARMACIST')";

    private PharmacyControllerSupport() {
    }

    static String currentUserId() {
        return SecurityContextHelper.getCurrentUserId()
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
    }

    static Pageable page(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
    }

    static Pageable page(int page, int size, Sort sort) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), sort);
    }
}
