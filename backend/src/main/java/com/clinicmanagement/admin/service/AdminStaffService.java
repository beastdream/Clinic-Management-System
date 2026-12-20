package com.clinicmanagement.admin.service;

import com.clinicmanagement.admin.dto.StaffDtos.*;
import com.clinicmanagement.audit.entity.AuditLog;
import com.clinicmanagement.audit.repository.AuditLogRepository;
import com.clinicmanagement.clinic.entity.Room;
import com.clinicmanagement.clinic.entity.Specialty;
import com.clinicmanagement.clinic.repository.RoomRepository;
import com.clinicmanagement.clinic.repository.SpecialtyRepository;
import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.notification.service.UserNotificationService;
import com.clinicmanagement.staff.entity.StaffProfile;
import com.clinicmanagement.staff.repository.StaffProfileRepository;
import com.clinicmanagement.user.entity.Role;
import com.clinicmanagement.user.entity.User;
import com.clinicmanagement.user.repository.RoleRepository;
import com.clinicmanagement.user.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AdminStaffService {

    private final StaffProfileRepository staffProfileRepository;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final SpecialtyRepository specialtyRepository;
    private final RoomRepository roomRepository;
    private final AdminAuditHelper auditHelper;
    private final PasswordEncoder passwordEncoder;
    private final SystemSettingService systemSettingService;
    private UserNotificationService userNotificationService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setUserNotificationService(UserNotificationService userNotificationService) {
        this.userNotificationService = userNotificationService;
    }

    private static final Set<String> VALID_STAFF_STATUSES = Set.of("ACTIVE", "ON_LEAVE", "TERMINATED");

    public AdminStaffService(StaffProfileRepository staffProfileRepository,
                             UserRepository userRepository,
                             RoleRepository roleRepository,
                             SpecialtyRepository specialtyRepository,
                             RoomRepository roomRepository,
                             AdminAuditHelper auditHelper,
                             PasswordEncoder passwordEncoder,
                             SystemSettingService systemSettingService) {
        this.staffProfileRepository = staffProfileRepository;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.specialtyRepository = specialtyRepository;
        this.roomRepository = roomRepository;
        this.auditHelper = auditHelper;
        this.passwordEncoder = passwordEncoder;
        this.systemSettingService = systemSettingService;
    }

    @Transactional(readOnly = true)
    public List<AdminStaffDto> getAllStaff() {
        List<StaffProfile> profiles = staffProfileRepository.findAll();
        Map<String, Specialty> specialtyMap = specialtyRepository.findAll().stream()
                .collect(Collectors.toMap(Specialty::getId, s -> s, (a, b) -> a));
        Map<String, Room> roomMap = roomRepository.findAll().stream()
                .collect(Collectors.toMap(Room::getId, r -> r, (a, b) -> a));
        Map<String, User> userMap = userRepository.findAll().stream()
                .collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));

        return profiles.stream().map(sp -> {
            User user = userMap.get(sp.getUserId());
            String username = user != null ? user.getUsername() : "—";
            String email = user != null ? user.getEmail() : null;
            List<String> roles = user != null && user.getRoles() != null
                    ? user.getRoles().stream().map(Role::getCode).sorted().collect(Collectors.toList())
                    : Collections.emptyList();

            String specName = sp.getSpecialtyId() != null && specialtyMap.containsKey(sp.getSpecialtyId())
                    ? specialtyMap.get(sp.getSpecialtyId()).getName()
                    : "—";

            String roomName = sp.getRoomId() != null && roomMap.containsKey(sp.getRoomId())
                    ? roomMap.get(sp.getRoomId()).getName()
                    : "—";

            return new AdminStaffDto(
                    sp.getId(),
                    sp.getUserId(),
                    username,
                    sp.getStaffCode(),
                    sp.getFullName(),
                    sp.getGender(),
                    sp.getDateOfBirth(),
                    sp.getPhone(),
                    email,
                    sp.getSpecialtyId(),
                    specName,
                    sp.getRoomId(),
                    roomName,
                    sp.getLicenseNumber(),
                    sp.getQualification(),
                    sp.getStatus() != null ? sp.getStatus() : "ACTIVE",
                    roles,
                    sp.getCreatedAt()
            );
        }).collect(Collectors.toList());
    }

    @Transactional
    public AdminStaffDto createStaff(CreateStaffRequest req, String adminUserId, String adminUsername) {
        String username = req.username().trim();
        String staffCode = req.staffCode().trim().toUpperCase();

        int minLen = systemSettingService.getPasswordMinLength();
        if (req.password() == null || req.password().length() < minLen) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Mật khẩu phải có độ dài tối thiểu " + minLen + " ký tự");
        }
        if (userRepository.existsByUsername(username)) {
            throw new BusinessException(ErrorCode.USERNAME_ALREADY_EXISTS, "Tên đăng nhập [" + username + "] đã được sử dụng");
        }
        if (staffProfileRepository.existsByStaffCode(staffCode)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Mã nhân viên [" + staffCode + "] đã tồn tại");
        }

        Set<Role> roles = resolveRolesStrictly(req.roles());

        // Tạo User
        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setEmail(req.email() != null && !req.email().isBlank() ? req.email().trim().toLowerCase() : null);
        user.setPhone(req.phone().trim());
        user.setStaff(true);
        user.setStatus("ACTIVE");
        user.setEmailVerifiedAt(Instant.now()); // Nhân viên do Admin tạo được kích hoạt luôn
        user.setRoles(roles);
        User savedUser = userRepository.save(user);

        // Tạo StaffProfile
        StaffProfile sp = new StaffProfile();
        sp.setUserId(savedUser.getId());
        sp.setStaffCode(staffCode);
        sp.setFullName(req.fullName().trim());
        sp.setGender(req.gender().toUpperCase());
        sp.setDateOfBirth(req.dateOfBirth());
        sp.setPhone(req.phone().trim());
        sp.setSpecialtyId(req.specialtyId() != null && !req.specialtyId().isBlank() ? req.specialtyId() : null);
        sp.setRoomId(req.roomId() != null && !req.roomId().isBlank() ? req.roomId() : null);
        sp.setLicenseNumber(req.licenseNumber() != null ? req.licenseNumber().trim() : null);
        sp.setQualification(req.qualification() != null ? req.qualification().trim() : null);
        sp.setStatus("ACTIVE");
        StaffProfile savedProfile = staffProfileRepository.save(sp);

        List<String> assignedRoleCodes = roles.stream().map(Role::getCode).sorted().toList();
        auditHelper.record(adminUserId, adminUsername, "CREATE", "staff_profiles", savedProfile.getId(),
                null,
                Map.of("staffCode", staffCode, "fullName", savedProfile.getFullName(),
                        "username", username, "roles", assignedRoleCodes));

        return getAllStaff().stream().filter(s -> s.id().equals(savedProfile.getId())).findFirst().orElse(null);
    }

    @Transactional
    public AdminStaffDto updateStaff(String id, UpdateStaffRequest req, String adminUserId, String adminUsername) {
        StaffProfile sp = staffProfileRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy hồ sơ nhân sự"));

        String normalizedStatus = req.status() != null && !req.status().isBlank()
                ? req.status().trim().toUpperCase()
                : sp.getStatus();
        if (normalizedStatus != null && !VALID_STAFF_STATUSES.contains(normalizedStatus)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Trạng thái nhân sự không hợp lệ: " + normalizedStatus);
        }

        Set<Role> resolvedRoles = resolveRolesStrictly(req.roles());
        List<String> newRoleCodes = resolvedRoles.stream().map(Role::getCode).sorted().toList();

        boolean isSelf = adminUserId != null && adminUserId.equals(sp.getUserId());
        if (isSelf && !newRoleCodes.contains("ROLE_ADMIN")) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Quản trị viên không thể tự gỡ vai trò ROLE_ADMIN của chính mình");
        }
        if (isSelf && "TERMINATED".equalsIgnoreCase(normalizedStatus)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Quản trị viên không thể tự chuyển trạng thái nghỉ việc cho chính mình");
        }

        String oldStatus = sp.getStatus();
        String oldFullName = sp.getFullName();
        List<String> oldRoleCodes = new ArrayList<>();

        sp.setFullName(req.fullName().trim());
        sp.setGender(req.gender().toUpperCase());
        sp.setDateOfBirth(req.dateOfBirth());
        sp.setPhone(req.phone().trim());
        sp.setSpecialtyId(req.specialtyId() != null && !req.specialtyId().isBlank() ? req.specialtyId() : null);
        sp.setRoomId(req.roomId() != null && !req.roomId().isBlank() ? req.roomId() : null);
        sp.setLicenseNumber(req.licenseNumber() != null ? req.licenseNumber().trim() : null);
        sp.setQualification(req.qualification() != null ? req.qualification().trim() : null);
        if (normalizedStatus != null) {
            sp.setStatus(normalizedStatus);
        }
        StaffProfile saved = staffProfileRepository.save(sp);

        // Cập nhật tài khoản User liên kết
        userRepository.findById(sp.getUserId()).ifPresent(user -> {
            if (user.getRoles() != null) {
                oldRoleCodes.addAll(user.getRoles().stream().map(Role::getCode).sorted().toList());
            }
            user.setPhone(req.phone().trim());
            if (req.email() != null && !req.email().isBlank()) {
                user.setEmail(req.email().trim().toLowerCase());
            }
            user.setRoles(resolvedRoles);
            if ("TERMINATED".equalsIgnoreCase(normalizedStatus)) {
                user.setStatus("SUSPENDED");
            } else if ("ACTIVE".equalsIgnoreCase(normalizedStatus)) {
                user.setStatus("ACTIVE");
            }
            userRepository.save(user);
        });

        auditHelper.record(adminUserId, adminUsername, "UPDATE", "staff_profiles", saved.getId(),
                Map.of("fullName", oldFullName, "status", oldStatus != null ? oldStatus : "ACTIVE", "roles", oldRoleCodes),
                Map.of("fullName", saved.getFullName(), "status", saved.getStatus(), "roles", newRoleCodes));

        if (userNotificationService != null && saved.getUserId() != null) {
            boolean rolesChanged = !oldRoleCodes.equals(newRoleCodes);
            boolean statusChanged = !Objects.equals(oldStatus, saved.getStatus());
            if (rolesChanged || statusChanged) {
                StringBuilder msg = new StringBuilder("Quản trị viên vừa cập nhật thông tin tài khoản nhân sự của bạn.");
                if (statusChanged) {
                    msg.append(" Trạng thái công tác: ").append(staffStatusLabel(saved.getStatus())).append(".");
                }
                if (rolesChanged) {
                    msg.append(" Vai trò hiện tại: ").append(String.join(", ", newRoleCodes)).append(".");
                }
                userNotificationService.notifyUser(
                        saved.getUserId(),
                        rolesChanged ? "ACCOUNT_ROLE_UPDATED" : "STAFF_STATUS_UPDATED",
                        UserNotificationService.SEVERITY_INFO,
                        "Cập nhật hồ sơ & phân quyền nhân sự",
                        msg.toString(),
                        "/",
                        saved.getId()
                );
            }
        }

        return getAllStaff().stream().filter(s -> s.id().equals(saved.getId())).findFirst().orElse(null);
    }

    @Transactional
    public void updateStaffStatus(String id, String status, String adminUserId, String adminUsername) {
        String normalized = status != null ? status.trim().toUpperCase() : "";
        if (!VALID_STAFF_STATUSES.contains(normalized)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Trạng thái nhân sự không hợp lệ: " + status);
        }

        StaffProfile sp = staffProfileRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy hồ sơ nhân sự"));

        if (adminUserId != null && adminUserId.equals(sp.getUserId()) && "TERMINATED".equalsIgnoreCase(normalized)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Quản trị viên không thể tự chuyển trạng thái nghỉ việc cho chính mình");
        }

        String oldStatus = sp.getStatus();
        sp.setStatus(normalized);
        staffProfileRepository.save(sp);

        userRepository.findById(sp.getUserId()).ifPresent(user -> {
            if ("TERMINATED".equalsIgnoreCase(normalized)) {
                user.setStatus("SUSPENDED");
            } else if ("ACTIVE".equalsIgnoreCase(normalized)) {
                user.setStatus("ACTIVE");
            }
            userRepository.save(user);
        });

        auditHelper.record(adminUserId, adminUsername, "UPDATE", "staff_profiles", sp.getId(),
                Map.of("fullName", sp.getFullName(), "status", oldStatus != null ? oldStatus : "ACTIVE"),
                Map.of("fullName", sp.getFullName(), "status", normalized));

        if (userNotificationService != null && sp.getUserId() != null) {
            String severity = "ACTIVE".equals(normalized)
                    ? UserNotificationService.SEVERITY_SUCCESS
                    : UserNotificationService.SEVERITY_WARNING;
            userNotificationService.notifyUser(
                    sp.getUserId(),
                    "STAFF_STATUS_UPDATED",
                    severity,
                    "Trạng thái công tác đã thay đổi",
                    "Quản trị viên đã chuyển trạng thái công tác của bạn sang: " + staffStatusLabel(normalized) + ".",
                    "/",
                    sp.getId()
            );
        }
    }

    private String staffStatusLabel(String status) {
        if ("ON_LEAVE".equalsIgnoreCase(status)) return "Nghỉ phép";
        if ("TERMINATED".equalsIgnoreCase(status)) return "Đã thôi việc";
        return "Đang công tác";
    }

    private Set<Role> resolveRolesStrictly(List<String> requestedRoles) {
        if (requestedRoles == null || requestedRoles.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Phải chọn ít nhất một vai trò hợp lệ cho nhân sự");
        }
        Set<Role> roles = new HashSet<>();
        for (String roleCode : requestedRoles) {
            if (roleCode == null || roleCode.isBlank()) {
                continue;
            }
            String normalized = roleCode.trim().toUpperCase();
            String code = normalized.startsWith("ROLE_") ? normalized : "ROLE_" + normalized;
            Role role = roleRepository.findByCode(code)
                    .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_REQUEST, "Vai trò [" + code + "] không tồn tại trong hệ thống"));
            roles.add(role);
        }
        if (roles.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Phải chọn ít nhất một vai trò hợp lệ cho nhân sự");
        }
        return roles;
    }
}

