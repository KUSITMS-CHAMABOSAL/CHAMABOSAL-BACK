// 부하테스트 사용자와 방을 API로 만든다. 결과는 data/users.json에 저장한다.
//
//   k6 run -e TEST_TOKEN_KEY=... -e USERS=1000 loadtest/scripts/prepare.js
//
// - 사용자: 테스트 토큰 API로 발급 (`test-lt00001` ...). 없으면 서버가 만든다
// - 방: 4명씩 한 방. 1번이 방을 만들고 초대 토큰으로 나머지 3명이 들어온다
// - 다시 실행해도 된다. 이미 들어간 방이 있으면 그대로 쓴다
// - 토큰은 24시간 유효하다. 지나면 다시 실행한다
import http from 'k6/http';
import { BASE_URL, TEST_TOKEN_KEY, userName } from '../lib/config.js';

const USERS = Number(__ENV.USERS || 1000);
const CHUNK = 25;

export const options = {
  vus: 1,
  iterations: 1,
  setupTimeout: '15m',
  // 준비 단계는 측정하지 않는다
  summaryTrendStats: ['avg', 'p(95)'],
};

function json(token) {
  const headers = { 'Content-Type': 'application/json' };
  if (token) headers.Authorization = `Bearer ${token}`;
  return { headers };
}

function body(res, label) {
  if (res.status < 200 || res.status >= 300) {
    throw new Error(`${label} 실패: ${res.status} ${res.body}`);
  }
  return res.json('data');
}

function batch(requests, label) {
  return http.batch(requests).map((res) => body(res, label));
}

function chunks(list, size) {
  const out = [];
  for (let i = 0; i < list.length; i += size) out.push(list.slice(i, i + size));
  return out;
}

export function setup() {
  if (!TEST_TOKEN_KEY) throw new Error('TEST_TOKEN_KEY가 필요합니다.');
  if (USERS % 4 !== 0) throw new Error('USERS는 4의 배수여야 합니다.');

  const users = [];
  for (let no = 1; no <= USERS; no++) users.push({ no, name: userName(no) });

  // 1. 토큰
  for (const part of chunks(users, 50)) {
    const tokens = batch(part.map((u) => ['POST', `${BASE_URL}/api/auth/test-token`,
      JSON.stringify({ testUser: u.name }),
      { headers: { 'Content-Type': 'application/json', 'X-Test-Token-Key': TEST_TOKEN_KEY } }]), 'test-token');
    part.forEach((u, i) => { u.token = tokens[i].accessToken; });
  }

  // 2. 방: 4명씩
  const rooms = chunks(users, 4);
  for (const group of chunks(rooms, CHUNK)) {
    const owners = group.map((members) => members[0]);
    const ownerMe = batch(owners.map((o) => ['GET', `${BASE_URL}/api/users/me`, null, json(o.token)]), 'me');
    owners.forEach((o, i) => { o.roomId = ownerMe[i].rooms.length ? ownerMe[i].rooms[0].roomId : null; });

    const needRoom = owners.filter((o) => !o.roomId);
    if (needRoom.length) {
      const colors = batch(needRoom.map((o) => ['GET', `${BASE_URL}/api/rooms/new-color`, null, json(o.token)]), 'new-color');
      const created = batch(needRoom.map((o, i) => ['POST', `${BASE_URL}/api/rooms`, JSON.stringify({
        name: `lt room ${o.no}`,
        goal: 'ETC',
        memberLimit: 4,
        potGoalAmount: 300,
        nickname: `u${o.no}`,
        color: colors[i].color,
      }), json(o.token)]), 'create-room');
      needRoom.forEach((o, i) => { o.roomId = created[i].roomId; });
    }

    const invites = batch(owners.map((o) => ['POST', `${BASE_URL}/api/rooms/${o.roomId}/members/me/invite-token`, null, json(o.token)]), 'invite-token');

    const joiners = [];
    group.forEach((members, i) => {
      members.slice(1).forEach((m) => joiners.push({ m, roomId: owners[i].roomId, token: invites[i].inviteToken }));
    });
    const joinerMe = batch(joiners.map((j) => ['GET', `${BASE_URL}/api/users/me`, null, json(j.m.token)]), 'me');
    const toJoin = joiners.filter((j, i) => !joinerMe[i].rooms.some((r) => r.roomId === j.roomId));
    if (toJoin.length) {
      batch(toJoin.map((j) => ['POST', `${BASE_URL}/api/invites/${j.token}/join`,
        JSON.stringify({ nickname: `u${j.m.no}` }), json(j.m.token)]), 'join');
    }
    joiners.forEach((j) => { j.m.roomId = j.roomId; });
  }

  return users.map((u) => ({ no: u.no, name: u.name, token: u.token, roomId: u.roomId }));
}

export default function () {}

// setup이 실패해도 handleSummary는 실행된다. 그때는 기존 users.json을 덮어쓰지 않는다.
export function handleSummary(data) {
  const users = data.setup_data;
  if (!Array.isArray(users) || users.length === 0) {
    return { stdout: '준비 실패: 기존 loadtest/data/users.json을 그대로 둡니다.\n' };
  }
  const rooms = new Set(users.map((u) => u.roomId)).size;
  return {
    'loadtest/data/users.json': JSON.stringify(users),
    stdout: `사용자 ${users.length}명, 방 ${rooms}개 → loadtest/data/users.json\n`,
  };
}
