# Infraestrutura de Identidade e Banco de Dados

Stack Docker isolada contendo **PostgreSQL 16** (`postgres:16-alpine`) e **Keycloak 26.8.2** (`quay.io/keycloak/keycloak:26.8.2`) na rede privada `app_net`, sem exposição de portas públicas.

## Arquitetura: Keycloak 100% invisível ao usuário final

- O Keycloak não possui portas expostas ao host nem ao usuário final; toda comunicação ocorre exclusivamente na rede interna Docker (`http://keycloak:8080`) a partir do backend Quarkus BFF.
- Fluxos interativos de browser do Keycloak estão desabilitados no realm `amigo-secreto` (`registrationAllowed: false`, `resetPasswordAllowed: false`, `verifyEmail: false`, `rememberMe: false`) e no client `amigo-secreto-backend` (`standardFlowEnabled: false`, `implicitFlowEnabled: false`, `frontchannelLogout: false`).
- **Nota de implementação futura (Backend Quarkus + Angular):** os fluxos de **redefinição de senha** e **verificação de e-mail** devem ser implementados com **tokens próprios armazenados com hash SHA-256** no banco da aplicação (`amigo_secreto`) e telas próprias no Angular — **nunca** utilizar `execute-actions-email` do Keycloak (que redireciona o usuário para páginas do Keycloak).

## Operação no dia a dia (Git Bash)

1. Preparar o arquivo de realm a partir do `.env` (**obrigatório antes do primeiro `up`**):
   ```bash
   ./deploy/scripts/setup-keycloak.sh
   ```
2. Subir a infraestrutura:
   ```bash
   docker compose up -d
   docker compose ps
   ```
3. Parar preservando os dados (**sem `-v`**):
   ```bash
   docker compose down
   ```

> **Persistência:** Na primeira subida (volume `postgres_data` novo), o PostgreSQL cria os bancos `amigo_secreto` e `keycloak`, e o Keycloak cria o schema e importa o realm `amigo-secreto`. Em reinícios (`docker compose restart keycloak`) ou recriações (`docker compose down && docker compose up -d`, sem `-v`), o realm já existente no volume `postgres_data` **não é sobrescrito**.
