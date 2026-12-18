$ErrorActionPreference = "Stop"

$RootDir = Split-Path -Parent $PSScriptRoot

function Resolve-Jdk17Plus {
    $prevPref = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        if ($env:JAVA_HOME -and (Test-Path "$env:JAVA_HOME\bin\java.exe")) {
            $verOut = cmd /c "`"$env:JAVA_HOME\bin\java.exe`" -version 2>&1" | Out-String
            if ($verOut -match '"(17|18|19|20|21|22|23)\.') {
                return $env:JAVA_HOME
            }
        }
        $candidates = Get-ChildItem -ErrorAction SilentlyContinue "C:\Program Files\Java" |
            Where-Object { $_.Name -match 'jdk-(17|21)' } |
            Sort-Object Name -Descending
        foreach ($dir in $candidates) {
            if (Test-Path "$($dir.FullName)\bin\java.exe") {
                return $dir.FullName
            }
        }
    } finally {
        $ErrorActionPreference = $prevPref
    }
    throw "JDK 17+ not found. Please install JDK 17+ or set JAVA_HOME."
}

$JdkPath = Resolve-Jdk17Plus
$env:JAVA_HOME = $JdkPath
$env:Path = "$JdkPath\bin;$env:Path"
Write-Host "[verify] Using JAVA_HOME=$JdkPath" -ForegroundColor Cyan

Write-Host "[verify] 1/3 Running backend tests & ArchUnit guardrails..." -ForegroundColor Cyan
Push-Location "$RootDir\backend"
try {
    & mvn test
    if ($LASTEXITCODE -ne 0) {
        throw "Backend mvn test failed with exit code $LASTEXITCODE"
    }
} finally {
    Pop-Location
}

Write-Host "[verify] 2/3 Running frontend TypeScript check..." -ForegroundColor Cyan
Push-Location "$RootDir\web"
try {
    if (-not (Test-Path "node_modules")) {
        Write-Host "[verify] Installing npm dependencies..." -ForegroundColor Yellow
        & npm install
        if ($LASTEXITCODE -ne 0) { throw "npm install failed" }
    }
    & npm run typecheck
    if ($LASTEXITCODE -ne 0) {
        throw "Frontend typecheck failed with exit code $LASTEXITCODE"
    }

    Write-Host "[verify] 3/3 Running frontend Vite production build..." -ForegroundColor Cyan
    & npm run build
    if ($LASTEXITCODE -ne 0) {
        throw "Frontend build failed with exit code $LASTEXITCODE"
    }
} finally {
    Pop-Location
}

Write-Host "[verify] ALL CHECKS PASSED!" -ForegroundColor Green
