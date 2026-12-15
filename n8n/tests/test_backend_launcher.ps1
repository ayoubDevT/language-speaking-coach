# Run with powershell -NoProfile -File or pwsh -NoProfile -File.
# Uses synthetic JDK installations and Maven, never a real webhook or database.
$ErrorActionPreference = 'Stop'
$launcher = Join-Path $PSScriptRoot '../scripts/start-backend-n8n.ps1'
. (Join-Path $PSScriptRoot '../scripts/java21.ps1')
$temporary = Join-Path ([IO.Path]::GetTempPath()) ('coach-launcher-' + [guid]::NewGuid().ToString('N'))
$original = @{}
foreach ($name in @('JAVA_HOME', 'PATH', 'ProgramFiles', 'ProgramFiles(x86)', 'AI_MODE', 'N8N_WORKFLOW', 'N8N_WEBHOOK_URL', 'N8N_WEBHOOK_TOKEN', 'COACH_LAUNCH_LOG', 'COACH_MAVEN_VERSION', 'COACH_MAVEN_FAILURE')) {
    $original[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
}
function Assert-True($Condition, [string]$Message) {
    if (-not $Condition) { throw $Message }
}
function Assert-Throws([scriptblock]$Action, [string]$Expected) {
    $message = ''
    try { & $Action } catch { $message = $_.Exception.Message }
    Assert-True ($message -like "*$Expected*") "Expected '$Expected', received '$message'"
}
function New-FixtureJdk([string]$Directory, [string]$Version) {
    $null = New-Item -ItemType Directory -Force -Path (Join-Path $Directory 'bin')
    $suffix = if ([Environment]::OSVersion.Platform -eq [PlatformID]::Win32NT) { '.exe' } else { '' }
    foreach ($name in @("java$suffix", "javac$suffix")) {
        Set-Content -LiteralPath (Join-Path $Directory "bin/$name") -Value 'synthetic fixture; not executed'
    }
    Set-Content -LiteralPath (Join-Path $Directory 'release') -Value ('JAVA_VERSION="' + $Version + '"')
}
try {
    $null = New-Item -ItemType Directory -Path $temporary
    $env:ProgramFiles = Join-Path $temporary 'Program Files'
    ${env:ProgramFiles(x86)} = Join-Path $temporary 'Program Files (x86)'
    $older = Join-Path $env:ProgramFiles 'Java/jdk-17'
    $selected = Join-Path $env:ProgramFiles 'Java/jdk-21'
    New-FixtureJdk $older '17.0.11'
    New-FixtureJdk $selected '21.0.12.1'
    $env:JAVA_HOME = $older
    $env:PATH = Join-Path $older 'bin'
    Assert-True ((Resolve-CoachJava21Home) -eq $selected) 'Must discover JDK 21 despite stale JAVA_HOME'
    Assert-Throws { Resolve-CoachJava21Home -RequestedHome $older } 'JDK 21 complet'
    Assert-Throws { Resolve-CoachJava21Home -RequestedHome (Join-Path $selected 'bin') } 'JDK 21 complet'

    Remove-Item -LiteralPath $selected -Recurse -Force
    Assert-Throws { Resolve-CoachJava21Home } 'JDK 21 introuvable'
    New-FixtureJdk $selected '21.0.12.1'
    $env:JAVA_HOME = $selected
    Assert-True ((Resolve-CoachJava21Home) -eq $selected) 'Must retain a valid JAVA_HOME'

    # A Maven script records exactly the process environment received at startup.
    $mavenDirectory = Join-Path $temporary 'maven'
    $null = New-Item -ItemType Directory -Path $mavenDirectory
    $env:COACH_LAUNCH_LOG = Join-Path $temporary 'invocation.json'
    $env:COACH_MAVEN_VERSION = '21.0.12.1'
    Set-Content -LiteralPath (Join-Path $mavenDirectory 'mvn.ps1') -Value @'
param([switch]$version)
if ($version) {
    Write-Output ("Java version: " + $env:COACH_MAVEN_VERSION + ", vendor: fixture")
    $global:LASTEXITCODE = 0
    return
}
[ordered]@{
    java = $env:JAVA_HOME
    path = $env:PATH
    mode = $env:AI_MODE
    workflow = $env:N8N_WORKFLOW
    token = $env:N8N_WEBHOOK_TOKEN
    url = $env:N8N_WEBHOOK_URL
    directory = (Get-Location).Path
    arguments = $args
} | ConvertTo-Json | Set-Content -LiteralPath $env:COACH_LAUNCH_LOG
$global:LASTEXITCODE = if ($env:COACH_MAVEN_FAILURE) { 7 } else { 0 }
'@
    $env:JAVA_HOME = $older
    $env:PATH = $mavenDirectory + [IO.Path]::PathSeparator + (Join-Path $older 'bin')
    $priorPath = $env:PATH
    $env:N8N_WEBHOOK_TOKEN = 'synthetic-old-secret'
    $env:N8N_WORKFLOW = 'standard'
    $env:AI_MODE = 'demo'
    $env:N8N_WEBHOOK_URL = 'https://example.com/previous'
    $priorDirectory = (Get-Location).Path
    & $launcher -Workflow oral-coach -WebhookUrl 'https://example.com/oral-coach'
    $invocation = Get-Content -Raw -LiteralPath $env:COACH_LAUNCH_LOG | ConvertFrom-Json
    Assert-True ($invocation.java -eq $selected) 'Maven must receive the selected JAVA_HOME'
    Assert-True ($invocation.path.Split([IO.Path]::PathSeparator)[0] -eq (Join-Path $selected 'bin')) 'Selected Java must lead PATH'
    Assert-True ($invocation.workflow -eq 'oral-coach' -and $invocation.mode -eq 'n8n') 'Must select the new contract'
    Assert-True ([string]::IsNullOrEmpty($invocation.token)) 'Must not send an old webhook secret'
    Assert-True ($invocation.arguments -contains 'spring-boot:run') 'Must actually reach the startup command'
    Assert-True ($env:JAVA_HOME -eq $older -and $env:PATH -eq $priorPath) 'Must restore original Java settings'
    Assert-True ($env:AI_MODE -eq 'demo' -and $env:N8N_WEBHOOK_TOKEN -eq 'synthetic-old-secret') 'Must restore application settings'
    Assert-True ((Get-Location).Path -eq $priorDirectory) 'Must restore the working directory'

    Remove-Item -LiteralPath $env:COACH_LAUNCH_LOG
    $env:COACH_MAVEN_VERSION = '17.0.11'
    Assert-Throws { & $launcher -Workflow oral-coach -WebhookUrl 'https://example.com/oral-coach' } 'Maven ne demarre pas avec Java 21'
    Assert-True (-not (Test-Path -LiteralPath $env:COACH_LAUNCH_LOG)) 'Wrong Maven runtime must stop before startup'
    Assert-True ($env:JAVA_HOME -eq $older -and $env:PATH -eq $priorPath) 'Must restore settings after version failure'

    $env:COACH_MAVEN_VERSION = '21.0.12.1'
    $env:COACH_MAVEN_FAILURE = '1'
    Assert-Throws { & $launcher -Workflow oral-coach -WebhookUrl 'https://example.com/oral-coach' -JavaHome $selected } 'Le backend a echoue'
    Assert-True ($env:JAVA_HOME -eq $older -and $env:PATH -eq $priorPath) 'Must restore settings after Maven failure'
    Assert-True ((Get-Location).Path -eq $priorDirectory) 'Must restore directory after Maven failure'
    Write-Host 'PASS: JDK 21 discovery, explicit selection, missing/invalid JDK, Maven verification and environment restoration.'
} finally {
    foreach ($name in $original.Keys) { [Environment]::SetEnvironmentVariable($name, $original[$name], 'Process') }
    if (Test-Path -LiteralPath $temporary) { Remove-Item -LiteralPath $temporary -Recurse -Force }
}
