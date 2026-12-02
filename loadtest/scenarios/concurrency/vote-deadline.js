// 투표 마감(15:00) 직전 몰림: 마감 전 WINDOW초 동안 초당 RATE건의 투표를 보내고,
// "마감 전에 보냈는데 거절된 투표"(VOTE_001)가 몇 건인지 센다. 초당 몇 건부터 거절이 생기는지 보는 용량 측정이다.
//
// 코드 기준 기대 동작 (VoteSubmitService.submit):
// - 방 행 락을 잡은 뒤에 현재 시각을 읽고, 마감(회차 날짜 다음 날 15:00)이 지났으면 VOTE_001
// - 그래서 마감 전에 보냈어도 줄을 서다 마감을 넘기면 거절된다. 5분마다 도는 마감 배치가 먼저 닫아도 거절된다
// - 방 4명이 모두 투표하면 그 자리에서 마감된다
//
// 실제 15:00을 기다리지 않으려면 측정용 이미지(시계 조작 패치)를 쓰고, 서버 시계를 옮겨 가짜 15:00을 만든다.
// DEADLINE_MS는 가짜 15:00이 되는 실제 순간(이 맥의 시계 기준 epoch ms)이다. 서버와 맥의 시각 차이를 보정해서 넣는다.
//
//   k6 run -e RATE=50 -e WINDOW=20 -e DEADLINE_MS=<epoch ms> loadtest/scenarios/concurrency/vote-deadline.js
//   준비: sql/setup/vote-deadline.sql, 확인: sql/assertions/vote-deadline.sql, 정리: sql/cleanup/vote-deadline.sql
import http from 'k6/http';
import { sleep } from 'k6';
import exec from 'k6/execution';
import { Counter } from 'k6/metrics';
import { BASE_URL } from '../../lib/config.js';
import { post, code } from '../../lib/request.js';
import { userAt, userCount } from '../../lib/users.js';

const RATE = Number(__ENV.RATE || 5);
const WINDOW = Number(__ENV.WINDOW || 20); // 마감 전 몇 초 동안 보낼지
const FROM = Number(__ENV.FROM || 1);
const DEADLINE_MS = Number(__ENV.DEADLINE_MS || 0);
const START_MS = DEADLINE_MS - WINDOW * 1000;
const NAME = 'POST /api/rounds/{roundId}/votes';

if (!DEADLINE_MS) throw new Error('DEADLINE_MS(가짜 15:00이 되는 실제 epoch ms)가 필요합니다.');
// 사용자가 모자라면 그 반복만 빠지고 결과가 통과해 버리므로 시작 전에 멈춘다. k6는 끝 지점에도 한 건을 더 보내서 +1.
const NEEDED = FROM - 1 + Math.ceil(RATE * WINDOW) + 1;
if (NEEDED > userCount()) {
  throw new Error(`사용자 ${NEEDED}명이 필요한데 users.json에는 ${userCount()}명입니다. RATE·WINDOW·FROM을 줄이세요.`);
}

const beforeOk = new Counter('vote_before_ok');
const beforeRejected = new Counter('vote_before_rejected'); // 마감 전에 보냈는데 VOTE_001
const afterOk = new Counter('vote_after_ok'); // 마감 뒤에 보냈는데 성공 (있으면 안 됨)
const afterRejected = new Counter('vote_after_rejected');
const other = new Counter('vote_other');

// VOTE_001(409)은 측정 대상이라 http 실패로 세지 않는다. 200은 준비 단계의 회차 조회
http.setResponseCallback(http.expectedStatuses(200, 201, 409));

export const options = {
  setupTimeout: '10m', // 시작 시각까지 setup에서 기다리므로 넉넉하게
  scenarios: {
    rush: {
      executor: 'constant-arrival-rate',
      rate: RATE,
      timeUnit: '1s',
      duration: `${WINDOW}s`,
      preAllocatedVUs: Math.max(10, RATE * 2),
      maxVUs: Math.max(50, RATE * 20),
    },
  },
  thresholds: {
    vote_other: ['count==0'],
    vote_after_ok: ['count==0'],
  },
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

function auth(token) {
  return { headers: { Authorization: `Bearer ${token}` } };
}

// 방마다 투표 중인 회차 ID를 읽어 두고, 시작 시각까지 기다린다.
export function setup() {
  const rooms = new Map();
  for (let i = FROM - 1; i < NEEDED; i++) {
    const u = userAt(i);
    if (!rooms.has(u.roomId)) rooms.set(u.roomId, u.token);
  }
  const entries = [...rooms.entries()];
  const rounds = {};
  for (let i = 0; i < entries.length; i += 50) {
    const part = entries.slice(i, i + 50);
    const res = http.batch(part.map(([roomId, token]) => ['GET', `${BASE_URL}/api/rooms/${roomId}/vote`, null, auth(token)]));
    res.forEach((r, j) => {
      const d = r.json('data');
      if (r.status !== 200 || d.status !== 'VOTING') {
        throw new Error(`방 ${part[j][0]}이 투표 중이 아님: ${r.status} ${r.body}`);
      }
      rounds[part[j][0]] = d.roundId;
    });
  }
  const wait = (START_MS - Date.now()) / 1000;
  if (wait < 1) throw new Error(`시작 시각이 이미 지났습니다 (${-wait.toFixed(1)}초 늦음). DEADLINE_MS를 다시 계산하세요.`);
  console.log(`방 ${entries.length}개 준비, ${wait.toFixed(1)}초 뒤 시작`);
  sleep(wait);
  return { rounds };
}

export default function (data) {
  const u = userAt(FROM - 1 + exec.scenario.iterationInTest);
  const sentAt = Date.now();
  const res = post(`/api/rounds/${data.rounds[u.roomId]}/votes`, { targetType: 'ALL_BOSAL' }, u.token, NAME);
  const before = sentAt < DEADLINE_MS;

  if (res.status === 201) {
    (before ? beforeOk : afterOk).add(1);
    return;
  }
  if (code(res) === 'VOTE_001') {
    (before ? beforeRejected : afterRejected).add(1);
    return;
  }
  other.add(1);
  console.warn(`${u.name} 예상 밖 응답 ${res.status} ${res.body}`);
}
