# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

电动汽车充电服务应用开发 (EV Charging Service Application) — a university course project with a 3-tier architecture spanning 4 weeks.

**Week 3 of 4** (prototype implementation complete). Next: Week 4 (report + presentation).

## Build & Test Commands

```bash
# Compile (from backend root)
cd ev-charging-backend && mvn compile -q

# Run all tests (12 tests: PricingService × 6, ChargingService × 6)
mvn test

# Run a single test class
mvn test -Dtest=PricingServiceTest

# Package as JAR
mvn package -DskipTests

# Start backend (requires MySQL + Redis running)
mvn spring-boot:run
```

**Test approach:** Tests use pure Mockito (`@ExtendWith(MockitoExtension.class)`) with `@Mock`/`@InjectMocks`. Do NOT use `@SpringBootTest` — it triggers MQTT/Redis auto-config and fails. Test config uses H2 in-memory database (`src/test/resources/application.yml`).

## Docker

```bash
# Start MySQL + Redis only (dev mode: run app from IDE)
docker compose up -d mysql redis

# Full stack one-click start
docker compose up -d

# Tear down (add -v to wipe data)
docker compose down
```

## Architecture

```
Python pile_simulator ──MQTT──→ Spring Boot ──WebSocket──→ WeChat Mini Program
  (paho-mqtt)        (EMQX)    (port 8080)   (Raw+STOMP)  (native framework)
                                     │
                                 REST API
                                     │
                              Vue 3 Admin SPA
                              (index.html CDN)
```

**Communication paths:**
- **MQTT** (broker.emqx.io:1883): Device → Server. Topics: `evcharging/{pileId}/data|heartbeat|alert`, `evcharging/{pileId}/command` (server→pile)
- **WebSocket Raw**: Server → Mini Program. Dual subscription: connect by `?orderId=ORD-XXX` or `?pileId=P001`
- **WebSocket STOMP**: Server → Admin SPA. Topics: `/topic/pile/{pileId}`
- **REST**: Standard JSON API at `http://localhost:8080/api/*`

## Key Packages

```
com.evcharging.app
├── domain/entity/     # 7 JPA entities (see below)
├── domain/dto/        # ApiResult<T> wrapper: {code, message, data}
├── repository/        # Spring Data JPA interfaces
├── service/           # Business logic layer
├── controller/        # REST controllers
└── config/            # MqttConfig, WebSocketConfig, RawWebSocketHandler, DataInitializer, CorsConfig
```

## Entities & Status Codes

| Entity | Table | Key Fields |
|--------|-------|------------|
| `ChargingStation` | t_charging_station | stationId (PK), serviceFee (BigDecimal) |
| `ChargingPile` | t_charging_pile | pileId (PK), status, accumulatedEnergy, currentVoltage/currentCurrent |
| `ChargingOrder` | t_charging_order | orderId (PK), startElectricity, endElectricity, billingDetail (TEXT JSON), carbonEmission |
| `PricingRule` | t_pricing_rule | stationId, periodName (峰/平/谷), startHour, endHour, pricePerKwh |
| `Reservation` | t_reservation | userId, pileId, reserveStart/End, status |
| `StationReview` | t_station_review | userId, stationId, rating (1-5), content |
| `Favorite` | t_favorite | userId + stationId (unique constraint) |
| `AlertRecord` | t_alert_record | pileId, alertType, message, resolved |

**Pile status:** 0=空闲 1=充电中 2=故障 3=离线
**Order status:** 0=进行中 1=待支付 2=已完成 3=已取消
**Reservation status:** 0=已预约 1=已使用 2=已取消 3=已过期

## Critical Implementation Details

1. **PricingService time-sliced billing:** `calculateFeeDetail()` slices charging duration by hour, maps each slice to 峰/平/谷 via pricing rules (or defaults: 峰 08-12 & 17-21 ¥1.20, 平 12-17 ¥0.85, 谷 21-08 ¥0.45). Distributes total kWh proportionally by time in each period. Returns Map with `{electricityFee, serviceFee, totalKwh, periods: [{period, seconds, kwh, unitPrice, fee}]}`. Old `calculateFee()` still works and delegates to `calculateFeeDetail()`.

2. **Redis distributed lock:** `ChargingService.startCharging()` uses `SET lock:pile:{pileId} NX EX 7200`. Released on stop/cancel. Prevents double-charging one pile.

3. **Meter-reading priority:** `stopCharging()` prefers `endElectricity - startElectricity` from pile's accumulated energy. Falls back to `powerRating × hours` if meter data is missing or negative (simulator reset).

4. **Carbon emission:** `totalKwh × 0.50 kg CO₂/kWh`, stored on order.

5. **HeartbeatMonitorService:** `@Scheduled(fixedRate=15000)`. Piles with `lastHeartbeat > 30s` ago → status=3 (offline). Charging piles with timeout get alert but NOT disconnected (allows billing reconciliation).

6. **WebSocket routing:** MQTT data messages push to BOTH pileId subscribers AND orderId subscribers (by looking up active orders for that pile in `MqttConfig.handleChargingData()`). Frontend WebSocket manager has built-in mock data fallback for demo without backend.

7. **Seed data:** `DataInitializer` runs on empty DB only. Creates 4 stations (科技园/万象天地/软件基地/深圳北站), 75 piles with mixed statuses, 16 pricing rules, 10 sample reviews.

## WeChat Mini Program Structure

```
ev-charging-miniprogram/
├── utils/api.js          # All 25+ API calls (no mock data)
├── utils/websocket.js    # WebSocket manager (reconnect, mock fallback)
├── pages/index/          # Map + station list with ratings & navigation
├── pages/station/        # Detail: piles grid, reviews, favorites, navigate
├── pages/scan/           # QR scan / input pile ID → start or reserve
├── pages/charging/       # Real-time monitor + bill modal with period breakdown
├── pages/orders/         # History with expandable billing detail
├── pages/reserve/        # Create/list/cancel reservations
└── pages/profile/        # Balance, stats, favorites count
```

API base URL is hardcoded as `http://localhost:8080` in `api.js`. The admin SPA also points to the same base URL.

## Pile Simulator

`scripts/pile_simulator.py` — Python MQTT client. Heartbeat every 5s, charging data every 2s (when charging). Console commands: `fault` (over-voltage alert), `offline` (10s disconnect), `unplug` (interrupt), `reset`. Usage: `python pile_simulator.py P0001`

## API Endpoints Summary

- `/api/user/*` — login, getUser, recharge
- `/api/station/*` — list (enriched), detail, piles, reviews, rating, favorite toggle/check/list, CRUD
- `/api/charge/*` — piles list, pile detail, start, stop
- `/api/order/*` — list, detail, pay
- `/api/reserve/*` — create, list, cancel
- `/api/admin/*` — dashboard, pricing CRUD, alerts list/resolve
