-- V5: Suporte a login social com Google (OAuth 2.0 Authorization Code + validacao server-side de id_token)
-- Nao altera migrations V1 a V4.

ALTER TABLE usuario
    ADD COLUMN IF NOT EXISTS google_sub VARCHAR(128);

CREATE UNIQUE INDEX IF NOT EXISTS uk_usuario_google_sub
    ON usuario (google_sub)
    WHERE google_sub IS NOT NULL;
