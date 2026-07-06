package com.evcharging.app.repository;

import com.evcharging.app.domain.entity.ChargingPile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ChargingPileRepository extends JpaRepository<ChargingPile, String> {
    List<ChargingPile> findByStatus(Integer status);
    List<ChargingPile> findByStationId(String stationId);
}
