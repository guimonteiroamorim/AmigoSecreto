-- =============================================================================
-- V7__historico_salas_e_sorteios.sql
-- 1) Controle de primeira revelacao em sorteio_par (primeira_revelacao_em)
-- 2) Historico imutavel ("print") de salas reais sorteadas que sobrevive
--    a exclusao da sala ou da conta (sem ON DELETE CASCADE vindo de sala)
-- Nao altera migrations V1 a V6.
-- =============================================================================

-- 1. Flag de primeira revelacao na tabela de pares sorteados
ALTER TABLE sorteio_par
    ADD COLUMN IF NOT EXISTS primeira_revelacao_em TIMESTAMPTZ NULL;

-- 2. Snapshot imutavel da sala sorteada (referencia solta para sala_origem_id)
CREATE TABLE IF NOT EXISTS historico_sala (
    id                        BIGSERIAL    PRIMARY KEY,
    sala_origem_id            BIGINT       NULL,
    nome_sala                 VARCHAR(120) NOT NULL,
    descricao_valor           VARCHAR(500) NULL,
    organizador_usuario_id    BIGINT       NULL REFERENCES usuario(id) ON DELETE SET NULL,
    organizador_nome_snapshot VARCHAR(120) NOT NULL,
    rodada                    INT          NOT NULL,
    data_prazo_sorteio        TIMESTAMPTZ  NULL,
    data_sorteio              TIMESTAMPTZ  NOT NULL,
    total_participantes       INT          NOT NULL,
    substituida               BOOLEAN      NOT NULL DEFAULT FALSE,
    sala_excluida             BOOLEAN      NOT NULL DEFAULT FALSE,
    sala_excluida_em          TIMESTAMPTZ  NULL,
    criado_em                 TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_historico_sala_rodada CHECK (rodada >= 1),
    CONSTRAINT chk_historico_sala_total CHECK (total_participantes >= 1)
);

CREATE INDEX IF NOT EXISTS idx_historico_sala_origem
    ON historico_sala (sala_origem_id);

CREATE INDEX IF NOT EXISTS idx_historico_sala_data
    ON historico_sala (data_sorteio DESC, id DESC);

-- 3. Snapshot imutavel de participantes e do amigo secreto sorteado naquela rodada
CREATE TABLE IF NOT EXISTS historico_sala_participante (
    id                           BIGSERIAL    PRIMARY KEY,
    historico_sala_id            BIGINT       NOT NULL REFERENCES historico_sala(id) ON DELETE CASCADE,
    usuario_id                   BIGINT       NULL REFERENCES usuario(id) ON DELETE SET NULL,
    nome_snapshot                VARCHAR(120) NOT NULL,
    papel_sala_snapshot          VARCHAR(20)  NOT NULL,
    amigo_usuario_id             BIGINT       NULL REFERENCES usuario(id) ON DELETE SET NULL,
    amigo_nome_snapshot          VARCHAR(120) NOT NULL,
    amigo_nome_exibicao_snapshot VARCHAR(80)  NULL,
    amigo_dicas_snapshot         TEXT         NULL,
    amigo_observacoes_snapshot   VARCHAR(500) NULL,
    CONSTRAINT chk_hist_part_papel CHECK (papel_sala_snapshot IN ('ORGANIZADOR', 'PARTICIPANTE'))
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_hist_part_sala_usuario
    ON historico_sala_participante (historico_sala_id, usuario_id)
    WHERE usuario_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_hist_part_usuario
    ON historico_sala_participante (usuario_id);

-- 4. Backfill seguro: apenas salas reais (modo_teste = FALSE) que possuem sorteio_par
INSERT INTO historico_sala (
    sala_origem_id,
    nome_sala,
    descricao_valor,
    organizador_usuario_id,
    organizador_nome_snapshot,
    rodada,
    data_prazo_sorteio,
    data_sorteio,
    total_participantes,
    substituida,
    sala_excluida,
    sala_excluida_em,
    criado_em
)
SELECT
    s.id,
    s.nome,
    s.descricao,
    s.criado_por_id,
    COALESCE(org.nome_completo, 'Organizador da sala'),
    r.rodada,
    s.prazo_confirmacao,
    COALESCE(
        CASE WHEN r.rodada = s.numero_rodada THEN s.sorteado_em ELSE NULL END,
        r.data_rodada,
        NOW()
    ),
    r.total_pares,
    (r.rodada < s.numero_rodada),
    FALSE,
    NULL,
    NOW()
FROM sala s
JOIN (
    SELECT
        sp.sala_id,
        sp.rodada,
        COUNT(*)::INT AS total_pares,
        MAX(sp.data_cadastro) AS data_rodada
    FROM sorteio_par sp
    GROUP BY sp.sala_id, sp.rodada
) r ON r.sala_id = s.id
LEFT JOIN usuario org ON org.id = s.criado_por_id
WHERE s.modo_teste = FALSE
  AND NOT EXISTS (
      SELECT 1
      FROM historico_sala hs
      WHERE hs.sala_origem_id = s.id
        AND hs.rodada = r.rodada
  );

INSERT INTO historico_sala_participante (
    historico_sala_id,
    usuario_id,
    nome_snapshot,
    papel_sala_snapshot,
    amigo_usuario_id,
    amigo_nome_snapshot,
    amigo_nome_exibicao_snapshot,
    amigo_dicas_snapshot,
    amigo_observacoes_snapshot
)
SELECT
    hs.id,
    sp.sorteador_id,
    COALESCE(p_sorteador.nome_exibicao, u_sorteador.nome_completo),
    CASE
        WHEN s.criado_por_id = sp.sorteador_id OR ps.papel_sala = 'ADMIN_SALA' THEN 'ORGANIZADOR'
        ELSE 'PARTICIPANTE'
    END,
    sp.sorteado_id,
    u_sorteado.nome_completo,
    COALESCE(p_sorteado.nome_exibicao, u_sorteado.nome_completo),
    p_sorteado.desejos_presente,
    p_sorteado.observacoes_extras
FROM sorteio_par sp
JOIN sala s ON s.id = sp.sala_id
JOIN historico_sala hs ON hs.sala_origem_id = sp.sala_id AND hs.rodada = sp.rodada
JOIN usuario u_sorteador ON u_sorteador.id = sp.sorteador_id
JOIN usuario u_sorteado ON u_sorteado.id = sp.sorteado_id
LEFT JOIN participacao_sala ps ON ps.sala_id = sp.sala_id AND ps.usuario_id = sp.sorteador_id
LEFT JOIN portfolio p_sorteador ON p_sorteador.usuario_id = sp.sorteador_id
LEFT JOIN portfolio p_sorteado ON p_sorteado.usuario_id = sp.sorteado_id
WHERE s.modo_teste = FALSE
  AND NOT EXISTS (
      SELECT 1
      FROM historico_sala_participante hsp
      WHERE hsp.historico_sala_id = hs.id
        AND hsp.usuario_id = sp.sorteador_id
  );
