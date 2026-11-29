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

export function userAt(index) {
  return users[index % users.length];
}
