package com.clinicmanagement.common.sequence;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.function.Predicate;

/**
 * Sinh mã nghiệp vụ tuần tự theo tiền tố (VD: {@code LH-20261217-001}) an toàn khi nhiều người thao tác cùng lúc.
 *
 * <p>Mỗi lần lấy số chạy trong transaction riêng (REQUIRES_NEW) và tăng nguyên tử bằng
 * {@code INSERT ... ON DUPLICATE KEY UPDATE}, nên hai request đồng thời không bao giờ nhận cùng một số,
 * và khóa dòng bộ đếm được nhả ngay thay vì giữ suốt nghiệp vụ. Số bị bỏ qua khi nghiệp vụ rollback là chấp nhận được.</p>
 */
@Service
public class CodeSequenceService {

    private static final int MAX_ATTEMPTS = 10_000;

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate requiresNew;

    public CodeSequenceService(JdbcTemplate jdbcTemplate, PlatformTransactionManager transactionManager) {
        this.jdbcTemplate = jdbcTemplate;
        this.requiresNew = new TransactionTemplate(transactionManager);
        this.requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * Lấy mã kế tiếp {@code prefix + số đệm 0 đủ width chữ số}.
     *
     * @param alreadyUsed kiểm tra mã đã tồn tại (dữ liệu cũ sinh trước khi có bộ đếm) để bỏ qua; có thể null
     */
    public String nextCode(String prefix, int width, Predicate<String> alreadyUsed) {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            long value = increment(prefix);
            String code = prefix + String.format("%0" + width + "d", value);
            if (alreadyUsed == null || !alreadyUsed.test(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Không sinh được mã mới cho tiền tố " + prefix);
    }

    private long increment(String key) {
        Long value = requiresNew.execute(status -> {
            jdbcTemplate.update(
                    "INSERT INTO code_sequences (seq_key, seq_value) VALUES (?, 1) "
                            + "ON DUPLICATE KEY UPDATE seq_value = seq_value + 1",
                    key);
            return jdbcTemplate.queryForObject(
                    "SELECT seq_value FROM code_sequences WHERE seq_key = ?", Long.class, key);
        });
        if (value == null) {
            throw new IllegalStateException("Bộ đếm mã không trả về giá trị cho " + key);
        }
        return value;
    }
}
