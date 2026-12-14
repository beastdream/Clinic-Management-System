package com.clinicmanagement.inventory.service;

import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.inventory.dto.PharmacyDtos.AdjustmentRequest;
import com.clinicmanagement.inventory.dto.PharmacyDtos.FefoAllocationLine;
import com.clinicmanagement.inventory.entity.InventoryTransaction;
import com.clinicmanagement.inventory.entity.Medicine;
import com.clinicmanagement.inventory.entity.MedicineBatch;
import com.clinicmanagement.inventory.repository.InventoryTransactionRepository;
import com.clinicmanagement.inventory.repository.MedicineBatchRepository;
import com.clinicmanagement.inventory.repository.MedicineRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StockServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 5);

    @Mock MedicineRepository medicineRepository;
    @Mock MedicineBatchRepository batchRepository;
    @Mock InventoryTransactionRepository transactionRepository;
    @Mock PharmacyAuditService auditService;

    private StockService stockService;
    private Medicine medicine;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(TODAY.atStartOfDay(ZONE).plusHours(9).toInstant(), ZONE);
        stockService = new StockService(medicineRepository, batchRepository, transactionRepository, auditService, clock);

        medicine = new Medicine();
        medicine.setId("med-1");
        medicine.setCode("THUOC_TEST");
        medicine.setName("Thuốc thử nghiệm 500mg");
        medicine.setUnit("VIEN");
        medicine.setCurrentStock(BigDecimal.valueOf(25));

        lenient().when(medicineRepository.findByIdForUpdate("med-1")).thenReturn(Optional.of(medicine));
        lenient().when(batchRepository.save(any(MedicineBatch.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static MedicineBatch batch(String code, LocalDate expiry, int qty) {
        MedicineBatch b = new MedicineBatch();
        b.setId("id-" + code);
        b.setMedicineId("med-1");
        b.setBatchCode(code);
        b.setExpiryDate(expiry);
        b.setInitialQuantity(qty);
        b.setCurrentQuantity(qty);
        b.setStatus(MedicineBatch.STATUS_ACTIVE);
        b.setCreatedAt(Instant.parse("2026-01-01T00:00:00Z"));
        return b;
    }

    // ---------- Xuất kho FEFO ----------

    @Test
    void deductFefo_depletesEarliestBatchThenTakesRemainderFromNext() {
        MedicineBatch early = batch("EARLY", TODAY.plusDays(20), 10);
        MedicineBatch late = batch("LATE", TODAY.plusDays(200), 15);
        when(batchRepository.findUsableBatchesForUpdate("med-1", TODAY)).thenReturn(List.of(early, late));

        List<FefoAllocationLine> lines = stockService.deductFefo("med-1", 12, "PRESCRIPTION", "rx-1", null, "user-1");

        assertThat(lines).extracting(FefoAllocationLine::batchCode).containsExactly("EARLY", "LATE");
        assertThat(lines).extracting(FefoAllocationLine::quantity).containsExactly(10, 2);
        assertThat(early.getCurrentQuantity()).isZero();
        assertThat(early.getStatus()).isEqualTo(MedicineBatch.STATUS_DEPLETED);
        assertThat(late.getCurrentQuantity()).isEqualTo(13);
        assertThat(late.getStatus()).isEqualTo(MedicineBatch.STATUS_ACTIVE);
        assertThat(medicine.getCurrentStock()).isEqualByComparingTo("13");

        ArgumentCaptor<InventoryTransaction> txCaptor = ArgumentCaptor.forClass(InventoryTransaction.class);
        verify(transactionRepository, times(2)).save(txCaptor.capture());
        assertThat(txCaptor.getAllValues()).extracting(InventoryTransaction::getQuantity).containsExactly(-10, -2);
        assertThat(txCaptor.getAllValues()).extracting(InventoryTransaction::getTransactionType)
                .containsOnly(InventoryTransaction.TYPE_DISPENSE);
    }

    @Test
    void deductFefo_insufficientStock_throwsAndChangesNothing() {
        MedicineBatch only = batch("ONLY", TODAY.plusDays(20), 5);
        when(batchRepository.findUsableBatchesForUpdate("med-1", TODAY)).thenReturn(List.of(only));

        assertThatThrownBy(() -> stockService.deductFefo("med-1", 6, "PRESCRIPTION", "rx-1", null, "user-1"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.INSUFFICIENT_MEDICINE_STOCK);

        assertThat(only.getCurrentQuantity()).isEqualTo(5);
        verify(batchRepository, never()).save(any());
        verify(transactionRepository, never()).save(any());
        verify(medicineRepository, never()).save(any());
    }

    // ---------- Nhập kho ----------

    @Test
    void receiveBatch_newBatch_increasesStockAndWritesImportTransaction() {
        when(batchRepository.findByMedicineIdAndBatchCodeForUpdate("med-1", "NEW01")).thenReturn(Optional.empty());

        MedicineBatch saved = stockService.receiveBatch(new StockService.ReceiveBatchCommand(
                "med-1", "NEW01", TODAY.minusDays(30), TODAY.plusDays(365),
                new BigDecimal("1000.00"), new BigDecimal("1500.00"), 40, "sup-1", "po-1", "user-1"));

        assertThat(saved.getCurrentQuantity()).isEqualTo(40);
        assertThat(saved.getInitialQuantity()).isEqualTo(40);
        assertThat(medicine.getCurrentStock()).isEqualByComparingTo("65");
        ArgumentCaptor<InventoryTransaction> txCaptor = ArgumentCaptor.forClass(InventoryTransaction.class);
        verify(transactionRepository).save(txCaptor.capture());
        assertThat(txCaptor.getValue().getTransactionType()).isEqualTo(InventoryTransaction.TYPE_IMPORT);
        assertThat(txCaptor.getValue().getQuantity()).isEqualTo(40);
        assertThat(txCaptor.getValue().getReferenceId()).isEqualTo("po-1");
    }

    @Test
    void receiveBatch_sameBatchCodeDifferentExpiry_isRejected() {
        MedicineBatch existing = batch("DUP", TODAY.plusDays(100), 10);
        when(batchRepository.findByMedicineIdAndBatchCodeForUpdate("med-1", "DUP")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> stockService.receiveBatch(new StockService.ReceiveBatchCommand(
                "med-1", "DUP", null, TODAY.plusDays(200), BigDecimal.ONE, null, 5, "sup-1", "po-1", "user-1")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.CONFLICT);
        assertThat(existing.getCurrentQuantity()).isEqualTo(10);
    }

    @Test
    void receiveBatch_expiredDate_isRejectedBeforeTouchingStock() {
        assertThatThrownBy(() -> stockService.receiveBatch(new StockService.ReceiveBatchCommand(
                "med-1", "OLD", null, TODAY, BigDecimal.ONE, null, 5, "sup-1", "po-1", "user-1")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_REQUEST);
        verify(medicineRepository, never()).findByIdForUpdate(anyString());
    }

    // ---------- Kiểm kê ----------

    @Test
    void adjustOut_moreThanCurrent_isRejected() {
        MedicineBatch b = batch("B1", TODAY.plusDays(50), 4);
        when(batchRepository.findMedicineIdById("id-B1")).thenReturn(Optional.of("med-1"));
        when(batchRepository.findByIdForUpdate("id-B1")).thenReturn(Optional.of(b));

        AdjustmentRequest request = new AdjustmentRequest("id-B1", "ADJUST_OUT", 5, "Kiểm kê cuối tháng thiếu hàng");

        assertThatThrownBy(() -> stockService.adjust(request, "user-1"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.INSUFFICIENT_MEDICINE_STOCK);
        assertThat(b.getCurrentQuantity()).isEqualTo(4);
        verifyNoInteractions(auditService);
    }

    @Test
    void writeOff_nonExpiredBatch_isRejected() {
        MedicineBatch b = batch("B1", TODAY.plusDays(50), 4);
        when(batchRepository.findMedicineIdById("id-B1")).thenReturn(Optional.of("med-1"));
        when(batchRepository.findByIdForUpdate("id-B1")).thenReturn(Optional.of(b));

        AdjustmentRequest request = new AdjustmentRequest("id-B1", "EXPIRE_WRITE_OFF", null, "Hủy lô theo biên bản số 01");

        assertThatThrownBy(() -> stockService.adjust(request, "user-1"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_REQUEST);
    }

    @Test
    void writeOff_expiredBatch_zeroesBatchReducesStockAndAudits() {
        MedicineBatch b = batch("B1", TODAY.minusDays(3), 7);
        when(batchRepository.findMedicineIdById("id-B1")).thenReturn(Optional.of("med-1"));
        when(batchRepository.findByIdForUpdate("id-B1")).thenReturn(Optional.of(b));

        MedicineBatch result = stockService.adjust(
                new AdjustmentRequest("id-B1", "EXPIRE_WRITE_OFF", null, "Hủy lô hết hạn theo biên bản số 01"), "user-1");

        assertThat(result.getCurrentQuantity()).isZero();
        assertThat(result.getStatus()).isEqualTo(MedicineBatch.STATUS_EXPIRED);
        assertThat(medicine.getCurrentStock()).isEqualByComparingTo("18");
        verify(auditService).record(eq("INVENTORY_ADJUST"), eq("medicine_batches"), eq("id-B1"), any(), any());
    }
}
