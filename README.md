# Sistema de amigo secreto em familia

Aplicação web para organizar o amigo secreto da família sem listas copiadas no grupo, papéis recortados nem deslocamento presencial apenas para o sorteio. Cada familiar tem uma conta própria, confirma participação com um clique até o prazo, recebe lembretes automáticos e consulta o portfólio de presentes dos demais integrantes.

> **Status:** Em planejamento / desenvolvimento inicial (v1.0)

---

## Problema que o projeto resolve

No formato tradicional, o organizador envia a lista no grupo, cada pessoa copia a mensagem inteira marcando `✅` ao lado do nome e, depois, os nomes são impressos, recortados e colocados em uma caixinha na casa de alguém — exigindo deslocamento apenas para sortear.

O sistema centraliza todo esse fluxo em uma interface **mobile-first** pensada tanto para jovens quanto para pessoas mais velhas: fontes legíveis, alto contraste, linguagem simples e botões diretos para as ações principais.

---

## Funcionalidades (v1.0)

### Participantes
- **Conta própria e acesso seguro:** cadastro, login, logout e recuperação de senha via link de uso único.
- **Confirmação em 1 clique:** entrada na sala por convite e botão em destaque para confirmar participação até a data-limite.
- **Portfólio de presentes:** upload de foto de perfil, nome de exibição e lista/descrição do que gostaria de ganhar, visível para os demais integrantes da sala.
- **Consulta do amigo sorteado:** após o sorteio, visualização individual e atalho direto para o portfólio de quem você tirou.

### Administradores (`ADMIN`)
- **Gestão da sala e prazos:** criação e edição da sala, link/código de convite e **alteração do prazo** de confirmação.
- **Acompanhamento e lembretes:** pré-cadastro de e-mails convidados, painel de confirmados vs. pendentes, disparo manual de lembretes e texto pronto para copiar no grupo.
- **Controle completo dos sorteios:** **visualização de todos os sorteios** (quem tirou quem) e opção de **refazer o sorteio** quando necessário.

### Automação e regras do sorteio
- **Lembretes automáticos:** envio de e-mails (SMTP) para quem ainda não criou conta ou ainda não confirmou presença antes do prazo (cessa assim que a pessoa confirma).
- **Sorteio automático no encerramento do prazo:** execução transacional em ciclo único com `SecureRandom` (Fisher-Yates), garantindo ausência de autotiro (`sorteador ≠ sorteado`) e bijeção exata (nenhum nome repetido).

---

## Stack e Arquitetura

| Camada | Tecnologias |
|---|---|
| **Backend** | Java 21, Quarkus 3.39.1, Maven, Quarkus REST + Jackson, Hibernate ORM com Panache, Hibernate Validator, Flyway, SmallRye Health (`/q/health/ready`), SmallRye OpenAPI, Quarkus Mailer (SMTP), Quarkus Scheduler |
| **Testes (Backend)** | JUnit (`quarkus-junit`), REST Assured, `quarkus-test-security`, `quarkus-test-oidc-server`, Quarkus Dev Services |
| **Frontend** | Angular 22.1, TypeScript 6.0, Angular Material & CDK 22.2, RxJS 7.8, Angular Signals, Vitest 4.0 + JSDOM, Prettier |
| **Identidade e Segurança** | Keycloak 26.8.2 (OIDC + Admin REST API, papéis `ADMIN` e `PARTICIPANTE`), padrão **BFF** com cookie `HttpOnly`/`SameSite=Lax` (`as_session`), anti-CSRF (`X-Requested-With`), rate limiting (`429`), tokens de uso único em hash **SHA-256** |
| **Banco de Dados** | PostgreSQL 16 (`postgres:16-alpine`) em rede privada, dividido em 2 bancos: `amigo_secreto` (aplicação) e `keycloak` (identidade). Senhas nunca são gravadas no banco da aplicação |
| **Storage** | RustFS 1.0.7 (compatível com S3 via `quarkus-amazon-s3`) para armazenamento das fotos dos portfólios |
| **Infraestrutura** | Docker, Docker Compose, Nginx 1.27 (proxy reverso `/api/*` + SPA Angular + gzip + headers de segurança), imagens multi-stage (`maven:3.9.9-eclipse-temurin-21`, `eclipse-temurin:21-jre-alpine` UID 1001, `node:22-alpine`), Docker Secrets, Bash e OpenSSL |

**Padrões adotados:**
- Backend em camadas (`Resource → Service → Repository → PostgreSQL`), exclusão lógica (`ativo = false`), DTOs `record` (Java 21) e respostas de erro padronizadas **RFC 7807 (Problem Details)**.
- **Autenticação BFF:** o navegador nunca manipula tokens JWT diretamente; apenas o backend gerencia os tokens junto ao Keycloak.
- **Integridade no banco:** tabela `sorteio_par` protegida com `UNIQUE(sala_id, sorteador_id)`, `UNIQUE(sala_id, sorteado_id)` e `CHECK (sorteador_id <> sorteado_id)`.
- **Schema por ambiente:** Flyway + Hibernate `validate` em `%prod`, Hibernate `update` + `import.sql` em `%dev`, e PostgreSQL temporário via Dev Services em `%test`.

---

## Estrutura prevista do repositório

```text
AmigoSecreto_Quarkus_Angular/
├── docker-compose.yml              # Stack completa em rede privada
├── .env.example                    # Modelo de variáveis de ambiente (SMTP, URLs, etc.)
├── deploy/
│   ├── docker/                     # Dockerfiles multi-stage (backend e frontend+nginx)
│   ├── nginx/default.conf          # Proxy reverso /api/* + SPA Angular
│   ├── keycloak/                   # Realm amigo-secreto (clients, roles e admin)
│   ├── postgres/                   # Script de criação do banco keycloak
│   └── scripts/                    # setup-vps.sh e backup-db.sh (.sql.gz)
├── docs/                           # Documentação de requisitos, arquitetura e guia da família
└── AmigoSecreto/
    ├── pom.xml
    ├── docker-compose.yml          # Compose leve de desenvolvimento (RustFS)
    ├── src/main/
    │   ├── java/br/amigosecreto/
    │   │   ├── resource/           # Controllers REST
    │   │   ├── service/            # Regras de negócio, sorteio, S3 e e-mail
    │   │   ├── scheduler/          # Tarefas agendadas (lembretes e sorteio)
    │   │   ├── repository/         # Repositories Panache
    │   │   ├── model/              # Entidades JPA e Enums
    │   │   ├── dto/                # Records de entrada/saída
    │   │   ├── security/           # BFF, Keycloak, CSRF, Rate Limit e Tokens
    │   │   └── exception/          # Exceções e TratadorDeErros (RFC 7807)
    │   └── resources/
    │       ├── application.properties
    │       ├── import.sql          # Seed de dev/test
    │       └── db/migration/       # Migrations Flyway (%prod)
    ├── src/test/
    └── frontend/                   # Aplicação Angular 22.1 (Standalone + Signals)
        └── src/app/
            ├── components/         # auth/, sala/, portfolio/, resultado/, admin/, shared/
            ├── services/
            ├── guards/
            ├── interceptors/
            ├── resolvers/
            └── models/
```

---

## Como executar

### Stack completa (Docker Compose)
Na raiz do repositório:

```bash
cp .env.example .env
# Preencha as variáveis de ambiente (SMTP, URLs e segredos) no .env
docker compose up -d --build
```

O script `deploy/scripts/backup-db.sh` realiza backups compactados (`.sql.gz`) de ambos os bancos (`amigo_secreto` e `keycloak`) via `pg_dump`.

### Desenvolvimento local
1. **Storage (RustFS):**
   ```bash
   cd AmigoSecreto
   docker compose up -d
   ```
2. **Backend (Quarkus em modo dev):**
   ```bash
   ./mvnw quarkus:dev
   ```
3. **Frontend (Angular):**
   ```bash
   cd frontend
   npm install
   npm start
   ```

---

## Testes

- **Backend (JUnit + REST Assured + Dev Services):**
  ```bash
  cd AmigoSecreto
  ./mvnw test
  ```
- **Frontend (Vitest):**
  ```bash
  cd AmigoSecreto/frontend
  npm test
  ```

---

## Documentação e evolução

A documentação completa do ciclo de vida do sistema (visão, requisitos `RF`/`RNF`/`RN`, modelagem, decisões técnicas, plano de testes, implantação e manutenção) fica em `docs/`.

**Fora do escopo da v1.0 (possíveis evoluções futuras):**
- Aplicativo móvel nativo (Android/iOS).
- Envio de lembretes via WhatsApp/SMS.
- Regras avançadas de exclusão no sorteio (ex.: impedir que casais ou pessoas da mesma casa se tirem).
- Chat anônimo entre participante e amigo sorteado.
