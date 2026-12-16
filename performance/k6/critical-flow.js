import http from 'k6/http';
import { check } from 'k6';
import { Rate, Trend } from 'k6/metrics';
import exec from 'k6/execution';
import { selectedProfile } from './config.js';

const BASE_URL = (__ENV.BASE_URL || 'http://localhost:3000').replace(/\/+$/, '');
const PASSWORD = __ENV.PERF_PASSWORD || 'performance-password';
const WORKER_COUNT = Number(__ENV.PERF_WORKER_COUNT || 50);
const FLOW_HUB_NAME = __ENV.PERF_HUB_NAME || 'performance-hub';
const FLOW_LOAD_KG = Number(__ENV.PERF_LOAD_KG || 30);
const FLOW_DISTANCE_KM = Number(__ENV.PERF_DISTANCE_KM || 20);
const FLOW_MIN_LOAD = Number(__ENV.PERF_MIN_LOAD || 30);
const FLOW_MIN_AUTONOMY = Number(__ENV.PERF_MIN_AUTONOMY || 20);

const profile = selectedProfile();
const flowDuration = new Trend('flow_duration', true);
const flowSuccess = new Rate('flow_success');

export const options = {
  scenarios: {
    critical_flow: profile.scenario,
  },
  thresholds: profile.thresholds,
  summaryTrendStats: ['avg', 'min', 'med', 'max', 'p(90)', 'p(95)', 'p(99)'],
};

let sessionReady = false;
let sessionCookie = null;

function workerUsername(index) {
  const workerNumber = (index % WORKER_COUNT) + 1;
  return `perf-worker-${String(workerNumber).padStart(2, '0')}@example.test`;
}

function parseJson(response) {
  try {
    return response.json();
  } catch (_error) {
    return null;
  }
}

function requestHeaders() {
  const headers = { 'Content-Type': 'application/json' };
  if (sessionCookie) {
    headers.Cookie = sessionCookie;
  }
  return headers;
}

function sessionCookieFrom(response) {
  const cookies = response.cookies && response.cookies.JSESSIONID;
  if (!Array.isArray(cookies) || cookies.length === 0 || !cookies[0].value) {
    return null;
  }
  return `JSESSIONID=${cookies[0].value}`;
}

function request(method, path, body, flow, operation, endpoint, expectedStatuses) {
  const response = http.request(method, `${BASE_URL}${path}`, body === undefined ? null : JSON.stringify(body), {
    headers: requestHeaders(),
    tags: { flow, operation, endpoint },
    timeout: '15s',
  });
  const statusOk = expectedStatuses.includes(response.status);
  check(response, {
    [`${flow} ${operation} returns ${expectedStatuses.join(' or ')}`]: () => statusOk,
  });
  return { response, ok: statusOk };
}

function login(flow) {
  const response = http.post(
    `${BASE_URL}/api/auth/login`,
    JSON.stringify({ username: workerUsername(exec.vu.idInTest - 1), password: PASSWORD }),
    {
      headers: { 'Content-Type': 'application/json' },
      tags: { flow, operation: 'login', endpoint: 'auth' },
      timeout: '15s',
    },
  );
  const cookie = sessionCookieFrom(response);
  const ok =
    response.status === 200 &&
    (parseJson(response) || {}).role === 'FIELD_WORKER' &&
    cookie !== null;
  check(response, {
    [`${flow} login returns 200 with FIELD_WORKER profile and session cookie`]: () => ok,
  });
  if (ok) {
    sessionCookie = cookie;
  }
  return ok;
}

function ensureSession(flow) {
  if (sessionReady) {
    return true;
  }
  sessionReady = login(flow);
  return sessionReady;
}

function listHubs(flow) {
  const result = request('GET', '/api/hubs', undefined, flow, 'hubs_list', 'read', [200]);
  if (!result.ok) {
    return null;
  }
  const hubs = parseJson(result.response);
  const hub = Array.isArray(hubs) ? hubs.find((candidate) => candidate.name === FLOW_HUB_NAME) : null;
  if (!hub) {
    check(result.response, { [`${flow} performance hub is listed`]: () => false });
    return null;
  }
  return hub;
}

function browseVehicles(flow, hubId) {
  const query = `?minLoad=${FLOW_MIN_LOAD}&minAutonomy=${FLOW_MIN_AUTONOMY}`;
  const result = request(
    'GET',
    `/api/hubs/${hubId}/vehicles${query}`,
    undefined,
    flow,
    'browse_vehicles',
    'read',
    [200],
  );
  if (!result.ok) {
    return false;
  }
  const vehicles = parseJson(result.response);
  const ok = Array.isArray(vehicles) && vehicles.length > 0;
  check(result.response, { [`${flow} browse returns available vehicles`]: () => ok });
  return ok;
}

function recommend(flow, hubId) {
  const result = request(
    'POST',
    '/api/recommendations',
    { hubId, loadKg: FLOW_LOAD_KG, distanceKm: FLOW_DISTANCE_KM },
    flow,
    'recommend',
    'read',
    [200],
  );
  if (!result.ok) {
    return false;
  }
  const recommendation = parseJson(result.response);
  const ok =
    recommendation !== null &&
    Array.isArray(recommendation.vehicles) &&
    recommendation.vehicles.length > 0;
  check(result.response, { [`${flow} recommendation returns at least one vehicle`]: () => ok });
  return ok;
}

function createImmediateReservation(flow, vehicleId) {
  const result = request(
    'POST',
    '/api/reservations/immediate',
    { vehicleId, durationMinutes: 15 },
    flow,
    'reserve_immediate',
    'write',
    [201],
  );
  if (!result.ok) {
    return null;
  }
  const reservation = parseJson(result.response);
  const ok =
    reservation !== null &&
    reservation.status === 'CONFIRMED' &&
    typeof reservation.id === 'number';
  check(result.response, { [`${flow} immediate reservation is confirmed`]: () => ok });
  return ok ? reservation : null;
}

function reservationCancelFlow(hubId, vehicleId) {
  const flow = 'reservation_cancel';
  const startedAt = Date.now();
  let ok = false;
  try {
    const hub = listHubs(flow);
    if (!hub) {
      return;
    }
    if (!browseVehicles(flow, hubId)) {
      return;
    }
    if (!recommend(flow, hubId)) {
      return;
    }
    const reservation = createImmediateReservation(flow, vehicleId);
    if (!reservation) {
      return;
    }
    const cancel = request(
      'POST',
      `/api/reservations/${reservation.id}/cancel`,
      undefined,
      flow,
      'cancel_reservation',
      'write',
      [200],
    );
    if (!cancel.ok) {
      return;
    }
    const cancelled = parseJson(cancel.response);
    ok = cancelled !== null && cancelled.status === 'CANCELLED';
    check(cancel.response, { [`${flow} cancellation returns CANCELLED`]: () => ok });
  } finally {
    flowDuration.add(Date.now() - startedAt, { flow });
    flowSuccess.add(ok, { flow });
  }
}

function tripLifecycleFlow(hubId, vehicleId) {
  const flow = 'trip_lifecycle';
  const startedAt = Date.now();
  let ok = false;
  try {
    const hub = listHubs(flow);
    if (!hub) {
      return;
    }
    if (!browseVehicles(flow, hubId)) {
      return;
    }
    if (!recommend(flow, hubId)) {
      return;
    }
    const reservation = createImmediateReservation(flow, vehicleId);
    if (!reservation) {
      return;
    }
    const start = request(
      'POST',
      '/api/trips',
      { reservationId: reservation.id },
      flow,
      'start_trip',
      'write',
      [201],
    );
    if (!start.ok) {
      return;
    }
    const trip = parseJson(start.response);
    if (!trip || typeof trip.id !== 'number' || trip.status !== 'ACTIVE') {
      check(start.response, { [`${flow} started trip is ACTIVE`]: () => false });
      return;
    }
    const end = request(
      'POST',
      `/api/trips/${trip.id}/end`,
      { hubId },
      flow,
      'end_trip',
      'write',
      [200],
    );
    if (!end.ok) {
      return;
    }
    const ended = parseJson(end.response);
    ok = ended !== null && ended.status === 'PAST' && typeof ended.endedAt === 'string';
    check(end.response, { [`${flow} ended trip is PAST with endedAt`]: () => ok });
  } finally {
    flowDuration.add(Date.now() - startedAt, { flow });
    flowSuccess.add(ok, { flow });
  }
}

export function setup() {
  const loginResponse = http.post(
    `${BASE_URL}/api/auth/login`,
    JSON.stringify({ username: workerUsername(0), password: PASSWORD }),
    {
      headers: { 'Content-Type': 'application/json' },
      tags: { setup: 'true' },
      timeout: '15s',
    },
  );
  if (loginResponse.status !== 200) {
    throw new Error(
      `Performance setup login failed with HTTP ${loginResponse.status}: ${loginResponse.body}`,
    );
  }
  const setupCookie = sessionCookieFrom(loginResponse);
  if (!setupCookie) {
    throw new Error('Performance setup login did not return a JSESSIONID cookie');
  }
  const setupHeaders = { Cookie: setupCookie };
  const hubsResponse = http.get(`${BASE_URL}/api/hubs`, { headers: setupHeaders, tags: { setup: 'true' } });
  if (hubsResponse.status !== 200) {
    throw new Error(`Performance setup could not list hubs: HTTP ${hubsResponse.status}`);
  }
  const hubs = hubsResponse.json();
  const hub = Array.isArray(hubs) ? hubs.find((candidate) => candidate.name === FLOW_HUB_NAME) : null;
  if (!hub) {
    throw new Error(`Performance hub "${FLOW_HUB_NAME}" was not found`);
  }
  const vehiclesResponse = http.get(
    `${BASE_URL}/api/hubs/${hub.id}/vehicles?minLoad=${FLOW_MIN_LOAD}&minAutonomy=${FLOW_MIN_AUTONOMY}`,
    { headers: setupHeaders, tags: { setup: 'true' } },
  );
  if (vehiclesResponse.status !== 200) {
    throw new Error(`Performance setup could not browse vehicles: HTTP ${vehiclesResponse.status}`);
  }
  const vehicles = vehiclesResponse.json();
  if (!Array.isArray(vehicles)) {
    throw new Error('Performance setup expected a vehicle array');
  }
  const requiredVehicles = profile.scenario.maxVUs * 2;
  if (vehicles.length < requiredVehicles) {
    throw new Error(
      `Performance setup found ${vehicles.length} available vehicles, but ${requiredVehicles} are required for ${profile.scenario.maxVUs} VUs`,
    );
  }
  if (WORKER_COUNT < profile.scenario.maxVUs) {
    throw new Error(
      `PERF_WORKER_COUNT=${WORKER_COUNT} must be at least maxVUs=${profile.scenario.maxVUs}`,
    );
  }
  return {
    profile: profile.name,
    hubId: hub.id,
    vehicles: vehicles.map((vehicle) => ({ id: vehicle.id, uniqueSerial: vehicle.uniqueSerial })),
  };
}

export default function criticalFlow(data) {
  const vuIndex = exec.vu.idInTest - 1;
  if (!ensureSession('critical_flow')) {
    flowSuccess.add(false, { flow: 'critical_flow' });
    return;
  }
  const vehicleA = data.vehicles[(vuIndex * 2) % data.vehicles.length];
  const vehicleB = data.vehicles[(vuIndex * 2 + 1) % data.vehicles.length];
  if (exec.vu.iterationInScenario % 2 === 0) {
    reservationCancelFlow(data.hubId, vehicleA.id);
  } else {
    tripLifecycleFlow(data.hubId, vehicleB.id);
  }
}
