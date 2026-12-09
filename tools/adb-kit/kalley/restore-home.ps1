# TV-Os Kalley · Vuelve al Inicio de fábrica (Google TV) y apaga el servicio de accesibilidad de TV-Os.
# No desinstala TV-Os. Uso: .\restore-home.ps1 [IP-de-la-TV]
param([string]$Target = "")
$script:TvosPkg = "com.jhonatan.tvos.kalley"
. (Join-Path $PSScriptRoot "..\common.ps1")
$prevFile = Join-Path $PSScriptRoot "..\reports\kalley-inicio-anterior.txt"
Connect-Tv $Target

# Sin el servicio, el botón Inicio deja de abrir TV-Os.
$cur = ((Sh "settings get secure enabled_accessibility_services") -join "").Trim()
$rest = @($cur -split ":" | Where-Object { $_ -ne "" -and $_ -ne "null" -and $_ -ne $script:TvosA11y })
if ($rest.Count -gt 0) { Sh ("settings put secure enabled_accessibility_services " + ($rest -join ":")) | Out-Null }
else { Sh "settings delete secure enabled_accessibility_services" | Out-Null }
Write-Host "Accesibilidad de TV-Os desactivada."

if (Test-Path $prevFile) {
    Sh ("cmd package set-home-activity " + (Get-Content $prevFile -Raw).Trim()) | Out-Null
} else {
    Write-Host "AVISO: no hay Inicio anterior guardado (reports\kalley-inicio-anterior.txt)."
    Write-Host "       Pulsa Inicio en el mando y elige el launcher de Google TV con 'Siempre'."
}
Sh "input keyevent KEYCODE_HOME" | Out-Null
Write-Host ("Inicio actual: " + (Get-CurrentHome))
