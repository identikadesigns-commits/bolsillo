$env:ANDROID_HOME = $null
$g = Get-ChildItem "$env:USERPROFILE\.gradle\wrapper\dists\gradle-8.9-bin\*\gradle-8.9\bin\gradle.bat" | Select-Object -First 1
& $g.FullName --offline assembleDebug
if (Test-Path "app\build\outputs\apk\debug\app-debug.apk") {
    Copy-Item "app\build\outputs\apk\debug\app-debug.apk" "Bolsillo.apk" -Force
    Write-Host "LISTO: Bolsillo.apk"
} else { Write-Host "FALLO" }
