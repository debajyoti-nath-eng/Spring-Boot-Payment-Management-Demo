#
# Copyright 2026 Debajyoti Nath
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
#

<#
  Runs every local SAST, SCA, secret and DAST scan for this project and collects the reports in security-reports\.

  Needs: Podman machine running (podman machine start), SonarQube on http://localhost:9000 unless -SkipSonar,
         Gitleaks on PATH, Maven and a JDK 17+.
  Usage: powershell -ExecutionPolicy Bypass -File security\run-security-scans.ps1 [-SkipSonar] [-SkipDast]
             [-SkipDependencyCheck] [-SonarCredentialsFile <path>]

  SonarQube token: set SONAR_TOKEN, or keep a line "SONAR_TOKEN: <token>" in -SonarCredentialsFile
  (default: $HOME\sonarqube-local\credentials.txt). It is never printed and never stored in the project.

  Dependency-Check without an NVD API key downloads the whole NVD feed (25+ minutes the first time);
  set NVD_API_KEY or pass -SkipDependencyCheck for a quick run.
#>
param([switch]$SkipSonar, [switch]$SkipDast, [switch]$SkipDependencyCheck,
      [string]$SonarCredentialsFile = (Join-Path $HOME "sonarqube-local\credentials.txt"))
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$reports = Join-Path $root "security-reports"
$jar = Join-Path $root "target\spring-boot-payment-management-1.0.0-SNAPSHOT.jar"
$port = 8090   # 8080 is taken by the local Jenkins
New-Item -ItemType Directory -Force $reports | Out-Null
Set-Location $root

function Step($name) { Write-Host "`n=== $name" -ForegroundColor Cyan }

# 1. SAST + SCA: tests and JaCoCo, SpotBugs + FindSecBugs, PMD, OWASP Dependency-Check
Step "Maven: tests, JaCoCo, SpotBugs/FindSecBugs, PMD$(if (-not $SkipDependencyCheck) {', Dependency-Check'})"
$mvnArgs = @("-B", "-Psecurity", "verify")
if ($SkipDependencyCheck) { $mvnArgs += "-Ddependency-check.skip=true" }
if ($env:NVD_API_KEY) { $mvnArgs += "-DnvdApiKey=$env:NVD_API_KEY" }
else { $mvnArgs += "-DnvdDatafeedUrl=https://dependency-check.github.io/DependencyCheck_Builder/nvd_cache/" }
& mvn @mvnArgs
if ($LASTEXITCODE -ne 0) { throw "Maven build failed" }
Copy-Item target\reports\spotbugs.html, target\spotbugsSarif.json, target\spotbugsXml.xml, target\pmd.xml $reports -ErrorAction SilentlyContinue
Copy-Item target\reports\pmd.html $reports -ErrorAction SilentlyContinue
Copy-Item target\dependency-check-report.* $reports -ErrorAction SilentlyContinue
Remove-Item $reports\jacoco -Recurse -Force -ErrorAction SilentlyContinue   # else Copy-Item nests jacoco\jacoco
Copy-Item target\site\jacoco $reports\jacoco -Recurse -Force -ErrorAction SilentlyContinue

# 2. SonarQube: SONAR_TOKEN if already set, else read from a local file outside the repo; never printed
if (-not $SkipSonar) {
    Step "SonarQube analysis"
    $tokenWasSet = [bool]$env:SONAR_TOKEN
    if (-not $tokenWasSet) {
        $line = Select-String -Path $SonarCredentialsFile -Pattern '^SONAR_TOKEN' | Select-Object -First 1
        $env:SONAR_TOKEN = ($line.Line -split ': ', 2)[1]
    }
    & mvn -B -Psecurity sonar:sonar "-Dsonar.qualitygate.wait=true"
    $sonarExit = $LASTEXITCODE
    if (-not $tokenWasSet) { Remove-Item Env:\SONAR_TOKEN }
    if ($sonarExit -ne 0) { throw "SonarQube analysis failed or the quality gate is red" }
    Write-Host "Dashboard: http://localhost:9000/dashboard?id=spring-boot-payment-management"
}

# 3. Secrets: Gitleaks over the git history and the working tree (findings redacted)
Step "Gitleaks"
gitleaks git . --redact --no-banner --report-format json --report-path "$reports\gitleaks-history.json"
gitleaks dir . --redact --no-banner --report-format sarif --report-path "$reports\gitleaks-dir.sarif"

# 4. DAST: start the app, run the OWASP ZAP API scan (passive + active) from Podman, stop the app
if (-not $SkipDast) {
    Step "OWASP ZAP API scan"
    $java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME "bin\java.exe" } else { "java" }
    $app = Start-Process $java -ArgumentList "-jar", $jar, "--server.port=$port" -PassThru -WindowStyle Hidden `
        -RedirectStandardOutput "$reports\app-under-test.log" -RedirectStandardError "$reports\app-under-test.err.log"
    try {
        for ($i = 0; $i -lt 60; $i++) {
            try { if ((Invoke-RestMethod "http://localhost:$port/actuator/health" -TimeoutSec 2).status -eq "UP") { break } } catch {}
            Start-Sleep 2
        }
        # Containers reach Windows through the Podman VM's default gateway (it can change after a reboot).
        # Run from TEMP: from Git Bash, podman machine ssh can leave a file called NUL in the current folder.
        Push-Location $env:TEMP
        $gw = ((podman machine ssh "ip route show default") -split '\s+')[2]
        Pop-Location
        Copy-Item docs\openapi.yaml $reports\openapi.yaml
        # The spec's examples (seed ids 1001.., the Idempotency-Key example) give ZAP valid requests to start from.
        podman run --rm -v "${reports}:/zap/wrk:rw" ghcr.io/zaproxy/zaproxy:stable zap-api-scan.py `
            -t openapi.yaml -f openapi -O "http://${gw}:$port" -a `
            -r zap-api-report.html -J zap-api-report.json -x zap-api-report.xml -w zap-api-report.md
        # zap-api-scan exits 1 on FAIL and 2 on WARN; both still produce reports
    } finally {
        Stop-Process -Id $app.Id -ErrorAction SilentlyContinue
    }
}

Step "Done. Reports are in $reports"
Get-ChildItem $reports | Select-Object Name, Length | Format-Table -AutoSize
