// 시나리오 3·4: 기록이 쌓일수록 느려지는지
//
// 곳간은 잔액을 저장하지 않고 장부(rice_histories) 합계로 구하고,
// 캘린더는 연속 인증을 구하려고 그 사용자의 인증 날짜를 전부 읽는다.
// seed/history.sql의 그룹을 번갈아 호출해 그룹별 p95를 비교한다.
//
//   k6 run -e K6_PROFILE=smoke loadtest/scenarios/growth/ledger-calendar.js
//   k6 run -e K6_PROFILE=load  loadtest/scenarios/growth/ledger-calendar.js
import { sleep } from 'k6';
import { vuScenario } from '../../lib/profiles.js';
import { get, ok } from '../../lib/request.js';
import { userAt } from '../../lib/users.js';

const STORE = 'GET /api/store';
const CALENDAR = 'GET /api/rooms/{roomId}/members/me/calendar';

// 사용자 번호 범위 (seed/history.sql과 같음)
const STORE_GROUPS = [
  { grp: 'rice_100', from: 121, to: 1000 },
  { grp: 'rice_1000', from: 41, to: 80 },
  { grp: 'rice_10000', from: 81, to: 120 },
];
const CALENDAR_GROUPS = [
  { grp: 'cert_30d', from: 121, to: 1000 },
  { grp: 'cert_365d', from: 1, to: 40 },
];

const thresholds = { http_req_failed: ['rate<0.01'] };
for (const g of STORE_GROUPS) thresholds[`http_req_duration{name:${STORE},grp:${g.grp}}`] = ['p(95)<200'];
for (const g of CALENDAR_GROUPS) thresholds[`http_req_duration{name:${CALENDAR},grp:${g.grp}}`] = ['p(95)<200'];

export const options = {
  scenarios: { growth: vuScenario('smoke') },
  summaryTrendStats: ['avg', 'med', 'p(95)', 'p(99)', 'max'],
  thresholds,
};

const THINK = Number(__ENV.THINK || 0.5);

function pick(g) {
  // users.json은 번호 순서라 index = 번호 - 1
  return userAt(g.from - 1 + Math.floor(Math.random() * (g.to - g.from + 1)));
}

export default function () {
  for (const g of STORE_GROUPS) {
    const u = pick(g);
    ok(get('/api/store', u.token, STORE, { grp: g.grp }), `store ${g.grp}`);
    if (THINK > 0) sleep(THINK);
  }
  for (const g of CALENDAR_GROUPS) {
    const u = pick(g);
    ok(get(`/api/rooms/${u.roomId}/members/me/calendar`, u.token, CALENDAR, { grp: g.grp }), `calendar ${g.grp}`);
    if (THINK > 0) sleep(THINK);
  }
}
