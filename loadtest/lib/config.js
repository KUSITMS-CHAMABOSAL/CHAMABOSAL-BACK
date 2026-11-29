// 대상 서버와 공통 값. 실행할 때 -e 로 바꾼다.
export const BASE_URL = (__ENV.BASE_URL || 'https://api-k8s.chamabosal.com').replace(/\/$/, '');

// 테스트 토큰 발급 키 (서버 AUTH_TEST_TOKEN_KEY). 준비 스크립트에서만 쓴다.
export const TEST_TOKEN_KEY = __ENV.TEST_TOKEN_KEY || '';

// 부하테스트 사용자 접두어. 테스트 토큰 사용자 키는 `test-<접두어><번호>`가 된다.
export const USER_PREFIX = 'lt';

export function userName(no) {
  return `${USER_PREFIX}${String(no).padStart(5, '0')}`;
}
