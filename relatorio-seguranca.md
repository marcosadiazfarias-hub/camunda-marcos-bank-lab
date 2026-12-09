# Relatório de Auditoria de Segurança e Remediação

> [!IMPORTANT]
> Este documento registra os achados da análise aprofundada de segurança aplicada ao ecossistema **Conta Orchestrator** (`conta-orchestrator`, `conta-frontend` e [docker-compose.yml](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/docker-compose.yml)), as simulações defensivas de invasão/corrupção executadas, as correções implementadas e a validação final com **63 testes automatizados** (`100%` de cobertura JaCoCo nas **19 classes**).

---

## 1. Vulnerabilidades Identificadas e Correções Aplicadas

| ID | Severidade | Vulnerabilidade / Vetor de Ataque | Local Afetado | Correção Implementada |
| --- | --- | --- | --- | --- |
| **SEC-01** | **Alta** | **Ausência de validação de entrada e corrupção de dados de negócio** (`rendaMensal` negativa/zero/overflow, `cpf` não numérico, `propostaId` de 64 KB, XSS/SQLi/JNDI em campos string) | [PropostaConta.java](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/java/br/com/itau/conta/domain/model/PropostaConta.java), [PropostaController.java](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/java/br/com/itau/conta/adapter/in/web/PropostaController.java) | Adicionado `spring-boot-starter-validation` ([pom.xml](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/pom.xml)), `@Valid` no controller e restrições estritas (*allowlist*): `propostaId` (`^[A-Za-z0-9_-]{3,64}$`), `cpf` (`^\d{11}$`), `nomeCliente` (`3..180`, `^[\p{L}0-9 .'-]+$`) e `rendaMensal` (`0.01` a `100000000.00`). |
| **SEC-02** | **Alta** | **Injeção em filtro de busca Camunda e manipulação de chaves de tarefa** (`"\"" + propostaId + "\""` sem sanitização; `userTaskKey <= 0`) | [PropostaController.java](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/java/br/com/itau/conta/adapter/in/web/PropostaController.java), [CamundaProcessoAdapter.java](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/java/br/com/itau/conta/adapter/out/zeebe/CamundaProcessoAdapter.java) | Validação rigorosa de `propostaId` em `/status` e `/auditoria`, além de bloqueio de `userTaskKey <= 0` em `/aprovar` e `/negar` retornando `400 Bad Request`. |
| **SEC-03** | **Média** | **CRLF / Log Injection e HTTP Response Splitting via `X-Correlation-Id`** | [CorrelationIdFilter.java](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/java/br/com/itau/conta/adapter/in/web/CorrelationIdFilter.java) | Aplicada validação `^[A-Za-z0-9_-]{1,64}$` ao header `X-Correlation-Id`; valores inválidos ou com `\r\n` são descartados e substituídos por um novo `UUID`. |
| **SEC-04** | **Média** | **Vazamento de informações internas e semântica incorreta de erros** (`ServletException` sem `@RestControllerAdvice`; `409 Conflict` retornado como `500`) | [GlobalExceptionHandler.java](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/java/br/com/itau/conta/adapter/in/web/GlobalExceptionHandler.java) | Criado `@RestControllerAdvice` centralizado retornando respostas sanitizadas (`400`, `405`, `409`, `415`, `500`, `502`) sem expor stack traces, pacotes Java ou mensagens internas do broker. |
| **SEC-05** | **Média** | **Exposição de topologia interna do cluster no `/actuator/health`** (`show-details: always`) | [application.yml](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/resources/application.yml) | Alterado `management.endpoint.health.show-details` para `never`, ocultando `clusterSize`, `partitionsCount` e `brokersCount` de chamadas não autenticadas. |
| **SEC-06** | **Baixa** | **Ausência de cabeçalhos defensivos HTTP** | [CorrelationIdFilter.java](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/java/br/com/itau/conta/adapter/in/web/CorrelationIdFilter.java) | Incluídos em todas as respostas: `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer` e `Cache-Control: no-store`. |

---

## 2. Simulações de Ataque e Validação Defensiva

As tentativas de invasão e corrupção de dados foram codificadas como testes automatizados em [PropostaSecurityTest.java](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/test/java/br/com/itau/conta/security/PropostaSecurityTest.java):

- **XSS, SQL Injection, CRLF, JNDI (`${jndi:ldap://...}`) e Path Traversal (`../../etc/passwd`)**: bloqueados na borda com **`400 Bad Request`** antes de atingir o `CamundaClient` ou o banco de dados.
- **Corrupção de dados financeiros e cadastrais**: `rendaMensal` negativa (`-100`), zero (`0`), overflow (`999999999999`), CPF incompleto (`123`) e `propostaId` vazio ou gigante (`64 KB`) rejeitados com **`400 Bad Request`**.
- **Injeção de filtro de consulta e manipulação de IDs**: `GET /propostas/prop"OR"1=1/status`, `GET /propostas/auditoria?propostaId='; DROP TABLE...` e `POST /propostas/tarefas/0/aprovar` rejeitados com **`400 Bad Request`**.
- **CRLF / Header Injection em `X-Correlation-Id`**: payload `evil\r\nSet-Cookie: hacked=true` neutralizado e substituído por UUID limpo.
- **Tampering de métodos HTTP e Mass Assignment**: `GET/PUT/PATCH/DELETE` em `/propostas` retornam **`405 Method Not Allowed`**; campos extras no JSON (`role: "ADMIN"`, `approved: true`) são ignorados pelo record `PropostaConta`.
- **Proteção LGPD**: CPFs persistidos em `propostas_historico` passam por mascaramento (`123.***.***-01`) e não são registrados em logs.

---

## 3. Resultado da Execução (`mvn clean verify`)

- **Testes**: **`63`** executados (unitários, integração, segurança, estabilidade e E2E contra Docker Camunda 8.8), **`0`** falhas, **`0`** erros, **`0`** ignorados.
- **Cobertura JaCoCo**: **`100%`** (`INSTRUCTION`, `BRANCH` e `LINE`) nas **`19` classes** do projeto (`All coverage checks have been met`).

---

## 4. Achados de Infraestrutura (Ambiente Local vs. Produção)

> [!WARNING]
> Os itens abaixo permanecem configurados em [docker-compose.yml](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/docker-compose.yml) e [application.yml](file:///c:/Users/mdiaz/Projetos/camunda-itau-lab/conta-orchestrator/src/main/resources/application.yml) exclusivamente para facilitar o laboratório local e **devem ser endurecidos antes de qualquer deploy produtivo**:

1. **Autenticação da API**: adicionar `spring-boot-starter-oauth2-resource-server` (JWT/OIDC) protegendo `/propostas/**` e `/actuator/**` (mantendo apenas `/actuator/health` público).
2. **Camunda & Elasticsearch**: remover `CAMUNDA_SECURITY_AUTHENTICATION_UNPROTECTEDAPI=true` e `xpack.security.enabled=false`, habilitando TLS no gRPC (`26500`) e autenticação OAuth2/Identity.
3. **Credenciais do PostgreSQL**: substituir `conta_user`/`conta_pass` em texto plano no `docker-compose.yml` por *secrets* gerenciados.
4. **Rate Limiting**: aplicar limitação de taxa (*rate limiting*) no API Gateway/Ingress para mitigação de DDoS em `POST /propostas`.
