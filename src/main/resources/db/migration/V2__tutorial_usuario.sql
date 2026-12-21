-- =============================================================================
-- V2__tutorial_usuario.sql - Controle de tutoriais e auditoria de promocao ADMIN
-- =============================================================================

ALTER TABLE usuario
    ADD COLUMN tutorial_participante_concluido_em TIMESTAMPTZ,
    ADD COLUMN tutorial_admin_concluido_em        TIMESTAMPTZ;

ALTER TABLE auditoria_evento
    DROP CONSTRAINT chk_auditoria_acao;

ALTER TABLE auditoria_evento
    ADD CONSTRAINT chk_auditoria_acao CHECK (acao IN (
        'ALTERAR_PRAZO',
        'REFAZER_SORTEIO',
        'CONSULTAR_TODOS_SORTEIOS',
        'INATIVAR_PARTICIPANTE',
        'DISPARAR_LEMBRETE_MANUAL',
        'ALTERAR_STATUS_USUARIO',
        'EXECUTAR_SORTEIO_MANUAL',
        'PROMOVER_ADMIN',
        'REVOGAR_ADMIN'
    ));
