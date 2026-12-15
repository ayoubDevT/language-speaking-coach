# Compatible with Windows PowerShell 5.1. No permanent system settings are changed.
function Test-CoachJava21Home {
    param([string]$CandidateHome)
    if ([string]::IsNullOrWhiteSpace($CandidateHome)) { return $false }
    $suffix = if ([Environment]::OSVersion.Platform -eq [PlatformID]::Win32NT) { '.exe' } else { '' }
    foreach ($relative in @("bin/java$suffix", "bin/javac$suffix", 'release')) {
        if (-not (Test-Path -LiteralPath (Join-Path $CandidateHome $relative) -PathType Leaf)) { return $false }
    }
    try {
        $version = Get-Content -LiteralPath (Join-Path $CandidateHome 'release') -ErrorAction Stop |
            Where-Object { $_ -match '^JAVA_VERSION="21([.\-+][^"]*)?"$' }
        return [bool]$version
    } catch { return $false }
}

function Resolve-CoachJava21Home {
    param([string]$RequestedHome = '')
    if (-not [string]::IsNullOrWhiteSpace($RequestedHome)) {
        $requested = $RequestedHome.Trim().Trim('"')
        if (-not (Test-CoachJava21Home $requested)) {
            throw "Le chemin -JavaHome doit designer un JDK 21 complet (java, javac et release), sans le sous-dossier bin : $requested"
        }
        return (Get-Item -LiteralPath $requested).FullName
    }

    $candidates = @($env:JAVA_HOME)
    $java = Get-Command java -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($java) { $candidates += Split-Path -Parent (Split-Path -Parent $java.Source) }
    foreach ($programRoot in @($env:ProgramFiles, ${env:ProgramFiles(x86)})) {
        if ([string]::IsNullOrWhiteSpace($programRoot)) { continue }
        foreach ($vendor in @('Java', 'Eclipse Adoptium', 'Microsoft', 'Amazon Corretto', 'BellSoft', 'Zulu')) {
            $vendorRoot = Join-Path $programRoot $vendor
            if (-not (Test-Path -LiteralPath $vendorRoot -PathType Container)) { continue }
            $candidates += Get-ChildItem -LiteralPath $vendorRoot -Directory -ErrorAction SilentlyContinue |
                Select-Object -ExpandProperty FullName
        }
    }
    foreach ($candidate in $candidates | Select-Object -Unique) {
        if (Test-CoachJava21Home $candidate) { return (Get-Item -LiteralPath $candidate).FullName }
    }
    throw "JDK 21 introuvable. Installez un JDK 21 ou relancez avec -JavaHome 'C:\Program Files\Java\votre-dossier-jdk-21'. Le chemin doit contenir bin\java.exe et bin\javac.exe."
}
