package com.evcharging.app.service;

import com.evcharging.app.domain.entity.AlertRecord;
import com.evcharging.app.repository.AlertRecordRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class AlertService {

    @Autowired
    private AlertRecordRepository alertRecordRepository;

    public AlertRecord createAlert(String pileId, String alertType, String message) {
        AlertRecord record = new AlertRecord();
        record.setPileId(pileId);
        record.setAlertType(alertType);
        record.setMessage(message);
        record.setResolved(false);
        record.setCreateTime(LocalDateTime.now());
        return alertRecordRepository.save(record);
    }

    public List<AlertRecord> getUnresolvedAlerts() {
        return alertRecordRepository.findByResolved(false);
    }

    public List<AlertRecord> getAlertsByPile(String pileId) {
        return alertRecordRepository.findByPileId(pileId);
    }

    public void resolveAlert(Long alertId) {
        alertRecordRepository.findById(alertId).ifPresent(alert -> {
            alert.setResolved(true);
            alert.setResolveTime(LocalDateTime.now());
            alertRecordRepository.save(alert);
        });
    }
}
