-- =============================================================================
-- V6__perfil_modo_teste_exclusao_e_admin.sql
-- Modo de teste, exclusao segura de sala preservando auditoria e CRUD admin
-- Nao altera migrations V1 a V5.
-- =============================================================================

-- 1. Flag de modo de teste na sala
ALTER TABLE sala
    ADD COLUMN IF NOT EXISTS modo_teste BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX IF NOT EXISTS idx_sala_modo_teste
    ON sala (modo_teste, criado_por_id)
    WHERE ativo = TRUE;

-- 2. Flags em usuario: conta ficticia de teste + controle seguro de senha local (Google-only vs senha)
ALTER TABLE usuario
    ADD COLUMN IF NOT EXISTS conta_teste BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS possui_senha_local BOOLEAN NOT NULL DEFAULT TRUE;

CREATE INDEX IF NOT EXISTS idx_usuario_conta_teste
    ON usuario (conta_teste);

-- 3. Preservar auditoria_evento apos exclusao definitiva de sala ou limpeza de contas de teste
ALTER TABLE auditoria_evento
    ADD COLUMN IF NOT EXISTS sala_nome_snapshot VARCHAR(120);

UPDATE auditoria_evento ae
SET sala_nome_snapshot = s.nome
FROM sala s
WHERE ae.sala_id = s.id
  AND ae.sala_nome_snapshot IS NULL;

ALTER TABLE auditoria_evento
    DROP CONSTRAINT IF EXISTS auditoria_evento_sala_id_fkey;

ALTER TABLE auditoria_evento
    ADD CONSTRAINT auditoria_evento_sala_id_fkey
        FOREIGN KEY (sala_id) REFERENCES sala(id) ON DELETE SET NULL;

ALTER TABLE auditoria_evento
    DROP CONSTRAINT IF EXISTS auditoria_evento_usuario_id_fkey;

ALTER TABLE auditoria_evento
    ADD CONSTRAINT auditoria_evento_usuario_id_fkey
        FOREIGN KEY (usuario_id) REFERENCES usuario(id) ON DELETE SET NULL;

-- 4. Expandir constraint de acoes de auditoria
ALTER TABLE auditoria_evento
    DROP CONSTRAINT IF EXISTS chk_auditoria_acao;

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
        'REVOGAR_ADMIN',
        'EXCLUIR_SALA',
        'INICIAR_MODO_TESTE',
        'SAIR_MODO_TESTE',
        'CRIAR_USUARIO_ADMIN',
        'EDITAR_USUARIO_ADMIN'
    ));
