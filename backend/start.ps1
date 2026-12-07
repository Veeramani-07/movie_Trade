# ============================================================
#  Tamil Cinema Battle - Backend Startup (PowerShell)
#  Edit the 4 lines below with your actual credentials
# ============================================================

$env:TMDB_API_KEY = "your_tmdb_v3_api_key_here"
$env:TMDB_ACCESS_TOKEN = "your_tmdb_v4_access_token_here"
$env:DB_USERNAME = "root"
$env:DB_PASSWORD = "your_mysql_password_here"

$MVN = "C:\Users\Welcome\maven\apache-maven-3.9.6\bin\mvn.cmd"

Write-Host "============================================================" -ForegroundColor Cyan
Write-Host " Starting Tamil Cinema Battle Backend..." -ForegroundColor Yellow
Write-Host " Backend: http://localhost:8080" -ForegroundColor Green
Write-Host " Make sure MySQL is running on port 3306" -ForegroundColor Green
Write-Host "============================================================" -ForegroundColor Cyan

Set-Location $PSScriptRoot
& cmd /c $MVN spring-boot:run
