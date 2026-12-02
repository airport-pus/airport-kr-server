# 주차요금 계산 구현 계획

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** `POST /api/airports/{airport}/parking-fee`로 4개 공항 주차장의 예상 주차요금을 24시간 구간별 내역과 함께 계산하고, `GET /api/airports/{airport}/parking-fee/groups`로 요금표 목록을 돌려준다.

**Architecture:** 요금표는 `parking-fees.yml`(직접 관리)을 `ParkingFeeProperties`로 읽는다. `ParkingFeeService`가 요금표를 찾고 입력을 검증하고, 필요하면 `HolidayService`(특일정보 API, 연도별 24시간 캐시)에서 공휴일을 받아 순수 계산기 `ParkingFeeCalculator`에 넘긴다. 공휴일을 못 받으면 요일만으로 계산하고 `partial: true`.

**Tech Stack:** Java 17, Spring Boot 4.2.0, Lombok, Jackson 3, Caffeine, JUnit 5, `MockRestServiceServer`, `@WebMvcTest`

**Spec:** `docs/design.md` 5-5·8·10장(결정 기록 2026-12-02), `docs/external-apis.md` 3-5(인천 요금표·24시간 규칙), 3-5-2(김포·김해·제주 요금표·무료 시간·계산 규칙·검증 사례), 6(공휴일 API)

## Global Constraints

- 코드 작성 방식은 구버전 airport-pus 양식 (Lombok, 공백 2칸, 주석 최소, DTO는 `record`, 설정 클래스는 `@Getter @Setter @Configuration @ConfigurationProperties`).
- 패키지: `com.airportkr.domain.parking.{exception, service, service.dto, presentation, presentation.dto, presentation.dto.value}`, `com.airportkr.domain.holiday.service(.dto)`, 설정 클래스는 `com.airportkr.common.config`.
- 계산 규칙 (4개 공항 공통):
  1. 전체 주차 시간(분)이 무료 시간 이하이면 0원, 넘으면 처음부터 정상 요금
  2. 입차 시각부터 24시간 단위 구간. 구간의 평일·휴일은 **구간 시작 시각** 기준. 휴일 = 금·토·일 또는 공휴일. 인천은 구분 없음
  3. 첫 구간 = 기본요금(기본 시간 이내) 또는 기본요금 + 올림(초과분 ÷ 단위) × 단위요금
  4. 둘째 구간부터 = 올림(구간 분 ÷ 단위) × 단위요금 (기본요금·무료 시간 없음)
  5. 구간마다 그 구간의 하루 최대요금으로 상한
  6. 합계 × (100 − 감면율) / 100, 원 단위 이하 버림
- 입력 검증: 출차 ≤ 입차 또는 90일 초과 → 400 `INVALID_ARGUMENT`. 시각은 분 단위로 자른다(초 무시).
- 공휴일 API: `/B090041/openapi/service/SpcdeInfoService/getRestDeInfo`, `solYear`, `_type=json`, `isHoliday == "Y"`만. 실패하면 공휴일 없이 계산 + `partial = true`.
- **커밋은 사용자가 요청할 때만**, 기능 단위로. Claude 표시 넣지 않음.
- 서버 확인은 18080 포트(8080은 회사 Jenkins), 확인 후 airport-kr 앱 프로세스만 종료.

## Review Focus

1. **무료 시간 경계:** 김해 P1·P2 20분 → 0원, 21분 → 900원 (처음부터 정상 요금). (Task 2)
2. **24시간을 몇 분 넘긴 출차:** 김해 목 10:00 → 금 10:05 = 10,300원(둘째 구간 기본요금 없음, 무료 시간 없음). 인천 단기 24시간 10분 = 24,600원. (Task 2)
3. **휴일이 낀 구간:** 목 20:00 입차 → 금 19:00 출차는 구간 시작이 목요일이라 평일 상한 10,000원. 수요일 공휴일(2026-06-03)은 휴일 상한 15,000원. (Task 2)
4. **공휴일 API 장애:** 계산은 되고 `partial: true`. 인천은 공휴일 API를 부르지 않는다. (Task 4)
5. **연말에 걸친 주차:** 12/31 입차 → 1/2 출차는 두 해의 공휴일을 모두 조회. (Task 4)

---

### Task 1: 요금표 설정 (`parking-fees.yml`)

**Files:**
- Create: `src/main/resources/parking-fees.yml`
- Modify: `src/main/resources/application.yml` (`spring.config.import`에 `classpath:parking-fees.yml` 추가)
- Create: `src/main/java/com/airportkr/common/config/ParkingFeeProperties.java`
- Create: `src/main/java/com/airportkr/domain/parking/presentation/dto/value/DayRule.java`
- Test: `src/test/java/com/airportkr/common/config/ParkingFeePropertiesTest.java`

**Interfaces:**
- Produces:
  - `enum DayRule { WEEKDAY_HOLIDAY, ALL_DAYS }` (김포·김해·제주 / 인천)
  - `ParkingFeeProperties` (prefix `parking-fees`): `List<FeeGroup> groups`
    - `FeeGroup`: `String id`, `Airport airport`, `String name`, `DayRule dayRule`, `int freeMinutes`, `Rate small`, `Rate large`(없으면 null)
    - `Rate`: `int baseMinutes`, `int baseFee`, `int unitMinutes`, `int unitFee`, `int maxWeekday`, `int maxHoliday` (인천은 두 값이 같음)

**요금표 값** (external-apis.md 3-5, 3-5-2):

| id | 공항 | 이름 | 규칙 | 무료 | 소형 (기본분/기본요금, 단위분/단위요금, 평일최대/휴일최대) | 대형 |
|---|---|---|---|---|---|---|
| GMP-DOMESTIC | GMP | 국내선 제1·제2주차장 | WEEKDAY_HOLIDAY | 10 | 30/1000, 15/500, 20000/30000 | 30/1200, 10/400, 40000/40000 |
| GMP-INTERNATIONAL | GMP | 국제선 주차장 (지하·주차빌딩) | WEEKDAY_HOLIDAY | 10 | 30/1000, 15/500, 20000/30000 | 30/1200, 10/400, 40000/40000 |
| GMP-CARGO | GMP | 화물청사 주차장 | WEEKDAY_HOLIDAY | 10 | 30/1000, 15/500, 12000/18000 | 30/1200, 10/400, 40000/40000 |
| PUS-P1P2 | PUS | P1, P2 여객주차장 | WEEKDAY_HOLIDAY | 20 | 30/900, 10/300, 10000/15000 | 30/1200, 10/400, 9000/13000 |
| PUS-P3 | PUS | P3 여객(화물)주차장 | WEEKDAY_HOLIDAY | 20 | 30/900, 10/300, 7000/10000 | 30/1200, 10/400, 5000/7000 |
| CJU-P1 | CJU | P1주차장 | WEEKDAY_HOLIDAY | 10 | 30/600, 10/200, 10000/15000 | 30/800, 15/400, 16000/24000 |
| CJU-CARGO | CJU | 국내화물주차장 | WEEKDAY_HOLIDAY | 15 | 30/600, 10/200, 10000/15000 | 30/800, 15/400, 16000/24000 |
| CJU-P2 | CJU | P2 장기주차장 | WEEKDAY_HOLIDAY | 10 | 30/600, 10/200, 9000/13500 | 30/800, 15/400, 14400/21600 |
| ICN-SHORT | ICN | 단기주차장 | ALL_DAYS | 10 | 30/1200, 15/600, 24000/24000 | 없음 |
| ICN-LONG | ICN | 장기주차장 | ALL_DAYS | 10 | 60/1000, 60/1000, 9000/9000 | 30/1200, 30/1200, 12000/12000 |
| ICN-RESERVED | ICN | 예약주차장 | ALL_DAYS | 10 | 60/1000, 60/1000, 9000/9000 | 없음 |
| ICN-CARGO | ICN | 화물터미널 주차장 | ALL_DAYS | 45 | 60/500, 15/500, 10000/10000 | 60/600, 15/600, 12000/12000 |

- 인천 화물은 "최초 45분 무료, 이후 15분마다 500원"을 기본 60분 500원 + 15분마다 500원 + 무료 45분으로 표현한다(46분 → 500원, 61분 → 1,000원, 76분 → 1,500원으로 공식 표기와 같고, 요금 API 문장 "최초 01:00 에 한해 500원"과도 같다).

- [ ] **Step 1: 실패하는 테스트** — `ParkingFeePropertiesTest` (`@SpringJUnitConfig` + `@EnableConfigurationProperties` + `parking-fees.yml` 로드)
  - `요금표_12개를_읽는다`: `groups.size() == 12`, id 목록이 위 표와 같다
  - `김해_P1P2_값`: `freeMinutes == 20`, `small.maxHoliday == 15000`, `large.baseFee == 1200`
  - `인천_단기는_대형이_없다`: `ICN-SHORT.large == null`, `dayRule == ALL_DAYS`
- [ ] **Step 2: 실패 확인** — `./gradlew test --tests '*ParkingFeePropertiesTest'`
- [ ] **Step 3: 구현**
- [ ] **Step 4: 통과 확인**

---

### Task 2: 요금 계산기

**Files:**
- Create: `src/main/java/com/airportkr/domain/parking/service/ParkingFeeCalculator.java`
- Create: `src/main/java/com/airportkr/domain/parking/service/dto/FeeCalculation.java`
- Create: `src/main/java/com/airportkr/domain/parking/presentation/dto/value/DayType.java`
- Test: `src/test/java/com/airportkr/domain/parking/service/ParkingFeeCalculatorTest.java`

**Interfaces:**
- Consumes: `ParkingFeeProperties.Rate`, `DayRule` (Task 1)
- Produces:
  - `enum DayType { WEEKDAY, HOLIDAY, ALL_DAYS }`
  - `record FeeCalculation(int feeBeforeDiscount, int fee, List<Block> blocks)`, 중첩 `record Block(LocalDateTime startAt, LocalDateTime endAt, DayType dayType, int fee, boolean capped)`
  - `static FeeCalculation ParkingFeeCalculator.calculate(Rate rate, DayRule dayRule, int freeMinutes, LocalDateTime entryAt, LocalDateTime exitAt, Set<LocalDate> holidays, int discountRate)` — 순수 함수, 규칙은 Global Constraints 1~6. 무료 시간 이하이면 `blocks`는 빈 목록.

- [ ] **Step 1: 실패하는 테스트** — external-apis.md 3-5-2 "검증 사례"(공식 계산기 결과)를 그대로. 기준: 김해 P1·P2 소형, 2026-12-03(목) 10:00 입차
  - 10:20 → 0 / 10:21 → 900 / 12:00 → 3,600 / 대형 12:00 → 4,800 / 경차(50%) 12:00 → 1,800 / 저공해 3종(20%) 12:00 → 2,880
  - 12/04 09:30 → 10,000 / 12/04 10:05 → 10,300 (둘째 구간 1 × 300) / 12/04 20:00 → 25,000 (둘째 구간 휴일 상한) / 12/05 12:00 → 28,600
  - 12/03 20:00 → 12/04 19:00 → 10,000 (구간 시작 목요일)
  - 2026-06-03(수) 10:00 → 06-04 09:00, 공휴일 {06-03} → 15,000
  - 김포 국내선 2시간 → 4,000 / 김포 11분 → 1,000 / 제주 P2 목 10:00 → 금 09:00 → 9,000 / 제주 P1 11분 → 600 / 제주 화물(무료 15) 15분 → 0, 16분 → 600
  - 인천 단기 31분 → 1,800 / 24시간 10분 → 24,600 / 인천 장기 소형 2시간 → 2,000 / 장기 대형 2시간 → 4,800 / 인천 화물 45분 → 0, 46분 → 500, 61분 → 1,000
  - 구간 내역: 12/05 12:00 사례의 `blocks`가 3개, 각각 `WEEKDAY/10,000/capped`, `HOLIDAY/15,000/capped`, `HOLIDAY/3,600/not capped`. 인천은 `ALL_DAYS`
- [ ] **Step 2: 실패 확인** — `--tests '*ParkingFeeCalculatorTest'`
- [ ] **Step 3: 구현**
- [ ] **Step 4: 통과 확인**

---

### Task 3: 공휴일 서비스

**Files:**
- Create: `src/main/java/com/airportkr/domain/holiday/service/HolidayService.java`
- Create: `src/main/java/com/airportkr/domain/holiday/service/dto/HolidayInfo.java`
- Test: `src/test/java/com/airportkr/domain/holiday/service/HolidayServiceTest.java`

**Interfaces:**
- Consumes: `DataGoKrClient.getAllItems`, `CacheConfig.HOLIDAYS`
- Produces:
  - `record HolidayInfo(String locdate, String dateName, String isHoliday)` (`@JsonIgnoreProperties(ignoreUnknown = true)`, `locdate`는 숫자로 와도 문자열로 받음)
  - `Set<LocalDate> HolidayService.getHolidays(int year)` — `@Cacheable(cacheNames = CacheConfig.HOLIDAYS, key = "#year", sync = true)`, 실패하면 `ExternalApiException`을 그대로 던짐(판단은 호출하는 쪽)

- [ ] **Step 1: 실패하는 테스트** — `MockRestServiceServer`
  - `해당_연도_공휴일을_읽는다`: 응답 `{locdate:20260603, dateName:"전국동시지방선거", isHoliday:"Y"}`, `{locdate:20261225, …, "Y"}` → `{2026-06-03, 2026-12-25}`. 쿼리에 `solYear=2026`, `_type=json` 포함, `type=json` 없음
  - `isHoliday가_N이면_뺀다`
  - `실패하면_예외`: 403 → `ExternalApiException`
- [ ] **Step 2~4**

---

### Task 4: 주차요금 서비스

**Files:**
- Create: `src/main/java/com/airportkr/domain/parking/service/ParkingFeeService.java`
- Create: `src/main/java/com/airportkr/domain/parking/exception/FeeGroupNotFoundException.java` (404 `FEE_GROUP_NOT_FOUND` "요금표를 찾을 수 없습니다.")
- Create: `src/main/java/com/airportkr/domain/parking/exception/VehicleTypeNotSupportedException.java` (400 `VEHICLE_TYPE_NOT_SUPPORTED` "이 주차장은 해당 차종 요금이 없습니다.")
- Create: `src/main/java/com/airportkr/domain/parking/exception/InvalidParkingPeriodException.java` (400 `INVALID_ARGUMENT` "주차 기간이 올바르지 않습니다.")
- Create: `src/main/java/com/airportkr/domain/parking/presentation/dto/value/VehicleType.java` (`SMALL`, `LARGE`)
- Create: `src/main/java/com/airportkr/domain/parking/presentation/dto/value/DiscountType.java` (`NONE 0`, `COMPACT_CAR 50`, `LOW_EMISSION_1_2 50`, `LOW_EMISSION_3 20`, `DISABLED 50`, `MULTI_CHILD 50`, `@Getter int discountRate`)
- Create: `src/main/java/com/airportkr/domain/parking/presentation/dto/ParkingFeeRequest.java`
- Create: `src/main/java/com/airportkr/domain/parking/presentation/dto/ParkingFeeResponse.java`
- Create: `src/main/java/com/airportkr/domain/parking/presentation/dto/FeeGroupResponse.java`
- Test: `src/test/java/com/airportkr/domain/parking/service/ParkingFeeServiceTest.java`

**Interfaces:**
- Consumes: `Airport.fromCode`, `ParkingFeeProperties` (Task 1), `ParkingFeeCalculator.calculate` (Task 2), `HolidayService.getHolidays` (Task 3)
- Produces:
  - `record ParkingFeeRequest(@NotBlank String feeGroupId, @NotNull VehicleType vehicleType, @NotNull LocalDateTime entryAt, @NotNull LocalDateTime exitAt, DiscountType discount)` — `discount`가 null이면 `NONE`
  - `record ParkingFeeResponse(String airport, String feeGroupId, String feeGroupName, VehicleType vehicleType, LocalDateTime entryAt, LocalDateTime exitAt, int fee, int feeBeforeDiscount, DiscountType discount, int discountRate, int freeMinutes, boolean partial, List<Block> blocks)` + 중첩 `record Block(LocalDateTime startAt, LocalDateTime endAt, DayType dayType, int fee, boolean capped)`
  - `record FeeGroupResponse(String id, String name, DayRule dayRule, int freeMinutes, Rate small, Rate large)` + 중첩 `record Rate(int baseMinutes, int baseFee, int unitMinutes, int unitFee, int maxWeekday, int maxHoliday)`
  - `ParkingFeeService.calculate(String airportCode, ParkingFeeRequest request): ParkingFeeResponse`
  - `ParkingFeeService.getFeeGroups(String airportCode): List<FeeGroupResponse>`

- [ ] **Step 1: 실패하는 테스트** — `HolidayService`는 Mockito, `ParkingFeeProperties`는 테스트에서 `ICN-SHORT`, `PUS-P1P2` 두 개만 직접 구성
  - `요금을_계산하고_요금표_정보를_담는다`: PUS-P1P2 목 10:00 → 12:00 → `fee 3600`, `feeGroupName`, `freeMinutes 20`, `partial false`
  - `감면을_적용한다`: `COMPACT_CAR` → `fee 1800`, `feeBeforeDiscount 3600`, `discountRate 50`
  - `할인이_없으면_NONE`
  - `다른_공항의_요금표는_404`: 공항 ICN + `PUS-P1P2` → `FeeGroupNotFoundException`
  - `대형_요금이_없으면_400`: ICN-SHORT + LARGE → `VehicleTypeNotSupportedException`
  - `출차가_입차보다_빠르거나_같으면_400`, `90일_초과는_400` (90일 정확히는 허용)
  - `초는_버린다`: 입차 10:00:59 → 10:00으로 계산
  - `공휴일_API가_실패하면_요일만으로_계산하고_partial`: `getHolidays`가 `ExternalApiException` → 수요일 공휴일 사례가 평일 상한 10,000, `partial true`
  - `인천은_공휴일을_조회하지_않는다`: `verifyNoInteractions(holidayService)`
  - `연말에_걸치면_두_해를_조회한다`: 2026-12-31 → 2027-01-02 → `getHolidays(2026)`, `getHolidays(2027)`
  - `요금표_목록은_공항_것만`: `getFeeGroups("pus")` → PUS-P1P2만
- [ ] **Step 2~4**

---

### Task 5: 주차요금 API와 문서

**Files:**
- Create: `src/main/java/com/airportkr/domain/parking/presentation/ParkingFeeController.java`
- Modify: `src/main/java/com/airportkr/common/config/SwaggerConfig.java` (오류 표에 `VEHICLE_TYPE_NOT_SUPPORTED` 400, `FEE_GROUP_NOT_FOUND` 404 추가)
- Modify: `docs/design.md` (5-5 상태, 9장 테스트 표, 11장 구현 순서)
- Test: `src/test/java/com/airportkr/domain/parking/presentation/ParkingFeeControllerTest.java`

**Interfaces:**
- Consumes: `ParkingFeeService` (Task 4)
- Produces: `POST /api/airports/{airport}/parking-fee` (`@Valid @RequestBody ParkingFeeRequest`), `GET /api/airports/{airport}/parking-fee/groups`

- [ ] **Step 1: 실패하는 테스트** — `@WebMvcTest(ParkingFeeController.class)` + `@MockitoBean ParkingFeeService`
  - `요청_본문을_서비스에_넘긴다`: `{"feeGroupId":"PUS-P1P2","vehicleType":"SMALL","entryAt":"2026-12-03T10:00","exitAt":"2026-12-03T12:00"}` → 200, `$.fee`
  - `필수값이_없으면_400_INVALID_ARGUMENT`: `vehicleType` 누락
  - `알_수_없는_할인이면_400`: `"discount":"VIP"`
  - `요금표_목록`: `GET …/parking-fee/groups` → 200 배열
  - `서비스_예외는_해당_코드로`: `FeeGroupNotFoundException` → 404 `FEE_GROUP_NOT_FOUND`
- [ ] **Step 2~4**
- [ ] **Step 5: 실제 확인** — 18080으로 띄워 `PUS-P1P2` 목→금 20:00 계산(25,000원), `ICN-LONG` 대형 2시간(4,800원), `groups` 목록, 잘못된 요청 400. 확인 후 airport-kr 앱만 종료
- [ ] **Step 6: 커밋 준비** — 사용자에게 보고, 커밋은 요청 시
