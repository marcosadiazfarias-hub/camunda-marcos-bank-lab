# 🏦 Conta Orchestrator — Orquestração Bancária com Camunda 8.8 & Arquitetura Hexagonal

Orquestrador de abertura de contas bancárias desenvolvido em **Java 25 + Spring Boot 3.5.16 + Camunda 8.8**, seguindo os princípios de **Arquitetura Hexagonal (Ports & Adapters)**, **Idempotência de Mensagens** e **100% de cobertura de testes automatizados (Unitários, Integração, Segurança, Estabilidade e E2E)**.

Este repositório serve como laboratório prático de engenharia de processos distribuídos (BPMN 2.0) aplicado ao setor financeiro, simulando triagem antifraude, roteamento baseado em regras de negócio (FEEL), aprovação humana (Tasklist) e efetivação de conta corrente.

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
* **SDK Unificado Camunda 8.8:** Utiliza `CamundaClient` e `@JobWorker` (`io.camunda.client`), eliminando APIs legadas (`ZeebeClient`) e garantindo compatibilidade com as versões 8.8+.
* **Idempotência Garantida na Origem:** O `ZeebePropostaPublisher` publica a mensagem `msg_proposta_recebida` utilizando `propostaId` como `messageId` e `correlationKey` (com `timeToLive` de 24h), impedindo que retentativas ou reprocessamentos criem instâncias duplicadas (o broker rejeita duplicatas com `ALREADY_EXISTS`).
* **Tratamento de Exceções de Negócio vs. Técnicas:** Erros de negócio (CPF iniciado em `"000"`) disparam `newThrowErrorCommand("FRAUDE_DETECTADA")`, capturados por um *Error Boundary Event* no BPMN sem gerar incidentes operacionais. Falhas técnicas seguem a política nativa de *retries* do broker.

---

## 🛠️ Stack Tecnológica

| Camada | Tecnologia | Versão |
| --- | --- | --- |
| **Linguagem & Runtime** | Java | 25 |
| **Framework** | Spring Boot | 3.5.16 |
| **Motor BPMN / Orquestração** | Camunda 8 (`camunda-spring-boot-starter`) | 8.8.0 |
| **Armazenamento Secundário** | Elasticsearch | 8.17.4 |
| **Testes & Cobertura** | JUnit 5, Mockito, Spring Boot Test, JaCoCo | 0.8.14 |
| **Infraestrutura Local** | Docker & Docker Compose | — |

---

## 📂 Estrutura do Projeto

```text
camunda-itau-lab/
├── docker-compose.yml                          # Stack unificada (Camunda 8.8 + Elasticsearch 8.17.4)
├── abertura-conta-bancaria.bpmn                # Definição do processo BPMN 2.0
├── readme.md
└── conta-orchestrator/                         # Microsserviço Java / Spring Boot
    ├── pom.xml                                 # Dependências + JaCoCo (mínimo 100% na fase verify)
    └── src/
        ├── main/
        │   ├── java/br/com/itau/conta/
        │   │   ├── ContaOrchestratorApplication.java
        │   │   ├── domain/
        │   │   │   ├── exception/FraudeDetectadaException.java
        │   │   │   ├── model/PropostaConta.java
        │   │   │   └── usecase/
        │   │   │       ├── EfetivarContaUseCase.java
        │   │   │       └── ValidarFraudeUseCase.java
        │   │   └── adapter/
        │   │       ├── in/
        │   │       │   ├── web/PropostaController.java
        │   │       │   └── zeebe/
        │   │       │       ├── EfetivarContaWorker.java
        │   │       │       └── ValidarFraudeWorker.java
        │   │       └── out/zeebe/ZeebePropostaPublisher.java
        │   └── resources/
        │       └── application.yml
        └── test/java/br/com/itau/conta/
            ├── ContaOrchestratorApplicationTest.java
            ├── domain/
            │   ├── exception/FraudeDetectadaExceptionTest.java
            │   ├── model/PropostaContaTest.java
            │   └── usecase/UseCasesContractTest.java
            ├── adapter/
            │   ├── in/web/PropostaControllerTest.java
            │   ├── in/zeebe/WorkersConstantsTest.java
            │   └── out/zeebe/ZeebePropostaPublisherTest.java
            ├── integration/PropostaControllerIntegrationTest.java
            ├── security/PropostaSecurityTest.java
            ├── stability/PropostaStabilityTest.java
            └── e2e/PropostaE2ETest.java
```

---

## 🚀 Como Executar o Ambiente Local

### 1. Subir a Infraestrutura (Camunda 8.8 + Elasticsearch)

Na raiz do repositório (`camunda-itau-lab`), inicie os containers:

```bash
docker compose up -d
```

Aguarde cerca de 30–40 segundos até que o broker interno eleja o líder da partição e exponha os serviços na porta `8080` (REST/UI) e `26500` (gRPC).

* **Operate (Monitoramento):** `http://localhost:8080/operate`
* **Tasklist (Tarefas Humanas):** `http://localhost:8080/tasklist`

### 2. Realizar o Deploy do Diagrama BPMN

Envie o arquivo `.bpmn` para a API REST v2 do Camunda:

```bash
curl -X POST "http://localhost:8080/v2/deployments" \
  -F "resources=@abertura-conta-bancaria.bpmn"
```

### 3. Iniciar o Orquestrador Spring Boot

Entre no diretório da aplicação Java e suba a API e os *Job Workers* na porta `8090`:

```bash
cd conta-orchestrator
mvn spring-boot:run
```

---

## 🧪 Testando os Cenários Manualmente

Com o Docker e o Spring Boot em execução, dispare requisições para `POST http://localhost:8090/propostas`:

### Cenário 1: Aprovação Automática (`rendaMensal >= 5000`)

O fluxo passa pela validação antifraude, segue direto pelo gateway XOR e efetiva a conta automaticamente (`341-XXXXXXXX`).

```powershell
# PowerShell
Invoke-RestMethod -Uri "http://localhost:8090/propostas" -Method Post -ContentType "application/json" -Body (@{
    propostaId = "PROP-001"
    cpf = "12345678900"
    nomeCliente = "Ana Silva"
    rendaMensal = 8500
} | ConvertTo-Json)
```

### Cenário 2: Mesa de Análise Humana (`rendaMensal < 5000`)

O gateway encaminha a instância para a *User Task* **Analisar Renda Manualmente**.

```powershell
Invoke-RestMethod -Uri "http://localhost:8090/propostas" -Method Post -ContentType "application/json" -Body (@{
    propostaId = "PROP-002"
    cpf = "98765432100"
    nomeCliente = "Carlos Souza"
    rendaMensal = 3200
} | ConvertTo-Json)
```

> **Ação manual:** Acesse `http://localhost:8080/tasklist`, selecione a tarefa, clique em **Assign to me** e depois em **Complete** para liberar a efetivação da conta.

### Cenário 3: Rejeição por Fraude (`cpf` iniciado em `000`)

O worker lança o erro BPMN `FRAUDE_DETECTADA`, desviando o fluxo pelo *Boundary Event* para o encerramento de rejeição sem gerar incidentes técnicos.

```powershell
Invoke-RestMethod -Uri "http://localhost:8090/propostas" -Method Post -ContentType "application/json" -Body (@{
    propostaId = "PROP-003"
    cpf = "00011122233"
    nomeCliente = "Suspeito"
    rendaMensal = 15000
} | ConvertTo-Json)
```

---

## ✅ Testes Automatizados & Cobertura (100% JaCoCo)

A suíte possui **34 testes** distribuídos em cinco camadas:

| Categoria | Classe(s) | O que valida |
| --- | --- | --- |
| **Unitários** | `ContaOrchestratorApplicationTest`, `PropostaContaTest`, `FraudeDetectadaExceptionTest`, `UseCasesContractTest`, `PropostaControllerTest`, `WorkersConstantsTest`, `ZeebePropostaPublisherTest` | Regras de domínio, contrato dos workers, publicação no `CamundaClient` e propagação de exceções. |
| **Integração** | `PropostaControllerIntegrationTest` | Fluxo completo Spring MVC (`MockMvc`) + Jackson + `PropostaController` + `ZeebePropostaPublisher` com `@MockitoBean CamundaClient`. |
| **Segurança** | `PropostaSecurityTest` | Payloads com XSS/SQLi/CRLF/JNDI tratados como dado puro, bloqueio de métodos HTTP não permitidos, ausência de stack trace em body vazio, proteção contra *mass assignment* e payloads grandes. |
| **Estabilidade** | `PropostaStabilityTest` | Rajada concorrente (50 requisições simultâneas), 100 requisições sequenciais e recuperação após falha transitória do broker. |
| **E2E (`@Tag("e2e")`)** | `PropostaE2ETest` | Deploy real de `abertura-conta-bancaria.bpmn` no Camunda 8.8 em Docker, execução real dos workers no fluxo aprovado, rejeição por fraude (`FRAUDE_DETECTADA`) e idempotência por `messageId`. |

### Executando a suíte completa (com Docker ativo)

```bash
cd conta-orchestrator
mvn clean verify
# Relatório HTML de cobertura disponível em: target/site/jacoco/index.html
```

O plugin **JaCoCo (`0.8.14`)** valida automaticamente **100% de cobertura** de instruções, branches e linhas na fase `verify`.

### Executando sem Docker (excluindo testes E2E)

```bash
cd conta-orchestrator
mvn clean verify -DexcludedGroups=e2e
```

---

## 🔒 Boas Práticas & Segurança Aplicadas

* **Desacoplamento de Broker:** Variáveis de processo trafegam como tipos primitivos/JSON serializáveis, evitando acoplamento de classes Java serializadas no histórico do Elasticsearch.
* **Isolamento de Workers:** Cada *Service Task* possui um tipo de job dedicado (`validar-fraude`, `efetivar-conta`), permitindo escalabilidade horizontal independente por gargalo de processamento.
* **Configuração Self-Managed:** Propriedades alinhadas ao padrão `camunda.client.*` (sem chaves depreciadas `camunda.client.zeebe.*`), preparadas para receber autenticação OAuth2/OIDC em ambientes produtivos.
