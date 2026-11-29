// 쿼리 수 라운드: 한 API를 1명이 순서대로 N번 호출한다.
// 서버에 Hibernate 통계를 켠 상태에서 돌리고, 로그의 "executing N JDBC statements"를 요청 수로 나눈다.
// 통계 로그가 성능에 영향을 주므로 부하 라운드와 따로 돌린다. 방법은 README 참고.
//
//   k6 run -e TARGET=today -e USER_NO=5 loadtest/scenarios/baseline/query-count.js
import { get, ok } from '../../lib/request.js';
import { userAt } from '../../lib/users.js';

const N = Number(__ENV.N || 20);
const u = userAt(Number(__ENV.USER_NO || 1) - 1);

const TARGETS = {
  me: () => '/api/users/me',
  today: () => `/api/rooms/${u.roomId}/today`,
  vote: () => `/api/rooms/${u.roomId}/vote`,
  store: () => '/api/store',
  calendar: () => `/api/rooms/${u.roomId}/members/me/calendar`,
};

export const options = { vus: 1, iterations: N, summaryTrendStats: ['avg', 'p(95)'] };

export default function () {
  const path = TARGETS[__ENV.TARGET]();
  ok(get(path, u.token, __ENV.TARGET), __ENV.TARGET);
}
