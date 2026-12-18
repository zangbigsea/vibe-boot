$ErrorActionPreference = "Stop"

$RootDir = Split-Path -Parent $PSScriptRoot
$ApiDocsUrl = "http://localhost:8080/v3/api-docs"

Write-Host "[sync-api] Fetching OpenAPI spec from $ApiDocsUrl ..." -ForegroundColor Cyan
Push-Location "$RootDir\web"
try {
    & npx openapi-typescript $ApiDocsUrl -o "src/api/generated/schema.d.ts"
    if ($LASTEXITCODE -ne 0) {
        throw "Failed to generate TypeScript types. Ensure backend is running at http://localhost:8080"
    }
    Write-Host "[sync-api] Updated web/src/api/generated/schema.d.ts" -ForegroundColor Green
} finally {
    Pop-Location
}
