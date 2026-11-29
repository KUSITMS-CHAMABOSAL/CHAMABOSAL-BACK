# loadtest

k6 부하테스트 스크립트입니다 (#245). 운영 서버가 아니라 측정용 서버(`api-k8s.chamabosal.com`)에 돌립니다.

## 규모 가정

| 항목 | 값 |
|---|---|
| DAU | 1,000명 (출시 초기 가정) |
| 피크 동시 사용자 | 100명 (DAU 10%) |
| 방 | 250개, 방당 4명 |
| 한계 확인 | 동시 500 → 1,000 → 2,000 → 5,000명 |

합격선은 p95 200ms 이하, 에러율 1% 미만입니다. 동시성 시나리오는 정합성(정원 초과 0건, 잔액 음수 0건)으로 봅니다.

## 구조

| 경로 | 내용 |
|---|---|
| `lib/` | 대상 서버(`config.js`), 요청 래퍼(`request.js`), 사용자 공유 배열(`users.js`), 지표(`metrics.js`), 부하 프로필(`profiles.js`) |
| `scripts/prepare.js` | 테스트 토큰으로 사용자를 만들고 4명씩 방에 넣어 `data/users.json`에 저장 |
| `sql/seed/` | 쌓인 기록(회차·인증·나발·공양미 장부) 넣기 |
| `sql/verify/` | 넣은 데이터 규모 확인. 결과 문서에 옮긴다 |
| `sql/assertions/` | 동시성 시나리오 뒤 정합성 확인. 모두 0행이어야 한다 |
| `scenarios/baseline/` | 조회 API 기준선·최대 동시 사용자(`read-apis.js`), 쿼리 수(`query-count.js`) |
| `scenarios/growth/` | 기록이 쌓일 때 곳간·캘린더 |
| `scenarios/concurrency/` | 동시 입장 정원, 동시 구매 |
| `results/` | 결과 요약. 원본(`results/raw/`)은 커밋하지 않는다 |

부하 프로필은 `K6_PROFILE`로 고릅니다: `smoke`(5명), `load`(100명), `stress`(500 → 5,000명), `spike`(50 → 1,000명 급증).

## 실행 순서

맥에서 `brew install k6`. 관리자 kubeconfig로 테스트 토큰 키와 DB에 접근합니다.

```bash
export KUBECONFIG=~/.kube/chamabosal-k3s.yaml
MYSQL=(kubectl -n chamabosal exec -i mysql-0 -- sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -u root -t chamabosal')
KEY=$(kubectl -n chamabosal get secret chamabosal-app-env -o jsonpath='{.data.AUTH_TEST_TOKEN_KEY}' | base64 -d)

# 1. 사용자·방 (토큰은 24시간 유효, 지나면 다시 실행)
mkdir -p loadtest/data
k6 run -e TEST_TOKEN_KEY="$KEY" -e USERS=1000 loadtest/scripts/prepare.js

# 2. 쌓인 기록과 규모 확인
"${MYSQL[@]}" < loadtest/sql/seed/history.sql
"${MYSQL[@]}" < loadtest/sql/verify/history.sql

# 3. 시나리오 (원본 결과는 results/raw/에). 앱을 재시작했으면 1분쯤 워밍업 후 시작
mkdir -p loadtest/results/raw
k6 run -e K6_PROFILE=smoke --summary-export loadtest/results/raw/smoke.json loadtest/scenarios/baseline/read-apis.js
k6 run -e K6_PROFILE=load  --summary-export loadtest/results/raw/load.json  loadtest/scenarios/baseline/read-apis.js
k6 run -e K6_PROFILE=load loadtest/scenarios/growth/ledger-calendar.js
k6 run -e TEST_TOKEN_KEY="$KEY" -e ROOMS=10 -e CONTENDERS=20 loadtest/scenarios/concurrency/join-room-full.js
k6 run -e MODE=different -e FROM=901 -e TO=950 loadtest/scenarios/concurrency/purchase-race.js
k6 run -e MODE=same -e FROM=951 -e TO=1000 loadtest/scenarios/concurrency/purchase-race.js
"${MYSQL[@]}" < loadtest/sql/assertions/concurrency.sql

# 4. 한계 (알림이 몰릴 수 있음, 아래 "주의"). 맥의 열린 파일 수 제한을 먼저 올린다
ulimit -n 65536
k6 run -e K6_PROFILE=stress --summary-export loadtest/results/raw/stress.json loadtest/scenarios/baseline/read-apis.js
k6 run -e K6_PROFILE=spike  --summary-export loadtest/results/raw/spike.json  loadtest/scenarios/baseline/read-apis.js

unset KEY
```

구매 시나리오는 잔액이 딱 100석인 사용자(121번 이후)를 쓰고, 산 사용자는 잔액이 0이 됩니다. 다시 돌릴 때는 `FROM`·`TO`를 다른 범위로 바꿉니다.

## 쿼리 수 측정

Hibernate 통계 로그가 성능에 영향을 주므로 부하 라운드와 따로, 1명으로 잽니다. 서버 설정을 잠깐 바꾸고 끝나면 되돌립니다 (바꿀 때마다 앱이 재시작됨).

```bash
# 켜기 (Hibernate 7은 세션 통계가 org.hibernate.session.metrics DEBUG 로그로 나옴)
kubectl -n chamabosal set env deployment/chamabosal-app \
  SPRING_JPA_PROPERTIES_HIBERNATE_GENERATE_STATISTICS=true \
  SPRING_JPA_PROPERTIES_HIBERNATE_SESSION_EVENTS_LOG=true \
  LOGGING_LEVEL_ORG_HIBERNATE_SESSION_METRICS=DEBUG
kubectl -n chamabosal rollout status deployment/chamabosal-app

# API 하나를 20번 호출하고 그 구간 로그에서 요청 스레드의 SQL 개수를 더한다
S=$(date -u +%Y-%m-%dT%H:%M:%SZ)
k6 run -e TARGET=today -e USER_NO=200 -e N=20 loadtest/scenarios/baseline/query-count.js
kubectl -n chamabosal logs deploy/chamabosal-app --since-time=$S | awk '
  /nio-8080.*session.metrics/ {r=1; next} /session.metrics/ {r=0; next}
  r && /executing [0-9]+ JDBC statements/ {s+=$4; ns+=$1}
  END {printf "SQL/req=%.1f DB ms/req=%.2f\n", s/20, ns/20/1e6}'

# 실제 SQL을 보려면 SPRING_JPA_SHOW_SQL=true (환경 변수로는 org.hibernate.SQL 로거 이름의 대문자가 유지되지 않음)

# 끄기
kubectl -n chamabosal set env deployment/chamabosal-app \
  SPRING_JPA_PROPERTIES_HIBERNATE_GENERATE_STATISTICS- \
  SPRING_JPA_PROPERTIES_HIBERNATE_SESSION_EVENTS_LOG- \
  LOGGING_LEVEL_ORG_HIBERNATE_SESSION_METRICS- \
  SPRING_JPA_SHOW_SQL-
```

## 주의

- 운영 도메인(`api.chamabosal.com`)이 k3s로 옮겨진 뒤에는 이 서버가 운영 서버입니다. 그때는 사용자가 적은 시간에 돌리고, 테스트 데이터는 직접 지웁니다.
- stress·spike는 서버를 한계까지 밀어 5xx가 날 수 있습니다. 디스코드 에러 알림(Secret `DISCORD_ERROR_WEBHOOK_URL`)과 Grafana 알림(contact point)을 미리 개인 채널로 돌리고, 끝나면 되돌립니다.
- `kubectl set env`로 바꾼 값은 레포 매니페스트에 없어서 CD 배포 때 지워지지 않습니다. 측정이 끝나면 반드시 끕니다.
