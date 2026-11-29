// 부하 프로필. K6_PROFILE 환경 변수로 고른다.
// 기준 규모: DAU 1,000명, 피크 동시 100명 (DAU 10%).
const VU_PROFILES = {
  smoke: [
    { duration: '30s', target: 5 },
    { duration: '30s', target: 5 },
  ],
  // 가정한 피크
  load: [
    { duration: '30s', target: 100 },
    { duration: '3m', target: 100 },
    { duration: '30s', target: 0 },
  ],
  // 가정의 5·10·20·50배. 단계마다 2분 유지
  stress: [
    { duration: '1m', target: 500 },
    { duration: '2m', target: 500 },
    { duration: '1m', target: 1000 },
    { duration: '2m', target: 1000 },
    { duration: '1m', target: 2000 },
    { duration: '2m', target: 2000 },
    { duration: '1m', target: 5000 },
    { duration: '2m', target: 5000 },
    { duration: '1m', target: 0 },
  ],
  // 합격선(p95 200ms)을 지키는 최대 동시 사용자 찾기. 100명 단위로 2분씩
  steps: [
    { duration: '30s', target: 100 },
    { duration: '2m', target: 100 },
    { duration: '30s', target: 200 },
    { duration: '2m', target: 200 },
    { duration: '30s', target: 300 },
    { duration: '2m', target: 300 },
    { duration: '30s', target: 400 },
    { duration: '2m', target: 400 },
    { duration: '30s', target: 500 },
    { duration: '2m', target: 500 },
    { duration: '30s', target: 0 },
  ],
  // 결과 발표 시각처럼 짧은 시간에 몰림
  spike: [
    { duration: '30s', target: 50 },
    { duration: '10s', target: 1000 },
    { duration: '1m', target: 1000 },
    { duration: '10s', target: 50 },
    { duration: '1m', target: 50 },
  ],
};

export function vuScenario(defaultProfile = 'smoke') {
  const name = __ENV.K6_PROFILE || defaultProfile;
  const stages = VU_PROFILES[name];
  if (!stages) throw new Error(`없는 프로필: ${name}`);
  return { executor: 'ramping-vus', startVUs: 0, stages, gracefulRampDown: '30s' };
}

// 초당 요청 수를 고정해 처리량 한계를 본다. RATE_STEPS=100,500,1000,2000
export function rateScenario() {
  const steps = (__ENV.RATE_STEPS || '100,500,1000,2000').split(',').map(Number);
  const stages = [];
  for (const rate of steps) {
    stages.push({ duration: '30s', target: rate });
    stages.push({ duration: '2m', target: rate });
  }
  return {
    executor: 'ramping-arrival-rate',
    startRate: 10,
    timeUnit: '1s',
    preAllocatedVUs: Number(__ENV.PRE_VUS || 500),
    maxVUs: Number(__ENV.MAX_VUS || 5000),
    stages,
  };
}
