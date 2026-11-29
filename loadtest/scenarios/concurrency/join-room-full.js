// 시나리오 5: 동시 입장에서 정원(4명)이 지켜지는지
//
// 3명인 방을 ROOMS개 만들고, 방마다 새 사용자 CONTENDERS명이 같은 순간에 입장한다.
// 기대: 방마다 정확히 1명만 입장(201), 나머지는 ROOM_003(409). 5xx 0건.
//
//   k6 run -e TEST_TOKEN_KEY=... -e ROOMS=10 -e CONTENDERS=20 loadtest/scenarios/concurrency/join-room-full.js
//   → 끝나고 sql/assertions/concurrency.sql로 정원 초과가 없는지 확인
//
// 실행마다 새 사용자를 쓴다 (RUN 접두어). 같은 RUN으로 다시 돌리면 이미 들어간 사람이 있어 결과가 달라진다.
import http from 'k6/http';
import { sleep } from 'k6';
import exec from 'k6/execution';
import { Counter } from 'k6/metrics';
import { BASE_URL, TEST_TOKEN_KEY } from '../../lib/config.js';
import { post, code } from '../../lib/request.js';
import { integrityFailures, unexpectedSuccess } from '../../lib/metrics.js';

const ROOMS = Number(__ENV.ROOMS || 10);
const CONTENDERS = Number(__ENV.CONTENDERS || 20);
const RUN = __ENV.RUN || Math.random().toString(36).slice(2, 4);

const joined = new Counter('join_success');
const full = new Counter('join_room_full');
const other = new Counter('join_other');

// 정원 초과(409)는 기대한 응답이라 실패로 세지 않는다
http.setResponseCallback(http.expectedStatuses({ min: 200, max: 299 }, 409));

export const options = {
  setupTimeout: '5m',
  scenarios: {
    join: { executor: 'per-vu-iterations', vus: ROOMS * CONTENDERS, iterations: 1, maxDuration: '2m' },
  },
  thresholds: {
    join_success: [`count==${ROOMS}`],
    join_other: ['count==0'],
    unexpected_success: ['count==0'],
    integrity_failures: ['count==0'],
    http_req_failed: ['rate==0'],
  },
  summaryTrendStats: ['avg', 'med', 'p(95)', 'p(99)', 'max'],
};

// testUser는 영문 소문자·숫자 8자 이내: c + RUN(2) + 방(2) + 번호(2)
function name(room, idx) {
  return `c${RUN}${String(room).padStart(2, '0')}${String(idx).padStart(2, '0')}`;
}

function tokens(names) {
  return http.batch(names.map((n) => ['POST', `${BASE_URL}/api/auth/test-token`, JSON.stringify({ testUser: n }),
    { headers: { 'Content-Type': 'application/json', 'X-Test-Token-Key': TEST_TOKEN_KEY } }]))
    .map((r) => r.json('data.accessToken'));
}

function auth(token) {
  return { headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` } };
}

export function setup() {
  if (!TEST_TOKEN_KEY) throw new Error('TEST_TOKEN_KEY가 필요합니다.');
  const rooms = [];
  for (let r = 0; r < ROOMS; r++) {
    // 0: 방장, 1~2: 미리 들어간 멤버, 10~: 동시에 들어올 사람
    const [owner, m1, m2] = tokens([name(r, 0), name(r, 1), name(r, 2)]);
    const color = http.get(`${BASE_URL}/api/rooms/new-color`, auth(owner)).json('data.color');
    const roomId = http.post(`${BASE_URL}/api/rooms`, JSON.stringify({
      name: `lt join ${RUN}${r}`, goal: 'ETC', memberLimit: 4, potGoalAmount: 300, nickname: 'owner', color,
    }), auth(owner)).json('data.roomId');
    const invite = http.post(`${BASE_URL}/api/rooms/${roomId}/members/me/invite-token`, null, auth(owner)).json('data.inviteToken');
    for (const t of [m1, m2]) {
      const res = http.post(`${BASE_URL}/api/invites/${invite}/join`, JSON.stringify({ nickname: 'pre' }), auth(t));
      if (res.status !== 201) throw new Error(`미리 입장 실패 ${res.status} ${res.body}`);
    }
    const contenders = [];
    for (let i = 0; i < CONTENDERS; i += 50) {
      const names = [];
      for (let j = i; j < Math.min(i + 50, CONTENDERS); j++) names.push(name(r, 10 + j));
      contenders.push(...tokens(names));
    }
    rooms.push({ roomId, invite, contenders });
  }
  // 모든 VU가 같은 순간에 보내도록 시작 시각을 맞춘다
  return { rooms, startAt: Date.now() + 5000, run: RUN };
}

export default function (data) {
  const i = exec.vu.idInTest - 1;
  const room = data.rooms[Math.floor(i / CONTENDERS)];
  const token = room.contenders[i % CONTENDERS];

  const wait = (data.startAt - Date.now()) / 1000;
  if (wait > 0) sleep(wait);

  const res = post(`/api/invites/${room.invite}/join`, { nickname: 'racer' }, token, 'POST /api/invites/{token}/join');
  if (res.status === 201) {
    joined.add(1);
  } else if (res.status === 409 && code(res) === 'ROOM_003') {
    full.add(1);
  } else {
    other.add(1);
    console.warn(`예상 밖 응답 ${res.status} ${res.body}`);
  }
}

// 방마다 정확히 4명인지는 SQL(sql/assertions/concurrency.sql)로 확인한다
export function teardown(data) {
  console.log(`RUN=${data.run} 방 ${data.rooms.length}개 roomId=${data.rooms.map((r) => r.roomId).join(',')}`);
}
