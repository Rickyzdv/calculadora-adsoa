# Cierra todos los procesos del proyecto (nodos, celulas, clones, GUIs, gestor y sus ventanas).
# Solo toca procesos de este proyecto: no cierra otros programas de Java (como el de VS Code).
# Uso:  .\detener.ps1

$patron = "nodo\.NodoMain|servidor\.CelulaServidor|cliente\.ClienteMain|gestor\.GestorMain"

$procesos = Get-CimInstance Win32_Process | Where-Object { $_.CommandLine -match $patron }
foreach ($p in $procesos) {
    Stop-Process -Id $p.ProcessId -Force -ErrorAction SilentlyContinue
}
Write-Host "Se cerraron $(@($procesos).Count) procesos."
