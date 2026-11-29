// scripts/prepare.js가 만든 사용자 목록을 VU끼리 공유한다 (VU마다 복사하지 않음).
import { SharedArray } from 'k6/data';
import exec from 'k6/execution';

const users = new SharedArray('users', () => JSON.parse(open('../data/users.json')));

export function userCount() {
  return users.length;
}

// VU마다 고정된 사용자. VU가 사용자 수보다 많으면 돌아가며 나눠 쓴다.
export function myUser() {
  return users[(exec.vu.idInTest - 1) % users.length];
}

// 번호로 고를 때는 돌려쓰지 않는다. 준비한 사용자보다 큰 번호면 그룹 비교가 틀어지므로 멈춘다.
export function userAt(index) {
  if (!Number.isInteger(index) || index < 0 || index >= users.length) {
    throw new Error(`사용자 index ${index}가 범위(0~${users.length - 1}) 밖입니다. prepare.js의 USERS를 늘려 다시 준비하세요.`);
  }
  return users[index];
}
