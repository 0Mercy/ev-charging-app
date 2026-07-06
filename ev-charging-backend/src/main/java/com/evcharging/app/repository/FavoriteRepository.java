package com.evcharging.app.repository;

import com.evcharging.app.domain.entity.Favorite;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FavoriteRepository extends JpaRepository<Favorite, Long> {

    /** 获取用户的所有收藏 */
    List<Favorite> findByUserIdOrderByCreateTimeDesc(Long userId);

    /** 查找用户对某站点的收藏 */
    Optional<Favorite> findByUserIdAndStationId(Long userId, String stationId);

    /** 删除用户对某站点的收藏 */
    void deleteByUserIdAndStationId(Long userId, String stationId);

    /** 用户是否收藏了某站点 */
    boolean existsByUserIdAndStationId(Long userId, String stationId);
}
