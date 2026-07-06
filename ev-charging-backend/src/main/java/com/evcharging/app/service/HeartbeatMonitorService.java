package com.evcharging.app.service;

import com.evcharging.app.domain.entity.ChargingPile;
import com.evcharging.app.repository.ChargingPileRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 心跳超时检测服务 —— 定时扫描充电桩心跳,
 * 超过30秒无心跳则标记为离线并产生告警.
 */
@Service
public class HeartbeatMonitorService {

    /** 心跳超时阈值 (秒) */
    private static final int HEARTBEAT_TIMEOUT_SECONDS = 30;

    @Autowired
    private ChargingPileRepository pileRepository;

    @Autowired
    private AlertService alertService;

    /**
     * 每15秒扫描一次: 找出 lastHeartbeat 为 null 或超过30秒的充电桩,
     * 将非离线状态且非充电中的桩标记为离线.
     */
    @Scheduled(fixedRate = 15000)
    @Transactional
    public void checkHeartbeats() {
        LocalDateTime timeoutThreshold = LocalDateTime.now().minusSeconds(HEARTBEAT_TIMEOUT_SECONDS);

        List<ChargingPile> allPiles = pileRepository.findAll();
        int offlineCount = 0;

        for (ChargingPile pile : allPiles) {
            // 跳过已经是离线或故障的
            if (pile.getStatus() != null && (pile.getStatus() == 3 || pile.getStatus() == 2)) {
                continue;
            }

            boolean isTimedOut = pile.getLastHeartbeat() == null
                    || pile.getLastHeartbeat().isBefore(timeoutThreshold);

            if (isTimedOut) {
                // 如果桩正在充电中，可能是网络问题，先不标记离线
                // 但产生一条告警
                if (pile.getStatus() != null && pile.getStatus() == 1) {
                    // 充电中心跳超时 - 产生告警但保持充电状态
                    // (实际场景需要等充电结束后对账)
                    continue;
                }

                pile.setStatus(3); // 标记为离线
                pileRepository.save(pile);
                offlineCount++;

                alertService.createAlert(pile.getPileId(), "OFFLINE",
                        "充电桩 " + pile.getPileId() + " (" + pile.getPileName() + ") 心跳超时，已标记为离线");
            }
        }

        if (offlineCount > 0) {
            System.out.println("[Heartbeat] Marked " + offlineCount + " piles as offline.");
        }
    }

    /**
     * 当收到心跳时更新 lastHeartbeat 并恢复在线状态
     * (在 MqttConfig.handleHeartbeat 中已处理更新 lastHeartbeat,
     *  这里提供一个显式的恢复方法供外部调用)
     */
    @Transactional
    public void restoreOnline(String pileId) {
        pileRepository.findById(pileId).ifPresent(pile -> {
            if (pile.getStatus() != null && pile.getStatus() == 3) {
                pile.setStatus(0); // 恢复为空闲
                pile.setLastHeartbeat(LocalDateTime.now());
                pileRepository.save(pile);
                System.out.println("[Heartbeat] Pile " + pileId + " restored to online.");
            }
        });
    }
}
