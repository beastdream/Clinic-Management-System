package com.clinicmanagement.inventory.service;

import com.clinicmanagement.inventory.entity.MedicineBatch;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FefoAllocatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 5);

    private static MedicineBatch batch(String code, LocalDate expiry, int qty, String status) {
        MedicineBatch b = new MedicineBatch();
        b.setId("id-" + code);
        b.setBatchCode(code);
        b.setMedicineId("med-1");
        b.setExpiryDate(expiry);
        b.setCurrentQuantity(qty);
        b.setInitialQuantity(qty);
        b.setStatus(status);
        b.setCreatedAt(Instant.parse("2026-01-01T00:00:00Z"));
        return b;
    }

    @Test
    void takesEverythingFromEarliestExpiringBatchWhenEnough() {
        MedicineBatch late = batch("LATE", TODAY.plusDays(300), 100, MedicineBatch.STATUS_ACTIVE);
        MedicineBatch early = batch("EARLY", TODAY.plusDays(30), 50, MedicineBatch.STATUS_ACTIVE);

        List<FefoAllocator.Allocation> result = FefoAllocator.allocate(List.of(late, early), 20, TODAY);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).batch().getBatchCode()).isEqualTo("EARLY");
        assertThat(result.get(0).quantity()).isEqualTo(20);
    }

    @Test
    void splitsAcrossBatchesInExpiryOrder() {
        MedicineBatch b1 = batch("B1", TODAY.plusDays(10), 5, MedicineBatch.STATUS_ACTIVE);
        MedicineBatch b2 = batch("B2", TODAY.plusDays(20), 8, MedicineBatch.STATUS_ACTIVE);
        MedicineBatch b3 = batch("B3", TODAY.plusDays(30), 100, MedicineBatch.STATUS_ACTIVE);

        List<FefoAllocator.Allocation> result = FefoAllocator.allocate(List.of(b3, b1, b2), 20, TODAY);

        assertThat(result).extracting(a -> a.batch().getBatchCode()).containsExactly("B1", "B2", "B3");
        assertThat(result).extracting(FefoAllocator.Allocation::quantity).containsExactly(5, 8, 7);
        assertThat(FefoAllocator.totalAllocated(result)).isEqualTo(20);
    }

    @Test
    void skipsExpiredDepletedAndInactiveBatches() {
        MedicineBatch expired = batch("EXPIRED", TODAY.minusDays(1), 100, MedicineBatch.STATUS_ACTIVE);
        MedicineBatch empty = batch("EMPTY", TODAY.plusDays(5), 0, MedicineBatch.STATUS_DEPLETED);
        MedicineBatch writtenOff = batch("WRITTEN_OFF", TODAY.plusDays(6), 10, MedicineBatch.STATUS_EXPIRED);
        MedicineBatch good = batch("GOOD", TODAY.plusDays(90), 30, MedicineBatch.STATUS_ACTIVE);

        List<FefoAllocator.Allocation> result = FefoAllocator.allocate(List.of(expired, empty, writtenOff, good), 10, TODAY);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).batch().getBatchCode()).isEqualTo("GOOD");
        assertThat(FefoAllocator.totalUsable(List.of(expired, empty, writtenOff, good), TODAY)).isEqualTo(30);
    }

    @Test
    void batchExpiringTodayIsStillUsable() {
        MedicineBatch today = batch("TODAY", TODAY, 10, MedicineBatch.STATUS_ACTIVE);

        List<FefoAllocator.Allocation> result = FefoAllocator.allocate(List.of(today), 10, TODAY);

        assertThat(FefoAllocator.totalAllocated(result)).isEqualTo(10);
    }

    @Test
    void returnsPartialAllocationWhenStockIsInsufficient() {
        MedicineBatch b1 = batch("B1", TODAY.plusDays(10), 3, MedicineBatch.STATUS_ACTIVE);
        MedicineBatch b2 = batch("B2", TODAY.plusDays(20), 4, MedicineBatch.STATUS_ACTIVE);

        List<FefoAllocator.Allocation> result = FefoAllocator.allocate(List.of(b1, b2), 10, TODAY);

        assertThat(FefoAllocator.totalAllocated(result)).isEqualTo(7);
    }

    @Test
    void sameExpiryPrefersOlderBatch() {
        MedicineBatch newer = batch("NEWER", TODAY.plusDays(60), 10, MedicineBatch.STATUS_ACTIVE);
        newer.setCreatedAt(Instant.parse("2026-06-01T00:00:00Z"));
        MedicineBatch older = batch("OLDER", TODAY.plusDays(60), 10, MedicineBatch.STATUS_ACTIVE);
        older.setCreatedAt(Instant.parse("2026-02-01T00:00:00Z"));

        List<FefoAllocator.Allocation> result = FefoAllocator.allocate(List.of(newer, older), 5, TODAY);

        assertThat(result.get(0).batch().getBatchCode()).isEqualTo("OLDER");
    }

    @Test
    void rejectsNonPositiveQuantity() {
        assertThatThrownBy(() -> FefoAllocator.allocate(List.of(), 0, TODAY))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
