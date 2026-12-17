# Instala o actualiza el servidor de ListaCompra en este PC (ejecutar como administrador).
#   powershell -File desplegar.ps1 [-Destino C:\ListaCompra] [-Venv C:\venvs\listacompra]
#  - Copia el código a <Destino>\servidor (los datos van en <Destino>\datos)
#  - Entorno de Python propio (no toca otros entornos del PC)
#  - Tarea «ListaCompra servidor» al iniciar sesión, que se reinicia si se cae
#  - Cortafuegos: puerto 8742 abierto SOLO en la red de Tailscale
param(
    [string]$Destino = $(if ($env:LISTACOMPRA_DESTINO) { $env:LISTACOMPRA_DESTINO } else { "C:\ListaCompra" }),
    [string]$Venv = "C:\venvs\listacompra"
)
$ErrorActionPreference = "Stop"
$origen = Split-Path -Parent $MyInvocation.MyCommand.Path
$codigo = Join-Path $Destino "servidor"   # (en PowerShell $destino y $Destino son la MISMA variable)
$venv = $Venv

New-Item -ItemType Directory -Force $codigo, (Join-Path $Destino "datos") | Out-Null
Copy-Item "$origen\*.py", "$origen\requisitos.txt" $codigo -Force
if (-not (Test-Path "$venv\Scripts\python.exe")) { & python -m venv $venv }
$ErrorActionPreference = "Continue"  # pip escribe avisos por stderr y PowerShell 5.1 los toma por errores
& "$venv\Scripts\python.exe" -m pip install -q --disable-pip-version-check -r "$codigo\requisitos.txt" 2>$null
if ($LASTEXITCODE -ne 0) { throw "pip falló ($LASTEXITCODE)" }
$ErrorActionPreference = "Stop"

$accion = New-ScheduledTaskAction -Execute "$venv\Scripts\pythonw.exe" -Argument "`"$codigo\servidor.py`"" -WorkingDirectory $codigo
$disparo = New-ScheduledTaskTrigger -AtLogOn -User $env:USERNAME
$ajustes = New-ScheduledTaskSettingsSet -RestartCount 99 -RestartInterval (New-TimeSpan -Minutes 1) -ExecutionTimeLimit ([TimeSpan]::Zero) -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries
$quien = New-ScheduledTaskPrincipal -UserId $env:USERNAME -LogonType Interactive -RunLevel Limited
Register-ScheduledTask -TaskName "ListaCompra servidor" -Action $accion -Trigger $disparo -Settings $ajustes -Principal $quien -Force | Out-Null

if (-not (Get-NetFirewallRule -DisplayName "ListaCompra (Tailscale)" -ErrorAction SilentlyContinue)) {
    New-NetFirewallRule -DisplayName "ListaCompra (Tailscale)" -Direction Inbound -Protocol TCP -LocalPort 8742 -InterfaceAlias "Tailscale" -Action Allow | Out-Null
}
Get-CimInstance Win32_Process | Where-Object { $_.CommandLine -match 'servidor\\servidor\.py' -and $_.CommandLine -match [regex]::Escape($codigo) } | ForEach-Object { Stop-Process -Id $_.ProcessId -Force }
Start-ScheduledTask -TaskName "ListaCompra servidor"
"Servidor de ListaCompra instalado en $Destino y arrancado."
