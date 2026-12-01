# airport-kr 백엔드 설계 (초안)

김해·김포·제주·인천 4개 공항의 항공편, 출국장 혼잡도, 주차장 현황, 주차요금 계산을 제공하는 백엔드의 설계 문서입니다.

- 작성일: 2026-12-01
- 외부 API의 상세 내용(호출 경로, 응답 필드, 검증 결과)은 [external-apis.md](external-apis.md)에 있습니다. 이 문서에서는 섹션 번호(예: 1-3)로만 참조합니다.
- 구조는 airport-pus(구버전, 김해 전용)를 따르되 기능은 새로 만듭니다.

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
| DTO | Java `record` | Lombok은 꼭 필요한 곳에만 사용 |
| 테스트 | JUnit 5, `MockRestServiceServer` | `contextLoads` 하나 → 기능별 테스트 |

---

## 3. 패키지 구조

구버전처럼 `domain/{기능}/presentation|service` 구조를 쓰고, 데이터 출처가 둘(한국공항공사, 인천공항공사)인 기능은 `provider` 계층으로 나눕니다.

```
com.airportkr
├── AirportKrApplication
├── common
│   ├── airport        Airport(enum), Operator(enum), Terminal(enum)
│   ├── client         DataGoKrClient (공통 호출, 페이지 처리, 오류 변환)
│   ├── config         RestClientConfig, CacheConfig, OpenApiConfig, CorsConfig, ApiProperties
│   ├── exception      AirportKrException, ErrorCode, ErrorResponse, GlobalExceptionHandler
│   └── time           KST 시간 처리 (Clock 주입)
├── domain
│   ├── flight
│   │   ├── presentation   FlightController, dto/FlightResponse ...
│   │   ├── service        FlightService, CodeshareMerger, FlightStatus(enum)
│   │   └── provider       FlightProvider(interface), KacFlightProvider, IiacFlightProvider, dto/(외부 응답 record)
│   ├── congestion
│   │   ├── presentation   CongestionController, dto/CongestionResponse
│   │   ├── service        CongestionService, CongestionLevel(enum)
│   │   └── provider       CongestionProvider, KacCongestionProvider, IiacCongestionProvider
│   ├── parking
│   │   ├── presentation   ParkingController, dto/(ParkingLotResponse, ParkingFeeRequest, ParkingFeeResponse)
│   │   ├── service        ParkingLotService, ParkingFeeCalculator, ParkingFeePolicy(요금표 바인딩)
│   │   └── provider       ParkingStatusProvider, KacParkingStatusProvider, IiacParkingStatusProvider
│   └── holiday
│       ├── service        HolidayService (내부 전용, 컨트롤러 없음)
│       └── provider       HolidayClient
└── resources
    ├── application.yml
    └── parking-fees.yml   주차요금표, 주차장 대응표
```

- 서비스는 `Airport.operator`(KAC / IIAC)로 provider를 고릅니다. 컨트롤러와 서비스는 출처를 모릅니다.
- 외부 응답 record는 provider 패키지 안에만 두고, 밖으로는 공통 모델만 내보냅니다.
- 구버전의 공휴일 API(`GET /holiday`)는 프런트가 휴일 시간을 직접 나눠 보내기 위해 있었습니다. 새 요금 계산은 서버가 입·출차 시각으로 직접 나누므로 공개 API로 두지 않습니다.

---

## 4. 공항 모델

```java
enum Operator { KAC, IIAC }   // 한국공항공사, 인천국제공항공사

enum Airport {
  GMP("김포국제공항", "Gimpo",   Operator.KAC,  List.of()),
  PUS("김해국제공항", "Gimhae",  Operator.KAC,  List.of()),
  CJU("제주국제공항", "Jeju",    Operator.KAC,  List.of()),
  ICN("인천국제공항", "Incheon", Operator.IIAC, List.of(Terminal.T1, Terminal.T2));
}
```

- 경로의 공항 코드는 대소문자를 구분하지 않습니다(`pus`, `PUS` 모두 허용). 지원하지 않는 코드는 404 `AIRPORT_NOT_FOUND`입니다.

---

## 5. 우리 서비스 API 명세

- 기본 경로: `/api/v1`
- 응답은 감싸지 않은 JSON입니다(구버전과 같음). 오류는 8장의 `ErrorResponse` 형식입니다.
- 시각은 모두 한국 시간 ISO-8601(`2026-12-01T14:30:00+09:00`)로 내려줍니다.

| 메서드 | 경로 | 설명 |
|---|---|---|
| GET | `/api/v1/airports` | 지원 공항 목록 |
| GET | `/api/v1/airports/{airport}/flights` | 오늘 항공편 목록 |
| GET | `/api/v1/airports/{airport}/congestion` | 출국장 혼잡도 |
| GET | `/api/v1/airports/{airport}/parking-lots` | 주차장 현황 |
| POST | `/api/v1/airports/{airport}/parking-fee` | 주차요금 계산 |

### 5-1. 공항 목록

`GET /api/v1/airports`

```json
[
  { "code": "PUS", "name": "김해국제공항", "nameEn": "Gimhae", "terminals": [] },
  { "code": "ICN", "name": "인천국제공항", "nameEn": "Incheon", "terminals": ["T1", "T2"] }
]
```

### 5-2. 항공편

`GET /api/v1/airports/{airport}/flights`

| 파라미터 | 필수 | 값 | 설명 |
|---|---|---|---|
| `type` | O | `DEPARTURE`, `ARRIVAL` | 출발 / 도착 |
| `line` | | `DOMESTIC`, `INTERNATIONAL` | 생략하면 전체 |
| `terminal` | | `T1`, `T2` | 인천만. 생략하면 두 터미널 |
| `flightNumber` | | 예: `KE1505` | 편명 검색. 코드쉐어 편명으로 검색해도 마스터 편을 돌려줌 |
| `from` | | `HH:mm` | 이 시각 이후 예정 편만. 생략하면 **지금 − 30분** 이후 |

```json
{
  "airport": "PUS",
  "type": "DEPARTURE",
  "updatedAt": "2026-12-01T14:30:12+09:00",
  "partial": false,
  "flights": [
    {
      "flightNumber": "BX8685",
      "codeshareFlightNumbers": ["LJ3743", "OZ8105"],
      "airline": "에어부산",
      "line": "DOMESTIC",
      "origin": { "code": "PUS", "name": "부산/김해" },
      "destination": { "code": "GMP", "name": "서울/김포" },
      "scheduledAt": "2026-12-01T15:00:00+09:00",
      "estimatedAt": "2026-12-01T15:10:00+09:00",
      "status": "DELAYED",
      "statusLabel": "지연",
      "gate": "3",
      "terminal": null
    }
  ]
}
```

- 정렬: `estimatedAt`(없으면 `scheduledAt`) 오름차순
- `partial`: 데이터 출처 일부가 실패했을 때 `true`입니다(예: 인천 T1 실패, T2만 반환). 8장 참고.

**운항상태 정규화** (`status`)

| 값 | 원본 (`rmkKor` / `remark`) |
|---|---|
| `SCHEDULED` | 빈 값 |
| `BOARDING` | 탑승중 |
| `DEPARTED` | 출발 |
| `ARRIVED` | 도착 |
| `LANDED` | 착륙 |
| `DELAYED` | 지연 |
| `CANCELLED` | 결항, 사전결항 |
| `DIVERTED` | 회항 |
| `OTHER` | 그 밖의 값 (원문은 `statusLabel`에 그대로) |

- `statusLabel`에는 원문을 그대로 넣습니다. 새 상태 값이 생겨도 화면에는 원문이 보입니다.

**출처별 처리**

| 항목 | 한국공항공사 (1-3) | 인천 (1-4) |
|---|---|---|
| 호출 | `/info` 전체 페이지 + 코드쉐어용 `/depart` 또는 `/arrival` | T1·T2 출발 또는 도착, `searchDate=오늘` |
| 시각 | `std`/`etd`(`HHmm`) + 오늘 날짜 | `scheduleDatetime`/`estimatedDatetime` (`YYYYMMDDHHmm`) |
| 코드쉐어 | 1-5 규칙 (대응표) | 1-5 규칙 (`Master`/`Slave`) |
| 상대 공항 | `city` + `boardingKor`/`arrivedKor` | `airportCode` + `airport` |

### 5-3. 출국장 혼잡도

`GET /api/v1/airports/{airport}/congestion`

```json
{
  "airport": "ICN",
  "updatedAt": "2026-12-01T14:30:00+09:00",
  "overall": { "level": 2, "label": "보통" },
  "areas": [
    { "id": "T1-DG1_E", "name": "1번 출국장 동편", "terminal": "T1",
      "level": 2, "label": "보통", "waitMinutes": 25, "waitingCount": 130 }
  ]
}
```

- 레벨: 0 미운영, 1 원활, 2 보통, 3 혼잡, 4 매우혼잡 (2-3)
- 한국공항공사 공항의 `areas`는 3구간입니다(`SECTION_1` 체크인→신분확인, `SECTION_2` 신분확인→보안검색, `SECTION_3` 보안검색→탑승). `waitMinutes`, `waitingCount`는 `null`입니다.
- 인천 `overall`은 운영 중인 출국장 평균 대기시간을 변환한 값입니다(초안, 2-3). 인천은 터미널별 `overall`도 필요할 수 있어 구현 때 정합니다.

### 5-4. 주차장 현황

`GET /api/v1/airports/{airport}/parking-lots`

```json
{
  "airport": "GMP",
  "updatedAt": "2026-12-01T14:30:03+09:00",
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

- `id`는 우리가 정한 고정 ID입니다. 외부 API의 이름과의 대응은 `parking-fees.yml`에서 관리합니다(3-6).
- `feeGroupId`는 요금 계산에 쓰는 요금표 ID입니다. 여러 주차장이 같은 요금표를 쓸 수 있습니다(예: 김해 P1, P2).
- `status`: 한국공항공사는 API의 `parkingCongestion` 값을 정규화합니다. 인천은 API에 상태가 없어서 `occupancyRate`로 계산합니다. 기준은 **미정**입니다(10장).
- 인천 `parkingarea`가 0인 구역(미운영)은 목록에서 뺍니다.

### 5-5. 주차요금 계산

`POST /api/v1/airports/{airport}/parking-fee`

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
| `vehicleType` | O | `SMALL`, `LARGE`. 대형 요금이 없는 주차장(인천 단기·장기 등)에 `LARGE`를 보내면 400 |
| `entryAt`, `exitAt` | O | 한국 시간 `yyyy-MM-ddTHH:mm`. `exitAt`이 `entryAt`보다 늦어야 함 |
| `discount` | | 생략하면 `NONE` |

`discount` 값:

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
  "fee": 12500,
  "feeBeforeDiscount": 25000,
  "discount": "COMPACT_CAR",
  "discountRate": 50,
  "freeMinutes": 20,
  "blocks": [
    { "startAt": "2026-12-03T10:00", "endAt": "2026-12-04T10:00", "dayType": "WEEKDAY", "fee": 10000, "capped": true },
    { "startAt": "2026-12-04T10:00", "endAt": "2026-12-04T20:00", "dayType": "HOLIDAY", "fee": 15000, "capped": true }
  ]
}
```

- 계산 규칙은 external-apis.md 3-5-2 "요금 계산 규칙 (확정)"을 그대로 구현합니다.
- 요금표 목록은 `GET /api/v1/airports/{airport}/parking-fee/groups`로 제공합니다(요금표 ID, 이름, 차종별 기본·추가·최대요금). 프런트가 요금 안내 화면을 만들 때 씁니다.

---

## 6. 외부 API 호출

### 6-1. 공통 클라이언트 (`DataGoKrClient`)

- 기본 주소 `https://apis.data.go.kr`, 인증키는 `DATA_GO_KR_SERVICE_KEY`(디코딩 키)입니다. `RestClient`가 URL 인코딩합니다.
- 모든 호출에 `type=json`을 붙입니다. 공휴일 API만 `_type=json`입니다.
- 타임아웃: 연결 3초, 응답 10초
- 재시도: 타임아웃과 5xx만 1회
- 오류 변환
  - `OpenAPI_ServiceResponse.cmmMsgHeader`가 오면 `errMsg`를 담아 `UpstreamException`으로 바꿉니다(예: `SERVICE_KEY_IS_NOT_REGISTERED_ERROR`).
  - `response.header.resultCode`가 `00`이 아니어도 `UpstreamException`입니다.
- 목록 위치 차이 흡수: 한국공항공사 `body.items.item[]`, 인천 `body.items[]`. 항목이 1개일 때 배열이 아니라 객체로 오는 경우도 처리합니다.
- 숫자 타입 차이 흡수: 인천은 숫자가 문자열(`"305.0"`)로 옵니다.
- 페이지 처리: `numOfRows=100`(한국공항공사 일부 API는 100 초과 시 오류)으로 `totalCount`까지 반복합니다.
- 로그에 인증키가 남지 않게 URL을 가려서 기록합니다.

### 6-2. 캐시 (Caffeine, 메모리)

| 대상 | 키 | 유지 시간 | 이유 |
|---|---|---|---|
| 항공편 | 공항 + 출발/도착 + (인천) 터미널 | 60초 | 원본이 1분 단위 갱신, 한 요청에 여러 페이지 호출 |
| 한국공항공사 코드쉐어 대응표 | 공항 + 출발/도착 | 5분 | 편성 변경이 드묾 |
| 혼잡도 | 공항 | 60초 | 원본 1분 단위 갱신 |
| 주차장 현황 | 공항 | 60초 | 원본 1분 단위 갱신 |
| 공휴일 | 연도 | 24시간 | 연 단위 데이터 |

- 요청이 왔을 때 비어 있으면 채우는 방식입니다. 스케줄러로 미리 채우지는 않습니다.
- 인천 API는 개발계정에서 하루 1,000건 제한이라, 캐시가 없으면 개발 중에도 한도에 걸릴 수 있습니다.

### 6-3. 요금 변경 확인 (후순위)

- 하루 한 번 한국공항공사 `parking-fee`(3-3)와 인천 `ParkingChargeInfo`(3-4)를 호출해 `parking-fees.yml`과 비교하고, 다르면 WARN 로그를 남깁니다.
- 이미 알고 있는 차이(김해 P1·P2 대형 요금, 무료 시간 등, 3-3 비교표)는 무시 목록으로 둡니다.
- 1차 출시에는 넣지 않습니다.

---

## 7. 설정

`application.yml`

```yaml
spring:
  config:
    import: optional:file:.env[.properties]

airport-kr:
  data-go-kr:
    base-url: https://apis.data.go.kr
    service-key: ${DATA_GO_KR_SERVICE_KEY}
    connect-timeout: 3s
    read-timeout: 10s
  cors:
    allowed-origins: ${CORS_ALLOWED_ORIGINS:http://localhost:3000}
```

- `.env`는 로컬 개발용이고 git에 올라가지 않습니다. 운영 환경에서는 환경변수로 넣습니다.
- CORS는 허용 출처를 설정으로 받습니다. 구버전의 "모든 출처 + 쿠키 허용"은 쓰지 않습니다(방문자 쿠키 기능이 없어져 쿠키도 필요 없음).

`parking-fees.yml` (주차요금표, 3-5·3-5-2 내용)

```yaml
parking-fees:
  groups:
    PUS-P1P2:
      airport: PUS
      name: P1, P2 여객주차장
      free-minutes: 20
      day-type: WEEKDAY_HOLIDAY   # 월~목 / 금~일·공휴일 (인천은 FLAT)
      small: { base-minutes: 30, base-fee: 900,  unit-minutes: 10, unit-fee: 300, max-weekday: 10000, max-holiday: 15000 }
      large: { base-minutes: 30, base-fee: 1200, unit-minutes: 10, unit-fee: 400, max-weekday: 9000,  max-holiday: 13000 }
  lots:
    - { id: PUS-P1, airport: PUS, name: P1 여객주차장, fee-group: PUS-P1P2, source-name: "P1 여객주차장" }
    - { id: PUS-P2, airport: PUS, name: P2 여객주차장, fee-group: PUS-P1P2, source-name: "P2 여객주차장" }
```

- `source-name`은 외부 현황 API의 주차장 이름입니다. 인천은 `floor` 앞부분으로 분류합니다(3-6).
- 인천 단기주차장은 기본 30분 이후 15분 단위인데 1시간당 요금 표기와 섞여 있으니, 요금표는 단위 요금(15분 600원)으로 입력합니다.

---

## 8. 오류 처리

`ErrorResponse` (구버전과 같은 형식)

```json
{ "status": 404, "errorCode": "AIRPORT_NOT_FOUND", "message": "지원하지 않는 공항입니다.", "timestamp": "2026-12-01T14:30:00+09:00" }
```

| 상태 | 코드 | 상황 |
|---|---|---|
| 400 | `INVALID_ARGUMENT` | 파라미터 값·형식 오류, 출차가 입차보다 빠름 |
| 400 | `VEHICLE_TYPE_NOT_SUPPORTED` | 대형 요금이 없는 주차장에 `LARGE` |
| 404 | `AIRPORT_NOT_FOUND` | 지원하지 않는 공항 코드 |
| 404 | `FEE_GROUP_NOT_FOUND` | 해당 공항에 없는 요금표 ID |
| 502 | `UPSTREAM_ERROR` | 외부 API 오류 응답 (인증키 미등록 포함) |
| 504 | `UPSTREAM_TIMEOUT` | 외부 API 시간 초과 |
| 500 | `SERVER_UNKNOWN` | 그 밖의 오류 |

- **부분 실패:** 한 요청이 여러 출처를 부를 때(인천 T1·T2, 한국공항공사 `/info` + 코드쉐어 대응표) 일부만 실패하면 실패로 끝내지 않습니다.
  - 인천 T1만 실패: T2 결과만 돌려주고 `partial: true`
  - 코드쉐어 대응표만 실패: 묶지 않은 목록을 돌려주고 `partial: true`
  - 모두 실패해야 502
- 구버전처럼 `NullPointerException`을 400으로 바꾸지 않습니다(서버 버그가 사용자 입력 오류로 보이는 문제). 입력 검증은 Bean Validation으로 합니다.

---

## 9. 테스트

| 대상 | 방법 | 기준 데이터 |
|---|---|---|
| 주차요금 계산 | 단위 테스트 | external-apis.md 3-5-2 "검증 사례" 표 (공식 계산기 결과) |
| 코드쉐어 묶기 | 단위 테스트 | 저장해 둔 실제 응답 (김해 출발, 인천 T2 출발·도착) |
| 혼잡도 레벨 변환 | 단위 테스트 | 19·20·39·40·59·60분 경계값 |
| 외부 응답 파싱 | `MockRestServiceServer` | 실제 응답 JSON (인증키 가린 것)을 `src/test/resources/fixtures`에 저장 |
| 부분 실패 | `MockRestServiceServer` | T1 403 + T2 정상 |

---

## 10. 결정이 필요한 것

| 항목 | 초안 | 비고 |
|---|---|---|
| API 경로·응답 형식 | 5장 | 프런트가 구버전 API를 그대로 쓰고 있다면 호환 여부를 정해야 함 |
| 항공편 기본 시간 필터 | 지금 − 30분 이후 | 구버전은 "지금 + 10분 이후"만 보여줘서 막 출발한 편이 안 보였음 |
| 인천 혼잡도 전체 레벨 | 운영 중 출국장 평균 대기시간 | 터미널별 전체 레벨도 줄지 |
| 인천 주차장 상태 기준 | 미정 | 예: 점유율 90% 미만 원활, 98% 미만 혼잡, 그 이상 만차 |
| 요금 변경 확인 기능 | 후순위 (6-3) | 1차 출시 포함 여부 |
| ~~Java 버전~~ | **결정: 17 유지** (2026-12-01) | 개발 PC가 회사 PC라 다른 프로젝트(모두 Java 17)에 영향을 주지 않는 것이 우선. 나중에 21이 필요하면 Gradle 툴체인으로 이 프로젝트에서만 전환하고, 시스템 `JAVA_HOME`·`PATH`·Oracle JDK 설치 프로그램은 쓰지 않음 |

---

## 11. 구현 순서

1. ✅ 프로젝트 생성: Gradle, Spring Boot 4.2, 공통(`Airport`, `DataGoKrClient`, 예외, 설정, Swagger), 공항 목록 API (2026-12-01)
2. 주차요금 계산: 외부 API가 공휴일 하나뿐이고 검증 사례가 있어 먼저 완성
3. 주차장 현황: 주차장 대응표(`parking-fees.yml`)를 2와 함께 씀
4. 출국장 혼잡도
5. 항공편 (코드쉐어 묶기, 부분 실패 처리)
6. 캐시 적용, Swagger 문서 정리
7. (후순위) 요금 변경 확인, 배포
