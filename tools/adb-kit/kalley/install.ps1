# TV-Os Kalley (Google TV) · Instala el APK de la variante kalley y lo deja como Inicio.
# No desactiva el launcher de Google TV: se guarda el Inicio anterior para volver con restore-home.ps1.
# Uso: .\install.ps1 [IP-de-la-TV] [ruta-al-apk]
param([string]$Target = "", [string]$Apk = "")
$script:TvosPkg = "com.jhonatan.tvos.kalley"
. (Join-Path $PSScriptRoot "..\common.ps1")
$reports = Join-Path $PSScriptRoot "..\reports"
$prevFile = Join-Path $reports "kalley-inicio-anterior.txt"

if ($Apk -eq "") {
    $root = Join-Path $PSScriptRoot "..\..\..\app\build\outputs\apk"
    foreach ($c in @("kalley\release\app-kalley-release.apk", "kalley\debug\app-kalley-debug.apk")) {
        $p = Join-Path $root $c
        if (Test-Path $p) { $Apk = (Resolve-Path $p).Path; break }
    }
}
if ($Apk -eq "" -or -not (Test-Path $Apk)) {
    Write-Host "ERROR: no se encontró el APK. Compila la variante kalleyRelease en Android Studio (Build > Build APK(s))"
    Write-Host "       o indica la ruta: .\install.ps1 192.168.1.50 C:\ruta\app.apk"
    exit 1
}

Connect-Tv $Target
$prev = Get-CurrentHome

Write-Host "Se va a hacer en la TV:"
Write-Host "  1. Instalar/actualizar TV-Os Kalley: $Apk"
Write-Host ("     (APK compilado el " + (Get-Item $Apk).LastWriteTime.ToString("yyyy-MM-dd HH:mm") + ")")
Write-Host "  2. Poner TV-Os como Inicio (antes: $prev). El launcher de Google TV NO se desactiva."
Write-Host "  3. Activar el servicio de accesibilidad de TV-Os (Inicio corto abre TV-Os; mantener Inicio o SET abre el Centro de control)"
Write-Host "  4. Permitir leer el contenido que publican las apps (Top Shelf y Continuar viendo)"
Write-Host "  (Sin limpieza: la lista de apps del Kalley se arma después del diagnóstico.)"
$ok = Read-Host "¿Continuar? (s/N)"
if ($ok -notmatch "^(s|si|sí)$") { Write-Host "Cancelado. No se cambió nada."; exit 0 }

# Guarda el Inicio de fábrica una sola vez (no se sobrescribe con TV-Os en reinstalaciones).
New-Item -ItemType Directory -Force -Path $reports | Out-Null
$hasPrev = (Test-Path $prevFile) -and ((Get-Content $prevFile -Raw) -ne $null) -and ((Get-Content $prevFile -Raw).Trim() -ne "")
if (-not $hasPrev -and $prev -ne "" -and -not (Test-TvosHome $prev)) {
    Set-Content -Encoding ASCII -Path $prevFile -Value $prev
    Write-Host "Inicio anterior guardado en reports\kalley-inicio-anterior.txt: $prev"
}

Write-Host "Instalando…"
$out = (& $script:Adb @script:AdbArgs install -r "$Apk" 2>&1) -join "`n"
Write-Host $out
if ($out -match "INSTALL_FAILED_UPDATE_INCOMPATIBLE") {
    Write-Host ""
    Write-Host "El APK está firmado con otra clave que la versión instalada."
    Write-Host "Para continuar hay que desinstalar TV-Os Kalley: se borran los perfiles, fondos y fotos."
    $ok = Read-Host "¿Desinstalar y volver a instalar? (s/N)"
    if ($ok -notmatch "^(s|si|sí)$") { Write-Host "Cancelado. TV-Os sigue como estaba."; exit 0 }
    if (Test-Path $prevFile) { Sh ("cmd package set-home-activity " + (Get-Content $prevFile -Raw).Trim()) | Out-Null }
    & $script:Adb @script:AdbArgs uninstall $script:TvosPkg | Out-Null
    $out = (& $script:Adb @script:AdbArgs install "$Apk" 2>&1) -join "`n"
    Write-Host $out
}
if ($out -notmatch "Success") { Write-Host "ERROR: falló la instalación."; exit 1 }

$ver = (Sh "dumpsys package $script:TvosPkg") | Where-Object { $_ -match "versionName=" } | Select-Object -First 1
Write-Host ("Versión instalada: " + ($ver -replace ".*versionName=", ""))
Write-Host "Poniendo TV-Os como Inicio…"
Sh "cmd package set-home-activity $script:TvosHome" | Out-Null
$now = Get-CurrentHome
if (Test-TvosHome $now) {
    Write-Host "OK: Inicio = $now"
} else {
    Write-Host "AVISO: el Inicio sigue siendo '$now'. Google TV puede no aceptar otro Inicio; el botón Inicio"
    Write-Host "       igual abrirá TV-Os gracias al servicio de accesibilidad (verificar en la TV)."
}
Write-Host "Activando el servicio de accesibilidad de TV-Os…"
$cur = ((Sh "settings get secure enabled_accessibility_services") -join "").Trim()
if ($cur -like "*$script:TvosA11y*") { $new = $cur }
elseif ($cur -eq "" -or $cur -eq "null") { $new = $script:TvosA11y }
else { $new = "${cur}:$script:TvosA11y" }   # conserva otros servicios ya activos
Sh "settings put secure enabled_accessibility_services $new" | Out-Null
Sh "settings put secure accessibility_enabled 1" | Out-Null
Start-Sleep -Seconds 2
if (((Sh "dumpsys accessibility") -join "`n") -match "TvOsAccessibilityService") {
    Write-Host "OK: accesibilidad activada"
} else {
    Write-Host "AVISO: el sistema no cargó el servicio de accesibilidad."
}
Write-Host "Permitiendo leer el contenido de las apps…"
Sh "pm grant $script:TvosPkg android.permission.READ_TV_LISTINGS" | Out-Null
if (((Sh "dumpsys package $script:TvosPkg") -join "`n") -match "READ_TV_LISTINGS: granted=true") {
    Write-Host "OK: permiso de contenido concedido"
} else {
    Write-Host "AVISO: no se pudo conceder READ_TV_LISTINGS; el Top Shelf mostrará solo colores"
}
Sh "input keyevent KEYCODE_HOME" | Out-Null
Write-Host ""
Write-Host "Listo. Pulsa Inicio en el mando: debe abrir TV-Os."
Write-Host "Para volver al Inicio de Google TV: .\restore-home.ps1 $Target"
