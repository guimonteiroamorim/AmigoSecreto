# Fase 0 — Diagnóstico Arquitetural e Plano de Estudo do Backend

## 1. Árvore atual do repositório inspecionada
- **Raiz do projeto (`amigo-secreto-familia/`):** `pom.xml`, `mvnw`, `mvnw.cmd`, `docker-compose.yml`, `.env`, `.env.example`, `.gitignore`, `.gitattributes`, `.dockerignore`, `README.md`.
- **Infraestrutura (`deploy/`):**
  - `deploy/postgres/01-init-keycloak.sql`
  - `deploy/keycloak/realm-amigo-secreto.template.json` (e `realm-amigo-secreto.json` gerado localmente, ignorado pelo Git)
  - `deploy/scripts/setup-keycloak.sh`
  - `deploy/README.md`
- **Subpasta `AmigoSecreto/`:**
  - `AmigoSecreto/frontend/` — aplicação Angular (estritamente fora do escopo; não será alterada).
  - `AmigoSecreto/src/` e `AmigoSecreto/test/` — arquivos default de quickstart (`GreetingResource`, `MyEntity`, `MyRemoteService`, `application.properties`) fora do diretório padrão Maven (`src/main/java` não existe ainda na raiz).
- **Skills no workspace:** `.agent/skills/` e `.agents/skills/` não existem neste repositório; portanto serão aplicados explicitamente os **5 playbooks de engenharia** abaixo.

## 2. Análise do `pom.xml` real e compatibilidade com Quarkus 4.0.2.1
- **Java:** `21` (`<maven.compiler.release>21</maven.compiler.release>`, ambiente validado com OpenJDK `21.0.13-LTS`).
- **Quarkus BOM:** `io.quarkus.platform:quarkus-bom:4.0.2.1`.
- **Diferenças críticas em relação ao Quarkus 3.39.1 (verificadas no effective POM):**
  - **Jackson 3 (`tools.jackson.core:jackson-databind:3.1.9`):** em Quarkus 4.x o `ObjectMapper` e APIs `databind` usam `tools.jackson.databind.*` (enquanto anotações como `@JsonInclude` permanecem em `com.fasterxml.jackson.annotation.*`).
  - **Hibernate ORM 8 (`8.0.0.CR2`)** com Jakarta Persistence 4.0.
  - **JUnit em Quarkus 4.x:** usar `io.quarkus:quarkus-junit` e `io.quarkus:quarkus-junit-mockito` (não `quarkus-junit5`).
  - **Flyway (`13.12.2`):** adicionar `io.quarkus:quarkus-flyway` e `org.flywaydb:flyway-database-postgresql` (ambos gerenciados pelo BOM `4.0.2.1`).
  - **S3 / RustFS:** `quarkus-amazon-s3` não integra o BOM principal do Quarkus 4.0.2.1; será usado o SDK oficial AWS v2 (`software.amazon.awssdk:s3` + `software.amazon.awssdk:url-connection-client`) encapsulado por um produtor CDI com `forcePathStyle(true)`, `endpointOverride` e timeouts explícitos (`connectTimeout`/`socketTimeout`), evitando qualquer incompatibilidade binária de extensões Quarkiverse 3.x.
- **Dependências já presentes:** `quarkus-rest`, `quarkus-rest-jackson`, `quarkus-rest-client`, `quarkus-rest-client-jackson`, `quarkus-hibernate-orm`, `quarkus-hibernate-orm-panache`, `quarkus-jdbc-postgresql`, `quarkus-hibernate-validator`, `quarkus-smallrye-openapi`, `quarkus-arc`, `quarkus-junit`, `rest-assured`.
- **Extensões adicionadas (todas verificadas no BOM `4.0.2.1` + AWS SDK v2):**
  - `io.quarkus:quarkus-flyway` + `org.flywaydb:flyway-database-postgresql`
  - `io.quarkus:quarkus-smallrye-health`
  - `io.quarkus:quarkus-security`
  - `io.quarkus:quarkus-mailer`
  - `io.quarkus:quarkus-scheduler`
  - `software.amazon.awssdk:s3` + `software.amazon.awssdk:url-connection-client`
  - `io.quarkus:quarkus-test-security` (`test`) + `io.quarkus:quarkus-junit-mockito` (`test`)

## 3. Pacote base Java adotado
- Como `src/main/java` ainda não existe na raiz do repositório Maven, adota-se o pacote base **`br.unitins.amigosecreto`** no layout padrão Maven (`src/main/java/br/unitins/amigosecreto/...`, `src/main/resources/...`, `src/test/java/br/unitins/amigosecreto/...`).
- O diretório `AmigoSecreto/frontend` não será tocado.

## 4. Conferência da infraestrutura existente (`deploy/` e `docker-compose.yml`)
- **Keycloak (`deploy/keycloak/realm-amigo-secreto.template.json`):**
  - Realm: `amigo-secreto` (`registrationAllowed: false`, `resetPasswordAllowed: false`, `verifyEmail: false`, `rememberMe: false`, `sslRequired: "none"`, `passwordPolicy: "length(8)"`, `accessTokenLifespan: 300`, `ssoSessionIdleTimeout: 28800`, `ssoSessionMaxLifespan: 86400`).
  - Client confidencial: `amigo-secreto-backend` (`publicClient: false`, `standardFlowEnabled: false`, `implicitFlowEnabled: false`, `directAccessGrantsEnabled: true`, `serviceAccountsEnabled: true`, `frontchannelLogout: false`).
  - Roles do realm: `ADMIN` e `PARTICIPANTE`.
  - Service account: `service-account-amigo-secreto-backend` com menor privilégio em `realm-management`: `manage-users`, `view-users`, `query-users`, `view-realm` (sem `realm-admin`).
- **PostgreSQL (`deploy/postgres/01-init-keycloak.sql`):** banco da aplicação `amigo_secreto` separado do banco `keycloak`.
- **Segurança do repositório:** `.gitignore` já protege `.env` e `deploy/keycloak/realm-amigo-secreto.json`; `.gitattributes` garante `LF`.

## 5. Estratégia local (`%dev`) vs. produção (`%prod`)
- `docker-compose.yml` permanece **intacto**, sem nenhuma porta pública para PostgreSQL ou Keycloak.
- Será criado **`docker-compose.dev.yml`** (override exclusivo de desenvolvimento local) expondo portas apenas em `127.0.0.1`:
  - `postgres`: `127.0.0.1:5432:5432`
  - `keycloak`: `127.0.0.1:8080:8080`
  - `rustfs` (`rustfs/rustfs:latest`, S3 compatível): API `127.0.0.1:9000:9000` e console `127.0.0.1:9001:9001`
  - `mailpit` (`axllent/mailpit:latest`, SMTP local): SMTP `127.0.0.1:1025:1025` e UI web `127.0.0.1:8025:8025`
- No Quarkus em `%dev`, a API rodará na porta `8081` (ou configurável via `QUARKUS_HTTP_PORT`, evitando colisão com o Keycloak local em `127.0.0.1:8080` durante `./mvnw quarkus:dev`), mantendo `8080` em `%prod`.

## 6. Bloqueios / observações técnicas
- **Docker Desktop parado durante a sessão:** caso o Docker não esteja rodando no momento do `./mvnw test`, os testes unitários puros executarão imediatamente e os testes `@QuarkusTest` com Dev Services PostgreSQL dependerão da inicialização do Docker Desktop (será verificado e reportado de forma transparente na Fase 6).
- Nenhum bloqueio estrutural impede a execução das Fases 1 a 6.

---

## Checklist dos 5 Playbooks de Engenharia

- [x] **Skill 1 — Descoberta Arquitetural:** `pom.xml`, infraestrutura `deploy/`, árvore de pastas e versões exatas do Quarkus `4.0.2.1` (Jackson 3, Hibernate 8, Flyway 13, `quarkus-junit`, `quarkus-swagger-ui.always-include` + política HTTP deny em `/q/openapi*`) inspecionadas e validadas no build real.
- [x] **Skill 2 — Engenharia Quarkus em Camadas:** `Resource → Service → Repository → Model → PostgreSQL`, DTOs `record`, exclusão lógica, `PageResponse<T>` e erros RFC 7807 (`Problem` + `TratadorDeErros`) implementados.
- [x] **Skill 3 — Segurança Headless:** BFF com cookie `HttpOnly`/`SameSite=Lax`, `CsrfProtectionFilter`, `SecurityHeadersFilter`, `LoginRateLimitService`, Keycloak 100% invisível, tokens SHA-256 com consumo atômico, upload com validação de magic bytes (`ValidadorImagem`) e proxy autenticado para fotos, zero vazamento de credenciais/PII/stack traces.
- [x] **Skill 4 — Confiabilidade e Integridade de Dados:** Flyway `V1__schema_inicial.sql` com `TIMESTAMPTZ`, `CHECK`, índices únicos parciais, `@Version`, `PESSIMISTIC_WRITE`, disparo de e-mails pós-commit (`TransactionPhase.AFTER_SUCCESS`), jobs agendados idempotentes.
- [x] **Skill 5 — Qualidade e Verificação Real:** testes unitários (15/15 passando), testes `@QuarkusTest` (migrations V1+V2, segurança, concorrência, portfólio/upload, sorteio, promoção/revogação de ADMIN, tutoriais e resiliência SMTP) escritos e compilados; `mvnw -DskipTests package` concluído com `BUILD SUCCESS` e zero avisos de configuração.

---

## Atualização — Migration `V2__tutorial_usuario.sql` e novos endpoints

- **Migration `V2__tutorial_usuario.sql`:**
  - Adiciona `tutorial_participante_concluido_em TIMESTAMPTZ` e `tutorial_admin_concluido_em TIMESTAMPTZ` na tabela `usuario`.
  - Atualiza `chk_auditoria_acao` em `auditoria_evento` para incluir `PROMOVER_ADMIN` e `REVOGAR_ADMIN`.
- **Estratégia de roles no Keycloak:**
  - `promoverParaAdmin` atribui a realm role `ADMIN` mantendo `PARTICIPANTE` (e encerra sessões SSO no Keycloak); `revogarAdmin` garante `PARTICIPANTE` e remove `ADMIN` (encerrando sessões SSO). Em ambos os casos, qualquer falha no PostgreSQL dispara compensação reversa no Keycloak e o sucesso invalida imediatamente as sessões ativas no `BffSessionStore`.
- **Novos endpoints:**
  - `PATCH /api/admin/usuarios/{id}/promover-admin` (`ADMIN`)
  - `PATCH /api/admin/usuarios/{id}/revogar-admin` (`ADMIN`)
  - `POST /api/auth/me/tutorial/{tipo}/concluir` (`@Authenticated`; `ADMIN` exigido quando `tipo=ADMIN`)
  - `DELETE /api/auth/me/tutorial/{tipo}/resetar` (`@Authenticated`; `ADMIN` exigido quando `tipo=ADMIN`)
