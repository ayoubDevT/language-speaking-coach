param(
    [string]$WebhookUrl = '',
    [ValidateSet('standard', 'oral-coach')][string]$Workflow = 'standard',
    [string]$JavaHome = ''
)
$ErrorActionPreference = 'Stop'
if (-not $WebhookUrl) {
    $WebhookUrl = if ($env:N8N_WEBHOOK_URL) { $env:N8N_WEBHOOK_URL } elseif ($Workflow -eq 'oral-coach') { 'https://yayoub.app.n8n.cloud/webhook/oral-coach' } else { 'http://localhost:5678/webhook/speaking-coach' }
}
$uri = [Uri]$WebhookUrl
$local = $uri.Scheme -eq 'http' -and $uri.Host -in @('localhost', '127.0.0.1', '[::1]', '::1')
if ((-not $local -and $uri.Scheme -ne 'https') -or $uri.UserInfo -or $uri.Query -or $uri.Fragment) {
    throw 'Utilisez une URL HTTPS, ou HTTP localhost, sans identifiant ni parametre secret.'
}
if ($local) {
    try {
        $null = Invoke-WebRequest -UseBasicParsing -TimeoutSec 10 -Uri ($uri.GetLeftPart([UriPartial]::Authority) + '/healthz/readiness')
    } catch { throw 'n8n ne repond pas. Lancez docker compose up -d depuis le dossier n8n.' }
}
. (Join-Path $PSScriptRoot 'java21.ps1')
$selectedJavaHome = Resolve-CoachJava21Home -RequestedHome $JavaHome
$original = @{}
foreach ($name in @('AI_MODE', 'N8N_WEBHOOK_URL', 'N8N_WEBHOOK_TOKEN', 'N8N_WORKFLOW', 'JAVA_HOME', 'PATH')) {
    $original[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
}
try {
    $env:JAVA_HOME = $selectedJavaHome
    $env:PATH = (Join-Path $selectedJavaHome 'bin') + [IO.Path]::PathSeparator + $env:PATH
    $maven = Get-Command mvn -CommandType Application, ExternalScript -ErrorAction Stop | Select-Object -First 1
    $version = & $maven.Source -version
    if ($LASTEXITCODE -ne 0 -or ($version -join "`n") -notmatch 'Java version:\s*21([.,\s+\-]|$)') {
        throw 'Maven ne demarre pas avec Java 21. Verifiez votre installation Maven et le chemin -JavaHome.'
    }
    Write-Host "JDK 21 selectionne pour Maven : $selectedJavaHome"
    if ($Workflow -eq 'standard' -and -not $env:N8N_WEBHOOK_TOKEN) {
        $secure = Read-Host 'Secret X-Coach-Token deja configure dans les credentials n8n (masque)' -AsSecureString
        $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { $env:N8N_WEBHOOK_TOKEN = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer); $secure.Dispose() }
    }
    if ($Workflow -eq 'standard' -and [string]::IsNullOrWhiteSpace($env:N8N_WEBHOOK_TOKEN)) { throw 'Secret n8n requis.' }
    if ($Workflow -eq 'oral-coach') { $env:N8N_WEBHOOK_TOKEN = $null }
    $env:N8N_WORKFLOW = $Workflow
    $env:AI_MODE = 'n8n'
    $env:N8N_WEBHOOK_URL = $WebhookUrl
    Write-Host "Mode n8n reel active, contrat $Workflow."
    if ($Workflow -eq 'oral-coach') { Write-Host 'Webhook sans authentification : aucun secret demande ou transmis.' }
    Push-Location (Join-Path $PSScriptRoot '../../backend')
    try {
        & $maven.Source spring-boot:run
        if ($LASTEXITCODE -ne 0) { throw 'Le backend a echoue. Verifiez Java 21, Maven et la configuration n8n.' }
    } finally { Pop-Location }
} finally {
    foreach ($name in $original.Keys) {
        [Environment]::SetEnvironmentVariable($name, $original[$name], 'Process')
    }
}
