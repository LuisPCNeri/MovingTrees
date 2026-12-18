# MovingTrees — Guião de apresentação (sem demo)

## 1. Antes de começar

A apresentação é feita com o repositório, o Jira/Xray, o GitHub Actions, o SonarCloud e as dashboards de observabilidade abertos. A UI da aplicação não é necessária para a demo, mas o stack deve estar a correr para alimentar o Grafana/Prometheus.

### 1.1 Preparar o ambiente

Na raiz do repositório:

```sh
cp .env.example .env
```

Preencher os segredos no `.env` (`POSTGRES_PASSWORD`, `MQTT_SIMULATOR_PASSWORD`, `MQTT_VIEWER_PASSWORD`, `SIMULATOR_API_KEY`). Nunca mostrar o `.env` durante a apresentação.

Subir a aplicação com a stack de observabilidade:

```sh
bash scripts/run-observability.sh
```

Verificar que está tudo pronto:

```sh
curl -fsS http://localhost:8081/actuator/health
curl -fsS http://localhost:8081/actuator/info
curl -fsS http://localhost:9090/-/ready
curl -fsS http://localhost:3001/api/health
```

Se for necessário validar os contentores:

```sh
docker compose -f compose.yaml -f observability/compose.observability.yaml ps
```

### 1.2 Evidências a gerar antes (não durante a apresentação)

Estes comandos podem demorar. Correr antes e deixar os relatórios abertos ou prontos a abrir:

```sh
# Backend: testes unitários, integração, Cucumber e gate JaCoCo de 70%
cd backend
./mvnw verify
cd ..

# Frontend: lint, testes, build e cobertura
cd frontend
npm ci
npm run lint
npm test
npm run build
cd ..

# Simulador
python3 -m venv .venv
source .venv/bin/activate
python -m pip install -r simulator/requirements.txt -r simulator/requirements-dev.txt
python -m pytest simulator
deactivate

# E2E full-stack real (NGINX + backend + DB + Mosquitto + simulador)
bash scripts/run-e2e-fullstack.sh

# Performance/SLO k6 (perfil real, ~2 min de carga + setup)
bash scripts/run-performance.sh
```

Relatórios locais úteis:

- Cobertura backend: `backend/target/site/jacoco/index.html`
- Relatório E2E: `e2e/reports/html/index.html`
- Resultados k6: `performance/results/real-*.json`
- Relatório de testes backend: `backend/target/failsafe-reports/`
- Relatório Xray gerado localmente: `backend/target/xray-reports/TEST-cucumber.xml`

Abrir Relatórios locais no browser com `file:///home/ines/Documents/MovingTrees/...` ou `xdg-open`.

### 1.3 Checklist final

- [ ] `.env` preenchido e escondido.
- [ ] `bash scripts/run-observability.sh` executado.
- [ ] Backend `UP`, Prometheus `ready`, Grafana acessível.
- [ ] Dashboards Grafana com séries de dados (não vazias).
- [ ] CI, SonarCloud, Jira e Xray abertos e com sessão iniciada.
- [ ] Artifacts do último CI e da última execução de performance identificados.
- [ ] Relatórios locais de JaCoCo e E2E abertos, se forem usados.
- [ ] Nenhuma tab com `.env`, tokens ou credenciais visíveis.

---

## 2. Janelas e dashboards a abrir

Abrir por esta ordem. As linhas marcadas como **essencial** são as que devem estar visíveis; as restantes são apoio para perguntas.

| # | Janela / dashboard | URL ou caminho | Como abrir | O que mostrar |
|---|---|---|---|---|
| 1 | Relatório do projeto | `docs/product-specification.pdf` ou `report.md` | Abrir localmente | Visão geral, requisitos, personas, user stories, regras de negócio, arquitetura, QA e limitações |
| 2 | Jira — projeto MT | https://treelens-pei.atlassian.net/jira/software/projects/MT/boards/35/backlog | Login Jira → projeto MT | Épicos, roadmap, user stories, estado dos trabalhos |
| 3 | GitHub — repositório | https://github.com/LuisPCNeri/MovingTrees | Browser | README, badges CI/Sonar/JaCoCo, arquitetura, hot links e comandos |
| 4 | GitHub Actions — CI | https://github.com/LuisPCNeri/MovingTrees/actions/workflows/ci.yml | GitHub → Actions → CI | Última execução, jobs Frontend/Backend/Simulator/NGINX/Full-stack E2E/SonarCloud, artifacts |
| 5 | GitHub Actions — Xray import | https://github.com/LuisPCNeri/MovingTrees/actions/workflows/xray-import.yml | GitHub → Actions → Xray import | Execução após CI, importação do relatório Cucumber para Xray |
| 6 | SonarCloud | https://sonarcloud.io/summary/new_code?id=LuisPCNeri_MovingTrees | Login SonarCloud | Quality gate, cobertura, bugs, vulnerabilidades, code smells e new code |
| 7 | Xray | Via Jira: projeto MT → Xray Test Management. Alternativa: https://xray.cloud.getxray.app/ | Login com a conta Jira/Xray | Test plans/executions, requisitos MT-29 a MT-51, testes Cucumber e pastas por story |
| 8 | Swagger UI | http://localhost:8081/swagger-ui/index.html | Browser com o stack a correr | API REST documentada; alternar com `docs/api.md` |
| 9 | Backend health + info | http://localhost:8081/actuator/health e http://localhost:8081/actuator/info | Browser | Estado `UP`, componentes de saúde, thresholds SLO em `/actuator/info` |
| 10 | Backend Prometheus metrics | http://localhost:8081/actuator/prometheus | Browser | Métricas Micrometer em bruto: HTTP, JVM, Hikari, MQTT, domínio, SLO |
| 11 | Grafana — MovingTrees SLOs | http://localhost:3001/d/movingtrees-slo | Grafana → Dashboards → MovingTrees → MovingTrees SLOs | Dashboard inicial: throughput, error ratio, error budget, latências auth/read/write, telemetry delay, alerts e domain events |
| 12 | Grafana — MovingTrees Backend (Actuator) | http://localhost:3001/d/movingtrees-backend | Mesma pasta MovingTrees | JVM, heap, CPU, HikariCP, HTTP por rota, latência p95 e domain events |
| 13 | Grafana — MovingTrees Telemetry and MQTT | http://localhost:3001/d/movingtrees-telemetry | Mesma pasta MovingTrees | MQTT connected, accepted/duplicate/rejected, telemetry delay, Mosquitto e simulator |
| 14 | Grafana — MovingTrees Infrastructure | http://localhost:3001/d/movingtrees-infrastructure | Mesma pasta MovingTrees | Targets Prometheus, PostgreSQL/TimescaleDB, NGINX, Mosquitto, simulador |
| 15 | Prometheus — Targets | http://localhost:9090/targets | Prometheus → Status → Targets | Todos os scrape targets `UP`: backend, postgres, nginx, mosquitto, simulator e Prometheus |
| 16 | Prometheus — Rules + Alerts | http://localhost:9090/rules e http://localhost:9090/alerts | Prometheus → Status → Rules / Alerts | Recording rules SLO, alert rules e alertas ativos |
| 17 | Alertmanager | http://localhost:9093/#/alerts | Browser | Alertas agrupados/ativos; `#/silences` para silêncios |
| 18 | Local alert sink | http://localhost:5001/alerts | Browser ou `curl` | Payloads recebidos do Alertmanager (JSON) |
| 19 | GitHub Actions — Performance | https://github.com/LuisPCNeri/MovingTrees/actions/workflows/performance.yml | GitHub → Actions → Performance | Última execução manual k6 e artifact `performance-results` |
| 20 | Resumo k6 local | `performance/results/real-*.json` | Abrir no editor ou `jq` | `iterations.rate`, `flow_success.value`, `http_req_failed.value`, `checks.value`, latências e flow durations |
| 21 | Relatório JaCoCo | `backend/target/site/jacoco/index.html` | Abrir localmente | Cobertura de linhas ≥ 70% e detalhe por pacote/classe |
| 22 | Relatório E2E | `e2e/reports/html/index.html` | Abrir localmente | 8 testes full-stack verdes, com os fluxos reais |
| 23 | GitHub Actions — vulnerabilidades | https://github.com/LuisPCNeri/MovingTrees/actions/workflows/dependency-vulnerability-scan.yml | GitHub → Actions | OSV-Scanner sem vulnerabilidades |
| 24 | GitHub Actions — container images | https://github.com/LuisPCNeri/MovingTrees/actions/workflows/container-image-scan.yml | GitHub → Actions | Trivy sem HIGH/CRITICAL corrigíveis; artifact `trivy-reports` |
| 25 | GitHub Actions — deploy | https://github.com/LuisPCNeri/MovingTrees/actions/workflows/deploy.yml | GitHub → Actions | Workflow de deploy em `main` (opcional) |

### Apoio / só se perguntarem

- **API manual:** `docs/api.md`
- **Arquitetura detalhada:** `docs/architecture-notebook/arch.md`
- **SQA:** `docs/sqa.md` e `docs/quality-manual.pdf`
- **SLOs:** `docs/slo.md`
- **Observabilidade:** `docs/observability.md`
- **Figma:** https://www.figma.com/design/gyrUJyVzN1sllOrNRCTQBR/Sem-t%C3%ADtulo?node-id=0-1&p=f&t=7QF2LMSXCVzl2o97-0
- **Jira backlog:** https://treelens-pei.atlassian.net/jira/software/projects/MT/boards/35/backlog

---

## 3. Como mostrar cada dashboard

### 3.1 Grafana

1. Abrir `http://localhost:3001`.
2. Fazer login com `GRAFANA_ADMIN_USER` / `GRAFANA_ADMIN_PASSWORD`. Em desenvolvimento local, os defaults documentados são `admin` / `movingtrees`.
3. Ir a **Dashboards → MovingTrees**.
4. Abrir, por esta ordem:
   1. **MovingTrees SLOs**
   2. **MovingTrees Backend (Actuator)**
   3. **MovingTrees Telemetry and MQTT**
   4. **MovingTrees Infrastructure**
5. Definir o intervalo de tempo para **Last 15 minutes** ou **Last 1 hour** e refresh para **10s** ou **30s**.

O que dizer em cada uma:

- **MovingTrees SLOs:** é o dashboard principal. Mostra request rate, 5xx ratio, error budget, latências de auth/read/write, telemetry delay, alerts ativos, pedidos por endpoint class e domain events.
- **Backend (Actuator):** confirma que o backend está instrumentado com Micrometer/Actuator: JVM, heap, CPU, threads, HikariCP, HTTP por rota e latência p95.
- **Telemetry and MQTT:** confirma a ligação ao Mosquitto, mensagens processadas, eventos aceites/duplicados/rejeitados, delay de receção e atividade do simulador.
- **Infrastructure:** confirma que Prometheus consegue fazer scrape ao backend, PostgreSQL/TimescaleDB, NGINX, Mosquitto e simulador, e mostra a saúde da infraestrutura.

### 3.2 Prometheus

1. Abrir `http://localhost:9090`.
2. **Status → Targets:** mostrar todos os jobs `UP`.
3. **Status → Rules:** mostrar recording rules de SLO e alert rules.
4. **Alerts:** mostrar alertas ativos ou explicar que não há alertas a disparar.
5. Opcional, via API:

```sh
curl -s http://localhost:9090/api/v1/targets
curl -s http://localhost:9090/api/v1/rules
curl -s http://localhost:9090/api/v1/alerts
```

### 3.3 Alertmanager e alert sink

1. Abrir `http://localhost:9093/#/alerts`.
2. Explicar que as regras do Prometheus enviam alertas para o Alertmanager, que agrupa e reencaminha para o sink local.
3. Abrir `http://localhost:5001/alerts` ou correr `curl -s http://localhost:5001/alerts` para mostrar os payloads recebidos.

Nota: os alertas têm janelas `for` de 1 a 10 minutos; não é suposto aparecerem instantaneamente.

### 3.4 GitHub Actions

1. Abrir **CI** e selecionar a última execução verde.
2. Mostrar os jobs: `Detect changes`, `Frontend`, `Backend`, `Simulator`, `NGINX proxy`, `Full-stack E2E` e `SonarCloud`.
3. Abrir os artifacts:
   - `backend-test-reports`: Surefire/Failsafe e `xray-reports/TEST-cucumber.xml`.
   - `backend-jacoco-coverage`: `jacoco.csv`.
   - `frontend-test-reports`: relatórios Vitest/Playwright.
   - `simulator-test-reports`: `pytest.xml`.
   - `fullstack-e2e-reports`: relatório Playwright e test-results.
4. Abrir **Xray import** e mostrar que corre depois do CI para importar os resultados Cucumber.
5. Abrir **Performance**, última execução manual, e o artifact `performance-results`.
6. Abrir **Dependency vulnerability scan** e **Container image scan** para mostrar OSV-Scanner e Trivy.

Nota: o CI usa path filters; se a última execução só correu alguns jobs, explicar que os restantes são ativados quando os respetivos paths mudam ou via `workflow_dispatch`.

### 3.5 SonarCloud

1. Abrir https://sonarcloud.io/summary/new_code?id=LuisPCNeri_MovingTrees.
2. Mostrar o **Quality Gate** e o estado dos indicadores.
3. Mostrar cobertura agregada, bugs, vulnerabilidades, code smells e new code.
4. Explicar que o job `SonarCloud` no CI agrega JaCoCo do backend, LCOV do frontend e coverage XML do simulador.

### 3.6 Jira e Xray

1. Abrir o board Jira do projeto MT.
2. Mostrar épicos e user stories, estado e roadmap.
3. Abrir a app **Xray Test Management** no projeto MT.
4. Mostrar test plans/executions importadas e os requisitos `MT-29` a `MT-51`.
5. Explicar o mapeamento: `@US_01` a `@US_23` → `MT-29` a `MT-51`; `@SC_24` → `MT-51`.
6. Referir que os 67 cenários Cucumber taggados são importados; os 2 cenários cross-cutting sem tag não são importados para Xray.

Se a app Xray não abrir diretamente no Jira, usar https://xray.cloud.getxray.app/ com a mesma conta.

### 3.7 Swagger e Actuator

1. Abrir `http://localhost:8081/swagger-ui/index.html` para mostrar a API documentada por OpenAPI.
2. Abrir `http://localhost:8081/v3/api-docs` ou `http://localhost:8081/v3/api-docs.yaml` se for necessário mostrar o contrato.
3. Abrir `http://localhost:8081/actuator/health` para mostrar `UP`.
4. Abrir `http://localhost:8081/actuator/info` para mostrar os thresholds SLO configurados.
5. Abrir `http://localhost:8081/actuator/prometheus` apenas se perguntarem pelas métricas em bruto.

### 3.8 Performance / k6

1. Abrir a execução de Performance no GitHub Actions e o artifact `performance-results`.
2. Abrir localmente o JSON mais recente:

```sh
ls -t performance/results/real-*.json | head -1
```

3. Mostrar os valores principais no JSON:
   - `metrics.iterations.rate`
   - `metrics.flow_success.value`
   - `metrics.http_req_failed.value`
   - `metrics.checks.value`
   - `metrics["http_req_duration{endpoint:read}"]`
   - `metrics["http_req_duration{endpoint:write}"]`
   - `metrics["http_req_duration{endpoint:auth}"]`
   - `metrics["flow_duration{flow:reservation_cancel}"]`
   - `metrics["flow_duration{flow:trip_lifecycle}"]`
4. Dizer que o perfil `real` corre a 10 iterações/s durante 2 minutos e falha se os thresholds de `performance/k6/config.js` não forem cumpridos.

### 3.9 Relatórios locais

- **JaCoCo:** `backend/target/site/jacoco/index.html` — mostrar cobertura total ≥ 70%.
- **E2E:** `e2e/reports/html/index.html` — mostrar os 8 testes full-stack verdes.
- **Failsafe/Surefire:** `backend/target/failsafe-reports/` e `backend/target/surefire-reports/` — mostrar contagens de unitários, integração e Cucumber.
- **Xray local:** `backend/target/xray-reports/TEST-cucumber.xml` — mostrar o XML que o workflow importa.

---

## 4. Ordem sugerida da apresentação

1. **Relatório / visão geral:** problema, produto, personas e roadmap.
2. **Jira:** épicos, user stories e planeamento.
3. **GitHub README:** arquitetura, stack, comandos e badges.
4. **CI:** pipeline, jobs, artifacts e quality gates.
5. **SonarCloud:** quality gate e cobertura.
6. **Xray:** rastreabilidade requisitos → testes.
7. **Swagger + Actuator:** contrato API e saúde do backend.
8. **Grafana SLO:** monitorização e SLOs.
9. **Grafana Backend / Telemetry / Infrastructure:** instrumentação, MQTT, simulador e infraestrutura.
10. **Prometheus + Alertmanager:** targets, regras e alertas.
11. **Performance/k6 + JaCoCo + E2E:** evidência de carga, cobertura e testes full-stack.

## 5. O que não fazer

- Não abrir a UI da aplicação para demo nem fazer login com utilizadores de demonstração.
- Não mostrar `.env`, tokens, cookies ou passwords.
- Não correr `docker compose down -v` durante a apresentação.
- Não executar o k6, o E2E full-stack ou `./mvnw verify` em direto se puderes mostrar os resultados já gerados.
- Não afirmar que os alertas disparam imediatamente; explicar as janelas `for` das regras.
