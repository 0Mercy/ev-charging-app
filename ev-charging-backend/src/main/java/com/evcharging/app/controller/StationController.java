package com.evcharging.app.controller;

import com.evcharging.app.domain.dto.ApiResult;
import com.evcharging.app.domain.entity.*;
import com.evcharging.app.repository.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/station")
public class StationController {

    @Autowired
    private ChargingStationRepository stationRepository;

    @Autowired
    private ChargingPileRepository pileRepository;

    @Autowired
    private PricingRuleRepository pricingRuleRepository;

    @Autowired
    private StationReviewRepository reviewRepository;

    @Autowired
    private FavoriteRepository favoriteRepository;

    /**
     * 获取所有充电站列表(用户端地图找桩), 含空闲桩数、价格范围、平均评分
     */
    @GetMapping("/list")
    public ApiResult<List<Map<String, Object>>> listStations() {
        List<ChargingStation> stations = stationRepository.findAll();
        List<Map<String, Object>> enriched = stations.stream().map(s -> {
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("stationId", s.getStationId());
            m.put("name", s.getName());
            m.put("address", s.getAddress());
            m.put("latitude", s.getLatitude());
            m.put("longitude", s.getLongitude());
            m.put("totalPiles", s.getTotalPiles());
            m.put("serviceFee", s.getServiceFee());
            m.put("status", s.getStatus());

            // 统计空闲/充电中的桩数
            List<ChargingPile> piles = pileRepository.findByStationId(s.getStationId());
            long available = piles.stream().filter(p -> p.getStatus() != null && p.getStatus() == 0).count();
            long charging = piles.stream().filter(p -> p.getStatus() != null && p.getStatus() == 1).count();
            m.put("availablePiles", (int) available);
            m.put("chargingPiles", (int) charging);

            // 获取价格范围
            List<PricingRule> rules = pricingRuleRepository.findByStationId(s.getStationId());
            if (rules != null && !rules.isEmpty()) {
                BigDecimal minPrice = rules.stream()
                        .map(PricingRule::getPricePerKwh)
                        .min(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
                BigDecimal maxPrice = rules.stream()
                        .map(PricingRule::getPricePerKwh)
                        .max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
                m.put("minPrice", minPrice);
                m.put("maxPrice", maxPrice);
            }

            // 平均评分
            Double avgRating = reviewRepository.getAverageRating(s.getStationId());
            long reviewCount = reviewRepository.countByStationId(s.getStationId());
            m.put("avgRating", avgRating != null ? Math.round(avgRating * 10.0) / 10.0 : 0.0);
            m.put("reviewCount", (int) reviewCount);

            return m;
        }).collect(Collectors.toList());
        return ApiResult.ok(enriched);
    }

    /**
     * 获取站点详情
     */
    @GetMapping("/{stationId}")
    public ApiResult<Map<String, Object>> getStation(@PathVariable String stationId) {
        return stationRepository.findById(stationId)
                .map(s -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("stationId", s.getStationId());
                    m.put("name", s.getName());
                    m.put("address", s.getAddress());
                    m.put("latitude", s.getLatitude());
                    m.put("longitude", s.getLongitude());
                    m.put("totalPiles", s.getTotalPiles());
                    m.put("serviceFee", s.getServiceFee());
                    m.put("status", s.getStatus());

                    List<ChargingPile> piles = pileRepository.findByStationId(s.getStationId());
                    long available = piles.stream().filter(p -> p.getStatus() != null && p.getStatus() == 0).count();
                    m.put("availablePiles", (int) available);

                    Double avgRating = reviewRepository.getAverageRating(s.getStationId());
                    long reviewCount = reviewRepository.countByStationId(s.getStationId());
                    m.put("avgRating", avgRating != null ? Math.round(avgRating * 10.0) / 10.0 : 0.0);
                    m.put("reviewCount", (int) reviewCount);

                    return ApiResult.ok(m);
                })
                .orElse(ApiResult.fail("站点不存在"));
    }

    /**
     * 获取某站点下的所有充电桩
     */
    @GetMapping("/{stationId}/piles")
    public ApiResult<List<ChargingPile>> listPilesByStation(@PathVariable String stationId) {
        return ApiResult.ok(pileRepository.findByStationId(stationId));
    }

    // ========== 站点评价 ==========

    /**
     * 获取站点评价列表
     */
    @GetMapping("/{stationId}/reviews")
    public ApiResult<List<Map<String, Object>>> getReviews(@PathVariable String stationId) {
        List<StationReview> reviews = reviewRepository.findByStationIdOrderByCreateTimeDesc(stationId);
        List<Map<String, Object>> list = reviews.stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("userId", r.getUserId());
            m.put("rating", r.getRating());
            m.put("content", r.getContent());
            m.put("createTime", r.getCreateTime());
            return m;
        }).collect(Collectors.toList());
        return ApiResult.ok(list);
    }

    /**
     * 获取站点平均评分
     */
    @GetMapping("/{stationId}/rating")
    public ApiResult<Map<String, Object>> getRating(@PathVariable String stationId) {
        Double avg = reviewRepository.getAverageRating(stationId);
        long count = reviewRepository.countByStationId(stationId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("avgRating", avg != null ? Math.round(avg * 10.0) / 10.0 : 0.0);
        result.put("reviewCount", (int) count);
        return ApiResult.ok(result);
    }

    /**
     * 提交评价
     */
    @PostMapping("/{stationId}/review")
    public ApiResult<StationReview> submitReview(@PathVariable String stationId,
                                                  @RequestBody Map<String, Object> body,
                                                  HttpServletRequest request) {
        Long userId = com.evcharging.app.config.AuthContext.currentUserId(request);
        Integer rating = (Integer) body.get("rating");
        String content = (String) body.getOrDefault("content", "");
        String orderId = (String) body.getOrDefault("orderId", null);

        if (rating == null || rating < 1 || rating > 5) {
            return ApiResult.fail("评分必须在1-5之间");
        }
        if (!stationRepository.existsById(stationId)) {
            return ApiResult.fail("站点不存在");
        }

        StationReview review = new StationReview();
        review.setUserId(userId);
        review.setStationId(stationId);
        review.setRating(rating);
        review.setContent(content);
        review.setOrderId(orderId);

        return ApiResult.ok(reviewRepository.save(review));
    }

    // ========== 收藏站点 ==========

    /**
     * 切换收藏状态 (收藏/取消收藏)
     */
    @PostMapping("/{stationId}/favorite")
    public ApiResult<Map<String, Object>> toggleFavorite(@PathVariable String stationId,
                                                          HttpServletRequest request) {
        Long userId = com.evcharging.app.config.AuthContext.currentUserId(request);
        boolean exists = favoriteRepository.existsByUserIdAndStationId(userId, stationId);

        Map<String, Object> result = new LinkedHashMap<>();
        if (exists) {
            favoriteRepository.deleteByUserIdAndStationId(userId, stationId);
            result.put("favorited", false);
            result.put("message", "已取消收藏");
        } else {
            Favorite fav = new Favorite();
            fav.setUserId(userId);
            fav.setStationId(stationId);
            favoriteRepository.save(fav);
            result.put("favorited", true);
            result.put("message", "已收藏");
        }
        return ApiResult.ok(result);
    }

    /**
     * 获取用户收藏列表
     */
    @GetMapping("/favorites")
    public ApiResult<List<Map<String, Object>>> getFavorites(HttpServletRequest request) {
        Long userId = com.evcharging.app.config.AuthContext.currentUserId(request);
        List<Favorite> favs = favoriteRepository.findByUserIdOrderByCreateTimeDesc(userId);
        List<Map<String, Object>> list = favs.stream().map(f -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", f.getId());
            m.put("stationId", f.getStationId());
            m.put("createTime", f.getCreateTime());

            // 补充站点信息
            stationRepository.findById(f.getStationId()).ifPresent(s -> {
                m.put("stationName", s.getName());
                m.put("address", s.getAddress());
                List<ChargingPile> piles = pileRepository.findByStationId(s.getStationId());
                long available = piles.stream().filter(p -> p.getStatus() != null && p.getStatus() == 0).count();
                m.put("availablePiles", (int) available);
                Double avg = reviewRepository.getAverageRating(s.getStationId());
                m.put("avgRating", avg != null ? Math.round(avg * 10.0) / 10.0 : 0.0);
            });

            return m;
        }).collect(Collectors.toList());
        return ApiResult.ok(list);
    }

    /**
     * 检查用户是否收藏了某站点
     */
    @GetMapping("/{stationId}/favorite/check")
    public ApiResult<Map<String, Object>> checkFavorite(@PathVariable String stationId,
                                                         HttpServletRequest request) {
        Long userId = com.evcharging.app.config.AuthContext.currentUserId(request);
        boolean favorited = favoriteRepository.existsByUserIdAndStationId(userId, stationId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("favorited", favorited);
        return ApiResult.ok(result);
    }

    // ========== 运营端站点管理 ==========

    /**
     * 新增站点(运营端)
     */
    @PostMapping
    public ApiResult<ChargingStation> addStation(@RequestBody ChargingStation station) {
        station.setCreateTime(java.time.LocalDateTime.now());
        return ApiResult.ok(stationRepository.save(station));
    }

    /**
     * 更新站点(运营端)
     */
    @PutMapping("/{stationId}")
    public ApiResult<ChargingStation> updateStation(@PathVariable String stationId,
                                                     @RequestBody ChargingStation update) {
        return stationRepository.findById(stationId)
                .map(existing -> {
                    if (update.getName() != null) existing.setName(update.getName());
                    if (update.getAddress() != null) existing.setAddress(update.getAddress());
                    if (update.getLatitude() != null) existing.setLatitude(update.getLatitude());
                    if (update.getLongitude() != null) existing.setLongitude(update.getLongitude());
                    if (update.getStatus() != null) existing.setStatus(update.getStatus());
                    if (update.getServiceFee() != null) existing.setServiceFee(update.getServiceFee());
                    return ApiResult.ok(stationRepository.save(existing));
                })
                .orElse(ApiResult.fail("站点不存在"));
    }

    /**
     * 删除站点(运营端)
     */
    @DeleteMapping("/{stationId}")
    public ApiResult<Void> deleteStation(@PathVariable String stationId) {
        stationRepository.deleteById(stationId);
        return ApiResult.ok();
    }

    /**
     * 新增充电桩(运营端)
     */
    @PostMapping("/pile")
    public ApiResult<ChargingPile> addPile(@RequestBody ChargingPile pile) {
        pile.setStatus(0);
        return ApiResult.ok(pileRepository.save(pile));
    }

    /**
     * 更新充电桩状态(运营端: 启用/停用)
     */
    @PutMapping("/pile/{pileId}/status")
    public ApiResult<ChargingPile> updatePileStatus(@PathVariable String pileId,
                                                     @RequestBody Map<String, Integer> body) {
        return pileRepository.findById(pileId)
                .map(pile -> {
                    pile.setStatus(body.get("status"));
                    return ApiResult.ok(pileRepository.save(pile));
                })
                .orElse(ApiResult.fail("充电桩不存在"));
    }
}
