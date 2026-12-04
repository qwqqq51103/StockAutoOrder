param(
    [string]$ProjectRoot = "",
    [string]$OutputRoot = ""
)

$skillRoot = Split-Path -Parent $PSScriptRoot
if ([string]::IsNullOrWhiteSpace($ProjectRoot)) {
    $ProjectRoot = Resolve-Path (Join-Path $skillRoot "..\..")
}
$ProjectRoot = (Resolve-Path $ProjectRoot).Path
if ([string]::IsNullOrWhiteSpace($OutputRoot)) {
    $OutputRoot = Join-Path $ProjectRoot "artifacts\ui-qa"
}
$OutputRoot = [System.IO.Path]::GetFullPath($OutputRoot)

$mavenRoot = Join-Path $ProjectRoot "StockMainAction"
if (-not (Test-Path -LiteralPath (Join-Path $mavenRoot "pom.xml"))) {
    throw "StockMainAction Maven project was not found under $ProjectRoot"
}
Push-Location $mavenRoot
try {
    $mavenArgs = @(
        "-q",
        "-Dtest=StockMainAction.uiqa.AutonomousSwingQaTest",
        "-Dui.qa.enabled=true",
        "-Dui.preview=true",
        "-Dui.qa.projectRoot=$ProjectRoot",
        "-Dui.qa.output=$OutputRoot",
        "test"
    )
    & mvn @mavenArgs
    if ($LASTEXITCODE -ne 0) {
        exit $LASTEXITCODE
    }
    $latest = Get-ChildItem -Directory (Join-Path $OutputRoot "run-*") |
        Sort-Object Name -Descending |
        Select-Object -First 1
    if ($null -ne $latest) {
        Write-Host "Autonomous Swing QA artifacts: $($latest.FullName)"
    }
}
finally {
    Pop-Location
}
