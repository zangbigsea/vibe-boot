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

if (-not (Get-Command node -ErrorAction SilentlyContinue)) {
    throw "Node.js not found. Please install Node.js 20+."
}

Push-Location "$RootDir\web"
try {
    if (-not (Test-Path "node_modules")) {
        Write-Host "[dev] Installing frontend dependencies..." -ForegroundColor Yellow
        & npm install
        if ($LASTEXITCODE -ne 0) { throw "npm install failed" }
    }
} finally {
    Pop-Location
}

Write-Host "==================================================" -ForegroundColor Green
Write-Host " VibeBoot Dev Environment Starting" -ForegroundColor Green
Write-Host " Frontend : http://localhost:5173"
Write-Host " Backend  : http://localhost:8080"
Write-Host " Swagger  : http://localhost:8080/swagger-ui.html"
Write-Host " H2 UI    : http://localhost:8080/h2-console"
Write-Host " Accounts : admin/admin123 | manager/manager123 | demo/demo123"
Write-Host "==================================================" -ForegroundColor Green

$backendProc = Start-Process -FilePath "powershell.exe" -ArgumentList "-NoExit", "-Command", "`$env:JAVA_HOME='$JdkPath'; `$env:Path='$JdkPath\bin;' + `$env:Path; Set-Location '$RootDir\backend'; mvn spring-boot:run" -PassThru
Write-Host "[dev] Backend window started (PID: $($backendProc.Id)). Starting frontend..." -ForegroundColor Cyan

Push-Location "$RootDir\web"
try {
    & npm run dev
} finally {
    Pop-Location
}
