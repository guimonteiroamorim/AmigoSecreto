<#
.SYNOPSIS
  Gera deploy/keycloak/realm-amigo-secreto.json a partir do template e do .env.
  Execute no Windows PowerShell antes de subir os containers Docker.
#>
$ErrorActionPreference = 'Stop'

$RootDir = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$EnvFile = Join-Path $RootDir '.env'
$TemplateFile = Join-Path $RootDir 'deploy\keycloak\realm-amigo-secreto.template.json'
$OutputFile = Join-Path $RootDir 'deploy\keycloak\realm-amigo-secreto.json'

if (-not (Test-Path $EnvFile)) {
  throw "Arquivo .env nao encontrado em $EnvFile. Copie .env.example para .env e preencha os valores."
}
if (-not (Test-Path $TemplateFile)) {
  throw "Template nao encontrado em $TemplateFile."
}
if (Test-Path $OutputFile -PathType Container) {
  throw "$OutputFile e um diretorio. Remova-o antes de executar este script."
}

$envMap = @{}
Get-Content $EnvFile | ForEach-Object {
  $line = $_.Trim()
  if ($line -and -not $line.StartsWith('#') -and $line -match '^([A-Za-z_][A-Za-z0-9_]*)=(.*)$') {
    $k = $Matches[1]
    $v = $Matches[2].Trim()
    if (($v.StartsWith('"') -and $v.EndsWith('"')) -or ($v.StartsWith("'") -and $v.EndsWith("'"))) {
      $v = $v.Substring(1, $v.Length - 2)
    }
    $envMap[$k] = $v
  }
}

$required = @('KC_BACKEND_CLIENT_SECRET', 'INIT_ADMIN_EMAIL', 'INIT_ADMIN_PASSWORD')
foreach ($key in $required) {
  if (-not $envMap.ContainsKey($key) -or [string]::IsNullOrWhiteSpace($envMap[$key])) {
    throw "Variavel obrigatoria '$key' ausente ou vazia no .env."
  }
  if ($envMap[$key].StartsWith('CHANGE_ME')) {
    throw "Variavel '$key' ainda contem valor de exemplo no .env."
  }
}

$content = Get-Content $TemplateFile -Raw -Encoding UTF8
foreach ($key in $required) {
  $escaped = ($envMap[$key] | ConvertTo-Json)
  $escaped = $escaped.Substring(1, $escaped.Length - 2)
  $content = $content.Replace('${' + $key + '}', $escaped)
}

if ($content -match '\$\{[A-Za-z0-9_]+\}') {
  throw "Placeholders nao substituidos encontrados no JSON gerado."
}

# Valida sintaxe JSON
$null = $content | ConvertFrom-Json

[System.IO.File]::WriteAllText($OutputFile, $content, [System.Text.UTF8Encoding]::new($false))
Write-Host "OK: deploy/keycloak/realm-amigo-secreto.json gerado com sucesso."
