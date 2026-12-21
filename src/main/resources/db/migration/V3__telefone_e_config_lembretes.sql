-- =============================================================================
-- V3__telefone_e_config_lembretes.sql
-- Telefone (WhatsApp) em usuario/convite_email + configuracao completa de lembretes
-- =============================================================================

-- 1. Telefone (padrao E.164 brasileiro: +55 + DDD + 8 ou 9 digitos)
ALTER TABLE usuario
    ADD COLUMN telefone VARCHAR(20);

ALTER TABLE usuario
    ADD CONSTRAINT chk_usuario_telefone_e164
        CHECK (telefone IS NULL OR telefone ~ '^\+55[1-9][0-9]{9,10}$');

CREATE INDEX idx_usuario_telefone ON usuario (telefone) WHERE telefone IS NOT NULL;

ALTER TABLE convite_email
    ADD COLUMN telefone VARCHAR(20);

ALTER TABLE convite_email
    ADD CONSTRAINT chk_convite_telefone_e164
        CHECK (telefone IS NULL OR telefone ~ '^\+55[1-9][0-9]{9,10}$');

-- 2. Configuracao de lembretes por sala
CREATE TABLE configuracao_lembrete_sala (
    id                            BIGSERIAL PRIMARY KEY,
    sala_id                       BIGINT      NOT NULL UNIQUE REFERENCES sala(id),
    ativo                         BOOLEAN     NOT NULL DEFAULT TRUE,
    modo_envio                    VARCHAR(20) NOT NULL DEFAULT 'AMBOS',
    canal_whatsapp                BOOLEAN     NOT NULL DEFAULT TRUE,
    canal_email                   BOOLEAN     NOT NULL DEFAULT FALSE,
    notificar_pendentes           BOOLEAN     NOT NULL DEFAULT TRUE,
    notificar_convidados_sem_conta BOOLEAN    NOT NULL DEFAULT TRUE,
    notificar_confirmados         BOOLEAN     NOT NULL DEFAULT FALSE,
    dias_antes_prazo              VARCHAR(50) NOT NULL DEFAULT '7,3,1',
    horario_envio                 VARCHAR(5)  NOT NULL DEFAULT '09:00',
    mensagem_template             TEXT,
    atualizado_em                 TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_config_lembrete_modo
        CHECK (modo_envio IN ('AUTOMATICO', 'MANUAL', 'AMBOS')),
    CONSTRAINT chk_config_lembrete_horario
        CHECK (horario_envio ~ '^([01][0-9]|2[0-3]):[0-5][0-9]$')
);

CREATE INDEX idx_config_lembrete_ativo_modo
    ON configuracao_lembrete_sala (ativo, modo_envio);

-- 3. Evolucao de log_lembrete para suportar canais EMAIL/WHATSAPP e PENDENTE_MANUAL
ALTER TABLE log_lembrete
    ADD COLUMN canal VARCHAR(20) NOT NULL DEFAULT 'EMAIL',
    ADD COLUMN destinatario_telefone VARCHAR(20);

ALTER TABLE log_lembrete
    DROP CONSTRAINT chk_log_lembrete_status;

ALTER TABLE log_lembrete
    ADD CONSTRAINT chk_log_lembrete_status
        CHECK (status_envio IN ('ENVIADO', 'FALHA', 'PENDENTE_MANUAL'));

ALTER TABLE log_lembrete
    DROP CONSTRAINT chk_log_lembrete_tipo;

ALTER TABLE log_lembrete
    ADD CONSTRAINT chk_log_lembrete_tipo CHECK (tipo IN (
        'CONVITE_CADASTRO',
        'CONFIRMACAO',
        'AVISO_CONFIRMADO',
        'SORTEIO_CONCLUIDO',
        'SORTEIO_REFEITO',
        'ALERTA_ADMIN_MINIMO'
    ));

ALTER TABLE log_lembrete
    ADD CONSTRAINT chk_log_lembrete_canal
        CHECK (canal IN ('EMAIL', 'WHATSAPP'));

-- 4. Auditoria para configuracao de lembretes
ALTER TABLE auditoria_evento
    DROP CONSTRAINT chk_auditoria_acao;

ALTER TABLE auditoria_evento
    ADD CONSTRAINT chk_auditoria_acao CHECK (acao IN (
        'ALTERAR_PRAZO',
        'REFAZER_SORTEIO',
        'CONSULTAR_TODOS_SORTEIOS',
        'INATIVAR_PARTICIPANTE',
        'DISPARAR_LEMBRETE_MANUAL',
        'CONFIGURAR_LEMBRETES',
        'ALTERAR_STATUS_USUARIO',
        'EXECUTAR_SORTEIO_MANUAL',
        'PROMOVER_ADMIN',
        'REVOGAR_ADMIN'
    ));
