// HTTP 요청 래퍼. 경로에 id가 들어가도 결과가 API별로 묶이도록 name 태그를 붙인다.
import http from 'k6/http';
import { check } from 'k6';
import { BASE_URL } from './config.js';

// tags: 결과를 더 나눠 볼 때 (예: { grp: 'rice_1000' })
function params(token, name, tags = {}, extra = {}) {
  const headers = { 'Content-Type': 'application/json' };
  if (token) headers.Authorization = `Bearer ${token}`;
  return { headers, tags: { name, ...tags }, ...extra };
}

export function get(path, token, name, tags) {
  return http.get(`${BASE_URL}${path}`, params(token, name || path, tags));
}

export function post(path, body, token, name, tags, extra) {
  return http.post(`${BASE_URL}${path}`, body === undefined ? null : JSON.stringify(body), params(token, name || path, tags, extra));
}

export function put(path, body, token, name) {
  return http.put(`${BASE_URL}${path}`, JSON.stringify(body), params(token, name || path));
}

export function data(res) {
  try {
    return res.json('data');
  } catch (e) {
    return null;
  }
}

export function code(res) {
  try {
    return res.json('code');
  } catch (e) {
    return null;
  }
}

export function ok(res, label, status = 200) {
  return check(res, { [`${label} ${status}`]: (r) => r.status === status });
}
