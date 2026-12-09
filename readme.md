# Conta Orchestrator

Laboratório completo de abertura de contas bancárias com **Java 25**, **Spring Boot 4.2.0**, **Camunda 8.8**, **PostgreSQL**, **Angular 22** e Docker Compose.

O projeto demonstra uma orquestração BPMN ponta a ponta: o frontend envia uma proposta, os workers do Spring Boot validam antifraude e efetivam a conta, a mesa humana aprova ou nega propostas de renda menor e o backend registra histórico e auditoria em PostgreSQL.

## Visão geral

```mermaid
flowchart LR
    UI[Frontend Angular] -->|POST /propostas| API[Spring Boot]
    API -->|Publica mensagem| CAM[Camunda 8.8]
    CAM --> FRAUDE[validar-fraude]
    FRAUDE -->|Renda alta| ABERTA[efetivar-conta]
    FRAUDE -->|Renda baixa| MESA[Análise manual]
    MESA -->|Aprovar| ABERTA
    MESA -->|Negar| NEGADA[Conta negada]
    FRAUDE -->|FRAUDE_DETECTADA| BLOQUEIO[Conta rejeitada]
    API --> PG[(PostgreSQL)]
```

## Tecnologias

| Camada | Tecnologia |
| --- | --- |
| Backend | Java 25, Spring Boot 4.2.0 |
| Orquestração | Camunda 8.8.48, Zeebe SDK |
| Persistência | PostgreSQL 17, Spring Data JPA |
| Cache secundário de dados do Camunda | Elasticsearch 8.17.4 |
| Frontend | Angular 22.3, Signals, Reactive Forms |
| Testes backend | JUnit 5, Mockito, Spring Boot Test, JaCoCo |
| Testes frontend | Angular Test Builder, Vitest e jsdom |
| Infraestrutura | Docker Compose |

## Fluxo BPMN

O processo está definido em [abertura-conta-bancaria.bpmn](abertura-conta-bancaria.bpmn).

1. A proposta inicia o processo pela mensagem `msg_proposta_recebida`.
2. O worker `validar-fraude` rejeita CPFs iniciados em `000`.
3. Para renda igual ou superior a `5000`, o gateway segue diretamente para efetivação.
4. Para renda inferior a `5000`, o processo aguarda a *user task* `Task_AnaliseManual`.
5. A mesa pode aprovar ou negar a proposta.
6. O worker `efetivar-conta` gera um número no formato `341-XXXXXXXX`.

## Estrutura

```text
.
├── abertura-conta-bancaria.bpmn
├── docker-compose.yml
├── apresentacao-cenarios.md
├── relatorio-seguranca.md
├── conta-orchestrator/
│   ├── pom.xml
│   └── src/
│       ├── main/java/br/com/itau/conta/
│       ├── main/resources/application.yml
│       └── test/java/br/com/itau/conta/
└── conta-frontend/
    ├── package.json
    ├── proxy.conf.json
    └── src/app/
```

## API

| Método | Rota | Descrição |
| --- | --- | --- |
| `POST` | `/propostas` | Publica uma proposta no Camunda |
| `GET` | `/propostas/{propostaId}/status` | Consulta status, conta e tarefa pendente |
| `GET` | `/propostas/tarefas` | Lista tarefas humanas pendentes |
| `POST` | `/propostas/tarefas/{userTaskKey}/aprovar` | Aprova uma tarefa manual |
| `POST` | `/propostas/tarefas/{userTaskKey}/negar` | Nega uma tarefa manual |
| `GET` | `/propostas/historico` | Lista o histórico persistido no PostgreSQL |
| `GET` | `/propostas/auditoria` | Lista eventos de auditoria, opcionalmente por `propostaId` |

Exemplo de payload:

```json
{
  "propostaId": "PROP-20261209-001",
  "cpf": "12345678901",
  "nomeCliente": "Ana Carolina Silva",
  "rendaMensal": 8500
}
```

## Execução local

### Pré-requisitos

- Docker Desktop
- Java 25
- Maven
- Node.js e npm

### 1. Iniciar Camunda, Elasticsearch e PostgreSQL

Na raiz do projeto:

```powershell
docker compose up -d
```

Serviços principais:

- Camunda/Operate/REST: `http://localhost:8080`
- Camunda gRPC: `localhost:26500`
- Elasticsearch: `http://localhost:9200`
- PostgreSQL: `localhost:5432`

### 2. Implantar o processo BPMN

```powershell
curl.exe -X POST "http://localhost:8080/v2/deployments" -F "resources=@abertura-conta-bancaria.bpmn"
```

### 3. Iniciar o backend

```powershell
cd conta-orchestrator
mvn spring-boot:run
```

O backend fica disponível em `http://localhost:8090`.

Endpoints úteis:

- Health: `http://localhost:8090/actuator/health`
- Métricas: `http://localhost:8090/actuator/metrics`
- Prometheus: `http://localhost:8090/actuator/prometheus`

### 4. Iniciar o frontend

Em outro terminal:

```powershell
cd conta-frontend
npm install
npm start
```

Acesse `http://localhost:4200`. O proxy redireciona `/propostas` para `http://localhost:8090`.

## Cenários do frontend

- **Aprovação automática:** renda mensal maior ou igual a `5000`.
- **Mesa manual:** renda mensal menor que `5000`, com ações de aprovar ou negar.
- **Rejeição por fraude:** CPF iniciado em `000`.
- **Idempotência:** reutilização de `propostaId` dentro da TTL de 24 horas do broker.
- **Histórico e auditoria:** consulta dos registros persistidos em PostgreSQL.

## Testes

### Backend

A suíte contém 63 testes distribuídos entre unidade, integração, segurança, estabilidade e E2E. O Maven está configurado para exigir 100% de cobertura de instruções, branches e linhas via JaCoCo.

```powershell
cd conta-orchestrator
mvn clean verify
```

Para executar sem os testes E2E que dependem do Docker:

```powershell
mvn clean verify -DexcludedGroups=e2e
```

### Frontend

```powershell
cd conta-frontend
npm run build
npm test -- --watch=false
```

## Segurança e observabilidade

- Validação de entrada com Jakarta Validation e padrões `allowlist`.
- CPF mascarado antes da persistência e fora dos logs.
- `X-Correlation-Id` validado e propagado pelo MDC.
- Cabeçalhos defensivos em todas as respostas.
- Tratamento centralizado e sanitizado de erros HTTP.
- Métricas Micrometer e exportação Prometheus.
- Health check próprio para o Camunda.

Detalhes dos cenários e das remediações estão em:

- [Apresentação dos cenários](apresentacao-cenarios.md)
- [Relatório de segurança](relatorio-seguranca.md)

## Observação de ambiente

O Docker Compose e o `application.yml` usam configurações facilitadas para laboratório local, incluindo credenciais locais, autenticação não protegida da API do Camunda e health check sem detalhes. Antes de produção, devem ser substituídos por secrets, TLS, OAuth2/JWT, autenticação do Elasticsearch e rate limiting.
