package com.evcharging.app.config;

import com.evcharging.app.domain.entity.*;
import com.evcharging.app.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 首次启动时自动初始化种子数据 (充电站、充电桩、计费规则).
 * 仅在数据库为空时执行, 已有数据则跳过.
 */
@Component
public class DataInitializer implements ApplicationRunner {

    @Autowired
    private ChargingStationRepository stationRepository;

    @Autowired
    private ChargingPileRepository pileRepository;

    @Autowired
    private PricingRuleRepository pricingRuleRepository;

    @Autowired
    private StationReviewRepository reviewRepository;

    @Override
    public void run(ApplicationArguments args) {
        if (stationRepository.count() > 0) {
            System.out.println("[Init] Data already exists, skipping seed.");
            return;
        }

        System.out.println("[Init] Seeding demo data...");

        // ==================== 充电站 ====================
        ChargingStation s1 = createStation("ST001", "科技园超级充电站",
                "深圳市南山区科技园中区科苑路15号", 22.5431, 113.9490, 20, new BigDecimal("0.30"));
        ChargingStation s2 = createStation("ST002", "万象天地快充站",
                "深圳市南山区深南大道9668号", 22.5370, 113.9520, 10, new BigDecimal("0.40"));
        ChargingStation s3 = createStation("ST003", "软件产业基地充电站",
                "深圳市南山区学府路软件产业基地", 22.5300, 113.9450, 15, new BigDecimal("0.25"));
        ChargingStation s4 = createStation("ST004", "深圳北站交通枢纽充电站",
                "深圳市龙华区民治街道深圳北站", 22.6100, 114.0300, 30, new BigDecimal("0.35"));

        stationRepository.saveAll(List.of(s1, s2, s3, s4));

        // ==================== 充电桩 ====================
        // 科技园 (ST001): 20个桩, 混合状态
        for (int i = 1; i <= 8; i++) {
            pileRepository.save(createPile("P" + String.format("%04d", i),
                    "ST001", "科技园-" + i + "号桩", new BigDecimal("120"), 0,
                    22.5431 + i * 0.0003, 113.9490 + i * 0.0003));
        }
        for (int i = 9; i <= 15; i++) {
            pileRepository.save(createPile("P" + String.format("%04d", i),
                    "ST001", "科技园-" + i + "号桩", new BigDecimal("60"), 0,
                    22.5431 + i * 0.0003, 113.9490 + i * 0.0003));
        }
        // 几个充电中
        pileRepository.save(createPile("P0016", "ST001", "科技园-16号桩", new BigDecimal("120"), 1,
                22.5460, 113.9510));
        pileRepository.save(createPile("P0017", "ST001", "科技园-17号桩", new BigDecimal("60"), 1,
                22.5463, 113.9513));
        // 几个故障
        pileRepository.save(createPile("P0018", "ST001", "科技园-18号桩", new BigDecimal("120"), 2,
                22.5466, 113.9516));
        pileRepository.save(createPile("P0019", "ST001", "科技园-19号桩", new BigDecimal("60"), 2,
                22.5469, 113.9519));
        // 一个离线
        pileRepository.save(createPile("P0020", "ST001", "科技园-20号桩", new BigDecimal("120"), 3,
                22.5472, 113.9522));

        // 万象天地 (ST002): 10个桩
        for (int i = 1; i <= 5; i++) {
            pileRepository.save(createPile("P1" + String.format("%04d", i),
                    "ST002", "万象-" + i + "号桩", new BigDecimal("120"), 0,
                    22.5370 + i * 0.0002, 113.9520 + i * 0.0002));
        }
        for (int i = 6; i <= 8; i++) {
            pileRepository.save(createPile("P1" + String.format("%04d", i),
                    "ST002", "万象-" + i + "号桩", new BigDecimal("60"), 0,
                    22.5370 + i * 0.0002, 113.9520 + i * 0.0002));
        }
        pileRepository.save(createPile("P1009", "ST002", "万象-9号桩", new BigDecimal("120"), 1,
                22.5388, 113.9538));
        pileRepository.save(createPile("P1010", "ST002", "万象-10号桩", new BigDecimal("60"), 0,
                22.5390, 113.9540));

        // 软件产业基地 (ST003): 15个桩
        for (int i = 1; i <= 12; i++) {
            pileRepository.save(createPile("P2" + String.format("%04d", i),
                    "ST003", "软件基地-" + i + "号桩", new BigDecimal("60"), 0,
                    22.5300 + i * 0.0002, 113.9450 + i * 0.0002));
        }
        pileRepository.save(createPile("P2013", "ST003", "软件基地-13号桩", new BigDecimal("60"), 2,
                22.5326, 113.9476));
        pileRepository.save(createPile("P2014", "ST003", "软件基地-14号桩", new BigDecimal("60"), 3,
                22.5328, 113.9478));
        pileRepository.save(createPile("P2015", "ST003", "软件基地-15号桩", new BigDecimal("60"), 0,
                22.5330, 113.9480));

        // 深圳北站 (ST004): 30个桩
        for (int i = 1; i <= 25; i++) {
            pileRepository.save(createPile("P3" + String.format("%04d", i),
                    "ST004", "北站-" + i + "号桩", new BigDecimal("120"), 0,
                    22.6100 + i * 0.0001, 114.0300 + i * 0.0001));
        }
        for (int i = 26; i <= 30; i++) {
            pileRepository.save(createPile("P3" + String.format("%04d", i),
                    "ST004", "北站-" + i + "号桩", new BigDecimal("60"), 0,
                    22.6100 + i * 0.0001, 114.0300 + i * 0.0001));
        }

        System.out.println("[Init] Created " + pileRepository.count() + " charging piles.");

        // ==================== 计费规则 ====================
        // 所有站点使用相同的峰平谷规则 (但单价可不同)
        String[] stationIds = {"ST001", "ST002", "ST003", "ST004"};
        BigDecimal[][] priceConfigs = {
            // ST001 科技园
            {new BigDecimal("1.20"), new BigDecimal("0.85"), new BigDecimal("0.45")},
            // ST002 万象天地
            {new BigDecimal("1.50"), new BigDecimal("1.00"), new BigDecimal("0.55")},
            // ST003 软件产业基地
            {new BigDecimal("1.10"), new BigDecimal("0.80"), new BigDecimal("0.40")},
            // ST004 深圳北站
            {new BigDecimal("1.30"), new BigDecimal("0.90"), new BigDecimal("0.50")},
        };

        for (int i = 0; i < stationIds.length; i++) {
            String sid = stationIds[i];
            // 峰时段: 08:00-12:00
            createRule(sid, "峰", 8, 12, priceConfigs[i][0]);
            // 峰时段: 17:00-21:00
            createRule(sid, "峰", 17, 21, priceConfigs[i][0]);
            // 平时段: 12:00-17:00
            createRule(sid, "平", 12, 17, priceConfigs[i][1]);
            // 谷时段: 21:00-08:00 (次日)
            createRule(sid, "谷", 21, 8, priceConfigs[i][2]);
        }

        // ==================== 种子评价 ====================
        seedReview("ST001", 1L, 5, "充电速度快，位置方便，下班常来充！");
        seedReview("ST001", 1L, 4, "价格合理，就是高峰期需要排队。");
        seedReview("ST001", 1L, 5, "120kW快充桩很给力，半小时充满。");
        seedReview("ST002", 1L, 4, "万象天地逛街顺便充电，很方便。");
        seedReview("ST002", 1L, 3, "周末人太多，桩不太够用。");
        seedReview("ST003", 1L, 5, "软件基地这里服务费便宜，推荐！");
        seedReview("ST003", 1L, 4, "环境不错，有遮阳棚。");
        seedReview("ST004", 1L, 5, "北站充电站桩位多，不用排队。");
        seedReview("ST004", 1L, 4, "离家近，常来。充电稳定。");
        seedReview("ST004", 1L, 5, "服务态度好，有专人引导！推荐。");

        System.out.println("[Init] Seed data complete! Stations: " + stationRepository.count()
                + ", Piles: " + pileRepository.count()
                + ", PricingRules: " + pricingRuleRepository.count()
                + ", Reviews: " + reviewRepository.count());
    }

    private ChargingStation createStation(String id, String name, String address,
                                          double lat, double lng, int totalPiles, BigDecimal serviceFee) {
        ChargingStation s = new ChargingStation();
        s.setStationId(id);
        s.setName(name);
        s.setAddress(address);
        s.setLatitude(lat);
        s.setLongitude(lng);
        s.setTotalPiles(totalPiles);
        s.setServiceFee(serviceFee);
        s.setStatus(0);
        s.setCreateTime(LocalDateTime.now());
        return s;
    }

    private ChargingPile createPile(String pileId, String stationId, String name,
                                    BigDecimal powerRating, int status, double lat, double lng) {
        ChargingPile p = new ChargingPile();
        p.setPileId(pileId);
        p.setStationId(stationId);
        p.setPileName(name);
        p.setPowerRating(powerRating);
        p.setStatus(status);
        p.setLatitude(lat);
        p.setLongitude(lng);
        p.setAccumulatedEnergy(new BigDecimal("0.0000"));
        p.setCurrentPower(BigDecimal.ZERO);
        return p;
    }

    private void createRule(String stationId, String periodName, int startHour, int endHour,
                            BigDecimal pricePerKwh) {
        PricingRule rule = new PricingRule();
        rule.setStationId(stationId);
        rule.setPeriodName(periodName);
        rule.setStartHour(startHour);
        rule.setEndHour(endHour);
        rule.setPricePerKwh(pricePerKwh);
        pricingRuleRepository.save(rule);
    }

    private void seedReview(String stationId, Long userId, int rating, String content) {
        StationReview review = new StationReview();
        review.setStationId(stationId);
        review.setUserId(userId);
        review.setRating(rating);
        review.setContent(content);
        reviewRepository.save(review);
    }
}
