[CmdletBinding(DefaultParameterSetName = 'Interactive')]
param(
    [Parameter(Position = 0, ParameterSetName = 'Interactive')]
    [string]$AvailabilityCsv,

    [Parameter(Mandatory, ParameterSetName = 'Demo')]
    [switch]$Demo,

    [Parameter(Mandatory, ParameterSetName = 'Check')]
    [switch]$Check,

    [Parameter(Mandatory, ParameterSetName = 'Rules')]
    [switch]$Rules,

    [Parameter(Mandatory, ParameterSetName = 'Export')]
    [switch]$Export,

    [Parameter(Mandatory, ParameterSetName = 'Consultation')]
    [switch]$Consultation,

    [Parameter(Mandatory, ParameterSetName = 'Verify')]
    [switch]$Verify,

    [Parameter(Mandatory, ParameterSetName = 'States')]
    [switch]$States,

    [Parameter(Mandatory, ParameterSetName = 'All')]
    [switch]$All
)

$ErrorActionPreference = 'Stop'
$compiler = Get-Command javac -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
if (-not $compiler) {
    throw 'Install JDK 17 or newer and make java and javac available on PATH.'
}
$runtime = Join-Path (Split-Path -Parent $compiler.Source) 'java.exe'
if (-not (Test-Path -LiteralPath $runtime -PathType Leaf)) {
    $runtime = (Get-Command java -CommandType Application -ErrorAction Stop | Select-Object -First 1).Source
}

$pocArguments = @()
if ($AvailabilityCsv) {
    $pocArguments += $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($AvailabilityCsv)
}

$sources = (Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'src') -Filter '*.java' -File -Recurse).FullName
$entryPoint = 'soen342.Main'
if ($Demo) {
    $sources += Join-Path $PSScriptRoot 'tests/soen342/PocDemo.java'
    $entryPoint = 'soen342.PocDemo'
}
if ($Check) {
    $sources += Join-Path $PSScriptRoot 'tests/soen342/PersistenceCheck.java'
    $entryPoint = 'soen342.PersistenceCheck'
}
if ($Rules) {
    $sources += Join-Path $PSScriptRoot 'tests/soen342/BusinessRulesCheck.java'
    $entryPoint = 'soen342.BusinessRulesCheck'
}
if ($Export) {
    $sources += Join-Path $PSScriptRoot 'tests/soen342/ExportCheck.java'
    $entryPoint = 'soen342.ExportCheck'
}
if ($Consultation) {
    $sources += Join-Path $PSScriptRoot 'tests/soen342/ConsultationCheck.java'
    $entryPoint = 'soen342.ConsultationCheck'
}
if ($Verify) {
    $sources += Join-Path $PSScriptRoot 'tests/soen342/IterationIIIVerification.java'
    $entryPoint = 'soen342.IterationIIIVerification'
}
if ($States) {
    $sources += Join-Path $PSScriptRoot 'tests/soen342/StateMachineCheck.java'
    $entryPoint = 'soen342.StateMachineCheck'
}
$allPrograms = @('PocDemo', 'PersistenceCheck', 'BusinessRulesCheck', 'ExportCheck', 'ConsultationCheck',
    'IterationIIIVerification', 'StateMachineCheck')
if ($All) {
    foreach ($program in $allPrograms) {
        $sources += Join-Path $PSScriptRoot "tests/soen342/$program.java"
    }
}
$libDirectory = Join-Path $PSScriptRoot 'lib'
$jars = @()
if (Test-Path -LiteralPath $libDirectory -PathType Container) {
    $jars = (Get-ChildItem -LiteralPath $libDirectory -Filter '*.jar' -File).FullName
}
$tempRoot = (Get-Item -LiteralPath ([System.IO.Path]::GetTempPath())).FullName.TrimEnd('\', '/')
$classes = Join-Path $tempRoot ('soen342-poc-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $classes | Out-Null

Push-Location -LiteralPath $PSScriptRoot
try {
    $classpath = (@($classes) + $jars) -join [System.IO.Path]::PathSeparator
    & $compiler.Source --release 17 -encoding UTF-8 -cp $classpath -d $classes @sources
    $code = $LASTEXITCODE
    if ($code -eq 0 -and $All) {
        # Each program runs in its own java process; keep going after a failure and report at the end.
        $summary = @()
        foreach ($program in $allPrograms) {
            Write-Host "=================== $program ==================="
            & $runtime -cp $classpath "soen342.$program"
            $summary += [pscustomobject]@{ Program = $program; Code = $LASTEXITCODE }
        }
        Write-Host '=================== SUMMARY ==================='
        foreach ($entry in $summary) {
            Write-Host ('{0}  {1}' -f $(if ($entry.Code -eq 0) { 'PASS' } else { 'FAIL' }), $entry.Program)
        }
        $failed = @($summary | Where-Object { $_.Code -ne 0 }).Count
        Write-Host $(if ($failed -eq 0) { 'OVERALL: PASS' } else { 'OVERALL: FAIL' })
        $code = if ($failed -eq 0) { 0 } else { 1 }
    } elseif ($code -eq 0) {
        & $runtime -cp $classpath $entryPoint @pocArguments
        $code = $LASTEXITCODE
    }
} finally {
    Pop-Location
    $resolved = (Resolve-Path -LiteralPath $classes -ErrorAction SilentlyContinue).ProviderPath
    if ($resolved -eq $classes -and (Split-Path -Parent $resolved) -eq $tempRoot) {
        Remove-Item -LiteralPath $resolved -Recurse -Force
    }
}

exit $code
