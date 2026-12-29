param([ValidateSet('scheduled','manual','deploy')][string]$Mode='manual')
$ErrorActionPreference = 'Stop'
& python.exe -I -B "$PSScriptRoot\backup.py" $Mode.ToLowerInvariant()
exit $LASTEXITCODE
