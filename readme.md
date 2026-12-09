# 🏦 Conta Orchestrator — Orquestração Bancária com Camunda 8.8, Spring Boot & Angular 3D

Orquestrador de abertura de contas bancárias desenvolvido em **Java 25 + Spring Boot 4.2.0 + Camunda 8.8** com frontend **Angular 22** na identidade visual do Banco Itaú, seguindo os princípios de **Arquitetura Hexagonal (Ports & Adapters)**, **Idempotência de Mensagens** e **100% de cobertura de testes automatizados (Unitários, Integração, Segurança, Estabilidade e E2E)**.

Todo o ciclo do processo BPMN — envio da proposta, acompanhamento ao vivo da instância, aprovação de tarefas humanas da mesa de análise e efetivação da conta — pode ser executado diretamente pelo frontend.

---

## 📐 Arquitetura e Fluxo BPMN

O processo `abertura-conta-bancaria` modela o ciclo de vida completo de uma proposta desde a recepção assíncrona até a abertura efetiva ou rejeição por fraude:

```text
[Msg: Proposta Recebida]
       │
       ▼
┌──────────────────────┐       (Erro: FRAUDE_DETECTADA)
│  Validar Antifraude  │──────────────────────────────────► (( Conta Rejeitada ))
└──────────┬───────────┘
           │ (antifraudeOk = true)
           ▼
      ◇ Renda >= 5000? ◇
       ├─── Sim (>= 5000) ─────────────────────────┐
       │                                           ▼
       └─── Não (Mesa) ──► [ Analisar Renda ] ──► (+) ──► [ Efetivar Conta ] ──► (( Conta Aberta ))
                             (User Task)
```

### Destaques Técnicos da Implementação

* **Arquitetura Hexagonal Pura:** O núcleo de domínio (`domain/model`, `domain/usecase`, `domain/exception`) não possui dependência de frameworks de orquestração (`io.camunda.*`), permitindo evoluir regras de crédito e antifraude de forma isolada.
* **SDK Unificado Camunda 8.8:** Utiliza `CamundaClient` e `@JobWorker` (`io.camunda.client`), além das APIs de consulta (`newVariableSearchRequest`, `newProcessInstanceGetRequest`, `newUserTaskSearchRequest`) e conclusão de tarefas humanas (`newCompleteUserTaskCommand`).
* **Idempotência Garantida na Origem:** O `ZeebePropostaPublisher` publica a mensagem `msg_proposta_recebida` utilizando `propostaId` como `messageId` e `correlationKey` (com `timeToLive` de 24h), impedindo que retentativas ou reprocessamentos criem instâncias duplicadas (o broker rejeita duplicatas com `ALREADY_EXISTS`).
* **Ciclo Completo no Frontend Angular:** O frontend em `conta-frontend` oferece cartão 3D interativo, simulador 3D de rota BPMN, *polling* em tempo real de status/conta gerada (`341-XXXXXXXX`) e mesa de aprovação manual integrada.

---

## 🛠️ Stack Tecnológica

| Camada | Tecnologia | Versão |
| --- | --- | --- |
| **Backend** | Java + Spring Boot | 25 / 4.2.0 |
| **Frontend** | Angular (Standalone, Signals, Reactive Forms) | 22.3.0 |
| **Motor BPMN / Orquestração** | Camunda 8 (`camunda-spring-boot-4-starter`) | 8.8.48 |
| **Armazenamento Secundário** | Elasticsearch | 8.17.4 |
| **Testes & Cobertura (Back)** | JUnit 5, Mockito, Spring Boot Test, JaCoCo | 0.8.14 |
| **Testes (Front)** | Vitest + jsdom | 5.x |
| **Infraestrutura Local** | Docker & Docker Compose | — |

---

## 📂 Estrutura do Projeto

```text
camunda-itau-lab/
├── docker-compose.yml                          # Stack unificada (Camunda 8.8 + Elasticsearch 8.17.4)
├── abertura-conta-bancaria.bpmn                # Definição do processo BPMN 2.0
├── readme.md
├── conta-orchestrator/                         # Backend Java / Spring Boot (porta 8090)
│   ├── pom.xml                                 # Dependências + JaCoCo (mínimo 100% na fase verify)
│   └── src/
│       ├── main/java/br/com/itau/conta/
│       │   ├── ContaOrchestratorApplication.java
│       │   ├── domain/
│       │   │   ├── exception/FraudeDetectadaException.java
│       │   │   ├── model/PropostaConta.java
│       │   │   └── usecase/
│       │   │       ├── EfetivarContaUseCase.java
│       │   │       └── ValidarFraudeUseCase.java
│       │   └── adapter/
│       │       ├── in/
│       │       │   ├── web/
│       │       │   │   ├── PropostaController.java
│       │       │   │   ├── PropostaStatusResponse.java
│       │       │   │   └── TarefaManualResponse.java
│       │       │   └── zeebe/
│       │       │       ├── EfetivarContaWorker.java
│       │       │       └── ValidarFraudeWorker.java
│       │       └── out/zeebe/
│       │           ├── CamundaProcessoAdapter.java
│       │           └── ZeebePropostaPublisher.java
│       └── test/java/br/com/itau/conta/        # 40 testes (Unit, Integration, Security, Stability, E2E)
└── conta-frontend/                             # Frontend Angular 22 responsivo com efeitos 3D (porta 4200)
    ├── proxy.conf.json                         # Proxy /propostas -> http://localhost:8090
    └── src/app/
        ├── app.ts / app.html / app.scss
        ├── core/
        │   ├── models/proposta.model.ts
        │   ├── services/proposta.service.ts
        │   └── validators/cpf.validator.ts
        └── features/
            ├── card-3d/                        # Cartão 3D interativo com identidade visual Itaú
            └── bpmn-flow-3d/                   # Visualizador 3D das etapas do processo BPMN
```

---

## 🔌 Endpoints da API (`conta-orchestrator`)

| Método | Rota | Descrição |
| --- | --- | --- |
| `POST` | `/propostas` | Publica `msg_proposta_recebida` no Camunda e inicia o fluxo (`202 Accepted`). |
| `GET` | `/propostas/{propostaId}/status` | Consulta estado da instância (`ACTIVE`, `COMPLETED`, `TERMINATED`), `numeroConta` e `userTaskKey`. |
| `GET` | `/propostas/tarefas` | Lista tarefas humanas pendentes (`Task_AnaliseManual`). |
| `POST` | `/propostas/tarefas/{userTaskKey}/aprovar` | Conclui a tarefa humana no Camunda e libera a efetivação da conta. |

---

## 🚀 Como Executar o Ambiente Completo

### 1. Subir a Infraestrutura (Camunda 8.8 + Elasticsearch)

Na raiz do repositório (`camunda-itau-lab`):

```bash
docker compose up -d
```

Aguarde cerca de 30–40 segundos até que o broker exponha os serviços nas portas `8080` (REST/Operate/Tasklist) e `26500` (gRPC).

### 2. Realizar o Deploy do Diagrama BPMN

```bash
curl.exe -X POST "http://localhost:8080/v2/deployments" -F "resources=@abertura-conta-bancaria.bpmn"
```

### 3. Iniciar o Backend Spring Boot (`conta-orchestrator`)

```bash
cd conta-orchestrator
mvn spring-boot:run
```

O backend sobe na porta **`8090`**.

### 4. Iniciar o Frontend Angular (`conta-frontend`)

Em outro terminal:

```bash
cd conta-frontend
npm start
```

Acesse **`http://localhost:4200`**. As chamadas para `/propostas` são redirecionadas automaticamente para `http://localhost:8090` via [proxy.conf.json](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-frontend/proxy.conf.json).

---

## 🧪 Fluxos Disponíveis no Frontend

1. **Aprovação Automática (`rendaMensal >= 5000`)**: envia a proposta, passa pelo worker `validar-fraude`, segue pelo gateway FEEL e exibe o número da conta gerada (`341-XXXXXXXX`).
2. **Mesa de Análise Humana (`rendaMensal < 5000`)**: o status exibe a tarefa pendente (`Task #...`) e o botão **Aprovar Renda Manualmente** tanto no painel de status quanto na seção **Mesa de Análise Humana**, concluindo o processo direto pela interface.
3. **Rejeição por Fraude (`cpf` iniciado em `000`)**: o worker dispara o erro BPMN `FRAUDE_DETECTADA` e o fluxo encerra sem efetivar conta.

---

## ✅ Testes Automatizados & Cobertura

### Backend (`conta-orchestrator` — 40 testes, 100% JaCoCo)

| Categoria | Classe(s) | O que valida |
| --- | --- | --- |
| **Unitários** | `ContaOrchestratorApplicationTest`, `PropostaContaTest`, `FraudeDetectadaExceptionTest`, `UseCasesContractTest`, `PropostaControllerTest`, `WorkersConstantsTest`, `ZeebePropostaPublisherTest`, `CamundaProcessoAdapterTest` | Domínio, workers, publicação/consulta no `CamundaClient` e conclusão de tarefas humanas. |
| **Integração** | `PropostaControllerIntegrationTest` | Fluxo Spring MVC (`MockMvc`) + Jackson + `PropostaController` + `ZeebePropostaPublisher`. |
| **Segurança** | `PropostaSecurityTest` | Payloads XSS/SQLi/CRLF/JNDI, bloqueio de métodos HTTP, proteção contra *mass assignment* e payloads grandes. |
| **Estabilidade** | `PropostaStabilityTest` | Rajada concorrente (50 requisições), 100 requisições sequenciais e recuperação após falha transitória. |
| **E2E (`@Tag("e2e")`)** | `PropostaE2ETest` | Deploy real do BPMN no Camunda 8.8 em Docker, execução real dos workers, erro `FRAUDE_DETECTADA` e idempotência. |

```bash
cd conta-orchestrator
mvn clean verify                     # Executa todos os 40 testes (com Docker ativo) + check 100% JaCoCo
mvn clean verify -DexcludedGroups=e2e # Executa sem Docker (exclui E2E)
```

### Frontend (`conta-frontend` — Build & Vitest)

```bash
cd conta-frontend
npm run build
npm test -- --watch=false
```
