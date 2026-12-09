# Security scans (SAST, SCA, secrets, DAST)

Everything runs locally with free tools. Reports go to `security-reports/` in the project root, which is git-ignored:
scan output can contain request samples and dependency details that do not belong in the repository.

| Tool | Kind | Configured in | Reports |
|---|---|---|---|
| SpotBugs (Maven plugin 4.10.5.0) + FindSecBugs 1.14 | SAST (bugs + security) | `pom.xml` profile `security`, exclusions in [`../spotbugs-exclude.xml`](../spotbugs-exclude.xml) | `target/reports/spotbugs.html`, `target/spotbugsXml.xml`, `target/spotbugsSarif.json` |
| PMD 7 (quickstart rules) | SAST (code quality) | `pom.xml` profile `security` | `target/reports/pmd.html`, `target/pmd.xml` |
| OWASP Dependency-Check 12 | SCA (known CVEs in dependencies) | `pom.xml` profile `security` | `target/dependency-check-report.html` / `.json` |
| SonarQube Community Build | SAST + coverage + quality gate | `pom.xml` profile `security` (`sonar.*` properties) | dashboard at <http://localhost:9000> |
| JaCoCo | coverage (fed to SonarQube) | `pom.xml` | `target/site/jacoco/` (`jacoco.xml` for Sonar) |
| Gitleaks | secrets in files and git history | [`../.gitleaks.toml`](../.gitleaks.toml) | `security-reports/gitleaks-*.json` / `.sarif` |
| OWASP ZAP (`zap-api-scan.py`) | DAST (passive + active scan of the running API) | driven by [`../docs/openapi.yaml`](../docs/openapi.yaml) | `security-reports/zap-api-report.{html,json,xml,md}` |

## Prerequisites

- JDK 17+ and Maven 3.9+
- [Podman](https://podman.io/) (or Docker) to run the ZAP container and, optionally, SonarQube:
  `podman machine start`
- Gitleaks on the `PATH` (`winget install Gitleaks.Gitleaks`)
- SonarQube (optional) on `http://localhost:9000` and a user token: either in the `SONAR_TOKEN` environment variable,
  or as a line `SONAR_TOKEN: <token>` in a file outside the project (`-SonarCredentialsFile`, default
  `$HOME\sonarqube-local\credentials.txt`). The token is never printed. Pass `-SkipSonar` to leave SonarQube out.
- Dependency-Check downloads the NVD database on its first run. Without an API key that takes 25+ minutes; get a free
  key from <https://nvd.nist.gov/developers/request-an-api-key> and set `NVD_API_KEY`, or pass `-SkipDependencyCheck`.

## Run everything

```powershell
powershell -ExecutionPolicy Bypass -File security\run-security-scans.ps1 [-SkipSonar] [-SkipDast] [-SkipDependencyCheck]
```

The script:

1. runs `mvn -Psecurity verify`: tests, JaCoCo, SpotBugs/FindSecBugs (fails on any finding), PMD and Dependency-Check;
2. runs `mvn -Psecurity sonar:sonar -Dsonar.qualitygate.wait=true` (fails if the quality gate is red);
3. runs Gitleaks over the git history and the working tree, with secrets redacted in the report;
4. starts the jar on port 8090, finds the Podman VM's gateway address (containers reach Windows through it; it can
   change after a reboot), runs the ZAP API scan from `ghcr.io/zaproxy/zaproxy:stable` against
   `http://<gateway>:8090` using `docs/openapi.yaml`, and stops the app.

Single tools:

```powershell
mvn -Psecurity verify "-Ddependency-check.skip=true"     # SpotBugs/FindSecBugs + PMD only
mvn -Psecurity verify sonar:sonar                        # + SonarQube (needs SONAR_TOKEN)
gitleaks dir . --redact -c .gitleaks.toml
```

## Latest results (2026-12-10)

| Scan | Result |
|---|---|
| SpotBugs + FindSecBugs | **0 findings** (after the fixes below) |
| PMD | 20 low-priority style warnings (report only): `GuardLogStatement` (SLF4J placeholders already avoid the string-building cost), `UnnecessaryConstructor` (explicit constructors exist so that JavaDoc doclint has something to document), `UseUtilityClass` on the Spring Boot main class, `PreserveStackTrace` in `ETags` (the `NumberFormatException` carries no useful information for the client), `MissingStaticMethodInNonInstantiatableClass` on `ValidationGroups` (it only holds marker interfaces) |
| SonarQube | Quality gate **PASSED**: 0 bugs, 0 vulnerabilities, 0 security hotspots, ratings A/A/A, coverage 91.7 %, 0 % duplication. Remaining code smells are the imported PMD warnings above |
| Gitleaks | **No leaks** (the `tok_demo...` vault tokens in the seed data and tests are allow-listed: they are fake tokens, not secrets) |
| OWASP ZAP API scan | 166 URLs, **0 FAIL, 0 WARN**, 122 rules passed |
| OWASP Dependency-Check | Not run in this pass (needs the NVD download, see above); enabled in the `security` profile |

### Findings fixed

| Tool | Finding | Fix |
|---|---|---|
| FindSecBugs | `CRLF_INJECTION_LOGS`: a customer e-mail from the request was logged | The e-mail is personal data, so it is no longer logged at all; only the numeric id is |
| FindSecBugs | `CRLF_INJECTION_LOGS`: the masked card number was logged when a payment method was added | Only the numeric ids are logged |
| SonarQube | `java:S8947` (bug): `final` public methods on JPA entities (`Customer.updateDetails`, `Merchant.update`) cannot be intercepted by Hibernate proxies | Methods made non-final; the constructors call a private helper instead |
| OWASP ZAP | *Server Error* and *Format String Error* (5 each): a stray `%` in the `sort` parameter (e.g. `sort=%SYSTEMROOT%`) made Spring Data's sort resolver throw `IllegalArgumentException`, answered as 500 | `GlobalExceptionHandler` answers 400 when that exception comes from Spring Data web; regression test `PaymentApiIT.malformedSortIsA400NotA500` |

### Accepted / excluded, with reasons

See the comments in [`../spotbugs-exclude.xml`](../spotbugs-exclude.xml):

- `EI_EXPOSE_REP` / `EI_EXPOSE_REP2`: JPA entities must hand out their managed associations, and Spring beans hold
  injected collaborators. Entities never leave the API; DTO records do.
- `HRS_REQUEST_PARAMETER_TO_HTTP_HEADER` in `CorrelationIdFilter`: the echoed `X-Correlation-Id` is used only if it
  matches `^[A-Za-z0-9-]{1,64}$`, so it cannot contain CR/LF.
- `CRLF_INJECTION_LOGS` in `CustomerService.ensureEmailFree` and `PaymentMethodService.add`: these log statements
  write only `Long` ids, which cannot contain CR/LF; FindSecBugs still treats them as tainted because they came
  from the request path.

ZAP informational alerts (not warnings): `Sec-Fetch-*` headers missing (they are set by browsers, not by API clients),
*Non-Storable Content* (intended: `/api/` responses are `Cache-Control: no-store`), and *Sensitive Information in URL*
for `HEAD /api/v1/customers?email=`: that endpoint exists to demonstrate `HEAD` with a query parameter; a production
API should look e-mails up with a `POST` body instead so they do not end up in access logs.
