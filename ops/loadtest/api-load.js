// Optional Phase 3 k6 load test.
// Usage (after starting the stack and registering a test account):
//   k6 run -e BASE_URL=http://localhost:3000 -e EMAIL=load@example.com -e PASSWORD=StrongPassphrase!1 ops/loadtest/api-load.js
import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  stages: [
    { duration: '20s', target: 5 },
    { duration: '40s', target: 20 },
    { duration: '20s', target: 0 },
  ],
  thresholds: {
    http_req_duration: ['p(95)<500'],
    http_req_failed: ['rate<0.01'],
  },
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:3000';

export function setup() {
  const jar = http.cookieJar();
  http.get(`${BASE_URL}/api/v1/auth/csrf`);
  const cookies = jar.cookiesForURL(BASE_URL);
  const xsrf = (cookies['XSRF-TOKEN'] || [])[0] || '';

  const loginRes = http.post(
    `${BASE_URL}/api/v1/auth/login`,
    JSON.stringify({ email: __ENV.EMAIL, password: __ENV.PASSWORD }),
    {
      headers: {
        'Content-Type': 'application/json',
        'X-XSRF-TOKEN': xsrf,
      },
    },
  );
  const authCookies = jar.cookiesForURL(BASE_URL);
  const cookieHeader = Object.entries(authCookies)
    .map(([name, values]) => `${name}=${values[0]}`)
    .join('; ');
  check(loginRes, { 'setup login ok': (r) => r.status === 200 });
  return { xsrf, cookieHeader };
}

export default function (data) {
  const health = http.get(`${BASE_URL}/healthz`);
  check(health, { 'healthz 200': (r) => r.status === 200 });

  const params = data && data.cookieHeader ? { headers: { Cookie: data.cookieHeader } } : {};
  const qRes = http.get(`${BASE_URL}/api/v1/questions?page=0&size=12`, params);
  check(qRes, { 'questions 200': (r) => r.status === 200 });

  sleep(0.5);
}
