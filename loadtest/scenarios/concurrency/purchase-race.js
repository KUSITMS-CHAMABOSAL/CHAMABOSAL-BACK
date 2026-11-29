// 시나리오 6: 동시 구매에서 잔액·보유가 맞는지
//
// 잔액이 딱 100석인 사용자(seed/history.sql의 "나머지" 그룹)가 같은 순간에 구매 요청 5개를 보낸다.
// - MODE=different: 서로 다른 100석 아이템 5개 → 1건만 성공, 나머지 STORE_001(공양미 부족)
// - MODE=same:      같은 100석 아이템 5번     → 1건만 성공, 나머지 STORE_003(이미 보유) 또는 STORE_001
// 기대: 사용자마다 성공 정확히 1건, 잔액 음수 0명, 같은 아이템 중복 보유 0건, 5xx 0건
//
//   k6 run -e MODE=different -e FROM=901 -e TO=950 loadtest/scenarios/concurrency/purchase-race.js
//   k6 run -e MODE=same      -e FROM=951 -e TO=1000 loadtest/scenarios/concurrency/purchase-race.js
//   → 끝나고 sql/assertions/concurrency.sql
//
// 산 사용자는 잔액이 0이 되므로 다시 돌릴 때는 다른 번호 범위를 쓴다.
import http from 'k6/http';
import { sleep } from 'k6';
import exec from 'k6/execution';
import { Counter } from 'k6/metrics';
import { BASE_URL } from '../../lib/config.js';
import { userAt } from '../../lib/users.js';
import { integrityFailures, unexpectedSuccess } from '../../lib/metrics.js';

const MODE = __ENV.MODE || 'different';
const FROM = Number(__ENV.FROM || 901);
const TO = Number(__ENV.TO || 950);
const PER_USER = 5;

const bought = new Counter('purchase_success');
const rejected = new Counter('purchase_rejected');
const other = new Counter('purchase_other');

// 잔액 부족·이미 보유(409)는 기대한 응답
http.setResponseCallback(http.expectedStatuses({ min: 200, max: 299 }, 409));

export const options = {
  scenarios: {
    race: { executor: 'per-vu-iterations', vus: TO - FROM + 1, iterations: 1, maxDuration: '2m' },
  },
  thresholds: {
    purchase_other: ['count==0'],
    unexpected_success: ['count==0'],
    integrity_failures: ['count==0'],
    http_req_failed: ['rate==0'],
  },
  summaryTrendStats: ['avg', 'med', 'p(95)', 'p(99)', 'max'],
};

function auth(token) {
  return { headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` } };
}

export function setup() {
  // 100석이고 아직 안 산 아이템
  const u = userAt(FROM - 1);
  const store = http.get(`${BASE_URL}/api/store`, auth(u.token)).json('data');
  const items = store.items.filter((i) => i.price === 100).map((i) => i.itemId);
  if (items.length < PER_USER) throw new Error(`100석 아이템이 ${PER_USER}개보다 적음: ${items.length}`);
  return { items: items.slice(0, PER_USER), startAt: Date.now() + 5000 };
}

export default function (data) {
  const u = userAt(FROM - 1 + exec.vu.idInTest - 1);

  const before = http.get(`${BASE_URL}/api/store`, auth(u.token)).json('data.riceBalance');
  if (before !== 100) {
    // 이미 산 사용자 범위로 다시 돌린 경우 등. 측정이 안 된 것이므로 실패로 센다
    integrityFailures.add(1);
    console.warn(`${u.name} 잔액이 100이 아니라 ${before}라서 건너뜀`);
    return;
  }

  const wait = (data.startAt - Date.now()) / 1000;
  if (wait > 0) sleep(wait);

  const targets = MODE === 'same' ? Array(PER_USER).fill(data.items[0]) : data.items;
  const responses = http.batch(targets.map((itemId) => ['POST', `${BASE_URL}/api/items/${itemId}/purchases`, null,
    { ...auth(u.token), tags: { name: 'POST /api/items/{itemId}/purchases' } }]));

  let success = 0;
  for (const res of responses) {
    const c = res.status === 409 ? res.json('code') : null;
    if (res.status >= 200 && res.status < 300) {
      success++;
      bought.add(1);
    } else if (c === 'STORE_001' || c === 'STORE_003') {
      rejected.add(1);
    } else {
      other.add(1);
      console.warn(`예상 밖 응답 ${res.status} ${res.body}`);
    }
  }
  if (success > 1) unexpectedSuccess.add(success - 1);
  if (success === 0) integrityFailures.add(1);

  const after = http.get(`${BASE_URL}/api/store`, auth(u.token)).json('data.riceBalance');
  if (after !== 0) integrityFailures.add(1);
}
