# docs

| File | What it is |
|---|---|
| `openapi.yaml` | The OpenAPI 3.1 description of the API, exported from the running application. |
| `ARCHITECTURE.md` | Component, deployment and runtime architecture. |
| `BUSINESS.md` | Payment domain, lifecycle, accounting rules and business constraints. |

`openapi.yaml` is committed so that the API contract can be read and reviewed without starting the app, and so the
OWASP ZAP DAST scan (`security/run-security-scans.ps1`) knows every endpoint, parameter and example value.

The integration test `PaymentApiIT` fails if the paths in this file differ from what the application serves. After
changing an endpoint, start the app and refresh it:

```powershell
mvn spring-boot:run
curl.exe -s http://localhost:8090/v3/api-docs.yaml -o docs/openapi.yaml
```

The same document is served live at <http://localhost:8090/v3/api-docs.yaml> and rendered by Swagger UI at
<http://localhost:8090/swagger-ui.html>.
