# 실시간 경매 플랫폼

여러 사용자가 동시에 입찰해도 **현재가가 틀어지지 않고**, 입찰 결과가 **실시간으로 모든 참여자에게 전달**되는 경매 백엔드입니다.

- Java 17 · Spring Boot 4.1.3 · Spring Security(JWT) · WebSocket(STOMP) · MyBatis · MariaDB · Flyway · Docker Compose · Nginx
- 개발 기간: 2026-11-22 ~ 2026-12-01 (커밋 기록 기준)
- 단독 개인 프로젝트

## 목차
1. [만든 이유와 범위](#만든-이유와-범위)
2. [개발 방식](#개발-방식)
3. [구현 기능](#구현-기능)
4. [아키텍처](#아키텍처)
5. [실행 방법](#실행-방법)
6. [API 문서](#api-문서)
7. [WebSocket(STOMP) 명세](#websocketstomp-명세)
8. [설계 결정과 이유](#설계-결정과-이유)
9. [테스트](#테스트)
10. [한계와 범위 제외](#한계와-범위-제외)
11. [ERD와 프로젝트 구조](#erd와-프로젝트-구조)

## 만든 이유와 범위
실무에서 Java/Spring Boot, MyBatis, MariaDB로 서버를 개발하고 Rocky Linux에 배포한 경험이 있습니다. 이 프로젝트는 그 경험에서 **직접 다뤄보지 못한 영역**을 실제로 구현해 보려고 만들었습니다.

| 직접 구현한 영역 | 이 프로젝트에서 다룬 내용 |
|---|---|
| 실시간 통신 | Spring WebSocket(STOMP), 구독/발행, 개인 큐로 오류 전달 |
| 인증 | Spring Security + JWT, STOMP CONNECT 단계 인증 |
| 동시성 | 조건부 UPDATE, 동시 입찰 테스트 |
| 스키마 관리 | Flyway 마이그레이션 |
| 배포 구성 | Docker Compose(앱·DB·Nginx), Nginx WebSocket 프록시 |
| 문서화 | Swagger(springdoc) |

결제, 포인트, 이미지 업로드, 푸시 알림 같은 기능은 의도적으로 제외했습니다. 제외 항목과 구현하지 못한 부분은 [한계와 범위 제외](#한계와-범위-제외)에 적었습니다.

## 개발 방식
- 범위 결정과 설계(ERD, 동시성 처리 방식, STOMP 경로)
- 기능은 작은 단위로 나눠 커밋했고(`git log` 참고), 각 단계를 직접 실행해 확인했습니다. (PowerShell, Swagger, 브라우저 창 2개로 실시간 방송 확인)
- 동시성처럼 말로만 설명하기 쉬운 부분은 테스트 코드로 검증했습니다.

## 구현 기능
- **회원**: 회원가입(BCrypt 해시 저장), 로그인(JWT 발급, 유효시간 1시간)
- **경매**: 등록, 목록(상태 필터·페이지), 상세
- **자동 상태 전환**: `SCHEDULED → ONGOING → ENDED` (1초 주기 스케줄러)
- **실시간 입찰**: WebSocket(STOMP)으로 입찰, 성공하면 해당 경매 구독자 전원에게 방송, 실패는 입찰자 본인에게만 전달
- **입찰 규칙**: 진행 중인 경매만, 판매자 본인 불가, 이미 최고 입찰자면 불가, 첫 입찰은 시작가 이상, 이후는 `현재가 + 입찰 단위` 이상
- **개인정보 보호**: 최고 입찰자 이름은 첫 글자만 보이게 마스킹(예: `b**`)
- **API 문서**: Swagger UI

## 아키텍처
```mermaid
flowchart LR
    B[브라우저 / STOMP.js] -->|HTTP, WebSocket| N[Nginx]
    N -->|/api, /ws, 정적 페이지| A[Spring Boot 앱]
    A -->|MyBatis| D[(MariaDB)]
    A -. 입찰 성공 시 방송 .-> B
```
- 앱과 DB는 호스트에 포트를 열지 않고, **Nginx만 외부에 노출**됩니다. (Docker Compose 구성 기준)
- `/ws` 경로는 Nginx에서 `Upgrade`, `Connection` 헤더를 넘기고 읽기 타임아웃을 1시간으로 늘려 WebSocket이 끊기지 않게 했습니다.

## 실행 방법
### A. 전체 구성 실행 (Docker Compose)
```bash
git clone https://github.com/js-git-del/auction-platform.git
cd auction-platform
cp .env.example .env      # Windows PowerShell: Copy-Item .env.example .env
```
`.env`의 값을 바꿉니다. `JWT_SECRET`은 48바이트 이상 랜덤 값을 Base64로 만든 문자열입니다.
```powershell
# PowerShell
$b = New-Object byte[] 48; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
```
```bash
# macOS/Linux
openssl rand -base64 48
```
```bash
docker compose up -d --build
```
- 접속: `http://localhost` (80번 포트가 사용 중이면 `.env`에 `HTTP_PORT=8000`을 추가하고 `http://localhost:8000`)
- 처음 빌드는 Gradle 의존성을 받느라 몇 분 걸립니다.
- 종료: `docker compose down` (데이터는 볼륨에 남습니다)

### B. 개발용 (DB만 Docker, 앱은 Gradle로)
```bash
docker compose -f docker-compose.dev.yml up -d   # MariaDB가 localhost:3307 로 열립니다
./gradlew bootRun                                  # Windows: .\gradlew.bat bootRun
```
- 기본 접속 설정은 `application.yml`의 `localhost:3307`입니다. Docker Compose 구성에서는 환경변수로 `db:3306`을 덮어씁니다.
- `.env`는 Git에 올라가지 않습니다. 값 예시는 `.env.example`에 있습니다.

### 화면으로 직접 해보기
첫 화면(`/`)에서 시작합니다. 개발자 도구 없이 브라우저만으로 전체 흐름을 해볼 수 있습니다.
1. **회원가입/로그인** (`/login.html`): 가입하면 바로 로그인됩니다.
2. **경매 등록** (`/new.html`): 상품명, 시작 가격, 입찰 단위, 시각을 입력합니다. "지금 바로 시작"과 종료 시각 버튼(10분·1시간·하루 뒤)으로 빠르게 채울 수 있습니다.
3. **경매 목록** (`/`): 진행 중·시작 전·종료로 걸러 보고, 남은 시간이 실시간으로 줄어듭니다.
4. **상세·입찰** (`/auction.html?id=`): 다른 계정(브라우저 창 2개)으로 입찰하면 서로의 화면에 바로 반영됩니다. 최소 입찰가를 화면에 안내하고, 거절되면 한글 사유가 입찰한 사람에게만 표시됩니다. 경매가 끝나면 낙찰자와 최종가가 모든 구독자에게 표시됩니다.

로그인하지 않아도 목록과 상세 현황은 볼 수 있습니다(상세는 3초마다 자동 새로고침). 실시간 연결(WebSocket)은 로그인한 사용자에게만 열립니다.
화면은 프레임워크 없이 HTML+JS로 만들어 `src/main/resources/static`에 있고, STOMP 클라이언트 라이브러리도 같은 폴더에 포함해 외부 CDN 없이 동작합니다. `/bid-test.html`은 개발용 최소 테스트 페이지로 남겨 두었습니다.

## API 문서
- Swagger UI: `/swagger-ui.html` (OpenAPI JSON: `/v3/api-docs`)
- 인증이 필요한 API는 `POST /api/auth/login`으로 받은 `accessToken`을 우측 상단 **Authorize**에 붙여넣어 호출합니다. (`Bearer ` 접두어는 생략)
- Authorize는 입력한 값을 헤더에 붙이는 기능일 뿐이라 값이 맞는지는 **서버가 요청 시점에** 검증합니다. 잘못된 토큰은 잠금 표시가 떠도 401이 됩니다.
- 문서 경로는 개발 편의를 위해 공개되어 있습니다. 운영 환경에서는 제한이 필요합니다.

| Method | 경로 | 설명 | 인증 |
|---|---|---|---|
| POST | `/api/auth/signup` | 회원가입 | 불필요 |
| POST | `/api/auth/login` | 로그인, `accessToken` 발급 | 불필요 |
| GET | `/api/me` | 토큰 확인용 내 정보 | 필요 |
| POST | `/api/auctions` | 경매 등록 | 필요 |
| GET | `/api/auctions?status=&page=&size=` | 경매 목록(최신순, size 1~50) | 불필요 |
| GET | `/api/auctions/{id}` | 경매 상세 | 불필요 |
| GET | `/api/auctions/{id}/bids` | 입찰 내역(최근 20건, 최신순, 입찰자 이름 마스킹) | 불필요 |

오류 응답은 `{"code": "...", "message": "..."}` 형식으로 통일했습니다.

## WebSocket(STOMP) 명세
Swagger는 WebSocket을 다루지 못해 여기에 따로 정리합니다.

| 구분 | 값 | 설명 |
|---|---|---|
| 접속 주소 | `ws://<host>/ws` | |
| 인증 | CONNECT 프레임 헤더 `Authorization: Bearer <accessToken>` | 없거나 유효하지 않으면 ERROR 프레임과 함께 연결 종료 |
| 구독 | `/topic/auctions/{id}` | 해당 경매의 입찰 성공 이벤트 수신 |
| 구독 | `/topic/auctions/{id}/status` | 경매 종료 알림 `{auctionId, status, finalPrice, winner}` (낙찰자는 마스킹, 입찰이 없었으면 `winner`는 null) |
| 구독 | `/user/queue/errors` | 내가 보낸 입찰의 실패 사유 (나에게만 전달) |
| 발행 | `/app/auctions/{id}/bid` | 입찰 요청 |

입찰 요청:
```json
{ "amount": 11000 }
```
입찰 성공 이벤트(구독자 전원):
```json
{ "auctionId": 1, "amount": 11000, "bidder": "b**", "bidAt": "2026-11-30T21:06:12.345" }
```
입찰 실패(보낸 사람에게만):
```json
{ "code": "BID_REJECTED", "message": "최소 입찰 금액은 12000원입니다." }
```
| code | 의미 |
|---|---|
| `BID_REJECTED` | 입찰 규칙 위반(진행 중 아님, 본인 경매, 이미 최고 입찰자, 금액 부족) |
| `NOT_FOUND` | 없는 경매 |
| `BAD_REQUEST` | 잘못된 값(금액 0 이하 등) |
| `INTERNAL_ERROR` | 예상하지 못한 오류(내용은 서버 로그에만 기록) |

## 설계 결정과 이유
### 1. 동시 입찰은 조건부 UPDATE 한 문장으로 처리
조건 확인과 갱신을 SQL 한 문장으로 합쳤습니다. 바뀐 행이 1이면 성공, 0이면 실패입니다.
```sql
UPDATE auctions
SET current_price = #{amount}, highest_bidder_id = #{bidderId}
WHERE id = #{id} AND status = 'ONGOING' AND end_at > #{now}
  AND seller_id <> #{bidderId}
  AND (highest_bidder_id IS NULL OR highest_bidder_id <> #{bidderId})
  AND ( (highest_bidder_id IS NULL AND #{amount} >= start_price)
     OR (highest_bidder_id IS NOT NULL AND #{amount} >= current_price + bid_unit) )
```
| 방식 | 장점 | 이 프로젝트에서 택하지 않은 이유 |
|---|---|---|
| 조건부 UPDATE (채택) | 락 구간이 짧고 코드가 단순, 읽고 쓰는 사이의 틈이 없음 | - |
| 비관적 락(`SELECT ... FOR UPDATE`) | 읽은 값을 보고 자바에서 자유롭게 판단 가능 | 락을 잡은 채 자바 로직이 도는 구간이 생김 |
| 낙관적 락(버전 컬럼) | 충돌이 드문 경우 유리 | 인기 경매는 충돌이 잦아 재시도가 늘어남 |

- 성공하면 같은 트랜잭션에서 `bids`에 내역을 저장합니다. `UNIQUE(auction_id, amount)`는 같은 금액이 중복 기록되지 않게 하는 DB 차원의 안전장치입니다.
- 실패하면 경매를 다시 읽어 사유를 만듭니다. 재조회 시점에 값이 이미 바뀌었을 수 있어서, 금액 부족 메시지는 **그 시점 기준**의 최소 금액입니다.

### 2. 시간 판단은 앱이 `now`를 정해서 SQL에 넘김
처음 설계에서는 DB의 `NOW()`를 쓰려 했지만, 구현은 자바에서 `LocalDateTime.now()`를 파라미터로 넘기는 방식으로 바꿨습니다. 앱과 DB 컨테이너의 시간대가 다를 때 어긋나는 문제를 피하고, 시각을 바꿔가며 테스트하기 쉽기 때문입니다. 클라이언트가 보낸 시간은 사용하지 않습니다. 앱 서버를 여러 대로 늘리면 서버 간 시계 오차가 생길 수 있어, 그때는 DB 시각으로 일원화해야 합니다. (앱은 `Asia/Seoul`, DB는 `+09:00`으로 맞춰 두었습니다.)

### 3. 방송은 커밋 이후에
입찰 처리(`BidService`, 트랜잭션)가 끝나 커밋된 뒤에 컨트롤러가 방송합니다. 저장되지 않은 입찰이 방송되는 일은 없습니다. 반대로 커밋 직후 방송 전에 서버가 죽으면 그 이벤트는 유실될 수 있고, 클라이언트는 상세 조회로 현재가를 복구해야 합니다.

### 4. WebSocket 인증은 CONNECT 한 번
HTTP 핸드셰이크(`/ws`)는 열어 두고, STOMP `CONNECT` 프레임에서 JWT를 검증해 세션에 사용자를 붙입니다. 이후 프레임은 같은 세션이라 다시 검증하지 않습니다. 토큰 만료 후에도 연결은 유지될 수 있다는 점은 한계로 남겨두었습니다.

### 5. 상태 전환은 UPDATE 두 문장 + 1초 폴링
`SCHEDULED→ONGOING`, `ONGOING→ENDED`를 각각 조건부 UPDATE로 처리합니다. 같은 작업이 두 번 실행돼도 결과가 같아서(멱등) 앱을 여러 대 띄워도 안전합니다. 대신 전환이 최대 약 1초 늦을 수 있습니다. 종료 시각이 지난 입찰은 상태와 별개로 입찰 UPDATE의 `end_at > now` 조건이 막습니다.

### 6. 인증·오류 처리
- 로그인 실패는 "아이디 없음"과 "비밀번호 틀림"을 구분하지 않고 같은 401로 응답합니다.
- 예외는 `GlobalExceptionHandler`(REST)와 `@MessageExceptionHandler`(WebSocket)에서 한 형식으로 변환합니다. 예상 못 한 오류는 내용을 숨기고 로그에만 남깁니다.
- 비밀번호는 BCrypt로 해시하고, 비밀 값(DB 비밀번호, JWT 키)은 `.env`로 분리해 저장소에 올리지 않습니다.

## 테스트
```bash
./gradlew test      # DB 컨테이너가 떠 있어야 합니다 (BidConcurrencyTest, 컨텍스트 로드 테스트)
```
총 32개 테스트입니다.
| 종류 | 내용 |
|---|---|
| 동시성(실제 DB) | 20명이 같은 금액으로 동시에 입찰하면 **정확히 1명만 성공**. 서로 다른 금액으로 동시에 입찰해도 최종가가 최고 금액이고, 입찰 내역 금액이 항상 증가하며, 마지막 입찰자가 최고 입찰자와 일치 |
| 서비스 단위(Mockito) | 입찰 규칙별 거절 사유, 경매 등록 시각 검증과 초기 상태 |
| 인증 단위 | JWT 발급/파싱/만료/위조 거부, STOMP CONNECT 인증(유효·없음·형식 오류·위조) |
| 기타 | 스케줄러 호출 순서와 종료 알림 방송, 입찰 내역 마스킹, 이름 마스킹, 컨텍스트 로드 |

동시성 테스트는 개발용 DB에 임시 사용자와 경매를 만들었다가 끝나면 삭제합니다.

## 한계와 범위 제외
의도적으로 제외했거나 아직 구현하지 않은 부분입니다.

**범위 제외(처음부터 계획)**
- 결제, 포인트·환불, 이미지 업로드, 푸시 알림, 종료 임박 자동 연장

**구현하지 못한 부분**
- 경매 시작 이벤트 방송: 종료는 `/topic/auctions/{id}/status`로 알리지만, 시작은 상세 화면이 시각이 되면 다시 조회하는 방식입니다.
- 마이페이지(내 경매·내 입찰) 화면과 API
- 화면(HTML+JS) 자동 테스트는 없습니다. 화면이 쓰는 API와 방송 로직은 테스트가 있습니다.
- WebSocket 흐름의 자동화된 통합 테스트: 브라우저 2개로 수동 확인했고, 인증 인터셉터와 입찰 로직은 별도로 테스트했습니다.

**보안·운영상 한계**
- 리프레시 토큰이 없어 1시간 후 재로그인이 필요합니다. 이미 연결된 WebSocket은 토큰이 만료돼도 끊기지 않습니다.
- 로그인 시도 횟수 제한(rate limiting)이 없습니다.
- HTTPS를 적용하지 않았습니다. (Nginx는 HTTP만 설정)
- Swagger 문서 경로가 공개 상태입니다. 운영에서는 제한해야 합니다.
- WebSocket 허용 출처가 `localhost`로 고정되어 있습니다. 배포 도메인에 맞게 바꿔야 합니다.

**확장성**
- STOMP 브로커가 앱 메모리 안의 SimpleBroker라서 **앱 서버가 한 대**일 때만 방송이 모든 구독자에게 갑니다. 여러 대로 늘리려면 RabbitMQ 등 외부 브로커 릴레이가 필요합니다.
- 인기 경매 하나에 입찰이 몰리면 그 경매의 DB 행 하나에 경합이 집중됩니다. 정합성은 유지되지만 처리량에는 한계가 있습니다.

## ERD와 프로젝트 구조
```mermaid
erDiagram
    USERS ||--o{ AUCTIONS : sells
    USERS ||--o{ BIDS : places
    AUCTIONS ||--o{ BIDS : receives

    USERS {
        bigint id PK
        varchar username UK
        varchar email UK
        varchar password_hash
        datetime created_at
    }
    AUCTIONS {
        bigint id PK
        bigint seller_id FK
        varchar title
        text description
        int start_price
        int bid_unit
        int current_price
        bigint highest_bidder_id FK
        varchar status
        datetime start_at
        datetime end_at
        datetime created_at
    }
    BIDS {
        bigint id PK
        bigint auction_id FK
        bigint bidder_id FK
        int amount
        datetime created_at
    }
```
스키마는 Flyway(`src/main/resources/db/migration/V1__init_schema.sql`)로 앱 시작 시 자동 적용됩니다.

```
src/main/java/com/jaesung/auction
├─ auth        회원가입·로그인, JWT 발급/검증, 인증 필터
├─ user        내 정보
├─ auction     경매 등록·조회, 입찰 로직, 스케줄러, WebSocket 입찰 컨트롤러
├─ websocket   STOMP CONNECT 인증 인터셉터, 세션 사용자
├─ config      Security, WebSocket, Scheduling, OpenAPI 설정
└─ common      공통 예외·응답, 마스킹 유틸
```
