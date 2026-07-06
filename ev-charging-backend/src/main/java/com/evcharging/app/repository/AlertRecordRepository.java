package com.evcharging.app.repository;

import com.evcharging.app.domain.entity.AlertRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AlertRecordRepository extends JpaRepository<AlertRecord, Long> {
    List<AlertRecord> findByPileId(String pileId);
    List<AlertRecord> findByResolved(Boolean resolved);
}
