-- =============================================================================
-- V4__admin_sala_e_confirmacao_automatica.sql
-- Papel ADMIN_SALA por sala + confirmacao automatica ao entrar/criar sala
-- =============================================================================

-- 1. Adiciona papel_sala em participacao_sala (ADMIN_SALA | PARTICIPANTE)
ALTER TABLE participacao_sala
    ADD COLUMN papel_sala VARCHAR(20) NOT NULL DEFAULT 'PARTICIPANTE';

ALTER TABLE participacao_sala
    ADD CONSTRAINT chk_participacao_papel_sala
        CHECK (papel_sala IN ('ADMIN_SALA', 'PARTICIPANTE'));

CREATE INDEX idx_participacao_sala_papel
    ON participacao_sala (sala_id, papel_sala)
    WHERE ativo = TRUE;

-- 2. Backfill: criadores ja participantes recebem ADMIN_SALA e confirmacao ativa
UPDATE participacao_sala ps
SET papel_sala    = 'ADMIN_SALA',
    ativo         = TRUE,
    confirmado    = TRUE,
    confirmado_em = COALESCE(ps.confirmado_em, ps.data_cadastro, NOW()),
    data_alteracao = NOW()
FROM sala s
WHERE ps.sala_id = s.id
  AND ps.usuario_id = s.criado_por_id;

-- 3. Backfill: criadores que ainda nao tinham linha em participacao_sala entram como ADMIN_SALA confirmados
INSERT INTO participacao_sala (
    sala_id,
    usuario_id,
    papel_sala,
    confirmado,
    confirmado_em,
    ativo,
    data_cadastro,
    data_alteracao
)
SELECT
    s.id,
    s.criado_por_id,
    'ADMIN_SALA',
    TRUE,
    COALESCE(s.data_cadastro, NOW()),
    TRUE,
    COALESCE(s.data_cadastro, NOW()),
    NOW()
FROM sala s
WHERE NOT EXISTS (
    SELECT 1
    FROM participacao_sala ps
    WHERE ps.sala_id = s.id
      AND ps.usuario_id = s.criado_por_id
);

-- 4. Regra nova: quem ja esta ativo em uma sala e automaticamente confirmado
UPDATE participacao_sala
SET confirmado     = TRUE,
    confirmado_em  = COALESCE(confirmado_em, data_cadastro, NOW()),
    data_alteracao = NOW()
WHERE ativo = TRUE
  AND confirmado = FALSE;
