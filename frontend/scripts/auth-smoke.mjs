import assert from 'node:assert/strict';

const username = process.env.NETSCOPE_ADMIN_USERNAME;
const password = process.env.NETSCOPE_ADMIN_PASSWORD;
if (!username || !password) throw new Error('Set NETSCOPE_ADMIN_USERNAME and NETSCOPE_ADMIN_PASSWORD for the smoke test');

const targets = [
  { name: 'direct backend', base: 'http://127.0.0.1:8080', origin: 'http://localhost:5173', crossOrigin: true },
  { name: 'Vite proxy', base: 'http://localhost:5173', origin: 'http://localhost:5173', crossOrigin: false },
];

function cookieJar() {
  const cookies = new Map();
  return {
    header: () => [...cookies].map(([name, value]) => `${name}=${value}`).join('; '),
    absorb(response) {
      for (const setCookie of response.headers.getSetCookie()) {
        const pair = setCookie.split(';', 1)[0];
        const equals = pair.indexOf('=');
        if (equals > 0) cookies.set(pair.slice(0, equals), pair.slice(equals + 1));
      }
    },
    get(name) { return cookies.get(name); },
  };
}

async function fetchWithCookies(base, jar, path, { method = 'GET', body, csrf, origin } = {}) {
  const headers = new Headers({ Accept: 'application/json' });
  if (body !== undefined) headers.set('Content-Type', 'application/json');
  if (csrf) headers.set('X-XSRF-TOKEN', csrf);
  if (origin) headers.set('Origin', origin);
  if (jar.header()) headers.set('Cookie', jar.header());
  const response = await fetch(`${base}${path}`, {
    method,
    headers,
    credentials: 'include',
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  jar.absorb(response);
  return response;
}

async function waitForServer(base) {
  const deadline = Date.now() + 90_000;
  let lastError;
  while (Date.now() < deadline) {
    try {
      const response = await fetch(`${base}/actuator/health`);
      if (response.status === 200) return;
      lastError = new Error(`health returned ${response.status}`);
    } catch (error) { lastError = error; }
    await new Promise(resolve => setTimeout(resolve, 500));
  }
  throw new Error(`${base} did not become healthy: ${lastError}`);
}

async function loginAndCheck(target) {
  const { name, base, origin } = target;
  const jar = cookieJar();
  const csrfResponse = await fetchWithCookies(base, jar, '/api/auth/csrf', { origin });
  assert.equal(csrfResponse.status, 200, `${name}: CSRF initialization`);
  const csrfBody = await csrfResponse.json();
  const rawCookieToken = jar.get('XSRF-TOKEN');
  assert.ok(rawCookieToken, `${name}: readable CSRF cookie was not set`);

  if (target.crossOrigin) {
    const preflight = await fetch(`${base}/api/auth/login`, {
      method: 'OPTIONS',
      headers: {
        Origin: origin,
        'Access-Control-Request-Method': 'POST',
        'Access-Control-Request-Headers': `content-type,${csrfBody.headerName.toLowerCase()}`,
      },
    });
    assert.equal(preflight.status, 200, `${name}: credentialed CORS preflight`);
    assert.equal(preflight.headers.get('access-control-allow-origin'), origin);
    assert.equal(preflight.headers.get('access-control-allow-credentials'), 'true');
  }

  const login = await fetchWithCookies(base, jar, '/api/auth/login', {
    method: 'POST', origin, csrf: rawCookieToken, body: { username, password },
  });
  assert.equal(login.status, 200, `${name}: login response ${login.status}`);
  assert.equal((await login.json()).username, username, `${name}: login identity`);
  assert.ok(jar.get('JSESSIONID'), `${name}: session cookie was not retained`);

  const me = await fetchWithCookies(base, jar, '/api/auth/me', { origin });
  assert.equal(me.status, 200, `${name}: authenticated /me`);
  assert.equal((await me.json()).username, username, `${name}: /me identity`);

  const invalidJar = cookieJar();
  const invalidCsrf = await fetchWithCookies(base, invalidJar, '/api/auth/csrf', { origin });
  assert.equal(invalidCsrf.status, 200, `${name}: invalid-credentials CSRF setup`);
  const invalid = await fetchWithCookies(base, invalidJar, '/api/auth/login', {
    method: 'POST', origin, csrf: invalidJar.get('XSRF-TOKEN'), body: { username, password: 'not-the-test-password' },
  });
  assert.equal(invalid.status, 401, `${name}: invalid credentials status`);
  assert.equal((await invalid.json()).error, 'Invalid username or password');

  const noCsrfJar = cookieJar();
  await fetchWithCookies(base, noCsrfJar, '/api/auth/csrf', { origin });
  const missingCsrf = await fetchWithCookies(base, noCsrfJar, '/api/auth/login', {
    method: 'POST', origin, body: { username, password },
  });
  assert.notEqual(missingCsrf.status, 200, `${name}: missing CSRF token must be rejected`);

  const anonymous = await fetch(`${base}/api/dashboard/summary`);
  assert.equal(anonymous.status, 401, `${name}: protected API must reject anonymous requests`);
  console.log(`${name}: csrf=200 login=200 me=200 invalid=401 missing-csrf=${missingCsrf.status} anonymous=401`);
}

for (const target of targets) await waitForServer(target.base);
for (const target of targets) await loginAndCheck(target);
