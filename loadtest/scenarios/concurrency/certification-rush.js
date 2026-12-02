// 인증 몰림: 초당 RATE건의 인증 등록을 DURATION 동안 보낸다. 요청마다 다른 사용자가 한 번씩 인증한다.
//
// 코드 기준 기대 동작 (CertificationService.create):
// - 방 행 락 안에서 회차 생성 → 인증 저장 → 공양미 10석 → 한 솥 10석 → 마지막 인증이면 투표 시작
// - 성공은 201, riceEarned 10, potEarned 10 (방 인원 2명 이상)
// - 방마다 4명이 모두 인증하면 그중 정확히 1건만 isVoteStarted=true
// - CERT_001(이미 인증)·CERT_006(인증 시간 아님)은 깨끗한 상태에서 돌리면 0건이어야 한다
//
// 사용자는 FROM번부터 번호 순서로 쓴다. 같은 방 4명이 연달아 오므로 방 락이 가장 붐비는 쪽이다.
// 필요한 사용자 수 = RATE × DURATION(초). users.json보다 많으면 멈춘다.
//
//   k6 run loadtest/scenarios/concurrency/certification-rush.js                        # 리허설: 초당 5건 × 4초 = 20명
//   k6 run -e RATE=100 -e DURATION=10s loadtest/scenarios/concurrency/certification-rush.js
//   → 끝나고 sql/assertions/certification-rush.sql, 다시 돌리기 전에 sql/cleanup/certification-rush.sql
//
// 사진은 보내지 않는다 (S3 비용 없음).
import exec from 'k6/execution';
import { Counter } from 'k6/metrics';
import { post, code } from '../../lib/request.js';
import { userAt, userCount } from '../../lib/users.js';
import { integrityFailures } from '../../lib/metrics.js';

const RATE = Number(__ENV.RATE || 5);
const DURATION = __ENV.DURATION || '4s';
const FROM = Number(__ENV.FROM || 1);
const NAME = 'POST /api/rooms/{roomId}/certifications';

// 사용자가 모자라면 그 반복만 예외로 빠지고 나머지는 통과해 버린다. 덜 보낸 결과가 목표 부하로 읽히지 않게 시작 전에 멈춘다.
// k6는 끝 지점에도 한 건을 더 보내서 +1.
function seconds(duration) {
  const units = { ms: 0.001, s: 1, m: 60, h: 3600 };
  let total = 0;
  for (const [, n, unit] of duration.matchAll(/(\d+(?:\.\d+)?)(ms|h|m|s)/g)) total += Number(n) * units[unit];
  if (total <= 0) throw new Error(`DURATION을 읽을 수 없습니다: ${duration}`);
  return total;
}
const NEEDED = FROM - 1 + Math.ceil(RATE * seconds(DURATION)) + 1;
if (NEEDED > userCount()) {
  throw new Error(`사용자 ${NEEDED}명이 필요한데 users.json에는 ${userCount()}명입니다. prepare.js의 USERS를 늘리거나 RATE·DURATION·FROM을 줄이세요.`);
}

const certified = new Counter('cert_success');
const already = new Counter('cert_already'); // CERT_001
const notOpen = new Counter('cert_not_open'); // CERT_006
const other = new Counter('cert_other');
const voteStarted = new Counter('vote_started');

export const options = {
  scenarios: {
    rush: {
      executor: 'constant-arrival-rate', // 응답이 느려져도 초당 RATE건을 계속 보낸다
      rate: RATE,
      timeUnit: '1s',
      duration: DURATION,
      preAllocatedVUs: Math.max(10, RATE * 2),
      maxVUs: Math.max(50, RATE * 10),
    },
  },
  thresholds: {
    [`http_req_duration{name:${NAME}}`]: ['p(95)<200'],
    http_req_failed: ['rate<0.01'], // 409도 실패로 센다. 깨끗한 상태면 0이어야 한다
    cert_other: ['count==0'],
    integrity_failures: ['count==0'],
  },
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

export default function () {
  const u = userAt(FROM - 1 + exec.scenario.iterationInTest);

  const failed = u.no % 5 === 0; // 다섯 명 중 한 명은 못 참았어요
  const res = post(`/api/rooms/${u.roomId}/certifications`, {
    result: failed ? 'FAILED' : 'ENDURED',
    memo: failed ? 'lt 치킨' : 'lt 참았다',
    spentAmount: failed ? 23000 : null,
  }, u.token, NAME);

  if (res.status === 201) {
    certified.add(1);
    const d = res.json('data');
    if (d.riceEarned !== 10 || d.potEarned !== 10) {
      integrityFailures.add(1);
      console.warn(`${u.name} 적립이 10석이 아님: rice=${d.riceEarned} pot=${d.potEarned}`);
    }
    if (d.isVoteStarted) voteStarted.add(1);
    return;
  }
  const c = code(res);
  if (c === 'CERT_001') already.add(1);
  else if (c === 'CERT_006') notOpen.add(1);
  else {
    other.add(1);
    console.warn(`${u.name} 예상 밖 응답 ${res.status} ${res.body}`);
  }
}
