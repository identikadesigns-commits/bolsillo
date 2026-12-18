# Publica una versión nueva de Bolsillo para Android: sube la versión, compila, firma y la publica en GitHub.
# Uso:  .\publicar.ps1 "Qué cambió en esta versión"
param([string]$Notas = "Mejoras y correcciones")

function Fallo($msg) { Write-Host "`nERROR: $msg" -ForegroundColor Red; exit 1 }

# Encontrar gh y git aunque esta terminal no tenga el PATH actualizado
$ghExe = (Get-Command gh.exe -ErrorAction SilentlyContinue).Source
if (-not $ghExe) { $ghExe = "$env:ProgramFiles\GitHub CLI\gh.exe" }
if (-not (Test-Path $ghExe)) { Fallo "No encuentro GitHub CLI (gh). Instálalo con:  winget install GitHub.cli" }
$gitExe = (Get-Command git.exe -ErrorAction SilentlyContinue).Source
if (-not $gitExe) { $gitExe = "$env:ProgramFiles\Git\cmd\git.exe" }
if (-not (Test-Path $gitExe)) { Fallo "No encuentro git. Instálalo con:  winget install Git.Git" }
function gh { & $ghExe @args }
function git { & $gitExe @args }

if (-not (Test-Path "firma\bolsillo-release.jks")) { Fallo "Falta la clave de firma (firma\bolsillo-release.jks). Sin ella no se puede actualizar la app." }
gh auth status *> $null
if ($LASTEXITCODE -ne 0) { Fallo "No has iniciado sesión en GitHub. Ejecuta primero:  gh auth login" }
$user = (gh api user --jq .login).Trim()
$repo = "$user/bolsillo"

# Leer y subir la versión
$p = @{}
Get-Content version.properties | ForEach-Object { if ($_ -match '^(\w+)=(.*)$') { $p[$matches[1]] = $matches[2] } }
$oldText = Get-Content version.properties -Raw
$code = [int]$p.versionCode + 1
$parts = $p.versionName.Split('.')
$name = "$($parts[0]).$([int]$parts[1] + 1)"
try { Set-Content version.properties "versionCode=$code`nversionName=$name`nrepo=$repo" -Encoding ascii -NoNewline -ErrorAction Stop } catch { Fallo "No se pudo escribir version.properties (¿otro programa lo tiene abierto?). No se publicó nada." }
Write-Host "Publicando Bolsillo $name (v$code) en $repo..." -ForegroundColor Cyan

# Compilar
$env:ANDROID_HOME = $null
$g = Get-ChildItem "$env:USERPROFILE\.gradle\wrapper\dists\gradle-8.9-bin\*\gradle-8.9\bin\gradle.bat" | Select-Object -First 1
& $g.FullName --offline -q assembleRelease
if ($LASTEXITCODE -ne 0) { Set-Content version.properties $oldText -NoNewline; Fallo "La compilación falló; no se publicó nada." }
$apk = "Bolsillo-v$name.apk"
Copy-Item "app\build\outputs\apk\release\app-release.apk" $apk -Force
Copy-Item $apk "Bolsillo.apk" -Force

# Guardar el código en git
if (-not (Test-Path ".git")) { git init -q -b main }
if (-not (git config user.name)) { git config user.name $user }
if (-not (git config user.email)) { git config user.email "$user@users.noreply.github.com" }
git add -A
git commit -q -m "Bolsillo Android $name"

gh repo view $repo *> $null
if ($LASTEXITCODE -ne 0) {
    gh repo create bolsillo --public --description "Gastos e ingresos con widget" --source . --remote origin --push
} else {
    if (-not (git remote)) { git remote add origin "https://github.com/$repo.git" }
    git push -q origin HEAD:main
}
if ($LASTEXITCODE -ne 0) { Fallo "No se pudo subir el código a GitHub." }

gh release create "v$code" $apk --repo $repo --title "Bolsillo $name" --notes $Notas
if ($LASTEXITCODE -ne 0) { Fallo "No se pudo crear la versión en GitHub." }

Write-Host "`nLISTO. Bolsillo $name publicada." -ForegroundColor Green
Write-Host "Enlace para instalarla la primera vez: https://github.com/$repo/releases/latest"
Write-Host "Quien ya la tenga verá el aviso al abrir la app o una notificación en unas horas."
