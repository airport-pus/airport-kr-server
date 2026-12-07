# airport-kr 백엔드 설계 (초안)

김해·김포·제주·인천 4개 공항의 항공편, 출국장 혼잡도, 주차장 현황, 주차요금 계산을 제공하는 백엔드의 설계 문서입니다.

- 작성일: 2026-12-01
- 외부 API의 상세 내용(호출 경로, 응답 필드, 검증 결과)은 [external-apis.md](external-apis.md)에 있습니다. 이 문서에서는 섹션 번호(예: 1-3)로만 참조합니다.
- 패키지 구조와 코드 작성 방식은 airport-pus(구버전, 김해 전용)를 따르고, 기능은 새로 만듭니다. 구버전보다 개선하는 부분은 확인을 받은 뒤 반영합니다(10장의 결정 기록 참고).

---

## 1. 범위

### 제공 기능

| 기능 | 김해·김포·제주 | 인천 |
|---|---|---|
| 항공편 현황 (운항상태·게이트, 코드쉐어 묶음) | 한국공항공사 `flight-status` (1-3) | 인천공항공사 T1·T2 운항 (1-4) |
| 출국장 혼잡도 | 한국공항공사 `airport-congestion` (2-1) | 인천공항공사 T1·T2 출국장 혼잡도 (2-2) |
| 주차장 현황 | 한국공항공사 `parking-congestion` (3-1) | 인천공항공사 `StatusOfParking` (3-2) |
| 주차요금 계산 | 직접 관리하는 요금표 (3-5-2) | 직접 관리하는 요금표 (3-5) |

### 제외

- 수하물 수취대, 승객수, 항공기상
- 방문자 수 (구버전의 Redis 기능)
- DB 저장 (혼잡도 이력 등). 필요해지면 그때 붙입니다.

---

## 2. 기술 스택

| 항목 | 선택 | 구버전과 비교 |
|---|---|---|
| 언어 | Java 17 | 같음. 개발 PC에 JDK 17이 설치되어 있음 |
| 프레임워크 | Spring Boot 4.2.0 (Spring Framework 7.1, Jackson 3) | 3.4.2 → 4.2.0 |
| 빌드 | Gradle 9.9.3 (Wrapper 포함, 시스템에 설치하지 않음) | |
| 웹 | Spring Web MVC | 같음 |
| 외부 API 호출 | **`RestClient`** (동기) | WebFlux `WebClient` + `.block()` → `RestClient`. WebFlux 의존성 제거 |
| 응답 형식 | JSON만 사용 (`type=json`) | XML 파싱(jackson-xml, JAXB) 제거 |
| 캐시 | Caffeine (메모리 캐시) | Redis 제거 |
| API 문서 | springdoc-openapi 3.2.1 (Swagger UI) | 2.4.0 → 3.2.1 (Boot 4 호환) |
| 코드 작성 | Lombok (`@Getter`, `@Setter`, `@RequiredArgsConstructor`, `@Slf4j`), DTO는 `record` | 같음 |
| 테스트 | JUnit 5, `MockMvc`, `MockRestServiceServer` | `contextLoads` 하나 → 기능별 테스트 |

---

## 3. 패키지 구조

구버전처럼 `common/{config, exception, logging}`과 `domain/{기능}/{domain, exception, service, presentation}` 구조를 씁니다.

```
com.airportkr
├── AirportKrApplication          @PostConstruct 에서 기본 시간대(Asia/Seoul) 설정
├── common
│   ├── client         DataGoKrClient, DataGoKrPage (data.go.kr 공통 호출)
│   ├── config         ApiProperties, CorsProperties, RestClientConfig, CacheConfig, SwaggerConfig, WebConfig
│   ├── exception      AirportKrException, ExternalApiException, ErrorResponse, GlobalExceptionHandler
│   └── logging        LoggingUtils
└── domain
    ├── airport
    │   ├── domain          Airport, Operator, Terminal (enum)
    │   └── exception       AirportNotFoundException
    ├── flight
    │   ├── service         FlightService, KacFlightService, IiacFlightService, dto/(외부 응답)
    │   └── presentation    FlightController, dto/FlightResponse ...
    ├── congestion
    │   ├── service         CongestionService, KacCongestionService, IiacCongestionService, dto/(외부 응답)
    │   └── presentation    CongestionController, dto/CongestionResponse, dto/value/CongestionLevel
    ├── parking
    │   ├── exception       FeeGroupNotFoundException, VehicleTypeNotSupportedException, InvalidParkingPeriodException
    │   ├── service         ParkingLotService, KacParkingLotService, IiacParkingLotService, ParkingFeeService, ParkingFeeCalculator, dto/(외부 응답)
    │   └── presentation    ParkingLotController, ParkingFeeController, dto/(ParkingLotListResponse, ParkingFeeRequest, ParkingFeeResponse ...), dto/value/(enum)
    └── holiday
        └── service         HolidayService (내부 전용, 컨트롤러 없음)

resources
├── application.yml
└── parking-fees.yml   주차요금표, 주차장 대응표
```

- 데이터 출처가 둘(한국공항공사, 인천공항공사)인 기능은 서비스를 운영기관별로 나눕니다(예: `KacFlightService`, `IiacFlightService`). 기능 서비스(`FlightService`)가 `Airport.getOperator()`로 골라 호출하고, 컨트롤러는 출처를 모릅니다.
- 외부 API 응답 DTO는 구버전처럼 `service/dto`에 두고, 밖으로는 `presentation/dto`의 응답만 내보냅니다.
- 구버전의 공휴일 API(`GET /holiday`)는 프런트가 휴일 시간을 직접 나눠 보내기 위해 있었습니다. 새 요금 계산은 서버가 입·출차 시각으로 직접 나누므로 공개 API로 두지 않습니다.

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

## 5. 우리 서비스 API 명세

- 기본 경로: `/api` (결정, 10장)
- 응답은 감싸지 않은 JSON입니다(구버전과 같음). 오류는 8장의 `ErrorResponse` 형식입니다.
- 시각은 한국 시간 `LocalDateTime` 형식(`2026-12-01T14:30:00`)으로 내려줍니다. 서버 기본 시간대가 Asia/Seoul입니다.

| 메서드 | 경로 | 설명 | 상태 |
|---|---|---|---|
| GET | `/api/airports/{airport}/flights` | 오늘 항공편 목록 | 구현됨 |
| GET | `/api/airports/{airport}/congestion` | 출국장 혼잡도 | 구현됨 |
| GET | `/api/airports/{airport}/parking-lots` | 주차장 현황 | 구현됨 |
| POST | `/api/airports/{airport}/parking-fee` | 주차요금 계산 | 구현됨 |
| GET | `/api/airports/{airport}/parking-fee/groups` | 요금표 목록 | 구현됨 |

- 지원 공항 목록 API는 두지 않습니다(결정, 10장). 공항 코드는 `GMP`, `PUS`, `CJU`, `ICN`이고 인천만 터미널(`T1`, `T2`)이 있습니다.
- API 문서: Swagger UI `/swagger-ui/index.html`, OpenAPI `/v3/api-docs` (`SwaggerConfig`)
  - 문서 상단에 공통 규칙(공항 코드, 시각 형식, 캐시, `partial`)과 오류 코드 표를 둡니다. 오류 표는 `SwaggerConfig.ApiError`에서 만들어 코드와 어긋나지 않게 합니다.
  - API마다 생길 수 있는 오류 응답(400·404·500·502·504)과 예시를 `SwaggerConfig`에서 한꺼번에 붙입니다. 컨트롤러에는 오류 응답 어노테이션을 두지 않습니다.
  - enum 값의 뜻은 enum 위 `@Schema(enumAsRef = true, description = ...)` 한곳에 적습니다. 스키마에 enum 하나로 나오고, 쓰는 필드마다 같은 설명이 보입니다.
  - API 순서는 항공편, 혼잡도, 주차장 현황, 주차요금입니다. 안쪽 레코드는 이름이 겹치지 않게 스키마 이름을 붙입니다(`CongestionArea`, `ParkingFeeBlock`, `FeeRate`, `FlightPlace` 등).

### 5-2. 항공편

`GET /api/airports/{airport}/flights`

| 파라미터 | 필수 | 값 | 설명 |
|---|---|---|---|
| `type` | O | `DEPARTURE`, `ARRIVAL` | 출발 / 도착 |
| `line` | | `DOMESTIC`, `INTERNATIONAL` | 생략하면 전체 |
| `terminal` | | `T1`, `T2` | 인천만. 생략하면 두 터미널. 탑승동 편(게이트 101번 이후)은 `T1` |
| `flightNumber` | | 예: `KE1505` | 편명 검색. 코드쉐어 편명으로 검색해도 마스터 편을 돌려줌 |
| `from` | | `HH:mm` | 이 시각 이후 편만(변경 시각, 없으면 예정 시각 기준). 생략하면 **지금 − 30분** 이후 |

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

- 정렬: `estimatedAt`(없으면 `scheduledAt`) 오름차순
- `partial`: 데이터 출처 일부가 실패했을 때 `true`입니다(예: 인천 T1 실패, T2만 반환). 8장 참고.
- 시간 필터는 `estimatedAt`(없으면 `scheduledAt`) 기준입니다. `from`이 없으면 지금 − 30분 이후, 있으면 오늘 그 시각 이후입니다.
- `flightNumber`로 검색할 때는 `from`을 따로 보내지 않는 한 시간 필터를 적용하지 않습니다(이미 출발한 편도 찾을 수 있게).
- `terminal`은 인천에만 적용하고, 다른 공항에서는 무시합니다.
- 인천 도착 조회에 섞여 오는 전날 예정 편(밤에 떠나 오늘 도착)도 포함합니다.

**운항상태 정규화** (`status`)

| 값 | 이름 (`statusLabel`) | 원본 (`rmkKor` / `remark`) |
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

- `statusLabel`은 화면에 보일 이름입니다. 공항마다 원문이 달라도(`탑승구 변경` / `게이트변경`) 같은 이름으로 줍니다.
  - 모르는 상태(`OTHER`)는 새 값이 생겨도 화면에 보이도록 원문을 그대로 이름으로 씁니다.
- `statusText`는 공항이 보낸 원문입니다. 비어 있으면 `null`입니다.
- 원문은 공백을 모두 빼고 비교합니다(`탑승장 입장`, `탑승구 변경`처럼 띄어쓰기가 섞여 옴).
- 수속·탑승 단계 값(`CHECK_IN` ~ `GATE_CHANGED`)은 2026-12-01 실제 데이터에서 확인한 원문으로 추가했습니다(김해·제주·인천).

**출처별 처리**

| 항목 | 한국공항공사 (1-3) | 인천 (1-4) |
|---|---|---|
| 호출 | `/info` 전체 페이지 + 코드쉐어용 `/depart` 또는 `/arrival` | T1·T2 각각 `searchDate=오늘`로 기본 조회 + 예정 기준 조회(`searchdtCode=S`), `fid`로 중복 제거 |
| 시각 | `std`/`etd`(`HHmm`) + 오늘 날짜. 변경 시각이 예정과 12시간 넘게 차이 나면 하루 앞뒤로 보정 | `scheduleDatetime`/`estimatedDatetime` (`YYYYMMDDHHmm`) |
| 코드쉐어 | 1-5 규칙 (대응표) | 1-5 규칙 (`Master`/`Slave`) |
| 상대 공항 | `city` + `boardingKor`/`arrivedKor` | `airportCode` + `airport` |

### 5-3. 출국장 혼잡도

`GET /api/airports/{airport}/congestion`

4개 공항이 **같은 형식**으로 나갑니다(결정, 10장). 출국장을 기본 단위로 두고, 원본이 수속 단계까지 주는 공항은 출국장 아래에 단계를 붙입니다.

```
공항 전체 (overall)
 └ 터미널 (terminals, 인천만)
    └ 출국장 (departureHalls)
       └ 수속 단계 (stages, 김포·김해·제주만)
```

- 키는 공항과 상관없이 모두 같습니다. 값이 없으면 `null`입니다.
- 목록(`terminals`, `departureHalls`, `stages`)은 해당이 없어도 `null`이 아니라 빈 배열 `[]`입니다.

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

- 레벨: 0 미운영, 1 원활, 2 보통, 3 혼잡, 4 매우혼잡 (external-apis.md 2-3). `label`은 레벨 이름입니다.
- **김포·김해·제주** (국내선 출국장 기준)
  - 원본은 공항 단위로 한 줄이라 `departureHalls`는 국내선 출국장 1곳(`{공항}-DOMESTIC`)입니다. 출국장 레벨과 `overall`은 API의 전체 레벨(`CGDR_ALL_LVL`)입니다.
  - `stages`는 수속 단계 3개입니다: `SECTION_1` 체크인 → 신분확인, `SECTION_2` 신분확인 → 보안검색, `SECTION_3` 보안검색 → 탑승.
  - 대기시간·대기 인원·운영시간은 원본에 없어 `null`, `terminals`는 빈 배열입니다.
  - 응답에 해당 공항 행이 없으면 `overall` 레벨 0, `departureHalls` 빈 배열입니다.
  - `updatedAt`은 처리 시각(`PRC_HR`, `HH:mm`)에 오늘 날짜를 붙인 값입니다. 처리 시각이 지금보다 10분 넘게 늦으면(자정 직후) 전날로 봅니다.
- **인천**
  - `departureHalls`는 출국장(T1 12곳, T2 8곳)입니다. 이름은 공식 홈페이지 표기를 따릅니다(T1 `DG3_E` → 출국장 3 동편, `W` → 서편 / T2 `DG1_A` → 출국장 1 A). 원본에 수속 단계 구분이 없어 `stages`는 빈 배열입니다.
  - **운영 여부:** 운영시간(`operatingHours`) 범위 안이고 대기시간이 있을 때만 운영 중입니다. 운영시간이 비었거나 범위 밖이면 레벨 0이고 `waitMinutes`·`waitingCount`는 `null`입니다(결정, 10장). 운영이 끝난 출국장도 API가 대기시간(3~7분)을 계속 보내기 때문입니다(external-apis.md 2-2).
  - 운영 중인 출국장은 대기시간을 20·40·60분 기준으로 레벨을 매깁니다.
  - `terminals`: 터미널별로 운영 중인 출국장의 평균 대기시간(반올림)을 같은 기준으로 바꿉니다. 모두 미운영이면 레벨 0, `waitMinutes` `null`입니다.
  - `overall`: 두 터미널 중 레벨이 높은 쪽(같으면 대기시간이 긴 쪽)의 값입니다(결정, 10장). 한쪽 터미널이 혼잡하면 공항 전체에 드러나게 하기 위해서입니다.
  - `updatedAt`은 출국장 `occurtime` 중 가장 최근 값입니다.
  - T1·T2 중 한쪽만 실패하면 남은 쪽만 돌려주고 `partial: true`, 둘 다 실패하면 502(시간 초과가 있으면 504)입니다.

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

- `id`는 우리가 정한 고정 ID입니다. 외부 API의 이름과의 대응은 `parking-fees.yml`의 `lots`에서 관리합니다(7장, external-apis.md 3-6).
- `feeGroupId`는 요금 계산에 쓰는 요금표 ID입니다. 여러 주차장이 같은 요금표를 쓸 수 있습니다(예: 김해 P1, P2).
- `terminal`은 인천만 `T1`·`T2`이고, 다른 공항은 `null`입니다.
- 순서는 대응표 순서입니다. 대응표에 없는 새 주차장이 오면 `id`·`feeGroupId`·`terminal`을 `null`로, `name`은 API 이름 그대로 목록 끝에 붙이고 WARN 로그를 남깁니다.
- `occupancyRate` = 주차 대수 ÷ 전체 면수 × 100, 소수 첫째 자리 반올림. 100을 넘을 수 있고, 그때 `availableSpaces`는 0입니다.
- `status`(`SMOOTH` 원활, `CONGESTED` 혼잡, `FULL` 만차)
  - 한국공항공사: API의 `parkingCongestion`(`원활`·`혼잡`·`만차`)을 그대로 씁니다. 알 수 없는 값이면 인천과 같은 기준으로 계산합니다.
  - 인천: API에 상태가 없어 점유율로 정합니다. **90% 미만 원활, 98% 미만 혼잡, 그 이상 만차** (결정, 10장)
- `updatedAt`은 원본 데이터의 기준 시각(주차장 중 가장 최근)입니다. 한국공항공사 `sysGetdate`+`sysGettime`, 인천 `datetm`.
- 전체 면수가 0인 구역(인천 미운영 등)과 숫자가 아닌 항목은 목록에서 뺍니다.
- 외부 API가 실패하면 502(시간 초과는 504)입니다. 출처가 하나라 부분 결과는 없습니다.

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
| `feeGroupId` | O | 5-4 응답의 `feeGroupId`, 또는 요금표 목록(아래)의 ID |
| `vehicleType` | O | `SMALL`, `LARGE`. 대형 요금이 없는 주차장(인천 단기·예약)에 `LARGE`를 보내면 400 |
| `entryAt`, `exitAt` | O | 한국 시간 `yyyy-MM-ddTHH:mm` 또는 `yyyy-MM-ddTHH:mm:ss`. **`Z`·`+09:00` 같은 시간대 표기는 400**(그대로 읽으면 9시간 어긋나기 때문). 초는 버림. `exitAt`이 `entryAt`보다 늦고 90일 이내 |
| `discount` | | 생략하면 `NONE` |

- 필수 값 누락과 형식 오류는 요청값 검증(`@Valid`)으로 400을 돌려줍니다(8장).

`discount` 값 (구버전 `DiscountType`처럼 `presentation/dto/value`의 enum):

| 값 | 감면율 | 공항 |
|---|---|---|
| `NONE` | 0% | 전체 |
| `COMPACT_CAR` 경차 | 50% | 전체 |
| `LOW_EMISSION_1_2` 저공해 1·2종 | 50% | 전체 |
| `LOW_EMISSION_3` 저공해 3종 | 20% | 전체 |
| `DISABLED` 장애인·상이 국가유공자 등 | 50% | 전체 |
| `MULTI_CHILD` 다자녀 | 50% | 전체 |

- 장애인 대리인 차량(김포·김해)은 현장 할인이 안 되고 사후 신청만 되어서 계산 옵션에서 뺍니다.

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

- `dayType`: `WEEKDAY`(월~목), `HOLIDAY`(금~일·공휴일), `ALL_DAYS`(인천)
- `partial`: 공휴일 정보를 확인하지 못해 요일만으로 계산했으면 `true`
- 무료 시간 이하이면 `fee`는 0이고 `blocks`는 빈 목록

- 계산 규칙은 external-apis.md 3-5-2 "요금 계산 규칙 (확정)"을 그대로 구현합니다.
- 요금표 목록은 `GET /api/airports/{airport}/parking-fee/groups`로 제공합니다(요금표 ID, 이름, 차종별 기본·추가·최대요금). 프런트가 요금 안내 화면을 만들 때 씁니다.

---

## 6. 외부 API 호출

### 6-1. 공통 클라이언트 (`common/client/DataGoKrClient`)

- `RestClientConfig`가 `dataGoKrRestClient` 빈(타임아웃 설정 포함)을 만들고, `DataGoKrClient`가 주입받아 씁니다(구버전 `WebClientConfig` 방식).
- 기본 주소 `https://apis.data.go.kr`, 인증키는 `DATA_GO_KR_SERVICE_KEY`(디코딩 키)입니다. `DataGoKrClient`가 모든 쿼리 값을 URL 인코딩합니다.
- 모든 호출에 `type=json`을 붙입니다. 호출하는 쪽에서 `type` 또는 `_type`(공휴일 API)을 넘기면 그 값을 씁니다.
- 타임아웃: 연결 3초, 응답 10초
- 재시도: 연결 실패와 5xx만 1회
- 실패 기억: 같은 요청(경로 + 파라미터)이 실패하면 30초 동안은 다시 부르지 않고 같은 오류(502·504)로 바로 응답합니다.
  - 장애 중 요청마다 타임아웃·재시도(최대 약 20초)를 기다리지 않게 하고, 인천 API 하루 호출 한도를 아끼기 위해서입니다.
  - 로그에는 `detail` 앞에 `최근 실패 재사용:`을 붙여 실제 호출 실패와 구분합니다.
- 오류 변환 (`ExternalApiException`)
  - `OpenAPI_ServiceResponse.cmmMsgHeader`가 오면 `errMsg`를 담습니다(예: `SERVICE_KEY_IS_NOT_REGISTERED_ERROR`). 502 `EXTERNAL_API_ERROR`
  - `response.header.resultCode`가 `00`이 아니거나 HTTP 4xx·5xx도 502 `EXTERNAL_API_ERROR`
  - JSON이 아닌 오류 본문은 XML의 `errMsg` 등을 꺼내 담습니다.
  - 응답 시간 초과는 504 `EXTERNAL_API_TIMEOUT`
  - 제공처의 오류 내용(`source`, `detail`)은 로그에만 남기고 응답에는 내보내지 않습니다.
- 목록 위치 차이 흡수: 한국공항공사 `body.items.item[]`, 인천 `body.items[]`. 항목이 1개일 때 객체로, 비었을 때 빈 문자열로 오는 경우도 처리합니다.
- 숫자 타입 차이 흡수: 인천은 숫자가 문자열(`"305.0"`)로 옵니다.
- 페이지 처리: `getAllItems`가 `numOfRows=100`(한국공항공사 일부 API는 100 초과 시 오류)으로 `totalCount`까지 반복합니다.
- 인증키는 로그와 예외에 남기지 않습니다.

### 6-2. 캐시 (Caffeine, 메모리)

| 대상 | 캐시 이름 | 키 | 유지 시간 | 이유 |
|---|---|---|---|---|
| 항공편 | `flights` | 공항 + 출발/도착 + 날짜 (인천은 T1·T2를 합쳐 저장, 터미널 필터는 캐시 뒤에서) | 60초 | 원본이 1분 단위 갱신, 한 요청에 여러 페이지 호출 |
| 한국공항공사 코드쉐어 대응표 | `kacCodeshare` | 공항 + 출발/도착 + 날짜 | 5분 | 편성 변경이 드묾 |
| 혼잡도 | `congestion` | `KAC`(한 번 호출로 김포·김해·제주를 함께 받음) / `ICN` | 60초 | 원본 1분 단위 갱신 |
| 주차장 현황 | `parkingStatus` | 공항 | 60초 | 원본 1분 단위 갱신 |
| 공휴일 | `holidays` | 연도 | 24시간 | 연 단위 데이터 |

- `CacheConfig`에 캐시 이름과 유지 시간을 등록해 두었습니다. 요청이 왔을 때 비어 있으면 채우는 방식이고, 스케줄러로 미리 채우지는 않습니다.
- `@Cacheable(sync = true)`로, 캐시가 만료된 순간 요청이 몰려도 외부 API는 한 번만 부릅니다.
- 캐시가 비었을 때 호출 수(1회 조회 기준): 김해 출발 약 6페이지(`/info` + 대응표), 인천 약 32페이지(T1·T2 × 기본·예정 기준 조회 × 약 8페이지).
- 인천 API는 개발계정에서 하루 1,000건 제한이라, 캐시가 없으면 개발 중에도 한도에 걸릴 수 있습니다.
- 실패한 호출은 캐시에 남지 않습니다. 대신 공통 호출기가 실패를 30초 동안 기억합니다(6-1).
- 공휴일(`HolidayService`)은 실패에 대비한 처리를 더 둡니다. 공휴일은 거의 바뀌지 않기 때문입니다.
  - 새로 받지 못하면 전에 받은 그해 값을 계속 씁니다(캐시가 만료돼도).
  - 실패하면 5분 동안은 다시 부르지 않습니다. 장애 중 요청마다 타임아웃·재시도(최대 약 20초)를 기다리지 않게 하기 위해서입니다.
  - 전에 받은 값도 없으면 예외를 던지고, 주차요금은 요일만으로 계산합니다(`partial: true`).

### 6-3. 요금 변경 확인 (후순위)

- 하루 한 번 한국공항공사 `parking-fee`(3-3)와 인천 `ParkingChargeInfo`(3-4)를 호출해 `parking-fees.yml`과 비교하고, 다르면 WARN 로그를 남깁니다.
- 이미 알고 있는 차이(김해 P1·P2 대형 요금, 무료 시간 등, 3-3 비교표)는 무시 목록으로 둡니다.
- 1차 출시에는 넣지 않습니다.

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

- `.env`는 로컬 개발용이고 git에 올라가지 않습니다. 운영 환경에서는 환경변수로 넣습니다.
- CORS(`WebConfig`)는 허용 출처를 설정에서 읽고 쿠키는 허용하지 않습니다. 요청 방식과 헤더 허용은 구버전과 같습니다(결정, 10장).

`parking-fees.yml` (주차요금표, 3-5·3-5-2 내용, `ParkingFeeProperties`로 읽음)

```yaml
parking-fees:
  groups:
    - id: PUS-P1P2
      airport: PUS
      name: P1, P2 여객주차장
      day-rule: WEEKDAY_HOLIDAY   # 월~목 / 금~일·공휴일 (인천은 ALL_DAYS)
      free-minutes: 20
      small: { base-minutes: 30, base-fee: 900,  unit-minutes: 10, unit-fee: 300, max-weekday: 10000, max-holiday: 15000 }
      large: { base-minutes: 30, base-fee: 1200, unit-minutes: 10, unit-fee: 400, max-weekday: 9000,  max-holiday: 13000 }
```

- 요금표는 12개입니다(김포 3, 김해 2, 제주 3, 인천 4). 대형 요금이 없는 주차장은 `large`를 적지 않습니다.
- 인천은 요일 구분이 없어 `max-weekday`와 `max-holiday`를 같은 값으로 적습니다.
- 인천 화물(최초 45분 무료, 이후 15분마다 500원)은 `free-minutes: 45` + 기본 60분 500원 + 15분마다 500원으로 표현합니다.
- **검증:** 직접 관리하는 값이라 오타·누락이 있으면 서버가 시작되지 않습니다. 0이나 빈 값이 들어가 무료로 계산되는 것을 막기 위해서입니다. `id`·`name`·`airport`·`day-rule`·`small` 필수, 요금과 시간은 양수, `id` 중복 불가.
- 같은 파일에 주차장 대응표(`lots`, external-apis.md 3-6)가 있습니다. 현황 API의 주차장 이름(`source-name`)을 우리 주차장 ID·이름·터미널·요금표로 연결합니다(30곳: 김포 5, 김해 3, 제주 3, 인천 19).

```yaml
  lots:
    - { id: GMP-DOM1, airport: GMP, name: 국내선 제1주차장, source-name: 국내선 제1주차장, fee-group-id: GMP-DOMESTIC }
    - { id: ICN-T1-SHORT-B1, airport: ICN, terminal: T1, name: 단기주차장 지하1층, source-name: T1 단기주차장지하1층, fee-group-id: ICN-SHORT }
```

- 대응표 검증: `id` 중복 불가, 한 공항에 같은 `source-name` 중복 불가, `fee-group-id`는 같은 공항의 요금표여야 함, 인천은 터미널 필수이고 다른 공항은 비워 둠. 어기면 서버가 시작되지 않습니다.

---

## 8. 오류 처리

구버전과 같은 구조입니다.

- `AirportKrException(status, errorCode, message)`를 기본으로, 기능별 예외 클래스를 둡니다(예: `AirportNotFoundException`). 외부 API 실패는 `ExternalApiException`입니다.
- `GlobalExceptionHandler`가 `ErrorResponse`로 바꾸고, `LoggingUtils`로 로그를 남깁니다.

`ErrorResponse`

```json
{ "status": 404, "errorCode": "AIRPORT_NOT_FOUND", "message": "지원하지 않는 공항입니다.", "timestamp": "2026-12-01T14:30:00" }
```

| 상태 | 코드 | 상황 | 상태 |
|---|---|---|---|
| 400 | `INVALID_ARGUMENT` | 요청값 검증 실패, 본문 형식 오류(시간대 표기가 붙은 시각 포함), 출차가 입차보다 빠르거나 같음, 주차 기간 90일 초과 | 구현됨 |
| 400 | `TYPE_MISMATCH` | 파라미터 타입 불일치 | 구현됨 |
| 400 | `NULL_VALUE` | 필수 파라미터 누락 | 구현됨 |
| 400 | `VEHICLE_TYPE_NOT_SUPPORTED` | 대형 요금이 없는 주차장에 `LARGE` | 구현됨 |
| 404 | `AIRPORT_NOT_FOUND` | 지원하지 않는 공항 코드 | 구현됨 |
| 404 | `FEE_GROUP_NOT_FOUND` | 해당 공항에 없는 요금표 ID | 구현됨 |
| 404 | `NOT_FOUND` | 없는 경로 | 구현됨 |
| 405 | `METHOD_NOT_ALLOWED` | 지원하지 않는 요청 방식 | 구현됨 |
| 500 | `SERVER_UNKNOWN` | 그 밖의 오류 (`NullPointerException` 포함) | 구현됨 |
| 502 | `EXTERNAL_API_ERROR` | 외부 API 오류 응답 (인증키 미등록 포함) | 구현됨 |
| 504 | `EXTERNAL_API_TIMEOUT` | 외부 API 시간 초과 | 구현됨 |

- `NullPointerException`은 구버전과 달리 500입니다(결정, 10장). 서버 버그가 사용자 입력 오류로 보이지 않게 하고, 입력 누락은 요청값 검증으로 잡습니다.
- 없는 경로(404)와 지원하지 않는 요청 방식(405)도 `ErrorResponse` 형식입니다(결정, 10장).
- **부분 실패:** 한 요청이 여러 출처를 부를 때(인천 T1·T2, 한국공항공사 `/info` + 코드쉐어 대응표) 일부만 실패하면 실패로 끝내지 않습니다.
  - 인천 T1만 실패: T2 결과만 돌려주고 `partial: true`
  - 코드쉐어 대응표만 실패: 묶지 않은 목록을 돌려주고 `partial: true`
  - 모두 실패해야 502. 실패 원인 중 시간 초과가 있으면 504

---

## 9. 테스트

| 대상 | 방법 | 기준 데이터 | 상태 |
|---|---|---|---|
| 공통 호출기 | `MockRestServiceServer` | 인증키 인코딩, 목록 위치 차이, 오류 응답 3종, 페이지 처리, 실패 후 30초간 재호출 안 함(파라미터 순서 무관, 시간 초과 포함), 파라미터가 다르면 호출 | 구현됨 |
| API 문서 | 단위 테스트 | API별 오류 응답을 상태별로 붙임, API 순서, 문서 상단 오류 표에 모든 오류 코드 | 구현됨 |
| 오류 처리·CORS | `@WebMvcTest`(테스트 전용 컨트롤러), 단위 테스트 | 404·405 형식, NPE → 500, 허용 출처만 통과 | 구현됨 |
| 주차요금 계산 | 단위 테스트 | external-apis.md 3-5-2 "검증 사례"(한국공항공사 공식 계산기 결과) + 인천 약관·계산기 사례 | 구현됨 |
| 주차요금 서비스 | 단위 테스트 | 요금표 찾기, 차종·기간 검증, 감면, 공휴일 실패 시 `partial`, 연말에 걸친 공휴일 조회 | 구현됨 |
| 요금표 설정 | `@SpringJUnitConfig`, `ApplicationContextRunner` | 실제 `parking-fees.yml` 12개 요금표 × 차종의 무료+1분·평일·휴일 최대요금, 오타·누락·중복 id면 시작 실패 | 구현됨 |
| 공휴일 | `MockRestServiceServer`, 캐시 테스트 | `_type=json`, `isHoliday=Y`만, 형식 오류도 외부 오류로, 실패 후 5분간 재호출 안 함, 전에 받은 값 사용, 같은 연도는 한 번만 호출 | 구현됨 |
| 주차요금 API | `@WebMvcTest` | 요청 본문 전달, 필수값·잘못된 할인 400, 요금표 목록, 404 | 구현됨 |
| 항공편 운항상태 이름 | 단위 테스트 | 원문이 달라도 같은 이름, 모르는 상태는 원문, 빈 원문은 `null` | 구현됨 |
| 코드쉐어 묶기 | 단위 테스트 | 마스터에 붙이기, 마스터 없는 편 유지, 예정 시각이 다른 편 구분 | 구현됨 |
| 항공편 출처별 변환 | `MockRestServiceServer` | 한국공항공사 출발·도착 변환, 자정 넘긴 지연, 코드쉐어 대응표 실패 시 `partial` / 인천 T1·T2 합치기, T1 403 시 `partial`, 둘 다 실패 시 502, 전날 예정 도착편 | 구현됨 |
| 항공편 필터·정렬 | 단위 테스트 | 지금 − 30분, `from`, 변경 시각 기준, 편명·코드쉐어 검색, 터미널(인천만), 자정 직후, 정렬 | 구현됨 |
| 항공편 API | `@WebMvcTest` | 파라미터 전달, `type` 누락 400, 잘못된 값 400, 없는 공항 404, 외부 오류 502 | 구현됨 |
| 주차장 상태 | 단위 테스트 | 점유율 89.9·90·97.9·98% 경계값, 한국공항공사 상태 이름 | 구현됨 |
| 주차장 현황 출처별 변환 | `MockRestServiceServer` | 한국공항공사 실수 대수·기준 시각, 인천 문자열 숫자·`datetm`, 면수 0·숫자 아닌 항목 제외, 외부 오류 | 구현됨 |
| 주차장 현황 서비스 | 단위 테스트 | 대응표 순서·ID·요금표·터미널, API 상태 우선, 점유율 계산, 남은 면수 0 하한, 대응표에 없는 주차장 | 구현됨 |
| 주차장 대응표 설정 | `@SpringJUnitConfig`, `ApplicationContextRunner` | 2026-12-02 현황 API의 이름 30개가 모두 대응표에 있음, 없는 요금표·다른 공항 요금표·중복 id·터미널 불일치면 시작 실패 | 구현됨 |
| 주차장 현황 캐시·API | 캐시 테스트, `@WebMvcTest` | 같은 공항은 한 번만 호출, 응답 형식, 404, 502 | 구현됨 |
| 혼잡도 레벨 변환 | 단위 테스트 | 19·20·39·40·59·60분 경계값, 한국공항공사 실수 레벨·범위 밖 값 | 구현됨 |
| 혼잡도 출처별 변환 | `MockRestServiceServer`, 단위 테스트 | 2026-12-07 실제 응답: 한국공항공사 3구간·공항 행 없음·자정 직후 처리 시각 / 인천 운영시간 판정(경계, 24:00, 자정 넘는 범위, 빈 값), 출국장 이름, 터미널 평균, 높은 터미널, T1 실패 시 `partial`, 둘 다 실패 시 예외 | 구현됨 |
| 혼잡도 서비스·캐시·API | 단위 테스트, 캐시 테스트, `@WebMvcTest` | 운영기관별 분기, 한국공항공사는 공항이 달라도 한 번만 호출, 응답 형식, 404, 502 | 구현됨 |
| 혼잡도 응답 형식 통일 | JSON 변환 테스트 | 4개 공항의 키 구성이 같음, 해당 없는 목록도 빈 배열, 데이터 없는 공항도 같은 형식 | 구현됨 |
| 외부 응답 파싱 | `MockRestServiceServer` | 실제 응답 JSON (인증키 가린 것)을 `src/test/resources/fixtures`에 저장 | |

---

## 10. 결정이 필요한 것

| 항목 | 초안 | 비고 |
|---|---|---|
| 요금 변경 확인 기능 | 후순위 (6-3) | 1차 출시 포함 여부 |

**결정 기록**

| 날짜 | 항목 | 결정 |
|---|---|---|
| 2026-12-01 | Java 버전 | 17 유지. 개발 PC가 회사 PC라 다른 프로젝트(모두 Java 17)에 영향을 주지 않는 것이 우선. 나중에 21이 필요하면 Gradle 툴체인으로 이 프로젝트에서만 전환하고, 시스템 `JAVA_HOME`·`PATH`·Oracle JDK 설치 프로그램은 쓰지 않음 |
| 2026-12-01 | 코드 작성 방식 | 구버전 airport-pus 양식을 따름 (Lombok, 패키지 구조, 예외·로그·설정 형식). 개선은 확인 후 반영 |
| 2026-12-01 | 외부 API 호출 | 공통 호출기(`DataGoKrClient`) 하나로 처리 |
| 2026-12-01 | API 경로 | `/api` 접두사 (`/api/airports`) |
| 2026-12-01 | CORS | 허용 출처만 설정에서 받고 쿠키는 허용하지 않음 |
| 2026-12-01 | NPE 처리 | 500으로 응답, 입력 누락은 요청값 검증으로 400 |
| 2026-12-01 | 404·405 형식 | `ErrorResponse`로 통일 |
| 2026-12-01 | 지원 공항 목록 API | 두지 않음. `Airport` enum만 유지 |
| 2026-12-01 | 구현 순서 | 메인 기능인 항공편부터 |
| 2026-12-01 | 항공편 기본 시간 필터 | 지금 − 30분 이후 (`from`을 보내면 그 시각 이후) |
| 2026-12-01 | 인천 도착의 전날 편 | 포함 (`searchDate=오늘`에 섞여 오는 전날 예정 편을 버리지 않음) |
| 2026-12-02 | 주차요금: 공휴일 정보를 못 받았을 때 | 요일(월~목 / 금~일)만으로 계산하고 응답에 `partial: true` |
| 2026-12-02 | 주차요금: 최대 주차 기간 | 90일 초과는 400. 출차가 입차보다 빠르거나 같으면 400. 미래·과거 날짜는 허용 |
| 2026-12-02 | 주차요금: 주차장 지정 | 요금표 ID(`feeGroupId`) + 요금표 목록 API. 주차장 현황 응답에 각 주차장의 `feeGroupId`를 넣어 연결 |
| 2026-12-02 | 주차요금: 인천 둘째 24시간 구간 | 김포·김해·제주와 같은 규칙(기본요금 없이 단위요금). 인천 계산기 코드로 확인 (external-apis.md 3-5) |
| 2026-12-02 | 주차요금: 인천 장기주차장 대형 | 계산 가능 (30분마다 1,200원, 하루 최대 12,000원). 약관 별표1 기준 |
| 2026-12-02 | 인천 주차장 상태 기준 | 점유율 90% 미만 원활, 98% 미만 혼잡, 그 이상 만차 |
| 2026-12-07 | 인천 출국장 운영 여부 | 운영시간 범위 안일 때만 운영. 운영시간이 비었거나 범위 밖이면 미운영(레벨 0) |
| 2026-12-07 | 인천 혼잡도 전체 레벨 | 터미널별 레벨(운영 중 출국장 평균 대기시간)을 두고, 공항 전체는 두 터미널 중 높은 레벨 |
| 2026-12-07 | 혼잡도 응답 형식 | `terminals`(인천만), 출국장별 `operatingHours` 추가 |
| 2026-12-07 | API 문서: enum 값 설명 | enum 위 설명 한곳에 모음 (`enumAsRef`), 값마다 붙이던 `@Schema` 제거 |
| 2026-12-07 | API 문서: 오류 응답 | `SwaggerConfig`에서 API별로 일괄 추가. 컨트롤러 어노테이션은 늘리지 않음 |
| 2026-12-07 | 외부 API 실패 시 | 같은 요청은 30초 동안 다시 부르지 않고 바로 오류 응답 |
| 2026-12-07 | 응답 형식·프런트 호환 | 구버전 API에 맞추지 않음. 프런트가 받기 편한 형식으로 정하고, 세부는 프런트와 협의 |
| 2026-12-07 | 항공편 운항상태 이름 | `statusLabel`은 정해진 이름(공항과 상관없이 같음), 원문은 `statusText`로 분리 |
| 2026-12-07 | 혼잡도 응답 구조 | 출국장 중심으로 4개 공항 같은 형식. 김포·김해·제주는 국내선 출국장 1곳 + 수속 단계 3개, 인천은 출국장 20곳(단계 없음). 해당 없는 목록은 빈 배열 |
| 2026-12-07 | 노동절 | 주차요금에서 휴일로 계산 (공휴일 API `isHoliday=Y`를 그대로 따름) |

---

## 11. 구현 순서

1. ✅ 프로젝트 생성과 공통 기반: 공통 호출기, 예외·로그, 설정(API·CORS·캐시·Swagger), 공항 모델 (2026-12-01)
2. ✅ 항공편 (코드쉐어 묶기, 부분 실패 처리) (2026-12-01)
3. ✅ 주차요금 계산 (2026-12-02)
4. ✅ 주차장 현황: 주차장 대응표(`parking-fees.yml` `lots`)로 요금표와 연결 (2026-12-02)
5. ✅ 출국장 혼잡도 (2026-12-07)
6. ✅ 캐시 적용, Swagger 문서 정리 (2026-12-07)
7. (후순위) 요금 변경 확인, 배포
