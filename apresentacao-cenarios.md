# Apresentação Técnica — Fluxos e Cenários do Conta Orchestrator

> [!NOTE]
> Esta apresentação detalha o caminho ponta a passo de cada cenário implementado entre o frontend **Angular 22** (`conta-frontend`), o orquestrador **Spring Boot 4.2.0 + Camunda 8.8** (`conta-orchestrator`), o diagrama [abertura-conta-bancaria.bpmn](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/abertura-conta-bancaria.bpmn) e a persistência em **PostgreSQL** ([docker-compose.yml](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/docker-compose.yml)).

---

## 1. Visão Geral da Arquitetura e Mapa BPMN

```mermaid
flowchart TD
    UI["Frontend Angular (Banco Marcos)"] -->|"POST /propostas"| Filter["CorrelationIdFilter (MDC)"]
    Filter --> Ctrl["PropostaController"]
    Ctrl -->|"1. Publica msg_proposta_recebida"| Pub["ZeebePropostaPublisher (Camunda 8.8)"]
    Ctrl -->|"2. Persiste RECEBIDA"| DB[("PostgreSQL: propostas_historico / auditoria_eventos")]

    Pub --> Start(("Start: msg_proposta_recebida"))
    Start --> Fraude["Worker: validar-fraude"]
    Fraude -->|"CPF 000..."| Err["Boundary: FRAUDE_DETECTADA"]
    Err --> EndFraude(("Fim: Conta Rejeitada"))

    Fraude -->|"antifraudeOk = true"| GwRenda{"Renda >= 5000?"}
    GwRenda -->|"Sim"| Merge((+))
    GwRenda -->|"Nao"| Mesa["User Task: Task_AnaliseManual"]
    Mesa --> GwMesa{"Aprovado pela Mesa?"}
    GwMesa -->|"aprovadoManual = true"| Merge
    GwMesa -->|"aprovadoManual = false"| EndNegada(("Fim: Conta Negada"))

    Merge --> Efetivar["Worker: efetivar-conta"]
    Efetivar --> EndOk(("Fim: Conta Aberta"))
```

---

## 2. Passo a Passo por Cenário

````carousel
### Cenário 1: Aprovação Automática (`rendaMensal >= 5000`)

1. **Frontend ([app.ts](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-frontend/src/app/app.ts))**: usuário seleciona *Aprovacao Direta* (ex.: `rendaMensal = 8500`, CPF `123.456.789-01`) e clica em **Iniciar Fluxo no Camunda**. O cartão 3D e o simulador BPMN 3D destacam a rota direta.
2. **Filtro HTTP ([CorrelationIdFilter.java](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/java/br/com/itau/conta/adapter/in/web/CorrelationIdFilter.java))**: gera/propaga o header `X-Correlation-Id` e grava `correlationId` no `MDC` dos logs.
3. **Recepção ([PropostaController.java](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/java/br/com/itau/conta/adapter/in/web/PropostaController.java))**: recebe `POST /propostas`, publica no Camunda via [ZeebePropostaPublisher.java](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/java/br/com/itau/conta/adapter/out/zeebe/ZeebePropostaPublisher.java) (`correlationKey` e `messageId = propostaId`, TTL 24h) e retorna `202 Accepted`.
4. **Persistência Inicial ([AuditoriaPersistenceAdapter.java](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/java/br/com/itau/conta/adapter/out/persistence/AuditoriaPersistenceAdapter.java))**: grava `status = RECEBIDA` em `propostas_historico` (com CPF mascarado) e evento `PROPOSTA_RECEBIDA` em `auditoria_eventos`.
5. **Antifraude ([ValidarFraudeWorker.java](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/java/br/com/itau/conta/adapter/in/zeebe/ValidarFraudeWorker.java))**: valida CPF em [ValidarFraudeUseCase.java](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/java/br/com/itau/conta/domain/usecase/ValidarFraudeUseCase.java), atualiza o banco para `APROVADA_AUTOMATICA` (`ANTIFRAUDE_APROVADO`) e completa o job com `antifraudeOk = true`.
6. **Gateway FEEL & Efetivação ([EfetivarContaWorker.java](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/java/br/com/itau/conta/adapter/in/zeebe/EfetivarContaWorker.java))**: `Gateway_RendaAlta` avalia `= rendaMensal >= 5000`, segue direto para `efetivar-conta`, gera o número `341-XXXXXXXX` em [EfetivarContaUseCase.java](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/java/br/com/itau/conta/domain/usecase/EfetivarContaUseCase.java), incrementa `propostas.efetivadas.total` e persiste `CONTA_ABERTA` (`CONTA_EFETIVADA`).
7. **Retorno ao Vivo no Front**: o polling (`GET /propostas/{propostaId}/status`) exibe status `COMPLETED` em verde e o número da conta gerada.
<!-- slide -->
### Cenário 2: Mesa Manual — Aprovação (`rendaMensal < 5000`)

1. **Envio e Antifraude**: segue os passos 1 a 4 do Cenário 1 (ex.: `rendaMensal = 3200`).
2. **Roteamento para Mesa ([ValidarFraudeWorker.java](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/java/br/com/itau/conta/adapter/in/zeebe/ValidarFraudeWorker.java))**: como `rendaMensal < 5000`, o banco é atualizado para `AGUARDANDO_MESA` e o gateway `Gateway_RendaAlta` segue o fluxo padrão `Flow_AnaliseManual` até a *User Task* `Task_AnaliseManual`.
3. **Exibição na Fila do Frontend**: o polling identifica `userTaskKey` e `GET /propostas/tarefas` lista a proposta na seção **Mesa de Análise Humana**, exibindo os botões **Aprovar** e **Negar Abertura**.
4. **Decisão de Aprovação**: ao clicar em **Aprovar**, o front chama `POST /propostas/tarefas/{userTaskKey}/aprovar?propostaId=...`.
5. **Conclusão no Camunda ([CamundaProcessoAdapter.java](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/java/br/com/itau/conta/adapter/out/zeebe/CamundaProcessoAdapter.java))**: envia `newCompleteUserTaskCommand(userTaskKey)` com `aprovadoManual = true` e grava `APROVADA_MESA` (`TAREFA_MANUAL_APROVADA`) no PostgreSQL.
6. **Efetivação**: `Gateway_DecisaoManual` avalia `= aprovadoManual = true`, encaminha para `EfetivarContaWorker`, gera `341-XXXXXXXX` e finaliza com `CONTA_ABERTA`.
<!-- slide -->
### Cenário 3: Mesa Manual — Negação (`rendaMensal < 5000`)

1. **Chegada à Mesa**: segue os passos 1 a 3 do Cenário 2 até parar em `Task_AnaliseManual` (`AGUARDANDO_MESA`).
2. **Decisão de Negação**: o analista clica em **Negar Abertura** no frontend.
3. **Atualização Otimista no Front ([app.ts](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-frontend/src/app/app.ts))**: remove a tarefa da fila imediatamente, exibe o banner **`Decisao Registrada`** (estilo `.is-decision`, sem tratar como erro) e marca o card de status como **`NEGADA`** / **`Negada pela Mesa`**.
4. **Conclusão no Backend ([PropostaController.java](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/java/br/com/itau/conta/adapter/in/web/PropostaController.java))**: `POST /propostas/tarefas/{userTaskKey}/negar?propostaId=...` chama `negarTarefaManual`, enviando `aprovadoManual = false` e `statusFinal = "CONTA_NEGADA"`, e grava `NEGADA_MESA` (`TAREFA_MANUAL_NEGADA`) no PostgreSQL.
5. **Encerramento no BPMN**: `Gateway_DecisaoManual` segue o fluxo padrão `Flow_NegadoManual` até `EndEvent_NegadaMesa`, sem acionar `EfetivarContaWorker`.
<!-- slide -->
### Cenário 4: Rejeição por Fraude (`cpf` iniciado em `"000"`)

1. **Envio**: usuário seleciona *Simular Fraude* (CPF `000.111.222-33`) e envia `POST /propostas`.
2. **Regra de Domínio ([ValidarFraudeUseCase.java](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/java/br/com/itau/conta/domain/usecase/ValidarFraudeUseCase.java))**: detecta `cpf.startsWith("000")` e lança `FraudeDetectadaException`.
3. **Tratamento no Worker ([ValidarFraudeWorker.java](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/java/br/com/itau/conta/adapter/in/zeebe/ValidarFraudeWorker.java))**:
   - Incrementa a métrica `propostas.fraude.detectada.total`.
   - Atualiza o PostgreSQL para `status = FRAUDE` e grava evento `FRAUDE_DETECTADA`.
   - Dispara `newThrowErrorCommand(jobKey).errorCode("FRAUDE_DETECTADA")`.
4. **Desvio BPMN**: o *Error Boundary Event* `BoundaryEvent_Fraude` captura o erro e encerra a instância em `EndEvent_RejeitadaFraude`, sem gerar incidente técnico e sem chamar `EfetivarContaWorker`.
<!-- slide -->
### Cenário 5: Idempotência (`propostaId` duplicado) & Auditoria

1. **Reenvio com mesmo `propostaId`**: usuário reenvia uma proposta sem gerar novo ID.
2. **Bloqueio no Broker ([ZeebePropostaPublisher.java](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/java/br/com/itau/conta/adapter/out/zeebe/ZeebePropostaPublisher.java))**: o Camunda 8.8 rejeita o comando `PUBLISH` com `409 ALREADY_EXISTS` porque o `messageId` ainda está dentro do `timeToLive` de 24h.
3. **Registro de Erro & Métrica**: [PropostaController.java](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/java/br/com/itau/conta/adapter/in/web/PropostaController.java) incrementa `propostas.recebidas.total{status="erro"}` e registra o evento `ERRO_PUBLICACAO` em `auditoria_eventos`.
4. **Conferência & Impressão no Modal `Auditoria`**: ao clicar em **Auditoria** no topo direito do frontend, o usuário consulta `propostas_historico` e `auditoria_eventos`, ordena por qualquer coluna (`↑`/`↓`), filtra por `propostaId` e pode imprimir ou salvar em PDF via botão **Imprimir** (`window.print()` + `@media print`).
````

---

## 3. Fluxo de Mensagens e Persistência (Sequência)

```mermaid
sequenceDiagram
    actor Analista as Analista / Cliente (Angular)
    participant API as PropostaController
    participant PG as PostgreSQL
    participant Camunda as Camunda 8.8
    participant Workers as Workers (Fraude / Conta)

    Analista->>API: POST /propostas (propostaId, cpf, nome, renda)
    API->>Camunda: Publish msg_proposta_recebida (messageId = propostaId)
    API->>PG: INSERT propostas_historico (RECEBIDA) + auditoria_eventos
    API-->>Analista: 202 Accepted + X-Correlation-Id

    Camunda->>Workers: Ativa job validar-fraude
    alt CPF inicia com 000
        Workers->>PG: UPDATE status = FRAUDE + evento FRAUDE_DETECTADA
        Workers-->>Camunda: Throw BPMN Error FRAUDE_DETECTADA
    else CPF valido e renda >= 5000
        Workers->>PG: UPDATE status = APROVADA_AUTOMATICA
        Workers-->>Camunda: Complete (antifraudeOk = true)
        Camunda->>Workers: Ativa job efetivar-conta
        Workers->>PG: UPDATE status = CONTA_ABERTA + numeroConta
    else CPF valido e renda < 5000
        Workers->>PG: UPDATE status = AGUARDANDO_MESA
        Workers-->>Camunda: Complete (para em Task_AnaliseManual)
        Analista->>API: POST /propostas/tarefas/{key}/aprovar ou /negar
        API->>Camunda: CompleteUserTask (aprovadoManual = true/false)
        API->>PG: UPDATE APROVADA_MESA ou NEGADA_MESA
    end
```

---

## 4. Resumo Consolidado dos Cenários

| Cenário | Condição de Entrada | Caminho no BPMN | Status Final no PostgreSQL | Efetiva Conta? |
| --- | --- | --- | --- | --- |
| **1. Aprovação Automática** | `rendaMensal >= 5000` e CPF válido | `ValidarFraude` → `Gateway_RendaAlta` → `EfetivarConta` | `CONTA_ABERTA` | Sim (`341-XXXXXXXX`) |
| **2. Mesa Manual (Aprovada)** | `rendaMensal < 5000` + clique em **Aprovar** | `ValidarFraude` → `Task_AnaliseManual` → `Gateway_DecisaoManual` → `EfetivarConta` | `CONTA_ABERTA` | Sim (`341-XXXXXXXX`) |
| **3. Mesa Manual (Negada)** | `rendaMensal < 5000` + clique em **Negar Abertura** | `ValidarFraude` → `Task_AnaliseManual` → `EndEvent_NegadaMesa` | `NEGADA_MESA` | Não |
| **4. Rejeição por Fraude** | `cpf` iniciado em `"000"` | `ValidarFraude` → `BoundaryEvent_Fraude` → `EndEvent_RejeitadaFraude` | `FRAUDE` | Não |
| **5. Idempotência** | Mesmo `propostaId` em menos de 24h | Rejeitado na entrada (`ALREADY_EXISTS`) | Evento `ERRO_PUBLICACAO` | Não duplica |
