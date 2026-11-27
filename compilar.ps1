# Compila el proyecto:
#   1. Los programas base (nodo, celula servidor, GUI, gestor) a la carpeta out\
#   2. Cada gen de genes-src\ a su propio archivo .jar en genes\
# Uso:  .\compilar.ps1      (con el sistema detenido: Windows no deja reescribir un .jar que una celula tiene cargado)

Set-Location $PSScriptRoot

# Busca el JavaFX SDK junto al proyecto (C:\dev\javafx-sdk-...) o dentro de lib\
$sdk = Get-ChildItem -Path "$PSScriptRoot\..", "$PSScriptRoot\lib" -Directory -Filter "javafx-sdk-*" -ErrorAction SilentlyContinue | Select-Object -First 1
if (-not $sdk) {
    Write-Host "No encontre el JavaFX SDK. Descomprimelo en C:\dev para que quede C:\dev\javafx-sdk-..." -ForegroundColor Red
    exit 1
}
$FX = Join-Path $sdk.FullName "lib"
Write-Host "Usando JavaFX de $FX"

# ---------- 1. Programas base ----------
javac --module-path $FX --add-modules javafx.controls -d out (Get-ChildItem -Recurse -Filter *.java src | ForEach-Object { $_.FullName })
if ($LASTEXITCODE -ne 0) { exit 1 }
Write-Host "Programas base compilados en out\" -ForegroundColor Green

# ---------- 2. Genes ----------
# Cada carpeta de genes-src\ (por ejemplo SUM-v1) se vuelve genes\SUM-v1.jar.
# El manifiesto del jar dice cual es la clase del gen:  Gen-Clase: genes.GenSuma
New-Item -ItemType Directory -Force genes | Out-Null
foreach ($carpeta in Get-ChildItem genes-src -Directory) {
    $tmp = Join-Path "out-genes" $carpeta.Name
    Remove-Item -Recurse -Force $tmp -ErrorAction SilentlyContinue
    New-Item -ItemType Directory -Force $tmp | Out-Null

    javac -cp out -d $tmp (Get-ChildItem -Recurse -Filter *.java $carpeta.FullName | ForEach-Object { $_.FullName })
    if ($LASTEXITCODE -ne 0) { exit 1 }

    $clase = (Get-ChildItem -Recurse -Filter *.class $tmp | Select-Object -First 1).BaseName
    $manifiesto = Join-Path $tmp "manifiesto.txt"
    Set-Content -Path $manifiesto -Value "Gen-Clase: genes.$clase" -Encoding ascii

    jar cfm "genes\$($carpeta.Name).jar" $manifiesto -C $tmp genes
    if ($LASTEXITCODE -ne 0) {
        Write-Host "No pude escribir genes\$($carpeta.Name).jar. Si el sistema esta corriendo, primero .\detener.ps1" -ForegroundColor Red
        exit 1
    }
    Write-Host "   gen genes\$($carpeta.Name).jar  (clase genes.$clase)"
}
Write-Host "Genes empaquetados en genes\" -ForegroundColor Green
