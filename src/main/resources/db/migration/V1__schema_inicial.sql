-- =============================================================================
-- V1__schema_inicial.sql - Sistema de Amigo Secreto em Familia (PostgreSQL 16)
-- =============================================================================
-- Regra de seguranca: NENHUMA senha ou hash de senha e armazenado neste banco.
-- Toda credencial de usuario permanece exclusivamente no Keycloak (banco keycloak).
-- Todos os timestamps utilizam TIMESTAMPTZ (UTC).

CREATE TABLE usuario (
    id              BIGSERIAL PRIMARY KEY,
    keycloak_id     VARCHAR(64)  NOT NULL UNIQUE,
    nome_completo   VARCHAR(120) NOT NULL,
    email           VARCHAR(180) NOT NULL,
    papel           VARCHAR(20)  NOT NULL,
    ativo           BOOLEAN      NOT NULL DEFAULT TRUE,
    data_cadastro   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    data_alteracao  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_usuario_papel CHECK (papel IN ('ADMIN', 'PARTICIPANTE'))
);

CREATE UNIQUE INDEX uq_usuario_email_lower ON usuario (LOWER(email));
CREATE INDEX idx_usuario_ativo ON usuario (ativo);

CREATE TABLE portfolio (
    id                  BIGSERIAL PRIMARY KEY,
    usuario_id          BIGINT       NOT NULL UNIQUE REFERENCES usuario(id),
    nome_exibicao       VARCHAR(80)  NOT NULL,
    foto_object_key     VARCHAR(255),
    foto_content_type   VARCHAR(60),
    desejos_presente    TEXT,
    observacoes_extras  VARCHAR(500),
    ativo               BOOLEAN      NOT NULL DEFAULT TRUE,
    data_cadastro       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    data_alteracao      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_portfolio_nome_lower ON portfolio (LOWER(nome_exibicao));

CREATE TABLE sala (
    id                    BIGSERIAL PRIMARY KEY,
    nome                  VARCHAR(120) NOT NULL,
    descricao             VARCHAR(500),
    codigo_convite        VARCHAR(64)  NOT NULL UNIQUE,
    prazo_confirmacao     TIMESTAMPTZ  NOT NULL,
    status                VARCHAR(20)  NOT NULL DEFAULT 'ABERTA',
    minimo_participantes  INT          NOT NULL DEFAULT 3,
    lembretes_dias_antes  VARCHAR(50)  NOT NULL DEFAULT '7,3,1',
    sorteado_em           TIMESTAMPTZ,
    numero_rodada         INT          NOT NULL DEFAULT 0,
    criado_por_id         BIGINT       NOT NULL REFERENCES usuario(id),
    version               BIGINT       NOT NULL DEFAULT 0,
    ativo                 BOOLEAN      NOT NULL DEFAULT TRUE,
    data_cadastro         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    data_alteracao        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_sala_status CHECK (status IN ('ABERTA', 'SORTEADA', 'ENCERRADA', 'CANCELADA')),
    CONSTRAINT chk_sala_minimo CHECK (minimo_participantes >= 3),
    CONSTRAINT chk_sala_rodada CHECK (numero_rodada >= 0)
);

CREATE INDEX idx_sala_status_prazo ON sala (status, prazo_confirmacao) WHERE ativo = TRUE;

CREATE TABLE convite_email (
    id                  BIGSERIAL PRIMARY KEY,
    sala_id             BIGINT       NOT NULL REFERENCES sala(id),
    email               VARCHAR(180) NOT NULL,
    nome_sugerido       VARCHAR(120),
    status              VARCHAR(20)  NOT NULL DEFAULT 'PENDENTE',
    ultimo_lembrete_em  TIMESTAMPTZ,
    ativo               BOOLEAN      NOT NULL DEFAULT TRUE,
    data_cadastro       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    data_alteracao      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_convite_status CHECK (status IN ('PENDENTE', 'CADASTRADO'))
);

CREATE UNIQUE INDEX uq_convite_email_sala_ativo
    ON convite_email (sala_id, LOWER(email))
    WHERE ativo = TRUE;

CREATE INDEX idx_convite_email_lower ON convite_email (LOWER(email)) WHERE ativo = TRUE;

CREATE TABLE participacao_sala (
    id                  BIGSERIAL PRIMARY KEY,
    sala_id             BIGINT      NOT NULL REFERENCES sala(id),
    usuario_id          BIGINT      NOT NULL REFERENCES usuario(id),
    confirmado          BOOLEAN     NOT NULL DEFAULT FALSE,
    confirmado_em       TIMESTAMPTZ,
    ultimo_lembrete_em  TIMESTAMPTZ,
    ativo               BOOLEAN     NOT NULL DEFAULT TRUE,
    data_cadastro       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    data_alteracao      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_participacao_sala_usuario UNIQUE (sala_id, usuario_id)
);

CREATE INDEX idx_participacao_sala_confirmado
    ON participacao_sala (sala_id, confirmado)
    WHERE ativo = TRUE;

CREATE TABLE sorteio_par (
    id              BIGSERIAL PRIMARY KEY,
    sala_id         BIGINT      NOT NULL REFERENCES sala(id),
    rodada          INT         NOT NULL,
    sorteador_id    BIGINT      NOT NULL REFERENCES usuario(id),
    sorteado_id     BIGINT      NOT NULL REFERENCES usuario(id),
    ativo           BOOLEAN     NOT NULL DEFAULT TRUE,
    data_cadastro   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    data_alteracao  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_sorteio_rodada CHECK (rodada >= 1),
    CONSTRAINT chk_sorteio_sem_autotiro CHECK (sorteador_id <> sorteado_id),
    CONSTRAINT uq_sorteio_rodada_sorteador UNIQUE (sala_id, rodada, sorteador_id),
    CONSTRAINT uq_sorteio_rodada_sorteado UNIQUE (sala_id, rodada, sorteado_id)
);

CREATE UNIQUE INDEX uq_sorteio_ativo_sorteador
    ON sorteio_par (sala_id, sorteador_id)
    WHERE ativo = TRUE;

CREATE UNIQUE INDEX uq_sorteio_ativo_sorteado
    ON sorteio_par (sala_id, sorteado_id)
    WHERE ativo = TRUE;

CREATE TABLE token_acao_conta (
    id              BIGSERIAL PRIMARY KEY,
    usuario_id      BIGINT      NOT NULL REFERENCES usuario(id),
    tipo            VARCHAR(30) NOT NULL,
    token_hash      VARCHAR(64) NOT NULL UNIQUE,
    expira_em       TIMESTAMPTZ NOT NULL,
    usado_em        TIMESTAMPTZ,
    ativo           BOOLEAN     NOT NULL DEFAULT TRUE,
    data_cadastro   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    data_alteracao  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_token_acao_tipo CHECK (tipo IN ('REDEFINICAO_SENHA', 'VERIFICACAO_EMAIL'))
);

CREATE INDEX idx_token_acao_usuario_tipo ON token_acao_conta (usuario_id, tipo);

CREATE TABLE log_lembrete (
    id                   BIGSERIAL PRIMARY KEY,
    sala_id              BIGINT       NOT NULL REFERENCES sala(id),
    destinatario_email   VARCHAR(180) NOT NULL,
    tipo                 VARCHAR(30)  NOT NULL,
    chave_idempotencia   VARCHAR(200) UNIQUE,
    status_envio         VARCHAR(20)  NOT NULL,
    enviado_em           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    detalhe_erro         VARCHAR(500),
    ativo                BOOLEAN      NOT NULL DEFAULT TRUE,
    data_cadastro        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    data_alteracao       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_log_lembrete_tipo CHECK (tipo IN (
        'CONVITE_CADASTRO',
        'CONFIRMACAO',
        'SORTEIO_CONCLUIDO',
        'SORTEIO_REFEITO',
        'ALERTA_ADMIN_MINIMO'
    )),
    CONSTRAINT chk_log_lembrete_status CHECK (status_envio IN ('ENVIADO', 'FALHA'))
);

CREATE INDEX idx_log_lembrete_sala ON log_lembrete (sala_id, enviado_em DESC);

CREATE TABLE auditoria_evento (
    id              BIGSERIAL PRIMARY KEY,
    usuario_id      BIGINT       REFERENCES usuario(id),
    sala_id         BIGINT       REFERENCES sala(id),
    acao            VARCHAR(40)  NOT NULL,
    detalhe         VARCHAR(500),
    ocorrido_em     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    ativo           BOOLEAN      NOT NULL DEFAULT TRUE,
    data_cadastro   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    data_alteracao  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_auditoria_acao CHECK (acao IN (
        'ALTERAR_PRAZO',
        'REFAZER_SORTEIO',
        'CONSULTAR_TODOS_SORTEIOS',
        'INATIVAR_PARTICIPANTE',
        'DISPARAR_LEMBRETE_MANUAL',
        'ALTERAR_STATUS_USUARIO',
        'EXECUTAR_SORTEIO_MANUAL'
    ))
);

CREATE INDEX idx_auditoria_sala_ocorrido ON auditoria_evento (sala_id, ocorrido_em DESC);
CREATE INDEX idx_auditoria_usuario ON auditoria_evento (usuario_id, ocorrido_em DESC);
