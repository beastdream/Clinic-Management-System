package com.clinicmanagement.inventory.service;

import com.clinicmanagement.inventory.entity.MedicineBatch;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Thuật toán phân bổ xuất kho FEFO (First Expired, First Out) - thuần logic, không truy cập DB.
 * <p>
 * Lô có hạn dùng sớm nhất được lấy trước; cùng hạn dùng thì lô nhập trước lấy trước.
 * Lô đã quá hạn, đã hết hàng hoặc không ở trạng thái ACTIVE bị bỏ qua.
 * Kết quả có thể thiếu so với số lượng yêu cầu - bên gọi tự quyết định chặn hay không.
 */
public final class FefoAllocator {

    private FefoAllocator() {
    }

    public record Allocation(MedicineBatch batch, int quantity) {}

    private static final Comparator<MedicineBatch> FEFO_ORDER = Comparator
            .comparing(MedicineBatch::getExpiryDate)
            .thenComparing(MedicineBatch::getCreatedAt, Comparator.nullsLast(Comparator.<Instant>naturalOrder()))
            .thenComparing(MedicineBatch::getBatchCode, Comparator.nullsLast(Comparator.<String>naturalOrder()));

    public static List<Allocation> allocate(List<MedicineBatch> batches, int requestedQuantity, LocalDate today) {
        if (requestedQuantity <= 0) {
            throw new IllegalArgumentException("Số lượng cần xuất phải lớn hơn 0");
        }

        List<MedicineBatch> candidates = batches.stream()
                .filter(b -> b.isUsable(today))
                .sorted(FEFO_ORDER)
                .toList();

        List<Allocation> result = new ArrayList<>();
        int remaining = requestedQuantity;
        for (MedicineBatch batch : candidates) {
            if (remaining == 0) {
                break;
            }
            int take = Math.min(remaining, batch.getCurrentQuantity());
            result.add(new Allocation(batch, take));
            remaining -= take;
        }
        return result;
    }

    public static int totalAllocated(List<Allocation> allocations) {
        return allocations.stream().mapToInt(Allocation::quantity).sum();
    }

    public static int totalUsable(List<MedicineBatch> batches, LocalDate today) {
        return batches.stream().filter(b -> b.isUsable(today)).mapToInt(MedicineBatch::getCurrentQuantity).sum();
    }
}
