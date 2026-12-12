"""Content of docs/Tejas_Financial_Planner_API.docx.

Edit here, then run  python3 tools/postman/generate_collection.py  to rebuild the
Word files and the Postman collection. The example request and the report-json
response come from tools/docs/examples/; ApiDocumentExamplesTest checks that the
request is valid and that the response is what the engine really returns.
All example data is made up.
"""
import json
import pathlib

EXAMPLES = pathlib.Path(__file__).resolve().parent / "examples"
BASE_URL = "http://localhost:8081"
API = "/api/tejas-financial-planner"

TITLE = "Tejas Financial Planner API Documentation"
SUBTITLE = "Report Generation, Email, PDF Download, Health and Support APIs"

REQUEST = json.loads((EXAMPLES / "report-request.json").read_text(encoding="utf-8"))
REPORT_JSON_RESPONSE_TEXT = (EXAMPLES / "report-json-response.json").read_text(encoding="utf-8").rstrip("\n")
_RESPONSE = json.loads(REPORT_JSON_RESPONSE_TEXT)
SCORE = _RESPONSE["data"]["score"]
AGE = _RESPONSE["data"]["customer"]["age"]
SIGNED_URL = (API + "/reports/local-reports/20261212_120000_report-45_3f9a1c2b7d4e_Financial_Planning_Report.pdf"
              "?expires=1765545600&signature=<hmac-sha256-signature>")


def pretty(value):
    return json.dumps(value, indent=2, ensure_ascii=False)


RESPONSES = {
    "health": {"success": True, "message": "Financial Planner service is running"},
    "report_pdf_direct": {
        "success": True,
        "message": "Financial planning PDF generated successfully",
        "data": {"report_id": 45, "full_name": REQUEST["full_name"], "email": REQUEST["email"],
                 "pdf_status": "pdf_generated", "report_pdf_url": SIGNED_URL},
    },
    "report": {
        "success": True,
        "message": "Financial planner report generated successfully",
        "data": {
            "report_id": 46, "status": "email_sent",
            "customer": {"full_name": REQUEST["full_name"], "email": REQUEST["email"], "age": AGE},
            "score": {"value": SCORE["value"], "label": SCORE["label"]},
            "report_pdf_url": SIGNED_URL.replace("report-45", "report-46"),
            "report_pdf_path": "local-reports/20261212_120000_report-46_8b2e4f6a1c9d_Financial_Planning_Report.pdf",
            "email_status": {"sent": True,
                             "message": "Report email sent successfully to " + REQUEST["email"] + "."},
            "pdf_status": {"saved": True, "report_pdf_url": SIGNED_URL.replace("report-45", "report-46"),
                           "report_pdf_path": "local-reports/20261212_120000_report-46_8b2e4f6a1c9d_"
                                              "Financial_Planning_Report.pdf"},
        },
    },
    "reports": {
        "success": True,
        "message": "Financial planner reports fetched successfully",
        "count": 1,
        "data": [{"report_id": 45, "user_id": 1, "full_name": REQUEST["full_name"], "contact": "******0001",
                  "email": "sa***@example.com", "status": "pdf_generated", "score_value": SCORE["value"],
                  "score_label": SCORE["label"], "report_pdf_url": SIGNED_URL, "created_at": "2026-12-12T06:30:00Z"}],
    },
    "smtp_status": {"success": True, "smtp": {"configured": True, "host": "smtp.example.com", "port": 587,
                                              "user": "re***@example.com", "password_set": True}},
    "test_email": {"success": True, "email_status": {"sent": True, "message": "Test email accepted by SMTP server"}},
}

JSON_HEADER = ("Content-Type", "application/json", "Yes")
API_KEY = ("X-API-Key", "API key for this environment", "Yes (when security is on)")
USER_ID = ("X-User-ID", "1 (the customer's user id; any positive whole number)", "Yes")

# (number, name, method, path, description, headers, request body, response, errors)
APIS = [
    ("Health Check", "GET", "/tejas-financial-planner/health",
     "Checks that the service is running. No authentication. Also served at /health.",
     [], None, pretty(RESPONSES["health"]), []),
    ("Report PDF JSON", "POST", API + "/report-json",
     "Saves the request, calculates the financial plan and returns it as structured JSON. The PDF is made "
     "in the background; its link appears later in the List Reports API.",
     [JSON_HEADER, API_KEY, USER_ID], pretty(REQUEST), REPORT_JSON_RESPONSE_TEXT,
     [("400", "VAL_001", "Request failed validation (see the Validation document)"),
      ("400", "INVALID_USER_ID", "X-User-ID missing or not a positive whole number"),
      ("500", "FP_CALC_001", "Planning calculation failed"),
      ("500", "FP_STORAGE_ERROR", "Unable to store the financial planner request")]),
    ("Report PDF Download", "POST", API + "/report-pdf-direct",
     "Calculates the plan, makes and stores the PDF, and returns a signed download link (valid for "
     "REPORT_LINK_TTL_SECONDS).",
     [JSON_HEADER, API_KEY, USER_ID], pretty(REQUEST), pretty(RESPONSES["report_pdf_direct"]),
     [("400", "VAL_001", "Request failed validation"),
      ("400", "INVALID_USER_ID", "X-User-ID missing or not a positive whole number"),
      ("500", "FP_REPORT_001", "Unable to generate the financial planning PDF."),
      ("500", "FP_STORAGE_001", "PDF was generated but could not be uploaded to S3 or saved successfully.")]),
    ("Generate and Email Report", "POST", API + "/report",
     "Calculates the plan, stores the PDF and emails it to the customer (when REPORT_EMAIL_ENABLED=true).",
     [JSON_HEADER, API_KEY], pretty(REQUEST), pretty(RESPONSES["report"]),
     [("400", "VAL_001", "Request failed validation"),
      ("500", "FP_REPORT_001", "PDF could not be generated"),
      ("500", "FP_STORAGE_001", "PDF could not be uploaded or saved"),
      ("500", "FP_EMAIL_001", "Email could not be sent")]),
    ("List Reports", "GET", API + "/reports",
     "Lists the user's reports, newest first. Contact and email are masked.",
     [API_KEY, USER_ID], None, pretty(RESPONSES["reports"]),
     [("400", "INVALID_USER_ID", "X-User-ID missing or not a positive whole number"),
      ("500", "FP_LIST_500", "Reports could not be listed")]),
    ("Download Report PDF", "GET", API + "/reports/{key}?expires=...&signature=...",
     "Downloads a stored PDF using the report_pdf_url exactly as returned. No API key: the signature is the "
     "permission. Returns application/pdf as an attachment named Tejas_Financial_Planning_Report.pdf.",
     [], None, "HTTP 200\nContent-Type: application/pdf\n"
               "Content-Disposition: attachment; filename=\"Tejas_Financial_Planning_Report.pdf\"\n\n<PDF file>",
     [("400", "VAL_001", "invalid report path"),
      ("401", "REPORT_LINK_REQUIRED_401", "signed report URL is required"),
      ("401", "REPORT_LINK_INVALID_401", "invalid report URL expiry / invalid report URL signature"),
      ("401", "REPORT_LINK_EXPIRED_401", "report URL has expired; request a new report link"),
      ("404", "FP_404", "Report file not found")]),
    ("SMTP Status", "GET", API + "/smtp-status",
     "Shows whether email is configured. The user name is masked and the password is never shown. "
     "The caller's IP must be on the allow-list when IP_WHITELIST_ENABLED=true.",
     [API_KEY], None, pretty(RESPONSES["smtp_status"]),
     [("403", "AUTH_403", "client IP is not allowed")]),
    ("Send Test Email", "POST", API + "/test-email",
     "Sends a test email to the given address. The caller's IP must be on the allow-list when "
     "IP_WHITELIST_ENABLED=true.",
     [JSON_HEADER, API_KEY], pretty({"to_email": "test.recipient@example.com"}), pretty(RESPONSES["test_email"]),
     [("400", "VAL_001", "invalid request payload"),
      ("400", "VAL_001", "to_email or email is required"),
      ("403", "AUTH_403", "client IP is not allowed")]),
    ("Local PDF Download (local profile only)", "POST", API + "/local/report-pdf",
     "Exists only with SPRING_PROFILES_ACTIVE=local. Returns the PDF directly; nothing is uploaded or emailed. "
     "In Postman use Send and Download.",
     [JSON_HEADER], pretty(REQUEST),
     "HTTP 200\nContent-Type: application/pdf\n"
     "Content-Disposition: attachment; filename=\"Tejas_Financial_Planning_Report.pdf\"\n\n<PDF file>",
     [("400", "VAL_001", "Request failed validation")]),
]


def _cell(text):
    return text.replace("|", "/")


def _api_section(number, api):
    name, method, path, description, headers, body, response, errors = api
    lines = ["!pagebreak", f"## {number}. {name}", "", "!kv",
             f"| API Name | {name} |", f"| Type of API | {method} |",
             f"| Endpoint URL | {_cell(BASE_URL + path)} |", f"| Endpoint Path | {_cell(path.lstrip('/'))} |",
             f"| Description | {_cell(description)} |", "", "#### Headers:", ""]
    if headers:
        lines += ["| Header Name | Value | Mandatory |", "|---|---|---|"]
        lines += [f"| {h} | {_cell(v)} | {m} |" for h, v, m in headers]
    else:
        lines += ["No headers required."]
    lines += ["", "#### Request Body:", ""]
    lines += ["```request", body, "```"] if body else ["No request body."]
    lines += ["", "#### Response:", "", "```response", response, "```"]
    if errors:
        lines += ["", "#### Error Responses:", "", "| HTTP Status | Code | Message |", "|---|---|---|"]
        lines += [f"| {status} | `{code}` | {_cell(message)} |" for status, code, message in errors]
    return lines


def _text():
    lines = [f"!center Base URL: {BASE_URL} (local; use your environment's host elsewhere)", "",
             "## API Summary", "", "| Sr No | API Name | Method | Endpoint URL |", "|---|---|---|---|"]
    for number, (name, method, path, *_rest) in enumerate(APIS, start=1):
        lines.append(f"| {number} | {name} | {method} | {_cell(BASE_URL + path)} |")
    lines += ["", "All examples use made-up data. Never put real customer data into requests, Postman or test files.",
              "The Postman collection in docs/postman has every API below, in the same order."]
    for number, api in enumerate(APIS, start=1):
        lines += [""] + _api_section(number, api)
    lines += ["", "!pagebreak", COMMON]
    return "\n".join(lines)


COMMON = r"""## Authentication and Limits

| Check | Applies to | Failure |
|---|---|---|
| `X-API-Key` header | every `/api/**` path except signed PDF downloads | `401 AUTH_401` "invalid or missing API key" |
| Signed link (`expires`, `signature`) | Download Report PDF | `401 REPORT_LINK_*` (see that API) |
| Client IP allow-list (`IP_WHITELIST_ENABLED`) | SMTP Status, Send Test Email | `403 AUTH_403` "client IP is not allowed" |
| Rate limit per client IP and path | Report PDF JSON, Report PDF Download, Generate and Email Report | `429 RATE_LIMITED` "too many report requests; please try again later", header `Retry-After: 60` |
| Body size 1 MB | every request | `413 REQUEST_TOO_LARGE` "request body is too large" |
| `X-User-ID` header | Report PDF JSON, Report PDF Download, List Reports | `400 INVALID_USER_ID` "X-User-ID header is required" / "X-User-ID must be a valid positive integer" |

API key, signed links, IP allow-list and rate limit are switched off when `SECURITY_ENABLED=false` (the `local` profile does this). Never turn security off on a shared environment.

## Error Format

```response
{
  "code": "VAL_001",
  "message": "full_name must be between 3 and 100 characters",
  "success": false
}
```

`code` and `data` are left out when empty. Some errors add `data`, for example `{"report_id": 12, "failed_module": "retirement"}`. Error messages never contain customer details.

| HTTP Status | Code | When |
|---|---|---|
| 400 | `VAL_001` | request failed validation, or bad report path |
| 400 | `INVALID_USER_ID` | missing or bad `X-User-ID` |
| 401 | `AUTH_401`, `REPORT_LINK_*` | missing API key, or bad signed link |
| 403 | `AUTH_403` | client IP not allowed |
| 404 | `FP_404` | unknown route or report file |
| 405 | `METHOD_NOT_ALLOWED` | wrong HTTP method |
| 413 | `REQUEST_TOO_LARGE` | body over 1 MB |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | wrong `Content-Type` |
| 429 | `RATE_LIMITED` | too many report requests |
| 500 | `FP_CALC_001` | planning calculation failed |
| 500 | `FP_RESPONSE_ERROR` | response could not be built |
| 500 | `FP_STORAGE_ERROR` | request could not be stored |
| 500 | `FP_REPORT_001` | PDF could not be generated |
| 500 | `FP_STORAGE_001` | PDF could not be uploaded or saved |
| 500 | `FP_EMAIL_001` | email could not be sent |
| 500 | `FP_LIST_500` | reports could not be listed |
| 500 | `FP_INTERNAL_500` | anything else ("An unexpected internal error occurred") |

## Report Status Values

`report_requested`, `calculation_in_progress`, `structured_json_generated`, `pdf_generation_in_progress`, `pdf_generated`, `pdf_generation_failed`, `pdf_upload_failed`, `email_sent`, `email_failed`, `goal_save_failed`, `planning_service_error`, `report_failed`. Older rows may show `report_generated` or `report_processing`.
"""

TEXT = _text()
