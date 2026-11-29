import { Counter } from 'k6/metrics';

// 성공해야 하는데 실패한 요청 (동시성 시나리오)
export const integrityFailures = new Counter('integrity_failures');

// 실패해야 하는데 성공한 요청 (예: 정원 초과 입장, 잔액 초과 구매)
export const unexpectedSuccess = new Counter('unexpected_success');
