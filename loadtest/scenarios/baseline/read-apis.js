// 시나리오 1·7: 주요 조회 API 기준선과 최대 동시 사용자
//
// 홈에 들어온 사용자 흐름: 내 정보 → 오늘 탭 → 투표 탭, 가끔 곳간·캘린더
//   k6 run -e K6_PROFILE=smoke loadtest/scenarios/baseline/read-apis.js   # 기준선 (5명)
//   k6 run -e K6_PROFILE=load  loadtest/scenarios/baseline/read-apis.js   # 가정 피크 100명
//   k6 run -e K6_PROFILE=stress loadtest/scenarios/baseline/read-apis.js  # 500 → 5,000명
//   k6 run -e K6_PROFILE=spike loadtest/scenarios/baseline/read-apis.js   # 결과 발표 시각 몰림
import { sleep } from 'k6';
import { vuScenario } from '../../lib/profiles.js';
import { get, ok } from '../../lib/request.js';
import { myUser } from '../../lib/users.js';

const THINK = Number(__ENV.THINK || 1); // 요청 사이 쉬는 시간(초). 0이면 쉬지 않음

export const options = {
  scenarios: { read: vuScenario('smoke') },
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
  thresholds: {
    http_req_failed: ['rate<0.01'],
    'http_req_duration{name:GET /api/users/me}': ['p(95)<200'],
    'http_req_duration{name:GET /api/rooms/{roomId}/today}': ['p(95)<200'],
    'http_req_duration{name:GET /api/rooms/{roomId}/vote}': ['p(95)<200'],
    'http_req_duration{name:GET /api/store}': ['p(95)<200'],
    'http_req_duration{name:GET /api/rooms/{roomId}/members/me/calendar}': ['p(95)<200'],
  },
};

function pause() {
  if (THINK > 0) sleep(THINK * (0.5 + Math.random()));
}

export default function () {
  const u = myUser();

  ok(get('/api/users/me', u.token, 'GET /api/users/me'), 'me');
  pause();
  ok(get(`/api/rooms/${u.roomId}/today`, u.token, 'GET /api/rooms/{roomId}/today'), 'today');
  pause();
  ok(get(`/api/rooms/${u.roomId}/vote`, u.token, 'GET /api/rooms/{roomId}/vote'), 'vote');
  pause();

  // 곳간·캘린더는 홈보다 덜 연다
  if (Math.random() < 0.3) {
    ok(get('/api/store', u.token, 'GET /api/store'), 'store');
    pause();
  }
  if (Math.random() < 0.3) {
    ok(get(`/api/rooms/${u.roomId}/members/me/calendar`, u.token, 'GET /api/rooms/{roomId}/members/me/calendar'), 'calendar');
    pause();
  }
}
