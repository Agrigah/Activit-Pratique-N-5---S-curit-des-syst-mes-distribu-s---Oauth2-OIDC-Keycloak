$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
docker compose up -d --build
if ($LASTEXITCODE -ne 0) { throw 'Docker Compose a échoué. Vérifiez Docker Desktop et les ports.' }
docker compose ps
Write-Host 'Keycloak : http://localhost:8180 | Angular : http://localhost:4200 | Gateway : http://localhost:8088'
