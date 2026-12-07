# airport-kr 백엔드 설계

김포·김해·제주·인천 4개 공항의 항공편, 출국장 혼잡도, 주차장 현황, 주차요금 계산을 제공하는 백엔드입니다.

- 최종 갱신: 2026-12-07
- 외부 API의 호출 경로·응답 필드·검증 결과는 [external-apis.md](external-apis.md)에 있습니다. 이 문서에서는 그 문서의 섹션 번호(예: 1-3)로만 가리킵니다.
- 패키지 구조와 코드 작성 방식은 airport-pus(구버전, 김해 전용)를 따르고, 기능은 새로 만들었습니다.

---

## 1. 범위

| 기능 | 김포·김해·제주 (한국공항공사) | 인천 (인천국제공항공사) |
|---|---|---|
| 항공편 현황 (운항상태·게이트, 코드쉐어 묶음) | `flight-status` (1-3) | T1·T2 운항 현황 (1-4) |
| 출국장 혼잡도 | `airport-congestion` (2-1) | T1·T2 출국장 혼잡도 (2-2) |
| 주차장 현황 | `parking-congestion` (3-1) | `StatusOfParking` (3-2) |
| 주차요금 계산 | 직접 관리하는 요금표 (3-5-2) | 직접 관리하는 요금표 (3-5) |

제공하지 않는 것: 수하물 수취대, 승객수, 항공기상, 방문자 수(구버전의 Redis 기능), DB 저장(혼잡도 이력 등. 필요해지면 그때 붙임)

---

## 2. 기술 스택

| 항목 | 선택 | 구버전과 비교 |
|---|---|---|
| 언어 | Java 17 | 같음 |
| 프레임워크 | Spring Boot 4.2.0 (Spring Framework 7.1, Jackson 3) | 3.4.2 → 4.2.0 |
| 빌드 | Gradle 9.9.3 (Wrapper 사용, 시스템에 설치하지 않음) | |
| 외부 API 호출 | `RestClient` (동기) | WebFlux `WebClient` + `.block()` 대신. WebFlux 의존성 제거 |
| 응답 형식 | JSON만 사용 (`type=json`) | XML 파싱(jackson-xml, JAXB) 제거 |
| 캐시 | Caffeine (메모리) | Redis 제거 |
| API 문서 | springdoc-openapi 3.2.1 (Swagger UI) | 2.4.0 → 3.2.1 |
| 코드 작성 | Lombok, DTO는 `record` | 같음 |
| 테스트 | JUnit 5, `MockMvc`, `MockRestServiceServer` | `contextLoads` 하나 → 기능별 테스트 |

---

## 3. 패키지 구조

구버전처럼 `common/{client, config, exception, logging}`과 `domain/{기능}/{domain, exception, service, presentation}`을 씁니다.

```
com.airportkr
├── AirportKrApplication   @PostConstruct 에서 기본 시간대(Asia/Seoul) 설정
├── common
│   ├── client      DataGoKrClient, DataGoKrPage
│   ├── config      ApiProperties, CorsProperties, ParkingFeeProperties, RestClientConfig, CacheConfig, SwaggerConfig, WebConfig
│   ├── exception   AirportKrException, ExternalApiException, ErrorResponse, GlobalExceptionHandler
│   └── logging     LoggingUtils
└── domain
    ├── airport
    │   ├── domain        Airport, Operator, Terminal
    │   └── exception     AirportNotFoundException
    ├── flight
    │   ├── domain        Flight, FlightStatus
    │   ├── service       FlightService, KacFlightService, IiacFlightService, KacCodeshareService, CodeshareMerger, FlightTimeParser, dto/
    │   └── presentation  FlightController, dto/(FlightListResponse, FlightResponse), dto/value/(FlightType, LineType)
    ├── congestion
    │   ├── service       CongestionService, KacCongestionService, IiacCongestionService, dto/
    │   └── presentation  CongestionController, dto/CongestionResponse, dto/value/CongestionLevel
    ├── parking
    │   ├── exception     FeeGroupNotFoundException, VehicleTypeNotSupportedException, InvalidParkingPeriodException
    │   ├── service       ParkingLotService, KacParkingLotService, IiacParkingLotService, ParkingFeeService, ParkingFeeCalculator, dto/
    │   └── presentation  ParkingLotController, ParkingFeeController, dto/(요청·응답), dto/value/(enum)
    └── holiday
        └── service       HolidayService, dto/HolidayInfo   (내부 전용, 컨트롤러 없음)

resources
├── application.yml
└── parking-fees.yml   주차요금표, 주차장 대응표
```

- 출처가 둘인 기능은 서비스를 운영기관별로 나눕니다(`KacFlightService`, `IiacFlightService`). 기능 서비스(`FlightService`)가 `Airport.getOperator()`로 골라 부르고, 컨트롤러는 출처를 모릅니다.
- 외부 API 응답 DTO는 `service/dto`에 두고, 밖으로는 `presentation/dto`의 응답만 내보냅니다.
- 공휴일은 서버가 요금 계산에만 쓰므로 공개 API로 두지 않습니다. 구버전의 `GET /holiday`는 프런트가 휴일 시간을 직접 나눠 보내기 위한 것이었습니다.

---

## 4. 공항 모델

`domain/airport/domain/Airport`

```java
@Getter
public enum Airport {
  GMP("김포국제공항", "Gimpo",   Operator.KAC,  List.of()),
  PUS("김해국제공항", "Gimhae",  Operator.KAC,  List.of()),
  CJU("제주국제공항", "Jeju",    Operator.KAC,  List.of()),
  ICN("인천국제공항", "Incheon", Operator.IIAC, List.of(Terminal.T1, Terminal.T2));

  public static Airport fromCode(String code) { ... }  // 없으면 AirportNotFoundException
}
```

- `Operator`: `KAC`(한국공항공사), `IIAC`(인천국제공항공사)
- 경로의 공항 코드는 대소문자와 앞뒤 공백을 무시합니다(`pus`, `PUS` 모두 허용). 지원하지 않는 코드는 404 `AIRPORT_NOT_FOUND`입니다.

---

## 5. 우리 서비스 API

### 5-1. 공통

| 메서드 | 경로 | 설명 |
|---|---|---|
| GET | `/api/airports/{airport}/flights` | 오늘 항공편 목록 |
| GET | `/api/airports/{airport}/congestion` | 출국장 혼잡도 |
| GET | `/api/airports/{airport}/parking-lots` | 주차장 현황 |
| POST | `/api/airports/{airport}/parking-fee` | 주차요금 계산 |
| GET | `/api/airports/{airport}/parking-fee/groups` | 요금표 목록 |

- 공항 코드는 `GMP`, `PUS`, `CJU`, `ICN`입니다. 인천만 터미널(`T1`, `T2`)이 있습니다. 지원 공항 목록 API는 두지 않습니다.
- 응답은 감싸지 않은 JSON이고, 오류는 8장의 `ErrorResponse` 형식입니다.
- 형식 규칙
  - 시각은 한국 시간 `yyyy-MM-ddTHH:mm:ss`(초 단위까지)입니다.
  - 값이 없어도 키는 빠지지 않고 `null`로 나갑니다.
  - 목록은 비어 있어도 `null`이 아니라 `[]`입니다.
  - `partial: true`는 데이터 출처 일부가 실패해 나머지로만 응답했다는 뜻입니다(8장).
- API 문서: Swagger UI `/swagger-ui/index.html`, OpenAPI `/v3/api-docs` (`SwaggerConfig`)
  - 문서 상단에 공통 규칙과 오류 코드 표를 둡니다. 오류 표는 `SwaggerConfig.ApiError`에서 만들어 코드와 어긋나지 않게 합니다.
  - API별 오류 응답(400·404·500·502·504)과 예시는 `SwaggerConfig`에서 한꺼번에 붙입니다. 컨트롤러에는 오류 응답 어노테이션을 두지 않습니다.
  - enum 값의 뜻은 enum 위 `@Schema(enumAsRef = true, description = ...)` 한곳에 적습니다.
  - API 순서는 항공편, 혼잡도, 주차장 현황, 주차요금입니다. 안쪽 레코드에는 겹치지 않는 스키마 이름을 붙입니다(`FlightPlace`, `CongestionOverall`, `CongestionTerminal`, `CongestionDepartureHall`, `CongestionStage`, `ParkingFeeBlock`, `FeeRate`).

### 5-2. 항공편

`GET /api/airports/{airport}/flights`

| 파라미터 | 필수 | 값 | 설명 |
|---|---|---|---|
| `type` | O | `DEPARTURE`, `ARRIVAL` | 출발 / 도착 |
| `line` | | `DOMESTIC`, `INTERNATIONAL` | 생략하면 전체 |
| `terminal` | | `T1`, `T2` | 인천만 적용(다른 공항은 무시). 생략하면 두 터미널. 탑승동 편(게이트 101번 이후)은 `T1` |
| `flightNumber` | | 예: `KE1505` | 편명 검색. 코드쉐어 편명으로 찾아도 마스터 편을 돌려줌 |
| `from` | | `HH:mm` | 오늘 이 시각 이후 편만. 생략하면 **지금 − 30분** 이후 |

```json
{
  "airport": "PUS",
  "type": "DEPARTURE",
  "updatedAt": "2026-12-01T14:30:12",
  "partial": false,
  "flights": [
    {
      "flightNumber": "BX8685",
      "codeshareFlightNumbers": ["LJ3743", "OZ8105"],
      "airline": "에어부산",
      "line": "DOMESTIC",
      "origin": { "code": "PUS", "name": "부산/김해" },
      "destination": { "code": "GMP", "name": "서울/김포" },
      "scheduledAt": "2026-12-01T15:00:00",
      "estimatedAt": "2026-12-01T15:10:00",
      "status": "DELAYED",
      "statusLabel": "지연",
      "statusText": "지연",
      "gate": "3",
      "terminal": null
    }
  ]
}
```

- 시간 필터와 정렬은 `estimatedAt`(없으면 `scheduledAt`) 기준이고, 오름차순입니다.
- `flightNumber`로 찾을 때는 `from`을 따로 보내지 않는 한 시간 필터를 적용하지 않습니다(이미 출발한 편도 찾도록).
- 인천 도착에 섞여 오는 전날 예정 편(밤에 떠나 오늘 도착)도 포함합니다.

**운항상태** (`status`)

| 값 | `statusLabel` | 원문 (`rmkKor` / `remark`) |
|---|---|---|
| `SCHEDULED` | 예정 | 빈 값 |
| `CHECK_IN` | 수속중 | 수속중 |
| `CHECK_IN_CLOSING` | 마감예정 | 마감예정 |
| `CHECK_IN_CLOSED` | 수속마감 | 수속마감 |
| `BOARDING_SOON` | 탑승준비 | 탑승준비, 탑승장 입장 |
| `BOARDING` | 탑승중 | 탑승중 |
| `BOARDING_CLOSED` | 탑승마감 | 탑승마감 |
| `GATE_CHANGED` | 탑승구 변경 | 탑승구 변경, 게이트변경 |
| `DEPARTED` | 출발 | 출발 |
| `ARRIVED` | 도착 | 도착 |
| `LANDED` | 착륙 | 착륙 |
| `DELAYED` | 지연 | 지연 |
| `CANCELLED` | 결항 | 결항, 사전결항 |
| `DIVERTED` | 회항 | 회항 |
| `OTHER` | 원문 그대로 | 그 밖의 값 |

- `statusLabel`은 화면에 보일 이름으로, 공항마다 원문이 달라도 같습니다. `OTHER`만 새 값이 생겨도 보이도록 원문을 씁니다.
- `statusText`는 공항이 보낸 원문입니다. 비어 있으면 `null`입니다.
- 원문은 공백을 모두 빼고 비교합니다(`탑승장 입장`처럼 띄어쓰기가 섞여 옴).

**출처별 처리**

| 항목 | 한국공항공사 (1-3) | 인천 (1-4) |
|---|---|---|
| 호출 | `/info` 전체 페이지 + 코드쉐어 대응표용 `/depart` 또는 `/arrival` | T1·T2 각각 `searchDate=오늘` 기본 조회 + 예정 기준 조회(`searchdtCode=S`), `fid`로 중복 제거 |
| 시각 | `std`/`etd`(`HHmm`) + 오늘 날짜. 변경 시각이 예정과 12시간 넘게 차이 나면 하루 앞뒤로 보정 | `scheduleDatetime`/`estimatedDatetime` (`YYYYMMDDHHmm`) |
| 코드쉐어 | 1-5 (대응표) | 1-5 (`Master`/`Slave`) |
| 상대 공항 | `city` + `boardingKor`/`arrivedKor` | `airportCode` + `airport` |

### 5-3. 출국장 혼잡도

`GET /api/airports/{airport}/congestion`

4개 공항이 **같은 형식**으로 나갑니다. 출국장을 기본 단위로 두고, 원본이 수속 단계까지 주는 공항은 출국장 아래에 단계를 붙입니다.

```
공항 전체 (overall)
 └ 터미널 (terminals, 인천만)
    └ 출국장 (departureHalls)
       └ 수속 단계 (stages, 김포·김해·제주만)
```

**인천**

```json
{
  "airport": "ICN",
  "updatedAt": "2026-12-07T21:08:09",
  "partial": false,
  "overall": { "level": 2, "label": "보통", "waitMinutes": 25 },
  "terminals": [
    { "terminal": "T1", "level": 2, "label": "보통", "waitMinutes": 25 },
    { "terminal": "T2", "level": 1, "label": "원활", "waitMinutes": 6 }
  ],
  "departureHalls": [
    { "id": "T1-DG3_W", "name": "출국장 3 서편", "terminal": "T1", "level": 3, "label": "혼잡",
      "waitMinutes": 42, "waitingCount": 209, "operatingHours": "00:00~24:00", "stages": [] },
    { "id": "T1-DG2_E", "name": "출국장 2 동편", "terminal": "T1", "level": 0, "label": "미운영",
      "waitMinutes": null, "waitingCount": null, "operatingHours": "06:00~19:00", "stages": [] }
  ]
}
```

**김포·김해·제주**

```json
{
  "airport": "PUS",
  "updatedAt": "2026-12-07T20:55:00",
  "partial": false,
  "overall": { "level": 3, "label": "혼잡", "waitMinutes": null },
  "terminals": [],
  "departureHalls": [
    { "id": "PUS-DOMESTIC", "name": "국내선 출국장", "terminal": null, "level": 3, "label": "혼잡",
      "waitMinutes": null, "waitingCount": null, "operatingHours": null,
      "stages": [
        { "id": "SECTION_1", "name": "체크인 → 신분확인", "level": 3, "label": "혼잡" },
        { "id": "SECTION_2", "name": "신분확인 → 보안검색", "level": 3, "label": "혼잡" },
        { "id": "SECTION_3", "name": "보안검색 → 탑승", "level": 4, "label": "매우혼잡" }
      ] }
  ]
}
```

레벨은 0 미운영, 1 원활, 2 보통, 3 혼잡, 4 매우혼잡이고, `label`은 레벨 이름입니다.

**김포·김해·제주** (2-1)

- 원본이 공항당 한 줄이라 `departureHalls`는 국내선 출국장 1곳(`{공항}-DOMESTIC`)입니다. 출국장 레벨과 `overall`은 원본의 전체 레벨(`CGDR_ALL_LVL`)입니다.
- `stages`는 수속 단계 3개입니다. `SECTION_1` 체크인 → 신분확인, `SECTION_2` 신분확인 → 보안검색, `SECTION_3` 보안검색 → 탑승.
- 대기시간·대기 인원·운영시간은 원본에 없어 `null`이고, `terminals`는 `[]`입니다.
- 원본에 그 공항 행이 없으면 `updatedAt` `null`, `overall` 레벨 0, `departureHalls` `[]`입니다.
- `updatedAt`은 처리 시각(`PRC_HR`, `HH:mm`)에 오늘 날짜를 붙인 값입니다. 처리 시각이 지금보다 10분 넘게 늦으면(자정 직후) 전날로 봅니다.

**인천** (2-2)

- `departureHalls`는 출국장 20곳(T1 12, T2 8)입니다. 이름은 공식 홈페이지 표기를 따릅니다(T1 `DG3_E` → 출국장 3 동편 / T2 `DG1_A` → 출국장 1 A). 수속 단계 구분이 없어 `stages`는 `[]`입니다.
- **운영 여부:** 운영시간(`operatingHours`) 범위 안이고 대기시간이 있을 때만 운영 중입니다. 운영시간이 비었거나 범위 밖이면 레벨 0이고 `waitMinutes`·`waitingCount`는 `null`입니다. 운영이 끝난 출국장에도 원본이 대기시간을 계속 보내기 때문입니다.
- 운영 중인 출국장은 대기시간으로 레벨을 정합니다. 20분 미만 원활, 40분 미만 보통, 60분 미만 혼잡, 그 이상 매우혼잡입니다(인천공항 공식 기준).
- `terminals`: 터미널별로 운영 중인 출국장의 평균 대기시간(반올림)을 같은 기준으로 바꿉니다. 모두 미운영이면 레벨 0, `waitMinutes` `null`입니다.
- `overall`: 두 터미널 중 레벨이 높은 쪽(같으면 대기시간이 긴 쪽)입니다. 한쪽 터미널이 붐비면 공항 전체에 드러나게 하기 위해서입니다.
- `updatedAt`은 출국장 `occurtime` 중 가장 최근 값입니다.
- T1·T2 중 한쪽만 실패하면 남은 쪽만 돌려주고 `partial: true`입니다. 둘 다 실패하면 502이고, 시간 초과가 있으면 504입니다.

### 5-4. 주차장 현황

`GET /api/airports/{airport}/parking-lots`

```json
{
  "airport": "GMP",
  "updatedAt": "2026-12-01T14:30:03",
  "parkingLots": [
    {
      "id": "GMP-DOM1",
      "name": "국내선 제1주차장",
      "terminal": null,
      "feeGroupId": "GMP-DOMESTIC",
      "totalSpaces": 2279,
      "occupiedSpaces": 1712,
      "availableSpaces": 567,
      "occupancyRate": 75.1,
      "status": "SMOOTH",
      "statusLabel": "원활"
    }
  ]
}
```

- `id`는 우리가 정한 고정 ID입니다. 외부 API 이름과의 대응은 `parking-fees.yml`의 `lots`에서 관리합니다(7장, external-apis.md 3-6).
- `feeGroupId`는 요금 계산에 쓰는 요금표 ID입니다. 여러 주차장이 같은 요금표를 쓸 수 있습니다(예: 김해 P1, P2).
- `terminal`은 인천만 `T1`·`T2`이고, 다른 공항은 `null`입니다.
- 순서는 대응표 순서입니다. 대응표에 없는 새 주차장은 `id`·`feeGroupId`·`terminal`을 `null`로, `name`은 API 이름 그대로 목록 끝에 붙이고 WARN 로그를 남깁니다.
- `occupancyRate` = 주차 대수 ÷ 전체 면수 × 100, 소수 첫째 자리 반올림. 100을 넘을 수 있고, 그때 `availableSpaces`는 0입니다.
- `status`: `SMOOTH` 원활, `CONGESTED` 혼잡, `FULL` 만차
  - 한국공항공사: API의 `parkingCongestion`(`원활`·`혼잡`·`만차`)을 씁니다. 모르는 값이면 아래 인천 기준으로 계산합니다.
  - 인천: API에 상태가 없어 점유율로 정합니다. **90% 미만 원활, 98% 미만 혼잡, 그 이상 만차**
- `updatedAt`은 주차장 중 가장 최근 원본 기준 시각입니다(한국공항공사 `sysGetdate`+`sysGettime`, 인천 `datetm`).
- 전체 면수가 0인 구역(인천 미운영 등)과 숫자가 아닌 항목은 뺍니다.
- 출처가 하나라 부분 결과는 없습니다. 외부 API가 실패하면 502(시간 초과는 504)입니다.

### 5-5. 주차요금 계산

`POST /api/airports/{airport}/parking-fee`

요청:

```json
{
  "feeGroupId": "PUS-P1P2",
  "vehicleType": "SMALL",
  "entryAt": "2026-12-03T10:00",
  "exitAt": "2026-12-04T20:00",
  "discount": "COMPACT_CAR"
}
```

| 필드 | 필수 | 설명 |
|---|---|---|
| `feeGroupId` | O | 5-4 응답의 `feeGroupId`, 또는 요금표 목록의 ID |
| `vehicleType` | O | `SMALL`, `LARGE`. 대형 요금이 없는 주차장(인천 단기·예약)에 `LARGE`면 400 |
| `entryAt`, `exitAt` | O | 한국 시간 `yyyy-MM-ddTHH:mm` 또는 `yyyy-MM-ddTHH:mm:ss`. 초는 버립니다. **`Z`·`+09:00` 같은 시간대 표기는 400**(그대로 읽으면 9시간 어긋남). `exitAt`은 `entryAt`보다 늦고 90일 이내 |
| `discount` | | 생략하면 `NONE` |

| `discount` | 대상 | 감면율 |
|---|---|---|
| `NONE` | 없음 | 0% |
| `COMPACT_CAR` | 경차 | 50% |
| `LOW_EMISSION_1_2` | 저공해 1·2종 | 50% |
| `LOW_EMISSION_3` | 저공해 3종 | 20% |
| `DISABLED` | 장애인·상이 국가유공자 등 | 50% |
| `MULTI_CHILD` | 다자녀 | 50% |

- 4개 공항 공통입니다. 장애인 대리인 차량(김포·김해)은 현장 할인이 안 되고 사후 신청만 되어서 뺐습니다.

응답:

```json
{
  "airport": "PUS",
  "feeGroupId": "PUS-P1P2",
  "feeGroupName": "P1, P2 여객주차장",
  "vehicleType": "SMALL",
  "entryAt": "2026-12-03T10:00:00",
  "exitAt": "2026-12-04T20:00:00",
  "fee": 12500,
  "feeBeforeDiscount": 25000,
  "discount": "COMPACT_CAR",
  "discountRate": 50,
  "freeMinutes": 20,
  "partial": false,
  "blocks": [
    { "startAt": "2026-12-03T10:00:00", "endAt": "2026-12-04T10:00:00", "dayType": "WEEKDAY", "fee": 10000, "capped": true },
    { "startAt": "2026-12-04T10:00:00", "endAt": "2026-12-04T20:00:00", "dayType": "HOLIDAY", "fee": 15000, "capped": true }
  ]
}
```

- `blocks`는 입차부터 24시간씩 나눈 구간입니다. `capped`는 그 구간이 하루 최대요금에 걸렸는지입니다.
- `dayType`: `WEEKDAY`(월~목), `HOLIDAY`(금~일·공휴일), `ALL_DAYS`(인천)
- 무료 시간 이하이면 `fee`는 0이고 `blocks`는 `[]`입니다.
- `partial: true`는 공휴일 정보를 받지 못해 요일만으로 계산했다는 뜻입니다.
- 계산 규칙은 external-apis.md 3-5-2 "요금 계산 규칙"을 그대로 구현했습니다.
- `GET /api/airports/{airport}/parking-fee/groups`는 요금표 목록(ID, 이름, 차종별 기본·추가·최대요금)입니다. 요금 안내 화면에 씁니다.

---

## 6. 외부 API 호출

### 6-1. 공통 호출기 (`common/client/DataGoKrClient`)

- `RestClientConfig`가 `dataGoKrRestClient` 빈을 만들고 `DataGoKrClient`가 주입받아 씁니다(구버전 `WebClientConfig` 방식).
- 기본 주소는 `https://apis.data.go.kr`이고, 인증키는 `DATA_GO_KR_SERVICE_KEY`(디코딩 키)입니다. 모든 쿼리 값을 URL 인코딩합니다.
- 모든 호출에 `type=json`을 붙입니다. 호출하는 쪽에서 `type` 또는 `_type`(공휴일 API)을 넘기면 그 값을 씁니다.
- 타임아웃은 연결 3초, 응답 10초입니다. 재시도는 연결 실패와 5xx만 1회 합니다.
- **실패 기억:** 같은 요청(경로 + 파라미터)이 실패하면 30초 동안 다시 부르지 않고 같은 오류로 바로 응답합니다. 장애 중 요청마다 타임아웃·재시도(최대 약 20초)를 기다리지 않게 하고, 인천 API 하루 호출 한도를 아끼기 위해서입니다. 로그의 `detail` 앞에 `최근 실패 재사용:`을 붙여 구분합니다.
- **오류 변환** (`ExternalApiException`)
  - 인증 오류(`OpenAPI_ServiceResponse.cmmMsgHeader`), `resultCode`가 `00`이 아님, HTTP 4xx·5xx → 502 `EXTERNAL_API_ERROR`
  - JSON이 아닌 오류 본문은 XML의 `errMsg` 등을 꺼내 담습니다.
  - 응답 시간 초과 → 504 `EXTERNAL_API_TIMEOUT`
  - 제공처의 오류 내용(`source`, `detail`)은 로그에만 남기고 응답에는 내보내지 않습니다. 인증키는 로그와 예외에 남기지 않습니다.
- **응답 차이 흡수:** 목록 위치(한국공항공사 `body.items.item[]`, 인천 `body.items[]`), 항목이 1개면 객체·비었으면 빈 문자열로 오는 경우, 인천의 문자열 숫자(`"305.0"`)
- **페이지 처리:** `getAllItems`가 `numOfRows=100`(한국공항공사 일부 API는 100 초과 시 오류)으로 `totalCount`까지 반복합니다.

### 6-2. 캐시 (Caffeine, 메모리)

| 대상 | 캐시 이름 | 키 | 유지 시간 | 이유 |
|---|---|---|---|---|
| 항공편 | `flights` | 공항 + 출발/도착 + 날짜 (인천은 T1·T2를 합쳐 저장, 터미널 필터는 캐시 뒤에서) | 60초 | 원본 1분 단위 갱신, 한 요청에 여러 페이지 호출 |
| 한국공항공사 코드쉐어 대응표 | `kacCodeshare` | 공항 + 출발/도착 + 날짜 | 5분 | 편성 변경이 드묾 |
| 혼잡도 | `congestion` | `KAC`(한 번 호출로 김포·김해·제주를 함께 받음) / `ICN` | 60초 | 원본 1분 단위 갱신 |
| 주차장 현황 | `parkingStatus` | 공항 | 60초 | 원본 1분 단위 갱신 |
| 공휴일 | `holidays` | 연도 | 24시간 | 연 단위 데이터 |

- 요청이 왔을 때 비어 있으면 채웁니다. 스케줄러로 미리 채우지 않습니다.
- `@Cacheable(sync = true)`라서 만료 순간 요청이 몰려도 외부 API는 한 번만 부릅니다.
- 캐시가 비었을 때 호출 수: 김해 출발 약 6페이지(`/info` + 대응표), 인천 약 32페이지(T1·T2 × 두 조회 × 약 8페이지). 인천 개발계정은 하루 1,000건 제한이라 캐시가 꼭 필요합니다.
- 실패한 호출은 캐시에 남지 않습니다(대신 6-1의 실패 기억).
- **공휴일**(`HolidayService`)은 거의 바뀌지 않아 실패 대비를 더 둡니다.
  - 새로 받지 못하면 전에 받은 그해 값을 계속 씁니다(캐시가 만료돼도).
  - 실패하면 5분 동안 다시 부르지 않습니다.
  - 전에 받은 값도 없으면 주차요금을 요일만으로 계산합니다(`partial: true`).

### 6-3. 요금 변경 확인 (후순위, 미구현)

- 하루 한 번 한국공항공사 `parking-fee`(3-3)와 인천 `ParkingChargeInfo`(3-4)를 불러 `parking-fees.yml`과 비교하고, 다르면 WARN 로그를 남깁니다.
- 이미 아는 차이(3-3 비교표: 김해 P1·P2 대형 요금, 무료 시간 등)는 무시 목록으로 둡니다. 인천 비교 대상 ID는 3-4 "확인용 비교 방법"에 있습니다.

---

## 7. 설정

`application.yml` (구버전처럼 `spring` 아래에 둡니다)

```yaml
spring:
  application:
    name: airport-kr
  config:
    import:
      - optional:file:.env[.properties]
      - classpath:parking-fees.yml   # 주차요금표 (없으면 시작 실패)
  jackson:
    time-zone: Asia/Seoul

  api:                      # ApiProperties
    service-key: ${DATA_GO_KR_SERVICE_KEY:}
    base-url: https://apis.data.go.kr
    connect-timeout: 3s
    read-timeout: 10s

  cors:                     # CorsProperties
    allowed-origins: ${CORS_ALLOWED_ORIGINS:http://localhost:3000}
```

- `.env`는 로컬 개발용이고 git에 올리지 않습니다. 운영 환경에서는 환경변수로 넣습니다.
- CORS(`WebConfig`)는 허용 출처를 설정에서 읽고 쿠키는 허용하지 않습니다. 요청 방식과 헤더 허용은 구버전과 같습니다.

`parking-fees.yml` (`ParkingFeeProperties`로 읽음)

```yaml
parking-fees:
  groups:                   # 요금표 (external-apis.md 3-5, 3-5-2)
    - id: PUS-P1P2
      airport: PUS
      name: P1, P2 여객주차장
      day-rule: WEEKDAY_HOLIDAY   # 월~목 / 금~일·공휴일 (인천은 ALL_DAYS)
      free-minutes: 20
      small: { base-minutes: 30, base-fee: 900,  unit-minutes: 10, unit-fee: 300, max-weekday: 10000, max-holiday: 15000 }
      large: { base-minutes: 30, base-fee: 1200, unit-minutes: 10, unit-fee: 400, max-weekday: 9000,  max-holiday: 13000 }
  lots:                     # 주차장 대응표 (external-apis.md 3-6)
    - { id: GMP-DOM1, airport: GMP, name: 국내선 제1주차장, source-name: 국내선 제1주차장, fee-group-id: GMP-DOMESTIC }
    - { id: ICN-T1-SHORT-B1, airport: ICN, terminal: T1, name: 단기주차장 지하1층, source-name: T1 단기주차장지하1층, fee-group-id: ICN-SHORT }
```

- **요금표 12개:** 김포 3(`GMP-DOMESTIC`, `GMP-INTERNATIONAL`, `GMP-CARGO`), 김해 2(`PUS-P1P2`, `PUS-P3`), 제주 3(`CJU-P1`, `CJU-P2`, `CJU-CARGO`), 인천 4(`ICN-SHORT`, `ICN-LONG`, `ICN-RESERVED`, `ICN-CARGO`)
  - 대형 요금이 없는 주차장은 `large`를 적지 않습니다. 인천은 `max-weekday`와 `max-holiday`를 같은 값으로 적습니다.
  - 인천 화물(최초 45분 무료, 이후 15분마다 500원)은 `free-minutes: 45` + 기본 60분 500원 + 15분마다 500원으로 표현합니다.
- **주차장 30곳:** 김포 5, 김해 3, 제주 3, 인천 19. 현황 API의 이름(`source-name`)을 우리 ID·이름·터미널·요금표로 연결합니다.
- **시작할 때 검증:** 직접 관리하는 값이라 오타·누락이 있으면 서버가 시작되지 않습니다(0이나 빈 값으로 무료 계산되는 것을 막기 위해).
  - 요금표: `id`·`name`·`airport`·`day-rule`·`small` 필수, 요금과 시간은 양수, `id` 중복 불가
  - 대응표: `id` 중복 불가, 한 공항에 같은 `source-name` 중복 불가, `fee-group-id`는 같은 공항의 요금표, 인천은 터미널 필수이고 다른 공항은 비워 둠

---

## 8. 오류 처리

구버전과 같은 구조입니다. `AirportKrException(status, errorCode, message)`를 기본으로 기능별 예외를 두고(외부 API 실패는 `ExternalApiException`), `GlobalExceptionHandler`가 `ErrorResponse`로 바꾸며 `LoggingUtils`로 로그를 남깁니다.

```json
{ "status": 404, "errorCode": "AIRPORT_NOT_FOUND", "message": "지원하지 않는 공항입니다.", "timestamp": "2026-12-01T14:30:00" }
```

| 상태 | 코드 | 상황 |
|---|---|---|
| 400 | `INVALID_ARGUMENT` | 요청값 검증 실패, 본문 형식 오류(시간대 표기가 붙은 시각 포함), 출차가 입차보다 빠르거나 같음, 주차 기간 90일 초과 |
| 400 | `TYPE_MISMATCH` | 파라미터 타입 불일치 |
| 400 | `NULL_VALUE` | 필수 파라미터 누락 |
| 400 | `VEHICLE_TYPE_NOT_SUPPORTED` | 대형 요금이 없는 주차장에 `LARGE` |
| 404 | `AIRPORT_NOT_FOUND` | 지원하지 않는 공항 코드 |
| 404 | `FEE_GROUP_NOT_FOUND` | 해당 공항에 없는 요금표 ID |
| 404 | `NOT_FOUND` | 없는 경로 |
| 405 | `METHOD_NOT_ALLOWED` | 지원하지 않는 요청 방식 |
| 500 | `SERVER_UNKNOWN` | 그 밖의 오류 (`NullPointerException` 포함) |
| 502 | `EXTERNAL_API_ERROR` | 외부 API 오류 응답 (인증키 미등록 포함) |
| 504 | `EXTERNAL_API_TIMEOUT` | 외부 API 시간 초과 |

**부분 실패:** 한 요청이 여러 출처를 부를 때 일부만 실패하면 실패로 끝내지 않고 `partial: true`로 응답합니다.

| 상황 | 응답 |
|---|---|
| 인천 T1·T2 중 한쪽 실패 (항공편, 혼잡도) | 남은 터미널 결과만 |
| 한국공항공사 코드쉐어 대응표만 실패 (항공편) | 코드쉐어를 묶지 않은 목록 |
| 공휴일 조회 실패 (주차요금) | 요일만으로 계산한 요금 |
| 모든 출처 실패 | 502, 실패 원인 중 시간 초과가 있으면 504 |

---

## 9. 테스트

`./gradlew test`로 실행합니다. 외부 API는 `MockRestServiceServer`로 대신해 실제로 호출하지 않습니다.

| 대상 | 방법 | 확인 내용 |
|---|---|---|
| 공통 호출기 | `MockRestServiceServer` | 인증키 인코딩, 목록 위치 차이, 오류 응답 3종, 페이지 처리, 실패 후 30초간 재호출 안 함(파라미터 순서 무관, 시간 초과 포함) |
| 오류 처리·CORS·API 문서 | `@WebMvcTest`, 단위 테스트 | 404·405 형식, NPE → 500, 허용 출처만 통과, `timestamp` 초 단위, API별 오류 응답·API 순서·오류 코드 표 |
| 항공편 | 단위 테스트, `MockRestServiceServer`, `@WebMvcTest` | 운항상태 이름, 코드쉐어 묶기, 출처별 변환(자정 넘긴 지연, 전날 예정 도착편), 부분 실패, 필터·정렬, `updatedAt` 초 단위, 파라미터 오류 |
| 혼잡도 | 단위 테스트, `MockRestServiceServer`, 캐시 테스트, `@WebMvcTest` | 레벨 경계값(19·20·39·40·59·60분), 2026-12-07 실제 응답 기반 변환, 인천 운영시간 판정(경계, `24:00`, 자정 넘는 범위, 빈 값), 터미널 평균·높은 터미널, 4개 공항 같은 JSON 형식 |
| 주차장 현황 | 단위 테스트, `MockRestServiceServer`, 캐시 테스트, `@WebMvcTest` | 점유율 경계값(89.9·90·97.9·98%), 출처별 변환, 대응표 순서·연결, 대응표에 없는 주차장 |
| 주차요금 | 단위 테스트, `@WebMvcTest` | external-apis.md 3-5-2 "검증 사례"(공식 계산기 결과)와 인천 약관·계산기 사례, 차종·기간 검증, 감면, 공휴일 실패 시 `partial` |
| 요금표·대응표 설정 | `@SpringJUnitConfig`, `ApplicationContextRunner` | 실제 `parking-fees.yml` 12개 요금표 × 차종, 2026-12-02 현황 API 이름 30개가 모두 대응표에 있음, 잘못된 값이면 시작 실패 |
| 공휴일 | `MockRestServiceServer`, 캐시 테스트 | `_type=json`, `isHoliday=Y`만, 실패 후 5분간 재호출 안 함, 전에 받은 값 사용 |

---

## 10. 남은 일

1차 기능(항공편, 혼잡도, 주차장 현황, 주차요금, 캐시, API 문서)은 모두 구현했습니다.

| 항목 | 상태 |
|---|---|
| 응답 형식 세부 | 프런트와 협의 |
| 인천 출국장 운영시간 | 낮 시간에도 운영 중인 출국장의 `operatingTime`이 비어 오지 않는지 확인 (지금까지 밤에만 확인, external-apis.md 2-2) |
| 공항 소요시간 API | 보류. 쓰려면 활용신청 후 대상 공항·구간 뜻 확인 (external-apis.md 2-4) |
| 요금 변경 확인 | 후순위 (6-3) |
| 배포 | 나중에 (AWS 검토 중). 운영에서 Swagger를 열어 둘지 그때 결정 |
