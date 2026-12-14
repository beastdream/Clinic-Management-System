package com.clinicmanagement.inventory.repository;

import com.clinicmanagement.inventory.entity.Dispensation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface DispensationRepository extends JpaRepository<Dispensation, String> {

    Optional<Dispensation> findByPrescriptionId(String prescriptionId);

    List<Dispensation> findByPrescriptionIdIn(Collection<String> prescriptionIds);

    boolean existsByPrescriptionId(String prescriptionId);

    boolean existsByDispenseCode(String dispenseCode);

    long countByDispenseCodeStartingWith(String prefix);
}
