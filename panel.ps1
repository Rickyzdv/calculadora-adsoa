# Abre el Panel de Control: una sola ventana para levantar, detener y observar
# todos los procesos del sistema, en vez de una consola de PowerShell por cada uno.
# Uso:  .\panel.ps1      (antes, .\compilar.ps1)

Set-Location $PSScriptRoot

$sdk = Get-ChildItem -Path "$PSScriptRoot\..", "$PSScriptRoot\lib" -Directory -Filter "javafx-sdk-*" -ErrorAction SilentlyContinue | Select-Object -First 1
if (-not $sdk) {
    Write-Host "No encontre el JavaFX SDK. Descomprimelo en C:\dev" -ForegroundColor Red
    exit 1
}
$FX = Join-Path $sdk.FullName "lib"
if (-not (Test-Path "out\panel\PanelMain.class")) {
    Write-Host "Primero compila: .\compilar.ps1" -ForegroundColor Red
    exit 1
}

Start-Process javaw -WorkingDirectory $PSScriptRoot -ArgumentList "--module-path", $FX, "--add-modules", "javafx.controls", "-cp", "out", "panel.PanelMain"
Write-Host "Panel de Control abierto." -ForegroundColor Green
