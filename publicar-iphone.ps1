# Publica una versión nueva de Bolsillo para iPhone: sube la versión, genera el script y lo sube a GitHub.
# Quien lo tenga instalado lo recibe solo (el widget revisa cada 12 h; la app, al abrirla).
# Uso:  .\publicar-iphone.ps1 "Qué cambió en esta versión"
param([string]$Notas = "Mejoras y correcciones")

function Fallo($msg) { Write-Host "`nERROR: $msg" -ForegroundColor Red; exit 1 }

$ghExe = (Get-Command gh.exe -ErrorAction SilentlyContinue).Source
if (-not $ghExe) { $ghExe = "$env:ProgramFiles\GitHub CLI\gh.exe" }
if (-not (Test-Path $ghExe)) { Fallo "No encuentro GitHub CLI (gh). Instálalo con:  winget install GitHub.cli" }
$gitExe = (Get-Command git.exe -ErrorAction SilentlyContinue).Source
if (-not $gitExe) { $gitExe = "$env:ProgramFiles\Git\cmd\git.exe" }
if (-not (Test-Path $gitExe)) { Fallo "No encuentro git. Instálalo con:  winget install Git.Git" }
function gh { & $ghExe @args }
function git { & $gitExe @args }

gh auth status *> $null
if ($LASTEXITCODE -ne 0) { Fallo "No has iniciado sesión en GitHub. Ejecuta primero:  gh auth login" }

# Subir la versión
$vfile = "ios\version.json"
$old = Get-Content $vfile -Raw
$v = ($old | ConvertFrom-Json).version + 1
$json = [ordered]@{ version = $v; notes = $Notas } | ConvertTo-Json -Compress
[IO.File]::WriteAllText((Resolve-Path $vfile), $json, (New-Object Text.UTF8Encoding $false))

python ios\build_ios.py
if ($LASTEXITCODE -ne 0) { [IO.File]::WriteAllText((Resolve-Path $vfile), $old, (New-Object Text.UTF8Encoding $false)); Fallo "No se pudo generar el script; no se publicó nada." }

git add -A
git commit -q -m "Bolsillo iPhone v$v"
git push -q origin HEAD:main
if ($LASTEXITCODE -ne 0) { Fallo "No se pudo subir a GitHub." }
Write-Host "`nLISTO. Bolsillo para iPhone v$v publicado. Llegará solo a los teléfonos en unas horas (o al abrir la app)." -ForegroundColor Green
