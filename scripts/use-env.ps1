<#
.SYNOPSIS
  Copy .env.<environment> thanh .env cho 1 service backend (Spring Boot chi doc dung ten file .env).

.EXAMPLE
  ./scripts/use-env.ps1 -Service online_learning_core -Env development
  ./scripts/use-env.ps1 -Service notification -Env production
#>
param(
    [Parameter(Mandatory = $true)]
    [ValidateSet("online_learning_core", "notification")]
    [string]$Service,

    [Parameter(Mandatory = $true)]
    [ValidateSet("development", "production")]
    [string]$Env
)

$root = Split-Path -Parent $PSScriptRoot
$serviceDir = if ($Service -eq "online_learning_core") {
    Join-Path $root "source_code/servers/online_learning_core"
} else {
    Join-Path $root "source_code/servers/services/notification"
}

$source = Join-Path $serviceDir ".env.$Env"
$target = Join-Path $serviceDir ".env"

if (-not (Test-Path $source)) {
    Write-Error "Khong tim thay $source"
    exit 1
}

Copy-Item $source $target -Force
Write-Host "Da copy $source -> $target"
