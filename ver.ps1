# Acomoda las ventanas para la demostracion (no cambia nada del sistema, solo las ventanas).
#
# Uso:
#   .\ver.ps1 nodos          -> las consolas de los nodos en cuadricula, pantalla completa
#   .\ver.ps1 celulas 1      -> las celulas servidor del nodo 1 a la derecha y gui1 a la izquierda
#   .\ver.ps1 clones         -> las consolas de los clones que existan, en cuadricula
#   .\ver.ps1 gestor         -> trae al frente el Gestor de Servicios
#   .\ver.ps1 ocultar        -> minimiza todas las celulas servidor y los clones
#
# Antes de mostrar cualquier grupo, minimiza las demas celulas para que no estorben.

param(
    [Parameter(Mandatory = $true)][string]$Que,
    [int]$Gui = 0
)

Add-Type -AssemblyName System.Windows.Forms
if (-not ("Ventanas" -as [type])) {
    Add-Type @"
using System;
using System.Text;
using System.Collections.Generic;
using System.Runtime.InteropServices;
public class Ventanas {
    public delegate bool EnumProc(IntPtr h, IntPtr p);
    [DllImport("user32.dll")] public static extern bool EnumWindows(EnumProc f, IntPtr p);
    [DllImport("user32.dll", CharSet = CharSet.Unicode)] public static extern int GetWindowText(IntPtr h, StringBuilder s, int n);
    [DllImport("user32.dll")] public static extern bool ShowWindow(IntPtr h, int c);
    [DllImport("user32.dll")] public static extern bool MoveWindow(IntPtr h, int x, int y, int w, int alto, bool r);
    [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr h);
    public static List<KeyValuePair<string, IntPtr>> Todas() {
        var lista = new List<KeyValuePair<string, IntPtr>>();
        EnumWindows(delegate (IntPtr h, IntPtr p) {
            var sb = new StringBuilder(256);
            GetWindowText(h, sb, 256);
            if (sb.Length > 0) lista.Add(new KeyValuePair<string, IntPtr>(sb.ToString(), h));
            return true;
        }, IntPtr.Zero);
        return lista;
    }
}
"@
}

$area = [System.Windows.Forms.Screen]::PrimaryScreen.WorkingArea
$todas = [Ventanas]::Todas()

function Buscar($patron) {
    return @($todas | Where-Object { $_.Key -match $patron } | Sort-Object Key)
}

# Acomoda ventanas en 2 columnas dentro de una franja de la pantalla
function Cuadricula($ventanas, [int]$x0, [int]$ancho) {
    if ($ventanas.Count -eq 0) { Write-Host "No encontre esas ventanas. Ya corriste iniciar.ps1?" -ForegroundColor Red; return }
    $filas = [math]::Ceiling($ventanas.Count / 2)
    $w = [int]($ancho / 2)
    $h = [int]($area.Height / $filas)
    for ($i = 0; $i -lt $ventanas.Count; $i++) {
        $v = $ventanas[$i].Value
        $col = $i % 2
        $fila = [math]::Floor($i / 2)
        [Ventanas]::ShowWindow($v, 9) | Out-Null   # 9 = restaurar
        [Ventanas]::MoveWindow($v, $area.X + $x0 + $col * $w, $area.Y + $fila * $h, $w, $h, $true) | Out-Null
        [Ventanas]::SetForegroundWindow($v) | Out-Null
    }
}

# Siempre empiezo minimizando todas las celulas servidor y los clones
foreach ($v in (Buscar "^(cel\d+-\d+|clon-.*)$")) { [Ventanas]::ShowWindow($v.Value, 6) | Out-Null }   # 6 = minimizar

function AlFrente($ventana, [int]$x, [int]$ancho, [int]$alto) {
    [Ventanas]::ShowWindow($ventana, 9) | Out-Null
    [Ventanas]::MoveWindow($ventana, $x, $area.Y, $ancho, $alto, $true) | Out-Null
    [Ventanas]::SetForegroundWindow($ventana) | Out-Null
}

if ($Que -eq "ocultar") {
    Write-Host "Celulas minimizadas."
}
elseif ($Que -eq "nodos") {
    Cuadricula (Buscar "^nodo\d+$") 0 $area.Width
}
elseif ($Que -eq "clones") {
    Cuadricula (Buscar "^clon-") 0 $area.Width
}
elseif ($Que -eq "gestor") {
    $g = Buscar "^Gestor de Servicios ADSOA"
    if ($g.Count -gt 0) { AlFrente $g[0].Value $area.X ([math]::Min($area.Width, 1250)) ([math]::Min($area.Height, 740)) }
}
elseif ($Que -eq "celulas") {
    if ($Gui -le 0) { $Gui = 1 }
    # La GUI ocupa la mitad izquierda y las consolas de las celulas la derecha
    $x0 = [int]($area.Width * 0.54)
    Cuadricula (Buscar ("^cel" + $Gui + "-\d+$")) $x0 ($area.Width - $x0)
    $g = Buscar ("^Calculadora ADSOA - gui" + $Gui + " ")
    if ($g.Count -gt 0) { AlFrente $g[0].Value ($area.X + 5) ([math]::Min($x0 - 10, 1030)) ([math]::Min($area.Height, 660)) }
}
else {
    Write-Host "Opciones: nodos, celulas <numero de nodo>, clones, gestor, ocultar   (ejemplo: .\ver.ps1 celulas 1)"
}
