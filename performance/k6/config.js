export const PROFILES = {
  preview: {
    scenario: {
      executor: 'constant-arrival-rate',
      rate: 5,
      timeUnit: '1s',
      duration: '20s',
      preAllocatedVUs: 10,
      maxVUs: 20,
    },
    thresholds: {
      'http_req_failed': ['rate<0.02'],
      'checks': ['rate>0.98'],
      'http_req_duration{endpoint:auth}': ['p(95)<2000'],
      'http_req_duration{endpoint:read}': ['p(95)<750'],
      'http_req_duration{endpoint:write}': ['p(95)<1200'],
      'flow_duration{flow:reservation_cancel}': ['p(95)<2000'],
      'flow_duration{flow:trip_lifecycle}': ['p(95)<2500'],
      'flow_success': ['rate>0.98'],
      'iterations': ['rate>=4.5'],
    },
  },
  real: {
    scenario: {
      executor: 'constant-arrival-rate',
      rate: 10,
      timeUnit: '1s',
      duration: '2m',
      preAllocatedVUs: 20,
      maxVUs: 40,
    },
    thresholds: {
      'http_req_failed': ['rate<0.01'],
      'checks': ['rate>0.99'],
      'http_req_duration{endpoint:auth}': ['p(95)<1500'],
      'http_req_duration{endpoint:read}': ['p(95)<300', 'p(99)<800'],
      'http_req_duration{endpoint:write}': ['p(95)<600', 'p(99)<1500'],
      'flow_duration{flow:reservation_cancel}': ['p(95)<1200', 'p(99)<2500'],
      'flow_duration{flow:trip_lifecycle}': ['p(95)<1600', 'p(99)<3000'],
      'flow_success': ['rate>0.99'],
      'iterations': ['rate>=9.5'],
    },
  },
  stress: {
    scenario: {
      executor: 'ramping-arrival-rate',
      startRate: 10,
      timeUnit: '1s',
      stages: [
        { target: 10, duration: '2m' },
        { target: 20, duration: '2m' },
        { target: 30, duration: '2m' },
        { target: 40, duration: '2m' },
      ],
      preAllocatedVUs: 20,
      maxVUs: 50,
    },
    thresholds: {
      'http_req_failed': ['rate<0.01'],
      'checks': ['rate>0.99'],
      'http_req_duration{endpoint:auth}': ['p(95)<1500'],
      'http_req_duration{endpoint:read}': ['p(95)<300', 'p(99)<800'],
      'http_req_duration{endpoint:write}': ['p(95)<600', 'p(99)<1500'],
      'flow_duration{flow:reservation_cancel}': ['p(95)<1200', 'p(99)<2500'],
      'flow_duration{flow:trip_lifecycle}': ['p(95)<1600', 'p(99)<3000'],
      'flow_success': ['rate>0.99'],
      'dropped_iterations': ['count<1'],
    },
  },
  soak: {
    scenario: {
      executor: 'constant-arrival-rate',
      rate: 10,
      timeUnit: '1s',
      duration: '30m',
      preAllocatedVUs: 20,
      maxVUs: 40,
    },
    thresholds: {
      'http_req_failed': ['rate<0.01'],
      'checks': ['rate>0.99'],
      'http_req_duration{endpoint:auth}': ['p(95)<1500'],
      'http_req_duration{endpoint:read}': ['p(95)<300', 'p(99)<800'],
      'http_req_duration{endpoint:write}': ['p(95)<600', 'p(99)<1500'],
      'flow_duration{flow:reservation_cancel}': ['p(95)<1200', 'p(99)<2500'],
      'flow_duration{flow:trip_lifecycle}': ['p(95)<1600', 'p(99)<3000'],
      'flow_success': ['rate>0.99'],
      'iterations': ['rate>=9.5'],
    },
  },
};

export function selectedProfile(env = __ENV) {
  const name = env.SLO_PROFILE || 'real';
  const profile = PROFILES[name];
  if (!profile) {
    throw new Error(
      `Unknown SLO_PROFILE "${name}". Use one of: ${Object.keys(PROFILES).join(', ')}`,
    );
  }
  return { name, ...profile };
}
