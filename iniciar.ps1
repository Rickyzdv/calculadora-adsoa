# Levanta el sistema completo: N nodos y, en cada nodo, 1 GUI + 4 celulas servidor. Ademas, el Gestor de Servicios.
#
# Uso:  .\iniciar.ps1            -> 4 nodos. Las celulas arrancan VACIAS y el gestor hace el
#                                   despliegue estandar (un gen de cada servicio por nodo).
#       .\iniciar.ps1 -Vacias    -> igual, pero nadie instala nada: todo se hace a mano desde el gestor
#       .\iniciar.ps1 -Nodos 5   -> cualquier otra cantidad de nodos, sin tocar el codigo

param([int]$Nodos = 4, [switch]$Vacias)

Set-Location $PSScriptRoot

$sdk = Get-ChildItem -Path "$PSScriptRoot\..", "$PSScriptRoot\lib" -Directory -Filter "javafx-sdk-*" -ErrorAction SilentlyContinue | Select-Object -First 1
if (-not $sdk) {
    Write-Host "No encontre el JavaFX SDK. Descomprimelo en C:\dev" -ForegroundColor Red
    exit 1
}
$FX = Join-Path $sdk.FullName "lib"
New-Item -ItemType Directory -Force datos | Out-Null

# Abre una ventana de PowerShell con titulo y corre un comando dentro
function Abrir($titulo, $comando, $estilo) {
    Start-Process powershell -WorkingDirectory $PSScriptRoot -WindowStyle $estilo `
        -ArgumentList "-NoExit", "-Command", "`$Host.UI.RawUI.WindowTitle = '$titulo'; $comando"
}

# 1. Nodos. Cada uno solo conoce al anterior: el resto de la malla la descubre solo.
Write-Host "1) Levantando $Nodos nodos del Campo de Datos..."
for ($i = 1; $i -le $Nodos; $i++) {
    $puerto = 5000 + $i
    $contacto = ""
    if ($i -gt 1) { $contacto = 5000 + $i - 1 }
    Abrir "nodo$i" "java -cp out nodo.NodoMain nodo$i $puerto $contacto" "Normal"
    Start-Sleep -Seconds 1
}
Start-Sleep -Seconds 1

# 2. Celulas servidor: 4 por nodo, todas con el mismo programa base y SIN genes (ventanas minimizadas)
Write-Host "2) Levantando $($Nodos * 4) celulas servidor vacias (minimizadas)..."
for ($i = 1; $i -le $Nodos; $i++) {
    $puerto = 5000 + $i
    for ($k = 1; $k -le 4; $k++) {
        $id = "cel$i-$k"
        Abrir $id "java -cp out servidor.CelulaServidor $id $puerto" "Minimized"
    }
}
Start-Sleep -Seconds 2

# 3. Celulas GUI: una por nodo. javaw = Java sin ventana de consola
Write-Host "3) Levantando $Nodos celulas GUI..."
for ($i = 1; $i -le $Nodos; $i++) {
    $puerto = 5000 + $i
    Start-Process javaw -WorkingDirectory $PSScriptRoot -ArgumentList "--module-path", $FX, "--add-modules", "javafx.controls", "-cp", "out", "cliente.ClienteMain", "gui$i", $puerto
}

# 4. Gestor de Servicios, conectado a un nodo cualquiera (el ultimo)
$puertoGestor = 5000 + $Nodos
$extra = @()
if (-not $Vacias) { $extra = @("--desplegar") }
Write-Host "4) Levantando el Gestor de Servicios (conectado a nodo$Nodos)..."
Start-Process javaw -WorkingDirectory $PSScriptRoot -ArgumentList (@("--module-path", $FX, "--add-modules", "javafx.controls", "-cp", "out", "gestor.GestorMain", "gestor1", $puertoGestor) + $extra)

Write-Host "Listo: $Nodos nodos, $($Nodos * 4) celulas servidor, $Nodos GUIs y el gestor." -ForegroundColor Green
if ($Vacias) {
    Write-Host "Las celulas estan vacias: instala genes desde el gestor."
} else {
    Write-Host "En unos 5 segundos el gestor instala un gen de cada servicio en cada nodo."
}
Write-Host "Para cerrar todo: .\detener.ps1"
