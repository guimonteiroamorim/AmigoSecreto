-- Cria o banco de dados dedicado ao Keycloak, separado do banco principal da aplicacao (amigo_secreto).
SELECT 'CREATE DATABASE keycloak'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'keycloak')\gexec
