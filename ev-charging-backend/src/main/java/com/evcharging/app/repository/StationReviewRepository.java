package com.evcharging.app.repository;

import com.evcharging.app.domain.entity.StationReview;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface StationReviewRepository extends JpaRepository<StationReview, Long> {

    /** 获取某站点的所有评价, 按时间倒序 */
    List<StationReview> findByStationIdOrderByCreateTimeDesc(String stationId);

    /** 获取某站点的平均评分 */
    @Query("SELECT COALESCE(AVG(r.rating), 0.0) FROM StationReview r WHERE r.stationId = :stationId")
    Double getAverageRating(@Param("stationId") String stationId);

    /** 获取某站点的评价总数 */
    long countByStationId(String stationId);

    /** 检查用户是否已评价过某站点 (防止刷评, 可选限制) */
    boolean existsByUserIdAndStationId(Long userId, String stationId);
}
