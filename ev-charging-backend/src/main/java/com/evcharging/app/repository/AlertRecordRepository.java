package com.evcharging.app.repository;

import com.evcharging.app.domain.entity.AlertRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AlertRecordRepository extends JpaRepository<AlertRecord, Long> {
    List<AlertRecord> findByPileId(String pileId);
    List<AlertRecord> findByResolved(Boolean resolved);
    List<AlertRecord> findByResolvedOrderByCreateTimeDesc(Boolean resolved);
    List<AlertRecord> findAllByOrderByCreateTimeDesc();
    Optional<AlertRecord> findFirstByPileIdAndAlertTypeAndResolvedOrderByCreateTimeDesc(String pileId, String alertType, Boolean resolved);
    long countByResolved(Boolean resolved);
}
