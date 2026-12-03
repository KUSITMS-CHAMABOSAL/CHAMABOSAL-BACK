# API 명세

경로, 요청·응답 필드, 에러 code를 적은 문서입니다. 동작 규칙은 각 기능 명세를 따르고, 엔드포인트마다 기능 ID를 붙였습니다. 구현된 API는 Swagger가 기준입니다.

- `[미정] Q-16`처럼 적힌 항목은 [`open-questions.md`](open-questions.md)의 답에 따라 바뀔 수 있습니다.

## 0. 공통

### 인증

- `POST /api/auth/login`, `POST /api/auth/test-token`, `POST /api/demo/reset`과 문서·상태 확인 경로(Swagger, `/docs/error-codes`, `/actuator/health`)를 뺀 모든 요청은 `Authorization: Bearer {accessToken}` 헤더가 필요합니다. (AUTH-02)
- 토큰이 없거나 만료되면 `COMMON_008` (401)을 돌려줍니다. 클라이언트는 인증 코드를 다시 받아 로그인합니다.

### 응답 형식

```json
{ "success": true, "code": "200", "message": "요청이 성공했어요.", "data": { } }
```

```json
{ "success": false, "code": "COMMON_002", "message": "요청 값이 올바르지 않아요.", "field": "nickname" }
```

- 새로 만들면 201, 조회·수정·삭제는 200입니다. 이미 있어서 새로 만들지 않고 기존 값을 돌려주면 200입니다.
- 돌려줄 값이 없으면 `data`를 빼고 보냅니다. `field`는 입력값 오류일 때만 보냅니다.

### 값 형식

- 시각은 `2026-11-05T19:24:00`, 날짜는 `2026-11-05` 형식이고 모두 KST입니다.
- `memberId`는 방 안의 멤버 ID입니다. 사용자 ID는 응답에 내보내지 않습니다.
- `riceBalance`는 화면 표시 잔액입니다. 실제 잔액이 음수면 0입니다. (RICE-01)
- 사진 URL은 응답할 때마다 만드는 만료 URL입니다. 삭제된 사진은 `null`입니다. (CERT-04)
- 인증 마감은 항상 회차 날짜 다음 날 03:00(KST)라 응답에 넣지 않습니다. 03:00 전에 등록한 인증은 전날 회차입니다. 프론트가 기기 시간대가 아니라 KST 기준으로 계산합니다.
- 투표는 늦어도 회차 날짜 다음 날 15:00(KST)에 마감되고, 투표가 마감되면 다음 회차 인증이 열립니다. 이전 회차 투표가 없으면 인증이 바로 열립니다.

### 필드 이름

| 종류 | 규칙 | 예 |
|---|---|---|
| ID | `{대상}Id` | `roomId`, `memberId` |
| 불린 | `is`·`has`·`can`으로 시작 | `isOwner`, `hasUnseen`, `canCreateRoom` |
| 개수 | `{대상}Count` | `memberCount`, `certifiedCount` |
| 시각 | `{동작}At`, 기한은 `{상태}Until` | `certifiedAt`, `closesAt`, `editableUntil` |
| 날짜 | `{대상}Date` | `roundDate` |
| enum 값 | 대문자 스네이크. 앱인토스 값은 받은 그대로 | `DELIVERY`, `NO_VOTE` |
| 상태 필드 | `status` | `round.status`, `defenseTicket.status` |

### enum

| 이름 | 값 |
|---|---|
| RoomGoal | `DELIVERY` (배달 끊기) `SNACK` (간식 참기) `SHOPPING` (쇼핑 참기) `ETC` (자율 절약) |
| BosalColor | `PINK` `PURPLE` `MINT` `YELLOW` |
| CertificationResult | `ENDURED` (참았어요) `FAILED` (못 참았어요) |
| LockReason | `TIME_OVER` (10분 지남) `VOTE_STARTED` (투표 시작) |
| RoundStatus | `CERTIFYING` (인증 중) `VOTING` (투표 중) `ANNOUNCED` (발표) `NO_VOTE` (투표 없음) |
| ReactionType | `GOOD` `BAD` |
| VoteTabStatus | `UNDER_THREE` `BEFORE_FIRST_VOTE` `NOT_IN_LIST` `NO_VOTING_RIGHT` `VOTING` `VOTED` `RESULT_UNSEEN` `TAP` `MOKTAK` `RESULT_SEEN` `NO_VOTE` |
| VoteTargetType | `MEMBER` (후보) `ALL_BOSAL` (오늘은 모두 보살) |
| ResultType | `PICKED` `ALL_BOSAL` `ALL_SAFE` `DEFENDED` |
| InviteStatus | `JOINABLE` `ALREADY_MEMBER` `ROOM_LIMIT` `ROOM_FULL` `UNAVAILABLE` |
| ItemSlot | `HAT` (모자) `FACE` (얼굴) `ACCESSORY` (악세사리) |
| DefenseTicketStatus | `NONE` `OWNED` |
| PushAgreementType | `POKE` (콕 찌르기) `RESULT` (투표 결과) `VOTE_OPENED` (새 투표) `CERT_REMINDER` (인증 마감) |
| PushAgreementResult | `newAgreement` `alreadyAgreed` `agreementRejected` (앱인토스 값 그대로) |

### 에러 code

- 각 API의 에러는 기능 명세의 `예외`를 따릅니다.
- 구현된 code 전체는 서버의 `/docs/error-codes` 페이지에서 볼 수 있습니다.
- 이미 정해진 code는 바꾸지 않습니다. (`src/test/resources/error-codes.snapshot`)

## 1. API 목록

`구현`은 실제로 호출할 수 있는 API입니다. API를 구현한 PR에서 같이 바꿉니다.

| 도메인 | 메서드 | 경로 | 기능 ID | 구현 |
|---|---|---|---|---|
| 인증 | POST | `/api/auth/login` | AUTH-01 | ✅ |
| 인증 | POST | `/api/auth/test-token` | AUTH-03 | ✅ |
| 사용자 | GET | `/api/users/me` | USER-01 | ✅ |
| 사용자 | GET | `/api/rooms/{roomId}/members/me/calendar` | USER-02 | ✅ |
| 사용자 | PATCH | `/api/users/me/settings` | USER-03 | ✅ |
| 나발 | PUT | `/api/users/me/seen-nabal-loss` | NABAL-02 | ✅ |
| 나발 | POST | `/api/users/me/nabal-replants` | NABAL-03 | ✅ |
| 사용자 | DELETE | `/api/users/me` | USER-05 | ✅ |
| 사용자 | POST | `/api/users/me/push-agreements` | NOTI-01 | ✅ |
| 방 | GET | `/api/rooms/new-color` | ROOM-01 | ✅ |
| 방 | POST | `/api/rooms` | ROOM-01 | ✅ |
| 방 | GET | `/api/rooms/{roomId}/today` | ROOM-02 | ✅ |
| 방 | PATCH | `/api/rooms/{roomId}/members/me/nickname` | ROOM-04 | ✅ |
| 방 | PUT | `/api/rooms/{roomId}/members/me/seen-result` | ROOM-06 | ✅ |
| 방 | PUT | `/api/rooms/{roomId}/members/me/seen-pot` | ROOM-06 | ✅ |
| 방 | GET | `/api/rooms/{roomId}/members/me/leave-preview` | RICE-03 | ✅ |
| 방 | DELETE | `/api/rooms/{roomId}/members/me` | ROOM-07 | ✅ |
| 방 | DELETE | `/api/rooms/{roomId}/members/{memberId}` | ROOM-08 | ✅ |
| 방 | POST | `/api/rooms/{roomId}/pot-decision/continue` | ROOM-09 | ✅ |
| 방 | DELETE | `/api/rooms/{roomId}` | ROOM-09 | ✅ |
| 초대 | POST | `/api/rooms/{roomId}/members/me/invite-token` | INVITE-01 | ✅ |
| 초대 | GET | `/api/invites/{token}` | INVITE-02 | ✅ |
| 초대 | POST | `/api/invites/{token}/join` | INVITE-03 | ✅ |
| 곳간 | GET | `/api/store` | STORE-01 | ✅ |
| 곳간 | POST | `/api/items/{itemId}/purchases` | STORE-02 | ✅ |
| 곳간 | PUT | `/api/users/me/equipped-items` | STORE-03 | ✅ |
| 인증 사진 | POST | `/api/certifications/upload-urls` | CERT-04 |  |
| 인증 사진 | POST | `/api/rooms/{roomId}/certifications` | CERT-01 |  |
| 인증 사진 | PATCH | `/api/certifications/{certificationId}` | CERT-02 |  |
| 인증 사진 | DELETE | `/api/certifications/{certificationId}` | CERT-02 |  |
| 리액션 | PUT | `/api/certifications/{certificationId}/reactions/me` | REACT-01 |  |
| 리액션 | DELETE | `/api/certifications/{certificationId}/reactions/me` | REACT-01 |  |
| 콕 | POST | `/api/rooms/{roomId}/pokes` | POKE-01 |  |
| 투표 | GET | `/api/rooms/{roomId}/vote` | VOTE-05 |  |
| 투표 | POST | `/api/rounds/{roundId}/votes` | VOTE-03 |  |
| 결과 | GET | `/api/rounds/{roundId}/result` | RESULT-02 |  |
| 톡톡 | POST | `/api/rounds/{roundId}/taps/start` | RESULT-03 |  |
| 톡톡 | POST | `/api/rounds/{roundId}/taps` | RESULT-03 |  |
| 톡톡 | GET | `/api/rounds/{roundId}/taps/received` | RESULT-03 |  |
| 톡톡 | POST | `/api/rounds/{roundId}/moktak` | RESULT-03, RICE-01 |  |
| 한 솥 | GET | `/api/rooms/{roomId}/pots/{seq}` | POT-01 |  |
| 방어권 | POST | `/api/defense-tickets` | SHIELD-01 |  |
| 방어권 | POST | `/api/rounds/{roundId}/defenses` | SHIELD-02 |  |
| 시연 | POST | `/api/demo/reset` | DEMO-01 | ✅ |

## 2. 인증

### POST /api/auth/login

AUTH-01. 앱인토스 인증 코드로 로그인합니다. 처음 온 사용자는 새로 만듭니다.

```json
// request
{ "authorizationCode": "..." }

// response 200
{ "accessToken": "...", "expiresIn": 3600, "isNewUser": true }
```

- `isNewUser`: 처음 온 사용자면 `true`. 내 데이터를 삭제한 뒤 다시 로그인해도 새 사용자라 `true` (AUTH-01 5번, Q-102)
- 리프레시 토큰 없이 액세스 토큰만 씀. 만료되면 인증 코드를 다시 받아 로그인 [Q-16]
- 에러: `AUTH_001` (400), `AUTH_002` (502), `COMMON_002` (400)

### POST /api/auth/test-token

AUTH-03. 개발 환경 전용입니다. 출시 전에 끄고 이후 제거합니다.

```json
// request (헤더 X-Test-Token-Key: 서버 비밀값)
{ "testUser": "tester1" }

// response 200
{ "accessToken": "...", "expiresIn": 86400 }
```

- `testUser`: 영문 소문자·숫자 1~8자
- 에러: `COMMON_001` (404, 기능 꺼짐), `COMMON_002` (400), `COMMON_003` (400), `COMMON_008` (401, 비밀값 불일치)

## 3. 사용자

### GET /api/users/me

USER-01. 앱을 열 때 호출합니다. 어느 화면으로 갈지 판단합니다.

```json
{
  "isPokePushEnabled": true,
  "isResultPushEnabled": true,
  "isVoteOpenedPushEnabled": true,
  "isCertReminderPushEnabled": true,
  "isPokeAgreed": false,
  "isResultAgreed": false,
  "isVoteOpenedAgreed": false,
  "isCertReminderAgreed": true,
  "equippedItemCodes": ["SANTA_HAT"],
  "nabal": { "fallenNumbers": [3, 7], "unseenFallenNumbers": [7], "lastNabalLossId": 12, "isFirstLoss": false },
  "rooms": [
    { "roomId": 1, "name": "배달 끊기 방", "nickname": "민지", "color": "PINK", "hasUnseen": false }
  ],
  "canCreateRoom": true
}
```

- `is…Agreed`: 알림 종류별 토스 알림 동의 (`POKE`, `RESULT`, `VOTE_OPENED`, `CERT_REMINDER`). 동의 카드를 띄울지 판단할 때 씀
- `equippedItemCodes`: 내 보살 캐릭터에 씀. 상점 노출 순서. 착용은 사용자 단위라 모든 방에 같음
- `rooms`: 현재 멤버인 방만, 들어온 순서. 비어 있으면 첫 화면. `nickname`, `color`는 그 방의 내 보살
- `hasUnseen`: 안 본 결과나 한 솥 축하가 있음
- `canCreateRoom`: 참여 중인 방이 2개면 `false`
- `nabal` (NABAL-02): 내 보살의 나발 상태. 보살은 사용자 단위라 모든 방에 같은 모습
  - `fallenNumbers`: 빠진 나발 번호(0~37), 오름차순. 비어 있으면 보살, 하나라도 있으면 중생
  - `unseenFallenNumbers`: 아직 빠지는 연출을 안 본 번호. 있으면 앱 진입 때 연출 → 본 뒤 `PUT /api/users/me/seen-nabal-loss`
  - `lastNabalLossId`: 확인 저장에 보낼 값. 기록이 없으면 `null`
  - `isFirstLoss`: 처음 빠짐. `true`면 보살 → 중생 회귀 스토리

### PUT /api/users/me/seen-nabal-loss

NABAL-02. 나발 빠지는 연출을 본 뒤 확인을 저장합니다.

```json
{ "nabalLossId": 12 }
```

- 보낸 기록과 그 이전 기록을 모두 본 것으로 처리. 화면을 그린 뒤 새로 빠진 나발은 다음에 다시 옴
- 에러: `COMMON_002` (400, `nabalLossId` 없음)

### POST /api/users/me/nabal-replants

NABAL-03. 화면에서 고른 빠진 나발을 개당 15석으로 다시 심습니다.

```json
// request
{ "nabalNumbers": [3, 7] }

// response 201
{ "riceBalance": 10, "fallenNumbers": [] }
```

- 하나라도 빠지지 않은 나발이면 아무것도 심지 않음. 빠진 나발을 모두 심으면 보살로 돌아옴
- 확인 순서: `COMMON_002`(빈 목록, 0~37 밖, 중복) → `NABAL_001` → `STORE_001`
- 에러: `COMMON_002` (400), `NABAL_001` (409, 빠지지 않은 나발), `STORE_001` (409, 공양미 부족)

### GET /api/rooms/{roomId}/members/me/calendar

USER-02. 내 보살 탭의 방별 인증 캘린더입니다. `month`를 비우면 지금 회차 날짜의 달입니다.

```
GET /api/rooms/1/members/me/calendar?month=2026-11
```

```json
{
  "month": "2026-11",
  "calendar": [
    { "date": "2026-11-01", "result": "ENDURED" },
    { "date": "2026-11-02", "result": "FAILED" }
  ]
}
```

- 이 방의 내 인증만. 회차 날짜 기준이라 03:00 전 인증은 전날로 들어감
- 인증이 없는 날과 삭제한 인증은 빠짐
- 참은 횟수·연속 인증·지목 횟수는 기획에서 빠져 주지 않음 (Q-104)
- 확인 순서: `ROOM_005` → `ROOM_002` → `COMMON_002`
- 에러: `ROOM_005` (404), `ROOM_002` (403), `COMMON_002` (400, 월 형식)

### PATCH /api/users/me/settings

USER-03. 앱 안의 알림 설정을 바꿉니다. 보낸 값만 바꿉니다.

```json
{ "isPokePushEnabled": false, "isResultPushEnabled": true, "isVoteOpenedPushEnabled": true, "isCertReminderPushEnabled": false }
```

- 알림 종류마다 토글 하나: 콕 찌르기·투표 결과·새 투표·인증 마감. 꺼진 토글을 켤 때 그 알림의 토스 동의 요청은 화면이 함

- 에러: `COMMON_002` (400)

### DELETE /api/users/me

USER-05. 내 데이터를 바로 삭제합니다. 모든 방에서 나가고 공양미·아이템·방어권·알림 동의·나발·사진을 지웁니다. 투표 결과와 지난 회차 한 줄·금액은 "떠난 보살"로 남습니다. 복구는 없고, 같은 토스 계정으로 다시 로그인하면 새 사용자입니다 (Q-102).

### POST /api/users/me/push-agreements

NOTI-01. 클라이언트가 받은 토스 알림 동의 결과를 저장합니다.

```json
{ "type": "CERT_REMINDER", "result": "newAgreement" }
```

- 알림 4종은 동의문이 따로 있어 종류마다 보냄 (Q-14). 다른 종류의 동의는 바뀌지 않음
- `agreementRejected`면 저장하지 않음
- 에러: `COMMON_002` (400)

## 4. 방

### GET /api/rooms/new-color

ROOM-01. 방 만들기 전에 내 보살 색을 뽑습니다 (내 보살 받기 화면). 저장하지 않아 부를 때마다 새로 뽑습니다.

```json
{ "color": "PINK" }
```

- 에러: `COMMON_008` (401)

### POST /api/rooms

ROOM-01. 방을 만들고 만든 사람을 방장 멤버로 등록합니다. 색은 색 뽑기에서 받은 색으로 확정합니다.

```json
// request
{ "name": "배달 끊기 방", "goal": "DELIVERY", "memberLimit": 4, "potGoalAmount": 350, "nickname": "민지", "color": "PINK" }

// response 201
{ "roomId": 1, "memberId": 11, "nickname": "민지", "color": "PINK", "isNewUser": true }
```

- `isNewUser`: 처음 보살을 받아 방에 등록했으면 true (가입 완료 지표용). 나간 방을 포함해 방 멤버였던 적이 있으면 false, 내 데이터 삭제 뒤 다시 가입했으면 true (ROOM-01 14번)

- `name`: 1~12자, `memberLimit`: 2~4 (예상 기간 계산용, 입장 제한은 항상 4명), `nickname`: 1~8자, 둘 다 앞뒤 띄어쓰기는 지움 (형식은 `common.md`)
- `potGoalAmount`: 공양미 한 솥 목표 석. 300~700 중 50 단위 (Q-80)
- `color`: 필수. `GET /api/rooms/new-color`에서 받은 색
- 방과 방장 멤버를 한 번에 만듦 (Q-37)
- 에러: `ROOM_001` (409), `COMMON_002` (400)

### GET /api/rooms/{roomId}/today

ROOM-02. 오늘 탭입니다. 지금 회차 날짜(03:00 전이면 전날)의 회차를 기준으로 돌려줍니다.

```json
{
  "room": {
    "roomId": 1, "name": "배달 끊기 방", "goal": "DELIVERY",
    "memberCount": 4, "isOwner": true, "potCompletedCount": 1, "hasVotingRound": true, "daysTogether": 7
  },
  "pot": { "amount": 186, "goalAmount": 300, "rewardAmount": 30 },
  "round": {
    "roundId": 101, "status": "CERTIFYING",
    "certifiedCount": 3, "isAllCertified": false, "isCertificationOpen": true
  },
  "members": [
    {
      "memberId": 11, "nickname": "민지", "color": "PINK", "equippedItemCodes": ["SANTA_HAT"], "fallenNabalNumbers": [3, 7],
      "isMe": true, "monthlyEnduredCount": 9, "monthlyPickedCount": 3,
      "certification": {
        "certificationId": 501, "result": "ENDURED", "memo": "집밥 해먹었어요", "spentAmount": null,
        "imageUrl": "https://...", "certifiedAt": "2026-11-05T19:24:00",
        "goodCount": 2, "badCount": 1, "myReaction": null,
        "editableUntil": "2026-11-05T19:34:00", "lockReason": null
      }
    }
  ],
  "me": { "isLastCertifier": false, "receivedPokeCount": 2, "isPotDecisionPending": false },
  "entry": {
    "unseenResultRoundId": 99,
    "hasUnseenPotCelebration": false
  }
}
```

- `room.potCompletedCount`: 이 방에서 한 솥을 다 채운 횟수. 몇 번째 솥인지 표시하고, 안 본 축하를 판단하는 기준(`seen-pot`의 `seenPotCount`)으로도 씀
- `room.daysTogether`: 현재 멤버가 1명에서 2명이 된 회차 날짜가 1일째 ("7일째 같이 참는중"). 혼자인 동안은 0이고, 혼자 남았다가 다시 2명이 되면 그날부터 새로 셈 (Q-105)
- `room.hasVotingRound`: 이 방에 투표 중인 회차가 있음 (어제 회차 포함). 이때 내보내기는 `ROOM_008`로 막힘. `round.status`는 지금 회차만의 상태라 다를 수 있음
- `round.roundId`: 오늘 회차 행이 아직 없으면 `null`. 행은 첫 인증이나 첫 콕 때 만듦
- `round.status`: 회차 행이 없으면 `CERTIFYING`
- `round.certifiedCount`: 현재 멤버 중 오늘 인증한 사람 수. 인증하고 나간 멤버는 세지 않음
- `round.isAllCertified`: 현재 멤버 전원이 인증함
- `round.isCertificationOpen`: 지금 회차에 인증할 수 있음. 이전 회차 투표가 끝나야 열림(Q-17·Q-82). `false`면 인증 버튼을 막음 (03:00~15:00 어제 투표 중 등)
- `certification`: 인증 전이면 `null`
- `editableUntil`: 수정·삭제 마감 시각 (인증 후 10분). `lockReason`이 `null`일 때 남은 시간 표시에 씀
- `lockReason`: 수정·삭제할 수 있으면 `null`. 10분이 지나면 `TIME_OVER`, 10분 안이어도 투표가 시작되면 `VOTE_STARTED`
- `equippedItemCodes`: 착용 중인 아이템 코드 목록, 상점 노출 순서. 없으면 빈 배열
- `fallenNabalNumbers`: 그 멤버 보살의 빠진 나발 번호(0~37). 보살은 사용자 단위라 모든 방에 같음 (NABAL-02, Q-101)
- `members[]`: 홈 카드, 방 정보, 멤버 프로필 시트에 같이 씀. 멤버 프로필 API는 따로 없음
- `monthlyEnduredCount`, `monthlyPickedCount`: 이 방의 이번 달 참은 횟수와 지목 횟수. 지목은 방어 성공을 세지 않음
- `goodCount`, `badCount`: 그 인증이 받은 잘 참았어요·아쉬워요 수. 누가 눌렀는지는 보내지 않음 (Q-52)
- `myReaction`: 내가 남긴 리액션(`GOOD`, `BAD`). 남기지 않았으면 `null`. 누가 눌렀는지는 보내지 않음
- `imageUrl`: 응답할 때마다 만드는 만료 URL. 사진이 없거나 지웠으면 `null` (CERT-04)
- `me.isLastCertifier`: 인증이 열려 있고 내가 인증하면 전원 인증이 되어 투표가 시작됨. 등록 전 확인 시트("등록하면 바로 투표가 시작되고, 인증내역 수정은 불가능해요")에 씀. 3명 미만 방은 투표가 열리지 않아 `false`
- `me.isPotDecisionPending`: 솥을 채운 뒤 방장이 아직 [더 수행하기]·[방 닫기]를 고르지 않음. 방장에게만 `true`. `true`면 방에 들어올 때마다 선택 팝업 (ROOM-09)
- `me.receivedPokeCount`: 이번 회차에 받은 콕 수. 인증하면 0으로 돌아갈지는 [미정] Q-54. 누가 찔렀는지는 보내지 않음
- `pot.amount`: 지금 쌓고 있는 솥의 진행도. 첫 적립 전에는 0. `pot.goalAmount`는 그 솥의 목표 석. 목표를 채우면 넘친 석으로 다음 솥이 바로 시작됨 (POT-01 6·7번)
- `pot.rewardAmount`: 지금 솥을 다 채우면 멤버 전원이 받는 개인 공양미. 한 솥 축하(`GET /api/rooms/{roomId}/pots/{seq}`)의 `rewardAmount`와 같은 값 (목표의 10%를 10석 단위로 반올림, 350석이면 40석. Q-81)
- `entry`: 앱을 열거나 방에 들어올 때 홈보다 먼저 띄울 화면. 미인증 투표 팝업·탈모 → 결과 → 한 솥 축하 → 방장 선택 팝업(`me.isPotDecisionPending`) → 방 홈 순서 (Q-107). 이마 톡톡·목탁은 앱을 열 때 띄우지 않고 투표 탭에서만 진행
  - `unseenResultRoundId`가 있으면 `GET /api/rounds/{roundId}/result` → 본 뒤 `PUT …/seen-result`. 투표 중인 회차가 있으면 지난 결과는 비어 있음 (ROOM-02 13번)
  - `hasUnseenPotCelebration`이 `true`면 `GET /api/rooms/{roomId}/pots/{room.potCompletedCount}` → 본 뒤 `PUT …/seen-pot`
- 에러: `ROOM_002` (403), `ROOM_005` (404)

### PATCH /api/rooms/{roomId}/members/me/nickname

ROOM-04. 이 방에서 쓰는 내 닉네임을 바꿉니다.

```json
{ "nickname": "지수2" }
```

- 1~8자, 한글(완성형)·영문·숫자. 앞뒤 띄어쓰기는 지움
- 같은 방 멤버와 같은 닉네임도 쓸 수 있음 (중복 검사 없음)
- 지금 닉네임과 같으면 저장하지 않고 성공
- 투표 중인 회차가 있으면 `ROOM_012`. 어제 회차가 투표 중이어도 같다 (오늘 탭 `room.hasVotingRound`). 지금 닉네임과 같으면 투표 중이어도 성공
- 에러: `ROOM_002` (403), `ROOM_005` (404), `ROOM_012` (409), `COMMON_002` (400)

### PUT /api/rooms/{roomId}/members/me/seen-result

ROOM-06. 결과를 어디까지 봤는지 저장합니다. 그 회차와 이전 회차를 모두 본 것으로 처리합니다.

```json
{ "roundId": 99 }
```

- 이미 저장한 회차보다 이전 회차를 보내면 바꾸지 않음
- 에러: `ROOM_002` (403), `ROOM_005` (404), `COMMON_002` (400, 이 방의 발표된 회차가 아님)

### PUT /api/rooms/{roomId}/members/me/seen-pot

ROOM-06. 한 솥 축하를 몇 번째 솥까지 봤는지 저장합니다.

```json
{ "seenPotCount": 2 }
```

- 저장값보다 작거나 같으면 바꾸지 않음
- 에러: `ROOM_002` (403), `ROOM_005` (404), `COMMON_002` (400, 현재 완성 횟수보다 큼·음수)

### GET /api/rooms/{roomId}/members/me/leave-preview

RICE-03 6번. 나가기 확인 화면(8-3)에 보여줄, 지금 나가면 사라질 공양미입니다.

```json
{ "riceToLose": 120 }
```

- 실제 차감과 같은 계산. 목표를 채운 방이거나 잔액이 0석 이하면 0
- 조회만 하고 잠그지 않아서, 화면을 본 뒤 공양미가 바뀌면 실제 차감은 나갈 때의 값
- 에러: `ROOM_005` (404) → `ROOM_002` (403)

### DELETE /api/rooms/{roomId}/members/me

ROOM-07. 방을 나갑니다. 방장이면 위임하고, 마지막 멤버면 방을 삭제합니다.

- 이 방의 내 인증 사진은 바로 삭제 (Q-48)
- 에러: `ROOM_002` (403), `ROOM_005` (404)

### DELETE /api/rooms/{roomId}/members/{memberId}

ROOM-08. 방장이 멤버를 내보냅니다. 내보낸 사람은 같은 방에 다시 들어올 수 없습니다.

- 투표 중인 회차가 있으면 `ROOM_008`. 어제 회차가 투표 중이어도 같음 (오늘 탭 `room.hasVotingRound`)
- 확인 순서: `ROOM_005` → `ROOM_002` → `ROOM_007` → `ROOM_010` → `ROOM_009` → `ROOM_008`
- 내보내진 사람이 목표를 채우기 전의 방에서 모은 공양미는 나가기처럼 차감 (RICE-03, Q-94)
- 에러: `ROOM_002` (403), `ROOM_005` (404), `ROOM_007` (403), `ROOM_008` (409), `ROOM_009` (404), `ROOM_010` (400)

### POST /api/rooms/{roomId}/pot-decision/continue

ROOM-09. 목표 달성 뒤 방장이 [더 수행하기]를 고릅니다. 선택 대기가 끝나고 방은 그대로입니다.

- 확인 순서: `ROOM_005` → `ROOM_002` → `ROOM_007` → `ROOM_011`
- 에러: `ROOM_002` (403), `ROOM_005` (404), `ROOM_007` (403), `ROOM_011` (409, 선택 대기가 아님)

### DELETE /api/rooms/{roomId}

ROOM-09. 목표 달성 뒤 방장이 [방 닫기]를 고릅니다. 방을 삭제합니다.

- 선택 대기일 때만 닫을 수 있음
- 목표를 채운 방이라 멤버 공양미 차감 없음 (RICE-03)
- 이 방에 있었던 멤버 전원(이미 나간 멤버 포함)의 인증 사진·한 줄 기록·쓴 금액을 바로 삭제. 진행 중 회차는 멈춤
- 다른 멤버에게 푸시 없음. 다음에 그 방을 열면 `ROOM_005` → "더이상 참여하지 않는 방이에요" 팝업 (Q-106)
- 확인 순서: `ROOM_005` → `ROOM_002` → `ROOM_007` → `ROOM_011`
- 에러: `ROOM_002` (403), `ROOM_005` (404), `ROOM_007` (403), `ROOM_011` (409, 선택 대기가 아님)

## 5. 초대

### POST /api/rooms/{roomId}/members/me/invite-token

INVITE-01. 내 초대 토큰을 돌려줍니다. 없으면 만듭니다. 클라이언트는 이 토큰으로 공유 링크를 만듭니다.

```json
// response 201 (새로 만듦), 200 (이미 있음)
{ "inviteToken": "..." }
```

- 에러: `ROOM_002` (403), `ROOM_005` (404)

### GET /api/invites/{token}

INVITE-02. 초대 미리보기와 입장 판단입니다. 막힌 경우도 200으로 보내고 `status`로 화면을 나눕니다.

```json
{
  "status": "JOINABLE",
  "room": {
    "roomId": 1, "name": "배달 끊기 방", "goal": "DELIVERY",
    "goalTitle": "배달 끊기 방", "goalDescription": "배달 대신 집밥 먹고\n공양미 한 솥까지 함께 가요",
    "memberCount": 3
  },
  "inviterNickname": "민지",
  "previousNickname": null
}
```

| status | 판단 순서 |
|---|---|
| `UNAVAILABLE` | 없는 토큰, 방 삭제, 초대한 사람이 내보내짐 |
| `ALREADY_MEMBER` | 이미 이 방 멤버 |
| `UNAVAILABLE` | 내가 이 방에서 내보내짐 (사유 표시 안 함) |
| `ROOM_LIMIT` | 참여 중인 방이 2개 |
| `ROOM_FULL` | 방 인원이 4명 (함께할 인원과 관계없음) |
| `JOINABLE` | 모두 통과 |

- `room`: `UNAVAILABLE`이면 `null`
- `room.goalTitle`, `room.goalDescription`: 절약 목표별 고정 문구 (INVITE-02 8번). 설명의 줄바꿈은 `\n`
- `inviterNickname`: 초대한 사람이 나갔으면 `null`
- `previousNickname`: 나간 지 6개월 안 된 방이면 예전 닉네임. 지금 다른 멤버가 같은 닉네임을 써도 그대로 돌려줌

### POST /api/invites/{token}/join

INVITE-03. 방에 들어옵니다. 나간 지 6개월 안이면 예전 멤버 행을 다시 씁니다.

```json
// request
{ "nickname": "지수" }

// response 201 (들어옴), 200 (이미 멤버)
{ "roomId": 1, "memberId": 12, "nickname": "지수", "color": "MINT", "isNewUser": true }
```

- `isNewUser`: 방 만들기와 같은 기준. 이미 멤버(200)면 false (INVITE-03 18번)

- 닉네임 규칙은 닉네임 수정과 같음 (1~8자, 앞뒤 띄어쓰기 지움, 중복 검사 없음)
- 나간 지 6개월 안이면 예전 기록이 이어지고, 예전 색을 다른 멤버가 쓰면 남은 색 중 랜덤
- 이미 멤버면 새로 만들지 않고 기존 정보를 돌려줌
- 투표가 시작된 뒤 들어오면 다음 회차부터 참여
- 닉네임 제출(WF 03) 때 입장까지 한 번에 처리 [Q-38]
- 에러: `ROOM_001` (409), `ROOM_003` (409), `ROOM_006` (403), `COMMON_002` (400)

## 6. 곳간

### GET /api/store

STORE-01. 공양미 잔액, 방어권 상태·보유 개수, 꾸미기 아이템 목록입니다.

```json
{
  "riceBalance": 120,
  "defenseTicket": { "status": "OWNED", "count": 2, "isUsedThisWeek": false },
  "items": [
    { "itemId": 1, "code": "SANTA_HAT", "name": "산타 모자", "price": 100, "slot": "HAT", "isOwned": true, "isEquipped": true }
  ]
}
```

- `count`: 보유한 미사용 방어권 개수. 없으면 0 (`status`가 `NONE`)
- `isUsedThisWeek`: 이번 주(회차 날짜 기준 월~일)에 방어권을 씀

### POST /api/items/{itemId}/purchases

STORE-02. 꾸미기 아이템을 사고 바로 착용합니다.

```json
// response 201
{ "riceBalance": 20, "equippedItemIds": [1] }
```

- `equippedItemIds`: 구매 뒤 착용 중인 아이템 전체. 산 아이템과 같은 슬롯에 있던 아이템은 빠짐
- 곳간 안의 API(구매, 착용)는 `itemId`를 쓰고, 보살 캐릭터를 그리는 응답(내 정보, 오늘 탭, 투표, 결과, 한 솥)은 `equippedItemCodes`를 씀. 곳간 조회의 `items[]`에 둘 다 있음
- 에러: `STORE_002` (404) → `STORE_003` (409) → `STORE_001` (409) 순서로 확인

### PUT /api/users/me/equipped-items

STORE-03. 착용할 아이템 목록을 보내면 착용 상태를 통째로 바꿉니다. 목록에 없는 아이템은 벗깁니다.

```json
{ "itemIds": [1] }
```

- `itemIds`: 슬롯마다 하나씩, 0~3개. 슬롯은 `HAT`(모자), `FACE`(얼굴), `ACCESSORY`(악세사리)
- 곳간에서 끼워 보고 벗어 보는 동안에는 보내지 않고, 마지막 착용 목록을 한 번에 보냄 (구현할 때 Swagger 설명에도 적음)
- 빈 배열이면 모두 벗음
- 에러: `COMMON_002` (400, 목록 없음·3개 초과·같은 ID 중복) → `STORE_004` (409, 없거나 보유하지 않은 아이템) → `COMMON_002` (400, 같은 슬롯 중복) 순서로 확인

## 7. 인증 사진

> 담당자 확인
> - `roundDate`를 화면에서 쓰는지 (오늘 탭에서는 뺌)

### POST /api/certifications/upload-urls

CERT-04. 사진을 올릴 presigned URL과 `imageKey`를 발급합니다. 프론트는 `uploadUrl`로 사진을 올리고, 인증 등록 요청에 `imageKey`를 넣습니다. 서버는 등록할 때 사진을 임시 경로에서 정식 경로로 옮깁니다.

```json
// request
{ "contentType": "image/jpeg" }

// response 201
{ "uploadUrl": "https://...", "imageKey": "tmp/...", "expiresIn": 300 }
```

- 업로드: `uploadUrl`에 `PUT`으로 사진 파일을 보냄. `Content-Type` 헤더는 요청의 `contentType`과 같아야 함 (다르면 저장소가 403)
- `expiresIn`: `uploadUrl` 유효 시간(초). 올린 사진의 `imageKey`는 업로드 후 1일 동안 인증 등록에 쓸 수 있음
- `contentType`: `image/jpeg`, `image/png`, `image/heic`, `image/webp` 중 하나. 크기 상한 10MB는 화면에서 지킴 (Q-30 임시 결정)
- `imageKey`: `tmp/{사용자 ID}/{임의 ID}`. 내가 받은 키만 인증 등록·수정에 쓸 수 있음
- 업로드에 실패해도 `imageKey`를 빼고 사진 없이 인증을 등록할 수 있음
- 에러: `COMMON_002` (400, 허용하지 않는 형식), `COMMON_008` (401)

### POST /api/rooms/{roomId}/certifications

CERT-01. 인증을 등록합니다. 회차는 서버가 요청을 받은 시각으로 정합니다. 03:00 전이면 전날 회차, 03:00 이후면 그날 회차이고, 그날 회차 인증은 이전 회차 투표가 마감돼야 열립니다.

```json
// request
{ "result": "FAILED", "memo": "치킨 시켰어요", "spentAmount": 23000, "imageKey": "tmp/..." }

// response 201
{
  "certificationId": 501, "roundDate": "2026-11-05",
  "certifiedAt": "2026-11-05T19:24:00", "editableUntil": "2026-11-05T19:34:00",
  "riceEarned": 10, "potEarned": 10,
  "isVoteStarted": false
}
```

- `memo`: 1~50자 (글자 수 기준은 [미정] Q-29)
- `spentAmount`: `FAILED`면 필수 1~999,999, `ENDURED`면 보내지 않음
- `imageKey`: 선택. 업로드 URL로 받은 키만 쓸 수 있음
- `riceEarned`, `potEarned`: 방 인원이 1명이면 0 (RICE-01)
- `isVoteStarted`: 이 등록으로 전원 인증이 되어 투표가 시작됨. 인증 완료 화면(디자인 p109)의 "모두가 인증해서 투표가 열렸어요"에 씀
- 에러: `CERT_001` (409, 이미 인증함), `CERT_006` (409, 아직 인증 시간이 아님: 이전 회차 투표가 끝나지 않음), `ROOM_002` (403), `ROOM_005` (404), `COMMON_002` (400, 입력값 오류·없거나 만료된 `imageKey`)

### PATCH /api/certifications/{certificationId}

CERT-02. 등록 후 10분 안에 수정합니다. 등록처럼 모든 값을 보내고, 보낸 값으로 통째로 바꿉니다. 공양미를 다시 주지 않습니다.

```json
// request
{ "result": "FAILED", "memo": "치킨 반 마리만 시켰어요", "spentAmount": 23000, "imageKey": null, "isImageKept": true }

// response 200
{
  "certificationId": 501, "result": "FAILED", "memo": "치킨 반 마리만 시켰어요", "spentAmount": 23000,
  "imageUrl": "https://...", "editableUntil": "2026-11-05T19:34:00"
}
```

- `result`, `memo`, `spentAmount`: 등록과 같은 규칙. `ENDURED`로 바꾸면 `spentAmount`를 보내지 않고, 저장된 금액은 지워짐
- 사진은 `imageKey`와 `isImageKept`로 정함

  | `imageKey` | `isImageKept` | 결과 |
  |---|---|---|
  | 있음 | `false` | 새 사진으로 바꾸고 기존 사진은 바로 삭제 |
  | 없음 | `true` | 기존 사진 유지 (사진이 없었으면 그대로 없음) |
  | 없음 | `false` | 사진 삭제 |
  | 있음 | `true` | `COMMON_002` |

- `isImageKept`: 필수. 빠지면 `COMMON_002`이고 인증은 그대로
- `editableUntil`: 수정해도 바뀌지 않음 (등록 후 10분)
- 확인 순서: 요청 형식(`COMMON_002`) → 없거나 삭제된 인증(`CERT_002`) → 본인 인증 아님(`CERT_003`) → 수정 시간 지남(`CERT_004`) → 투표 시작(`CERT_005`) → 사진 키 확인(`COMMON_002`)
- 에러: `CERT_002` (404), `CERT_003` (403, 본인 인증 아님), `CERT_004` (409, 수정 시간 지남), `CERT_005` (409, 투표 시작), `COMMON_002` (400)

### DELETE /api/certifications/{certificationId}

CERT-02. 등록 후 10분 안에 삭제합니다. 지급한 공양미와 한 솥 적립을 회수하고 사진을 바로 지웁니다.

```json
// response 200
{ "riceRecalled": 10, "potRecalled": 10 }
```

- `potRecalled`: 그 인증이 들어간 솥이 이미 가득 찼으면 0 (RICE-02)
- 이미 삭제한 내 인증을 다시 삭제하면 회수 없이 `0`, `0`으로 성공 (재시도해도 안전). 이 확인은 10분·투표 시작 잠금 검사보다 먼저 해서, 10분이 지났거나 투표가 시작된 뒤의 재시도도 `CERT_004`·`CERT_005` 대신 성공
- 확인 순서: 없는 인증(`CERT_002`) → 본인 인증 아님(`CERT_003`) → 이미 삭제됨(성공) → 수정 시간 지남(`CERT_004`) → 투표 시작(`CERT_005`)
- 삭제한 뒤 같은 회차에 다시 인증할 수 있음
- 에러: `CERT_002` (404, 없는 인증), `CERT_003` (403), `CERT_004` (409), `CERT_005` (409)

## 8. 리액션

> 담당자 확인
> - 리액션 이름이 "잘 참았어요/아쉬워요"로 바뀌었는지. 받은 수는 오늘 탭 `goodCount`·`badCount`로 보여줌 (Q-52 결정)

### PUT /api/certifications/{certificationId}/reactions/me

REACT-01. 리액션을 남기거나 바꿉니다.

```json
// request
{ "type": "GOOD" }

// response 200
{ "riceEarned": 1, "potEarned": 1 }
```

- `riceEarned`, `potEarned`: 이 인증에 처음 리액션을 남길 때만 1, 바꾸거나 다시 남기면 0. 방 인원이 1명이면 0 (RICE-01)

- 보낸 리액션으로 설정만 함. 같은 값으로 다시 보내도 그대로 (재시도해도 안전)
- 같은 리액션을 다시 눌러 취소하는 동작은 프론트가 DELETE를 부름
- 확인 순서: 요청 형식(`COMMON_002`) → 없는 인증(`CERT_002`) → 방 멤버 아님(`ROOM_002`) → 본인 인증(`REACT_001`) → 투표 시작 후(`REACT_002`)
- 에러: `CERT_002` (404), `ROOM_002` (403, 인증이 있는 방의 멤버 아님), `REACT_001` (403, 본인 인증), `REACT_002` (409, 투표 시작 후), `COMMON_002` (400, 없는 `type`)

### DELETE /api/certifications/{certificationId}/reactions/me

REACT-01. 리액션을 취소합니다.

- 남긴 리액션이 없어도 성공 (재시도해도 안전)
- 확인 순서: 없는 인증(`CERT_002`) → 방 멤버 아님(`ROOM_002`) → 남긴 리액션 없음(성공) → 본인 인증(`REACT_001`) → 투표 시작 후(`REACT_002`). 그래서 투표 시작 뒤라도 남긴 리액션이 없으면 성공
- 에러: `CERT_002` (404), `ROOM_002` (403), `REACT_001` (403), `REACT_002` (409)

## 9. 콕

### POST /api/rooms/{roomId}/pokes

POKE-01. 인증 시간에 아직 인증하지 않은 같은 방 멤버를 콕 찌릅니다. 연타는 화면에서 1~2초 모아 횟수로 보내고, 서버는 받은 횟수를 더합니다.

```json
// request
{ "toMemberId": 12, "count": 5 }

// response 201 (data 없음)
```

- `count`: 요청 한 번에 1~30. 앱 안 누적 횟수에는 제한이 없음
- 받은 콕 수는 받는 사람의 오늘 탭 `me.receivedPokeCount`로 보임. 누가 찔렀는지는 보내지 않음. 찌른 사람에게도 보일지는 [미정] Q-55
- 보낸 사람별 처음 콕만 푸시를 보내고, 받는 사람은 하루 최대 3건만 받음. 21:00~08:00에는 보내지 않음 (POKE-02). 이미 보낸 푸시의 숫자는 바꿀 수 없어서 늘어나는 횟수는 앱 안에서만 보임
- 받는 사람이 지금 인증할 수 있을 때만 보냄 (인증 등록이 열리는 조건과 같음). 투표 중이거나 결과 뒤 다음 회차 인증 전이면 `POKE_002`, 받는 사람이 이번 회차에 이미 인증했으면 `POKE_003`
- 확인 순서: `COMMON_002` → `ROOM_005` → `ROOM_002` → `POKE_001` → `ROOM_009` → `POKE_002` → `POKE_003`
- 에러: `POKE_001` (400, 본인), `POKE_002` (409, 인증 시간 아님), `POKE_003` (409, 이미 인증한 사람), `ROOM_009` (404, 받는 사람이 이 방 현재 멤버 아님), `ROOM_002` (403), `ROOM_005` (404), `COMMON_002` (400, `count` 범위)

## 10. 투표 · 결과 · 톡톡

> 담당자 확인 (최신 디자인과 다른 부분)
> - "오늘은 모두 보살" 선택지가 디자인에 없음 (VOTE-02)
> - 받은 톡톡이 "0/3번", "해린 보살의 톡톡!"으로 보낸 사람 단위 표시 (p110~117). 받은 톡톡만큼 직접 두드리는 목탁 수행(끝까지 하면 번뇌 완료 +2석)은 `POST /api/rounds/{roundId}/moktak` (Q-92)
> - `roundDate`를 화면에서 쓰는지
> - 투표 탭 status별로 채우는 필드가 화면에 필요한 값과 맞는지

### GET /api/rooms/{roomId}/vote

VOTE-05. 투표 탭 상태와 화면 데이터입니다.

```json
{
  "status": "VOTING",
  "roundId": 100, "roundDate": "2026-11-04",
  "closesAt": "2026-11-05T15:00:00",
  "votedCount": 2, "voterCount": 4,
  "candidates": [
    {
      "memberId": 12, "nickname": "지수", "color": "MINT", "equippedItemCodes": [],
      "certification": { "result": "FAILED", "memo": "치킨 시켰어요", "spentAmount": 23000, "imageUrl": null, "certifiedAt": "2026-11-04T19:24:00" }
    }
  ]
}
```

| status | 조건 |
|---|---|
| `UNDER_THREE` | 방 인원 3명 미만 |
| `BEFORE_FIRST_VOTE` | 지난 결과가 없고 투표 전 |
| `NOT_IN_LIST` | 투표 시작 후 들어와 명단에 없음 |
| `NO_VOTING_RIGHT` | 명단에 있지만 인증하지 않아 투표권이 없음 |
| `VOTING` | 투표 중, 아직 투표 안 함 |
| `VOTED` | 투표한 뒤 마감 전 |
| `RESULT_UNSEEN` | 마감 후 결과를 아직 안 봄 |
| `TAP` | 결과를 봤고 지금 이마 톡톡을 보낼 수 있음 (결과 화면 `canTap`과 같은 기준) |
| `MOKTAK` | 결과를 봤고 지목된 본인이 지금 목탁 수행을 해야 함 (톡톡 전달 뒤, 받은 톡톡 1번 이상, 아직 안 마침, 방 인원 2명 이상) |
| `RESULT_SEEN` | 결과를 본 뒤 톡톡·목탁 수행을 끝냈거나 할 것이 없음, 다음 투표 전 |
| `NO_VOTE` | 직전 회차에 투표가 열리지 않음, 다음 투표 전 (VOTE-05 6번) |

판단 순서: 투표 중(`NOT_IN_LIST`·`NO_VOTING_RIGHT`·`VOTING`·`VOTED`) → `RESULT_UNSEEN` → `TAP` → `MOKTAK` → `UNDER_THREE` → `NO_VOTE` → `RESULT_SEEN`·`BEFORE_FIRST_VOTE` (VOTE-05 5번)

status마다 아래 필드만 채우고 나머지는 `null`입니다. (VOTE-05 4번)

| status | 채우는 필드 |
|---|---|
| `UNDER_THREE` | `memberCount` |
| `BEFORE_FIRST_VOTE` | `uncertifiedCount`, `firstUncertifiedMember` |
| `NOT_IN_LIST` | `roundId`, `roundDate`, `closesAt` |
| `NO_VOTING_RIGHT` | `roundId`, `roundDate`, `closesAt`, `candidates` (투표 버튼만 막고 후보는 보여줌) |
| `VOTING` | `roundId`, `roundDate`, `closesAt`, `votedCount`, `voterCount`, `candidates` |
| `VOTED` | `roundId`, `roundDate`, `closesAt`, `votedCount`, `voterCount` |
| `RESULT_UNSEEN`, `RESULT_SEEN` | `roundId`, `roundDate` (가장 최근 발표 회차. 내용은 `GET /api/rounds/{roundId}/result`) |
| `TAP` | `roundId`, `roundDate`, `tapClosesAt` (톡톡 마감 시각) |
| `MOKTAK` | `roundId`, `roundDate`, `moktakCount` (두드려야 할 횟수 = 받은 톡톡 합계) |
| `NO_VOTE` | `roundId`, `roundDate` (투표가 열리지 않은 회차. 인증도 콕도 없던 날은 회차 행이 없어 `roundId`가 `null`) |

```json
// BEFORE_FIRST_VOTE 예
{
  "status": "BEFORE_FIRST_VOTE",
  "uncertifiedCount": 2,
  "firstUncertifiedMember": { "memberId": 13, "nickname": "도윤", "color": "YELLOW" }
}
```

- `uncertifiedCount`, `firstUncertifiedMember`: 나를 뺀 미인증 멤버 수와 그중 첫 번째 멤버. 미인증 멤버가 없으면 `0`, `null` (순서는 [미정] Q-25)
- `closesAt`: 늦어도 닫히는 시각 (회차 날짜 다음 날 15:00). 그 전에 투표권 있는 명단 전원이 투표하면 그때 닫힘. 15:00 자동 마감 처리와 결과 발표는 10초 뒤(15:00:10)라, 그 사이 상태는 아직 투표 중이고 투표하면 `VOTE_001` (VOTE-04 2번)
- `voterCount`: 투표권 있는 인원 (명단 중 인증한 멤버)
- `candidates`: `certification`이 `null`이면 인증 안 함. 투표권이 없는 사람(`NO_VOTING_RIGHT`)도 후보로 들어감 (CERT-05). 투표 중에 나간 사람도 후보로 남음 (Q-27)
- `certification.certifiedAt`: 후보 카드의 인증 시각 표시
- 투표 중 득표 수는 보내지 않음
- 투표 중 3명 미만이 될 때 상태는 [미정] Q-34
- 에러: `ROOM_002` (403), `ROOM_005` (404)

### POST /api/rounds/{roundId}/votes

VOTE-03. 후보 또는 "오늘은 모두 보살"에 투표합니다.

```json
// request (후보)
{ "targetType": "MEMBER", "targetMemberId": 12 }

// request (오늘은 모두 보살)
{ "targetType": "ALL_BOSAL" }

// response 201
{ "riceEarned": 5, "potEarned": 5, "isClosed": false }
```

- `targetType`: 필수. `MEMBER`면 `targetMemberId` 필수, `ALL_BOSAL`이면 `targetMemberId`를 보내지 않음. 어긋나면 `COMMON_002`
- `isClosed`: 이 표로 투표권 있는 명단 전원이 투표해 마감됨
- 마감(15:00)은 서버가 요청을 받은 시각으로 판단한다. 15:00 전에 받았으면 처리 중 15:00을 넘겨도 저장하지만, 그사이 이미 마감된 회차면 `VOTE_001` (VOTE-03 11번)
- 에러: `ROUND_001` (404), `ROOM_002` (403), `VOTE_001` (409, 투표 중 아님), `VOTE_002` (403, 명단 밖), `VOTE_003` (403, 투표권 없음), `VOTE_004` (409, 이미 투표함), `VOTE_005` (400, 본인 선택), `VOTE_006` (400, 선택할 수 없는 후보), `COMMON_002` (400)

### GET /api/rounds/{roundId}/result

RESULT-02. 결과 화면입니다.

```json
{
  "roundId": 99, "roundDate": "2026-11-03", "resultType": "PICKED",
  "picked": {
    "memberId": 12, "nickname": "지수", "color": "MINT", "equippedItemCodes": [], "isLeft": false,
    "certificationResult": "FAILED", "spentAmount": 23000
  },
  "voteCounts": [ { "memberId": 12, "nickname": "지수", "count": 3, "isLeft": false } ],
  "allBosalCount": 1,
  "isMePicked": false,
  "defenseUsableUntil": null,
  "defenseTicketCount": null,
  "canUseDefense": false,
  "canTap": true,
  "isTapExpired": false,
  "tappedMemberCount": 2,
  "isDefensePending": true
}
```

- 누가 누구에게 투표했는지는 보내지 않음
- `voteCounts`, `allBosalCount`: 지목이 없을 때(`ALL_BOSAL`, `ALL_SAFE`)만 채움. 지목이 있으면(`PICKED`, `DEFENDED`) `voteCounts`는 빈 배열, `allBosalCount`는 `null`
- `canTap`: `PICKED`이고, 지목된 사람이 방에 남아 있고(Q-27), 내가 지목된 사람이 아니고, 내가 그 회차 멤버이고(투표 시작 뒤 들어오지 않음, 투표·인증은 무관), 아직 톡톡하지 않았고, `isTapExpired`가 `false`. 15:00에 자동 마감된 결과도 같음
- `isTapExpired`: `PICKED` 결과인데 투표 마감 후 5시간이 지나 톡톡 시간이 지남. 화면은 `톡톡 시간이 지났어요`를 안내
- `tappedMemberCount`: 나를 뺀, 그 회차 톡톡을 끝낸 멤버 수
- `picked`: `PICKED`, `DEFENDED`일 때만. 나머지는 `null`
- `defenseUsableUntil`: 내가 지목된 `PICKED` 결과이고 처음 연 시각이 톡톡 마감 전일 때만, 처음 연 시각 + 2분. 나머지는 `null`. 이 조회가 처음이면 서버가 처음 연 시각을 기록함 (SHIELD-02)
- `defenseTicketCount`: 내가 지목된 `PICKED`·`DEFENDED` 결과일 때만, 보유한 미사용 방어권 개수 ("보유 방어권 n개" 표시, 보유 개수 제한 없음). 나머지는 `null`
- `canUseDefense`: 지금 방어권을 쓰면 성공함 (지목된 본인, 그 회차에 인증함, 처음 연 지 2분 안, 방어권 1개 이상 보유)
- `isDefensePending`: 모든 멤버에게. 지목된 사람이 아직 방어권을 쓸 수 있으면 true (`방어권 고민 중` 표시). `PICKED`이고 톡톡 마감 전이며, 지목된 사람이 아직 결과를 열지 않았거나 처음 연 지 2분이 안 지났을 때. 표시용이라 톡톡 가능 여부(`canTap`)와는 상관없음
- `picked.certificationResult`, `picked.spentAmount`: 결과 화면(디자인 p91)에 씀. 인증 안 했으면 둘 다 `null`, `ENDURED`면 `spentAmount`가 `null`
- 에러: `ROUND_001` (404), `ROOM_002` (403), `RESULT_001` (409, 아직 발표 전)
- "모두 보살"이 과반이 아닐 때 지목은 [미정] Q-22

### POST /api/rounds/{roundId}/taps/start

RESULT-03 10번. 톡톡 화면에 들어갈 때 한 번 보냅니다. 방어 전에 시작했다는 기록이라, 지목된 사람이 그사이 방어해도 끝까지 보낼 수 있습니다.

```json
// response 201 (처음 시작) / 200 (이미 시작함), data 없음
```

- 보내기와 같은 조건을 확인함 (`PICKED`, 그 회차 멤버, 지목된 본인 아님, 아직 보내지 않음, 톡톡 마감 전)
- 다시 보내도 성공 (재시도해도 안전)
- 에러: `ROUND_001` (404), `ROOM_002` (403), `TAP_001` (409, `PICKED`가 아님: 이미 방어된 결과 포함), `TAP_002` (403), `TAP_006` (403), `TAP_003` (409), `TAP_004` (409)

### POST /api/rounds/{roundId}/taps

RESULT-03. 톡톡을 끝낼 때 한 번 보냅니다. 0번(건너뛰기)도 보냅니다.

```json
// request
{ "count": 7 }

// response 201
{ "riceEarned": 5, "potEarned": 5 }
```

- `count`: 0 이상, 상한 없음
- 지목된 사람을 뺀 그 회차 멤버 전원이 보낼 수 있음. 투표·인증 여부는 보지 않음. 투표 시작 뒤 들어온 멤버는 `TAP_006`
- `riceEarned`, `potEarned`: `count`가 1 이상이면 5, 0이면 0. 방 인원이 1명이면 0 (RICE-01)
- 지목된 사람이 방어 시간(2분) 중이어도 바로 보낼 수 있음. 방어되면 보낸 톡톡은 전달하지 않고 +5석은 유지
- 방어된 뒤에는 방어 전에 `taps/start`를 보낸 사람만 보낼 수 있음 (그 외 `TAP_001`)
- 에러: `ROUND_001` (404), `ROOM_002` (403), `TAP_001` (409, 처음부터 톡톡이 없는 회차: `PICKED`가 아님, 방어된 결과, 지목된 사람이 방을 나간 결과 포함), `TAP_002` (403, 지목된 본인), `TAP_006` (403, 그 회차 멤버가 아님: 투표 시작 뒤 들어옴), `TAP_003` (409, 이미 톡톡함), `TAP_004` (409, 톡톡 시간 지남: 투표 마감 후 5시간이 지남), `COMMON_002` (400, `count` 범위)

### GET /api/rounds/{roundId}/taps/received

RESULT-03. 지목된 사람이 받은 톡톡입니다. 투표 마감 후 5시간(톡톡 마감 시각)이 지나면 한 번에 전달됩니다.

```json
{
  "isDelivered": true,
  "deliveredAt": "2026-11-05T20:00:00",
  "totalCount": 14,
  "isMoktakDone": false,
  "taps": [
    { "nickname": "민지", "color": "PINK", "count": 10 },
    { "nickname": "도윤", "color": "YELLOW", "count": 4 }
  ]
}
```

- `taps`: `count`가 0인 행(건너뛰기)은 빼고 보냄
- `isDelivered`, `deliveredAt`: 전달 여부와 전달 시각. 보통 투표 마감 + 5시간이고, 전원이 보냈으면 더 일찍(전원이 보낸 시각과 지목된 사람의 방어 시간이 끝나는 시각 중 늦은 시각, 투표 마감 + 5시간을 넘지 않음). 지목된 사람이 결과를 열지 않았으면 투표 마감 + 5시간 (RESULT-03 5·6번). 전달 전에는 `taps`가 빈 목록이고 `totalCount`는 0
- `totalCount`: 받은 톡톡 합계. 목탁 수행에서 두드려야 하는 횟수
- `isMoktakDone`: 그 회차 목탁 수행을 끝냈는지 (끝까지 했거나 [종료하기]로 나감)
- 방어된 회차(`DEFENDED`)는 빈 목록, `totalCount` 0
- 받은 톡톡은 투표 탭 목탁 수행 화면에서 보여줌. 재생 완료는 따로 저장하지 않음 (Q-108)
- 에러: `ROUND_001` (404), `ROOM_002` (403), `TAP_005` (403, 지목된 사람이 아님)

### POST /api/rounds/{roundId}/moktak

RESULT-03 9번, RICE-01 6번. 지목된 사람이 목탁 수행을 끝까지 했을 때나 [종료하기]로 나갈 때 두드린 횟수와 함께 한 번 보냅니다. 서버가 그 회차 목탁 수행을 끝난 것으로 기록합니다. 받은 톡톡 합계 이상이면 번뇌 완료 보상(개인 +2석)을 주고, 적으면 부분 보상 없이 끝납니다.

```json
// request
{ "count": 201 }

// response 201
{ "riceEarned": 2 }
```

- `count`: 두드린 횟수 (0 이상). 그 회차에 받은 톡톡 합계(받은 톡톡 조회의 `totalCount`)보다 적으면 `riceEarned: 0`으로 끝남
- 이미 끝낸 회차면 보상 없이 `riceEarned: 0`으로 성공 (재시도해도 안전)
- 끝낸 회차는 투표 탭에 `MOKTAK`이 더 나오지 않음. 앱을 그냥 꺼서 보내지 않으면 다시 들어와 이어서 할 수 있음
- 방 인원이 1명이면 `riceEarned` 0 (RICE-01)
- 확인 순서: `ROUND_001` → `ROOM_002` → `TAP_005` → `MOKTAK_001` → 이미 끝냄(성공) → `MOKTAK_005` → `MOKTAK_002` → `MOKTAK_003`
- 에러: `ROUND_001` (404), `ROOM_002` (403), `TAP_005` (403, 지목된 사람 아님), `MOKTAK_001` (409, 번뇌 보상이 없는 결과: `PICKED` 아님, 방어됨 포함), `MOKTAK_002` (409, 받은 톡톡 없음), `MOKTAK_003` (409, 다음 투표가 열려 기한 지남), `MOKTAK_005` (409, 톡톡이 아직 전달되지 않음), `COMMON_002` (400, `count` 없음·음수)
- 톡톡이 전달된 뒤부터 다음 투표가 열리기 전까지 보낼 수 있음 (Q-92)

## 11. 한 솥

> 담당자 확인
> - 방 목표 석은 방을 만들 때 300~700석 중 50석 단위로 정함 (Q-80). 방 만들기 요청의 `potGoalAmount`, `rooms.pot_goal_amount`에 저장
> - 목표를 채우면 다음 솥이 자동으로 시작됨. 방장의 [더 수행하기]·[방 닫기]는 4장 ROOM-09

### GET /api/rooms/{roomId}/pots/{seq}

POT-01. 다 채운 솥의 축하 화면입니다. `seq`는 몇 번째 솥인지이고, 보통 `room.potCompletedCount`를 넣습니다.

```json
{
  "seq": 1,
  "goalAmount": 300,
  "rewardAmount": 30,
  "contributions": [
    { "rank": 1, "memberId": 11, "nickname": "민지", "color": "PINK", "equippedItemCodes": [], "amount": 84 },
    { "rank": 2, "memberId": 12, "nickname": "지수", "color": "MINT", "equippedItemCodes": [], "amount": 77 }
  ]
}
```

- `goalAmount`: 이 솥의 목표 석 (방 목표 석)
- `rewardAmount`: 멤버 전원이 받은 개인 공양미 (목표의 10%를 10석 단위로 반올림, 350석이면 40석. Q-81)
- `contributions`: 그 솥에 넣은 석(인증·투표·톡톡 완료·리액션)이 많은 순. 인증 삭제로 회수한 석은 뺌
- 같은 석이면 같은 순위(예: 1, 1, 3). 같은 순위 안에서는 그 솥에 먼저 넣은 멤버가 앞
- 그 솥에 넣은 기록이 있는 현재 멤버만 넣음. 나간 멤버와 넣은 기록이 없는 멤버는 뺌
- 에러: `POT_001` (404, 없거나 아직 다 채우지 않은 솥), `ROOM_002` (403), `ROOM_005` (404)

## 12. 방어권

> 담당자 확인
> - Q-75·Q-76·Q-77: 정책서대로 결과를 처음 연 순간부터 2분 안(톡톡 마감 전에 열었을 때만), 인증하지 않은 방에서는 못 씀 (2026-11-19)
> - [미정] Q-78 (톡톡 재생과 결과 순서)

### POST /api/defense-tickets

SHIELD-01. 공양미 100석으로 방어권을 삽니다. 보유 개수 제한이 없습니다.

```json
// response 201
{ "riceBalance": 20 }
```

- 에러: `STORE_001` (409, 공양미 부족)

### POST /api/rounds/{roundId}/defenses

SHIELD-02. 지목된 사람이 결과 발표 뒤 그 결과를 처음 연 순간부터 2분 안에(톡톡 마감 전에 열었을 때만) 그 회차에 방어권을 씁니다. 그 회차에 인증하지 않았으면 쓸 수 없습니다. 쓰는 순간 소모되고 결과가 `DEFENDED`로 바뀝니다. 차순위로 넘기지 않습니다.

```json
// response 201 (data 없음)
```

- 결과 화면(`GET /api/rounds/{roundId}/result`)의 `defenseUsableUntil`, `canUseDefense`로 버튼과 남은 시간을 표시
- 결과를 조회하지 않고 바로 쓰면 이 요청 시각을 처음 연 시각으로 기록함
- 방어하면 그 회차에 이미 보낸 톡톡은 무효가 되어 재생하지 않음
- 이미 이 회차에 방어한 본인이 다시 보내면 방어권을 더 쓰지 않고 성공 (재시도해도 안전)
- 사용 횟수 제한이 없음. 방어하면 그 회차 번뇌 완료 보상(2석)은 받지 않음
- 목탁 수행을 마친 회차에는 방어할 수 없음 (받은 보상을 되돌리지 않음)
- 확인 순서: `ROUND_001` → `ROOM_002` → `RESULT_001` → 이미 방어함(성공) → `DEFENSE_008` → `DEFENSE_011` → `DEFENSE_010` → `DEFENSE_009` → `DEFENSE_002` (고칠 수 없는 사유부터)
- 에러: `ROUND_001` (404), `ROOM_002` (403), `RESULT_001` (409, 발표 전), `DEFENSE_008` (403, 지목된 사람 아님), `DEFENSE_011` (403, 그 회차에 인증하지 않음), `DEFENSE_010` (409, 목탁 수행을 마침), `DEFENSE_009` (409, 방어 시간 지남), `DEFENSE_002` (409, 방어권 없음)

## 13. 시연

시연 설정이 켜져 있을 때만 동작합니다. 시연 방에서의 자동 처리(DEMO-02 투표 시작·가짜 팀원 자동 투표)는 기존 API 응답을 바꾸지 않습니다. ([`demo.md`](demo.md))

### POST /api/demo/reset

DEMO-01. 시연 번호의 시연 계정을 촬영 전 상태로 되돌리고 시연 방 2개를 새로 만듭니다. 팀원이 촬영마다 Swagger에서 실행합니다. 로그인 없이 시연 키로 보호합니다.

```json
// request (헤더 X-Demo-Key: 시연 키, 쿼리 slot: 시연 번호)
POST /api/demo/reset?slot=1

// response 201
{ "mainRoomId": 12, "moktakRoomId": 13, "inviteToken": "...", "inviteLink": "intoss://chamabosal/invite?code=..." }
```

- `mainRoomId`: 시연 방 1 (초대 입장 → 인증 → 투표 → 이마 톡톡). 시연 계정은 들어가 있지 않음
- `moktakRoomId`: 시연 방 2 (투표 탭에서 바로 목탁)
- `inviteToken`: 시연 방 1 초대 토큰. 리셋마다 바뀜
- `inviteLink`: 그 토큰의 초대 링크 `intoss://chamabosal/invite?code={inviteToken}`. 시연 폰에서 열어 시연 계정이 들어옴
- 에러: `COMMON_001` (404, 시연 설정 꺼짐), `COMMON_008` (401, 시연 키 불일치), `DEMO_001` (404, 설정에 없는 시연 번호), `DEMO_002` (409, 시연 계정이 일반 방에 참여 중)
