#!/usr/bin/env python3
"""Builds docs/postman/*.json. Run from the project root:

    python3 tools/postman/generate_collection.py

It also builds the two Word documents in docs/.

All request data is synthetic. ValidationCollectionTest checks every
validation case below against the real validator, so edit the cases here and
regenerate rather than editing the JSON by hand.
"""
import copy
import json
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1] / "docs"))
import api_document  # noqa: E402
import docx_writer  # noqa: E402

ROOT = pathlib.Path(__file__).resolve().parents[2]
OUT = ROOT / "docs" / "postman"
API = "{{baseUrl}}/api/tejas-financial-planner"

# ---------------------------------------------------------------- base requests

LONG = {
    "goal_selection_mode": "long",
    "full_name": "Sample User",
    "contact": "9000000001",
    "email": "sample.user@example.com",
    "dob": "15/03/1990",
    "city": "Sample City",
    "marital_status": "married",
    "spouse_dob": "20/08/1991",
    "spouse_income": "50000",
    "dependents": "1",
    "children_count": "1",
    "child_1_name": "Child One",
    "child_1_dob": "10/06/2018",
    "risk_appetite": "medium",
    "investment_experience": "Intermediate",
    "existing_life_term": "no",
    "existing_health": "no",
    "existing_critical": "no",
    "existing_personal": "no",
    "existing_life_term_cover": "0",
    "existing_health_cover": "0",
    "existing_critical_cover": "0",
    "existing_personal_cover": "0",
    "monthly_income": "100000",
    "monthly_expenses": "40000",
    "monthly_savings": "30000",
    "selected_goals_json": [
        {"key": "retirement", "label": "Retirement Planning", "type": "long", "timeline": "25 Years",
         "amount": 20000000, "years": 25}
    ],
}

SHORT = copy.deepcopy(LONG)
SHORT.update({"goal_selection_mode": "short", "marital_status": "single", "spouse_income": "0",
              "dependents": "0", "children_count": "0"})
for key in ("spouse_dob", "child_1_name", "child_1_dob"):
    SHORT.pop(key)
SHORT["selected_goals_json"] = [
    {"key": "car_purchase", "label": "Car Purchase", "type": "short", "timeline": "3 Years",
     "amount": 1000000, "years": 3}
]

INSTANT = {
    "goal_selection_mode": "instant",
    "full_name": "Sample User",
    "contact": "9000000001",
    "email": "sample.user@example.com",
    "dob": "15/03/1990",
    "city": "Sample City",
    "risk_appetite": "low",
    "investment_experience": "Beginner",
    "monthly_income": "70000",
    "monthly_expenses": "30000",
    "monthly_savings": "30000",
    "selected_goals_json": [
        {"key": "iphone", "label": "Phone", "type": "instant", "timeline": "12 Months",
         "amount": 90000, "months": 12}
    ],
}

EXPLORER = copy.deepcopy(LONG)
EXPLORER["goal_selection_mode"] = "create_your_own"
EXPLORER["existing_health"] = "yes"
EXPLORER["existing_health_cover"] = "500000"
EXPLORER["selected_goals_json"] = [
    LONG["selected_goals_json"][0],
    SHORT["selected_goals_json"][0],
    {"key": "higher_education", "label": "Higher Education", "type": "short", "timeline": "5 Years",
     "amount": 1500000, "years": 5},
]


def with_(base, drop=(), **changes):
    body = copy.deepcopy(base)
    for key in drop:
        body.pop(key, None)
    body.update(changes)
    return body


def goal(base, **changes):
    """Base request with the first goal changed (mode create_your_own skips the mode/type check)."""
    body = copy.deepcopy(base)
    if base is LONG:
        body["goal_selection_mode"] = "create_your_own"
    first = body["selected_goals_json"][0]
    for key, value in changes.items():
        if value is None:
            first.pop(key, None)
        else:
            first[key] = value
    return body


# ---------------------------------------------------------------- validation cases
# (section, name, body, expected message). body may be a dict or raw text.

CASES = [
    # Request body and JSON types
    ("1. Request body", "Empty body", "", "Invalid financial planner request payload"),
    ("1. Request body", "Malformed JSON", "{\"full_name\": ", "Invalid financial planner request payload"),
    ("1. Request body", "Body is not an object", "[]", "request payload must be a JSON object"),
    ("1. Request body", "Duplicate field",
     "{\"full_name\":\"Sample User\",\"full_name\":\"Other User\",\"selected_goals_json\":[]}",
     "duplicate JSON field \"full_name\" is not allowed"),
    ("1. Request body", "selected_goals_json missing", with_(LONG, drop=["selected_goals_json"]),
     "selected_goals_json is required"),
    ("1. Request body", "Text field sent as number", with_(LONG, full_name=12345), "full_name must be a string"),
    ("1. Request body", "child_1_name sent as number", with_(LONG, child_1_name=7),
     "child_1_name must be a string"),
    ("1. Request body", "child_dob sent as number", with_(LONG, drop=["child_1_dob"], child_dob=2018),
     "child_dob must be a string"),
    ("1. Request body", "child_name and child_1_name together", with_(LONG, child_name="Child One"),
     "use either child_name or child_1_name, not both"),
    ("1. Request body", "selected_goals_json string is not JSON", with_(LONG, selected_goals_json="[oops"),
     "selected_goals_json must be a valid stringified JSON array: invalid JSON"),
    ("1. Request body", "selected_goals_json is an object", with_(LONG, selected_goals_json={"key": "retirement"}),
     "selected_goals_json must be a JSON array or stringified JSON array: expected an array of goal objects"),
    ("1. Request body", "Goal is not an object", with_(LONG, selected_goals_json=["retirement"]),
     "selected_goals_json must be a JSON array or stringified JSON array: each goal must be a JSON object"),
    ("1. Request body", "Goal amount is text", goal(LONG, amount="20000000"),
     "selected_goals_json must be a JSON array or stringified JSON array: amount must be a number"),
    ("1. Request body", "Goal key is a number", goal(LONG, key=1),
     "selected_goals_json must be a JSON array or stringified JSON array: key must be a string"),
    ("1. Request body", "Goal retirement flag is text", goal(LONG, retirement="yes"),
     "selected_goals_json must be a JSON array or stringified JSON array: retirement must be true or false"),
    ("1. Request body", "Goal years is not a number", goal(LONG, years="abc"),
     "selected_goals_json must be a JSON array or stringified JSON array: years must be a whole number or an empty string"),

    # Goal selection mode
    ("2. Goal selection mode", "No goals", with_(LONG, selected_goals_json=[]),
     "selected_goals_json must contain at least one goal"),
    ("2. Goal selection mode", "Mode missing", with_(LONG, drop=["goal_selection_mode"]),
     "goal_selection_mode is required and must be one of: instant, short, long, create_your_own"),
    ("2. Goal selection mode", "Mode not supported", with_(LONG, goal_selection_mode="yearly"),
     "goal_selection_mode 'yearly' is invalid; supported values are: instant, short, long, create_your_own"),
    ("2. Goal selection mode", "Goal type does not match mode",
     with_(LONG, selected_goals_json=SHORT["selected_goals_json"]),
     "selected_goals_json[0].type 'short' is not allowed when goal_selection_mode is 'long'; only 'long' goals are "
     "allowed. Use goal_selection_mode 'create_your_own' to select multiple goal types"),

    # Customer details
    ("3. Customer details", "full_name too short", with_(LONG, full_name="Al"),
     "full_name must be between 3 and 100 characters"),
    ("3. Customer details", "full_name too long", with_(LONG, full_name="A" * 101),
     "full_name must be between 3 and 100 characters"),
    ("3. Customer details", "full_name has digits", with_(LONG, full_name="Sample User 2"),
     "full_name may contain only letters, spaces, apostrophes, dots, and hyphens"),
    ("3. Customer details", "contact not a mobile number", with_(LONG, contact="5000000001"),
     "contact must be valid 10 digit Indian mobile number"),
    ("3. Customer details", "contact wrong length", with_(LONG, contact="900000001"),
     "contact must be valid 10 digit Indian mobile number"),
    ("3. Customer details", "email invalid", with_(LONG, email="sample.user.example.com"), "email must be valid"),
    ("3. Customer details", "email with display name", with_(LONG, email="Sample <sample.user@example.com>"),
     "email must be valid"),
    ("3. Customer details", "dob wrong format", with_(LONG, dob="1990-03-15"), "dob must be in DD/MM/YYYY format"),
    ("3. Customer details", "dob in the future", with_(LONG, dob="15/03/2099"),
     "dob year must be between 1900 and current year and cannot be future date"),
    ("3. Customer details", "Customer under 18", with_(LONG, dob="15/03/2015"),
     "customer age calculated from dob must be between 18 and 100 years"),
    ("3. Customer details", "city empty", with_(LONG, city=""), "city is required"),
    ("3. Customer details", "city too short", with_(LONG, city="A"), "city must be between 2 and 100 characters"),

    # Flow-specific family fields
    ("4. Family fields by flow", "Instant flow with family details", with_(INSTANT, marital_status="single"),
     "Family details are not applicable for instant goals. marital_status and child details must be empty; "
     "spouse_dob, spouse_income, children_count, and dependents must be empty or 0"),
    ("4. Family fields by flow", "Explorer flow without dependents", with_(EXPLORER, drop=["dependents"]),
     "dependents is required when selected goals contain multiple goal types (Explorer flow)"),
    ("4. Family fields by flow", "Long flow without children_count", with_(LONG, drop=["children_count"]),
     "children_count is required for short-term, long-term, and Explorer flows; 0 is allowed"),
    ("4. Family fields by flow", "dependents not a whole number", with_(LONG, dependents="two"),
     "dependents must be a whole number"),

    # Profile choices
    ("5. Profile choices", "marital_status invalid", with_(LONG, marital_status="divorced"),
     "marital_status must be single or married"),
    ("5. Profile choices", "risk_appetite invalid", with_(LONG, risk_appetite="extreme"),
     "risk_appetite must be one of: low, medium, high"),
    ("5. Profile choices", "investment_experience invalid", with_(LONG, investment_experience="Expert"),
     "investment_experience must be one of: Beginner, Intermediate, Advance"),

    # Numbers
    ("6. Numbers and cash flow", "monthly_savings missing", with_(LONG, drop=["monthly_savings"]),
     "monthly_income, monthly_expenses, and monthly_savings are required"),
    ("6. Numbers and cash flow", "More than 2 decimals", with_(LONG, monthly_income="100000.123"),
     "monthly_income can have maximum 2 decimal places"),
    ("6. Numbers and cash flow", "Not numeric", with_(LONG, monthly_expenses="forty thousand"),
     "monthly_expenses must be numeric"),
    ("6. Numbers and cash flow", "Negative number", with_(LONG, spouse_income="-5"),
     "spouse_income cannot be negative"),
    ("6. Numbers and cash flow", "children_count with decimals", with_(LONG, children_count="1.5"),
     "children_count must be a whole number"),
    ("6. Numbers and cash flow", "Income below 10000",
     with_(LONG, monthly_income="9000", monthly_expenses="4000", monthly_savings="3000"),
     "monthly_income must be at least 10000"),
    ("6. Numbers and cash flow", "Expenses above income", with_(LONG, monthly_expenses="120000"),
     "monthly_expenses cannot be greater than monthly_income"),
    ("6. Numbers and cash flow", "Savings above income", with_(LONG, monthly_savings="120000"),
     "monthly_savings cannot be greater than monthly_income"),
    ("6. Numbers and cash flow", "Expenses plus savings above income",
     with_(LONG, monthly_expenses="60000", monthly_savings="50000"),
     "monthly_expenses plus monthly_savings cannot be greater than monthly_income"),
    ("6. Numbers and cash flow", "Inflation above 20", with_(LONG, retirement_inflation="25"),
     "retirement_inflation must be between 0 and 20"),
    ("6. Numbers and cash flow", "Return above 50", with_(LONG, wealth_sip_return="60"),
     "wealth_sip_return must be between 0 and 50"),
    ("6. Numbers and cash flow", "Target age above 100", with_(LONG, education_1_target_age="150"),
     "education_1_target_age must be between 1 and 100"),

    # Marital details
    ("7. Spouse details", "Single with spouse_dob", with_(SHORT, spouse_dob="20/08/1991"),
     "spouse_dob must be empty when marital_status is single"),
    ("7. Spouse details", "Single with spouse_income", with_(SHORT, spouse_income="10000"),
     "spouse_income must be 0 when marital_status is single"),
    ("7. Spouse details", "Single with children", with_(SHORT, children_count="1"),
     "children_count must be 0 when marital_status is single"),
    ("7. Spouse details", "Married without spouse_dob", with_(LONG, drop=["spouse_dob"]),
     "spouse_dob is required when marital_status is married"),
    ("7. Spouse details", "Married without spouse_income", with_(LONG, drop=["spouse_income"]),
     "spouse_income is required when marital_status is married"),
    ("7. Spouse details", "spouse_dob wrong format", with_(LONG, spouse_dob="1991-08-20"),
     "spouse_dob must be in DD/MM/YYYY format"),
    ("7. Spouse details", "spouse_dob in the future", with_(LONG, spouse_dob="20/08/2099"),
     "spouse_dob year must be between 1900 and current year and cannot be a future date"),
    ("7. Spouse details", "Spouse under 18", with_(LONG, spouse_dob="20/08/2015"),
     "spouse age calculated from spouse_dob must be between 18 and 100 years"),

    # Children
    ("8. Children", "Child details with children_count 0", with_(LONG, children_count="0"),
     "child details cannot be provided when children_count is 0"),
    ("8. Children", "Fewer children than children_count", with_(LONG, children_count="2"),
     "children_count is 2 but 1 child detail(s) were provided; provide exactly one name and DOB for each child"),
    ("8. Children", "Child index above children_count",
     with_(LONG, child_3_name="Child Three", child_3_dob="01/01/2020"),
     "child_3 details cannot be provided when children_count is 1"),
    ("8. Children", "Child name without DOB", with_(LONG, drop=["child_1_dob"]),
     "child_1_name and child_1_dob are both required when children_count is 1"),
    ("8. Children", "Child name invalid", with_(LONG, child_1_name="Ch1ld"),
     "child_1_name must be a valid name up to 100 characters"),
    ("8. Children", "Child DOB wrong format", with_(LONG, child_1_dob="2018-06-10"),
     "child_1_dob must be in DD/MM/YYYY format"),
    ("8. Children", "Child DOB in the future", with_(LONG, child_1_dob="10/06/2099"),
     "child_1_dob cannot be a future date"),
    ("8. Children", "Child older than 25", with_(LONG, child_1_dob="10/06/1995"),
     "child age calculated from child_1_dob must be between 0 and 25 years"),
    ("8. Children", "Customer not 18 years older than child", with_(LONG, child_1_dob="10/06/2005"),
     "child_1_dob is invalid; customer age must be at least 18 years greater than child age"),
    ("8. Children", "Spouse not 18 years older than child", with_(LONG, spouse_dob="20/08/2002"),
     "child_1_dob is invalid; spouse age must be at least 18 years greater than child age"),

    # Insurance
    ("9. Existing insurance", "Selection not yes/no", with_(LONG, existing_life_term="maybe"),
     "existing_life_term must be one of: yes, no, true, false, 1, 0"),
    ("9. Existing insurance", "Selected but cover is 0", with_(LONG, existing_health="yes"),
     "existing_health_cover must be greater than 0 when existing_health is selected"),
    ("9. Existing insurance", "Not selected but cover given",
     with_(LONG, existing_critical_cover="50000"),
     "existing_critical_cover must be 0 when existing_critical is not selected"),
    ("9. Existing insurance", "Cover given without selection",
     with_(LONG, drop=["existing_personal"], existing_personal_cover="100000"),
     "existing_personal is required when existing_personal_cover is greater than 0"),
    ("9. Existing insurance", "Cover not numeric", with_(LONG, existing_life_term_cover="lots"),
     "existing_life_term_cover must be numeric"),
    ("9. Existing insurance", "Instant flow with insurance", with_(INSTANT, existing_health="yes"),
     "insurance details are not applicable for instant goals; insurance selections must be no/false/0 and cover "
     "amounts must be 0"),

    # Goals
    ("10. Goals", "Goal type missing", goal(LONG, type=""), "selected_goals_json[0].type is required"),
    ("10. Goals", "Goal type invalid", goal(LONG, type="medium"),
     "selected_goals_json[0].type 'medium' is invalid; supported types are: instant, short, long"),
    ("10. Goals", "Goal key missing", goal(LONG, key=""),
     "selected_goals_json[0].key is required for type 'long'"),
    ("10. Goals", "Goal key unknown", goal(LONG, key="yacht"),
     "selected_goals_json[0].key 'yacht' is invalid for type 'long'; supported long goal keys are: retirement, wealth"),
    ("10. Goals", "Goal key belongs to another type", goal(LONG, key="car_purchase"),
     "selected_goals_json[0].key 'car_purchase' is invalid for type 'long'; the goal 'car_purchase' belongs to type "
     "'short'. Select type 'short'. Supported long goal keys are: retirement, wealth"),
    ("10. Goals", "Same goal twice",
     with_(LONG, selected_goals_json=LONG["selected_goals_json"] * 2),
     "selected_goals_json[1].key 'retirement' must be unique"),
    ("10. Goals", "Goal label missing", goal(LONG, label=""),
     "selected_goals_json[0].label is required for long goal key 'retirement'"),
    ("10. Goals", "Goal label wrong", goal(LONG, label="Retire"),
     "selected_goals_json[0].label 'Retire' is invalid for long goal key 'retirement'; expected label is "
     "'Retirement Planning'"),
    ("10. Goals", "Goal amount 0", goal(LONG, amount=0), "selected_goals_json[0].amount must be greater than 0"),
    ("10. Goals", "Timeline missing", goal(LONG, timeline=""),
     "selected_goals_json[0].timeline is required for long goal key 'retirement'"),
    ("10. Goals", "Timeline not in years", goal(LONG, timeline="soon"),
     "selected_goals_json[0].timeline must be in year format, for example '20 Years', for long goal key 'retirement'"),
    ("10. Goals", "Timeline in months for a long goal", goal(LONG, timeline="25 Months"),
     "selected_goals_json[0].timeline must use Years for long goal key 'retirement'"),
    ("10. Goals", "Timeline outside range", goal(LONG, timeline="30 Years", years=30),
     "selected_goals_json[0].timeline must be between 20 and 25 Years for long goal key 'retirement'"),
    ("10. Goals", "Timeline does not match years", goal(LONG, years=20),
     "selected_goals_json[0].timeline '25 Years' does not match years=20 for long goal key 'retirement'"),
    ("10. Goals", "Months on a long goal", goal(LONG, months=3),
     "selected_goals_json[0].months must not be provided for long goal key 'retirement'"),
    ("10. Goals", "Instant timeline in years", goal(INSTANT, timeline="1 Year"),
     "selected_goals_json[0].timeline must use Months for instant goal key 'iphone'"),
    ("10. Goals", "Instant timeline not in months", goal(INSTANT, timeline="next year"),
     "selected_goals_json[0].timeline must be in month format, for example '12 Months', for instant goal key 'iphone'"),
    ("10. Goals", "Instant timeline outside range", goal(INSTANT, timeline="3 Months", months=3),
     "selected_goals_json[0].timeline must be between 6 and 12 Months for instant goal key 'iphone'"),
    ("10. Goals", "Instant timeline does not match months", goal(INSTANT, months=6),
     "selected_goals_json[0].timeline '12 Months' does not match months=6 for instant goal key 'iphone'"),
    ("10. Goals", "Years on an instant goal", goal(INSTANT, years=1),
     "selected_goals_json[0].years must not be provided for instant goal key 'iphone'"),
    ("10. Goals", "Others without customName", goal(INSTANT, key="others", label="Others"),
     "selected_goals_json[0].customName is required for instant goal key 'others'"),
]

VALID = [
    ("Instant goal", INSTANT),
    ("Short-term goal (single)", SHORT),
    ("Long-term goal (married, one child)", LONG),
    ("Create your own (mixed goals, health cover)", EXPLORER),
]

# ---------------------------------------------------------------- Postman helpers


def raw_body(body):
    return body if isinstance(body, str) else json.dumps(body, indent=2)


def url(raw):
    return {"raw": raw}


def request(name, method, path, body=None, headers=(), tests=(), description="", auth=None, example=None):
    item_headers = [{"key": key, "value": value} for key, value in headers]
    req = {"method": method, "header": item_headers, "url": url(path)}
    if body is not None:
        item_headers.append({"key": "Content-Type", "value": "application/json"})
        req["body"] = {"mode": "raw", "raw": raw_body(body), "options": {"raw": {"language": "json"}}}
    if description:
        req["description"] = description
    if auth is not None:
        req["auth"] = auth
    item = {"name": name, "request": req}
    if tests:
        item["event"] = [{"listen": "test", "script": {"type": "text/javascript", "exec": list(tests)}}]
    if example is not None:
        item["response"] = [{
            "name": "200 OK (example)", "originalRequest": req, "status": "OK", "code": 200,
            "_postman_previewlanguage": "json", "header": [{"key": "Content-Type", "value": "application/json"}],
            "body": example if isinstance(example, str) else json.dumps(example, indent=2, ensure_ascii=False)}]
    return item


def status_tests(status, code=None, message=None, extra=()):
    lines = [f"const expectedStatus = {status};",
             f"pm.test('status is {status}', () => pm.response.to.have.status(expectedStatus));"]
    if code is not None:
        lines.append(f"pm.test('code is {code}', () => pm.expect(pm.response.json().code).to.eql({json.dumps(code)}));")
    if message is not None:
        lines.append(f"const expected = {json.dumps(message)};")
        lines.append("pm.test('message matches', () => pm.expect(pm.response.json().message).to.eql(expected));")
    lines.extend(extra)
    return lines


NO_AUTH = {"type": "noauth"}
USER = ("X-User-ID", "{{userId}}")


def folder(name, items, description=""):
    result = {"name": name, "item": items}
    if description:
        result["description"] = description
    return result


def build():
    sections = {}
    for section, name, body, message in CASES:
        sections.setdefault(section, []).append(request(
            name, "POST", API + "/report-json", body, headers=[USER],
            tests=status_tests(400, "VAL_001", message),
            description="Expected: 400 VAL_001 `" + message + "`"))

    doc = api_document
    body = doc.REQUEST
    is_pdf = "pm.test('is a PDF', () => pm.expect(pm.response.headers.get('Content-Type')).to.include('application/pdf'));"
    apis = [
        request("1. Health Check", "GET", "{{baseUrl}}/tejas-financial-planner/health", auth=NO_AUTH,
                tests=status_tests(200), description=doc.APIS[0][3],
                example=doc.RESPONSES["health"]),
        request("2. Report PDF JSON", "POST", API + "/report-json", body, headers=[USER],
                tests=status_tests(200, extra=[
                    "pm.test('structured JSON', () => pm.expect(pm.response.json().response_type).to.eql('structured_json'));"]),
                description=doc.APIS[1][3], example=doc.REPORT_JSON_RESPONSE_TEXT),
        request("3. Report PDF Download", "POST", API + "/report-pdf-direct", body, headers=[USER],
                tests=status_tests(200, extra=[
                    "pm.test('has a download link', () => pm.expect(pm.response.json().data.report_pdf_url).to.include('/reports/'));"]),
                description=doc.APIS[2][3], example=doc.RESPONSES["report_pdf_direct"]),
        request("4. Generate and Email Report", "POST", API + "/report", body,
                tests=status_tests(200), description=doc.APIS[3][3] + " With the local profile no email is sent.",
                example=doc.RESPONSES["report"]),
        request("5. List Reports", "GET", API + "/reports", headers=[USER],
                tests=status_tests(200, extra=[
                    "const withPdf = pm.response.json().data.find(r => r.report_pdf_url);",
                    "if (withPdf) { pm.collectionVariables.set('reportPdfUrl', withPdf.report_pdf_url); }",
                    "pm.test('contact is masked', () => pm.response.json().data.forEach("
                    "r => pm.expect(r.contact).to.match(/^\\*+/)));"]),
                description=doc.APIS[4][3] + " Saves the first PDF link in `reportPdfUrl` for the next request.",
                example=doc.RESPONSES["reports"]),
        request("6. Download Report PDF", "GET", "{{baseUrl}}{{reportPdfUrl}}", auth=NO_AUTH,
                tests=status_tests(200, extra=[is_pdf]),
                description="Run '5. List Reports' first. " + doc.APIS[5][3]),
        request("7. SMTP Status", "GET", API + "/smtp-status", tests=status_tests(200),
                description=doc.APIS[6][3], example=doc.RESPONSES["smtp_status"]),
        request("8. Send Test Email", "POST", API + "/test-email", {"to_email": "{{testEmail}}"},
                tests=status_tests(200), description=doc.APIS[7][3], example=doc.RESPONSES["test_email"]),
        request("9. Local PDF Download (local profile only)", "POST", API + "/local/report-pdf", body,
                tests=status_tests(200, extra=[is_pdf]), description=doc.APIS[8][3]),
    ]

    more = []
    for name, sample in VALID:
        more.append(request(
            "Report PDF JSON: " + name, "POST", API + "/report-json", sample, headers=[USER],
            tests=status_tests(200, extra=[
                "pm.test('structured JSON', () => pm.expect(pm.response.json().response_type).to.eql('structured_json'));"]),
            description="A smaller valid request for this flow."))
    for name, sample in VALID:
        more.append(request(
            "Local PDF Download: " + name, "POST", API + "/local/report-pdf", sample,
            tests=status_tests(200, extra=[is_pdf]),
            description="Local profile only. Use 'Send and Download' to save the PDF."))
    more += [
        request("OpenAPI document", "GET", "{{baseUrl}}/tejas-financial-planner/openapi.json", auth=NO_AUTH,
                tests=status_tests(200)),
        request("Send Test Email: missing address", "POST", API + "/test-email", {},
                tests=status_tests(400, "VAL_001", "to_email or email is required")),
        request("Send Test Email: invalid JSON", "POST", API + "/test-email", "{oops",
                tests=status_tests(400, "VAL_001", "invalid request payload")),
    ]

    security = [
        request("Missing API key", "POST", API + "/report-json", LONG, headers=[USER], auth=NO_AUTH,
                tests=status_tests(401, "AUTH_401", "invalid or missing API key"),
                description="Only when SECURITY_ENABLED=true (off in the local profile)."),
        request("Missing X-User-ID", "POST", API + "/report-json", LONG,
                tests=status_tests(400, "INVALID_USER_ID", "X-User-ID header is required")),
        request("X-User-ID not a positive number", "GET", API + "/reports", headers=[("X-User-ID", "abc")],
                tests=status_tests(400, "INVALID_USER_ID", "X-User-ID must be a valid positive integer")),
        request("Download without signature", "GET", API + "/reports/local-reports/missing.pdf", auth=NO_AUTH,
                tests=status_tests(401, "REPORT_LINK_REQUIRED_401", "signed report URL is required"),
                description="Only when SECURITY_ENABLED=true."),
        request("Download with a non-PDF path", "GET", API + "/reports/local-reports/notes.txt", auth=NO_AUTH,
                tests=status_tests(400, "VAL_001", "invalid report path"),
                description="With SECURITY_ENABLED=true the signature check runs first (401)."),
        request("Unknown route", "GET", API + "/does-not-exist", tests=status_tests(404, "FP_404")),
        request("Wrong method", "DELETE", API + "/reports", headers=[USER], tests=status_tests(405)),
    ]

    validation = [folder(name, items) for name, items in sections.items()]

    collection = {
        "info": {
            "name": "Tejas Financial Planner API",
            "description": "The 9 APIs from the API document, more examples, security checks and one request per validation rule. All data is "
                           "synthetic. See docs/Tejas_Financial_Planner_API.docx and docs/Tejas_Financial_Planner_Validation.docx. Generated by "
                           "tools/postman/generate_collection.py; do not edit by hand.",
            "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json",
        },
        "auth": {"type": "apikey", "apikey": [
            {"key": "key", "value": "X-API-Key", "type": "string"},
            {"key": "value", "value": "{{apiKey}}", "type": "string"},
            {"key": "in", "value": "header", "type": "string"}]},
        # All settings live in the collection (no environment files). Change baseUrl for another server and
        # type the real apiKey in Postman only: never save a real key into this file.
        "variable": [
            {"key": "baseUrl", "value": "http://localhost:8081"},
            {"key": "userId", "value": "1"},
            {"key": "apiKey", "value": ""},
            {"key": "testEmail", "value": "test.recipient@example.com"},
            {"key": "reportPdfUrl", "value": ""},
        ],
        "item": [
            folder("Tejas Financial Planner APIs", apis,
                   "The 9 APIs in the same order as Tejas_Financial_Planner_API.docx, with the same example "
                   "request. Each has the documented response saved as an example."),
            folder("More examples", more,
                   "Smaller valid requests for each flow, and the OpenAPI document."),
            folder("Security and headers", security),
            folder("Validation (every rule)", validation,
                   "Each request breaks exactly one rule and expects 400 VAL_001 with the exact message."),
        ],
    }

    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / "Tejas_Financial_Planner.postman_collection.json").write_text(
        json.dumps(collection, indent=2) + "\n", encoding="utf-8")
    print(f"{len(CASES)} validation cases, {len(VALID)} valid requests written to {OUT}")


VALIDATION_INTRO = """Applies to `POST /report-json`, `/report-pdf-direct`, `/report` and (local profile)
`/local/report-pdf`. The request is parsed, normalized, then validated. Checking
stops at the **first** broken rule, and the API returns:

```json
{"code": "VAL_001", "message": "<one of the messages below>", "success": false}
```

with HTTP status `400`. Rules are listed in the order they are checked.
Every message here is tested against the code (`PostmanCollectionTest`), and the
Postman collection has one request per rule (folder "Validation (every rule)").

## Before validation (normalization)

- `goal_selection_mode` is lower-cased; `-` and spaces become `_`;
  `create_your_own_goals`, `custom` and `explorer` mean `create_your_own`.
- `full_name`, `contact`, `dob`, `city`, `spouse_dob` and child fields are trimmed.
- `email`, `marital_status` and `risk_appetite` are trimmed and lower-cased.
- `investment_experience` accepts any case; `advanced` means `Advance`.
- Goal `key` and `label` are trimmed; goal `type` is trimmed and lower-cased.
- `child_name` / `child_dob` are the same as `child_1_name` / `child_1_dob`.
- In the short and long flows an empty `dependents` counts as `0`.

## Flows

The flow decides which family and insurance rules apply.

| `goal_selection_mode` | Flow | Allowed goal types |
|---|---|---|
| `instant` | Instant | instant only; no family or insurance details |
| `short` | Short term | short only |
| `long` | Long term | long only |
| `create_your_own` | Explorer | any mix; `dependents` required |

## Fields

| Field | Type | Required | Rule |
|---|---|---|---|
| `goal_selection_mode` | text | yes | see Flows |
| `full_name` | text | yes | 3-100 characters; letters, spaces, `'`, `.`, `-` |
| `contact` | text | yes | 10 digits starting 6-9 |
| `email` | text | yes | plain address `name@domain` (no display name) |
| `dob` | text | yes | `DD/MM/YYYY`; age 18-100 |
| `city` | text | yes | 2-100 characters |
| `marital_status` | text | not instant | `single` or `married` |
| `spouse_dob` | text | married | `DD/MM/YYYY`; age 18-100; empty when single |
| `spouse_income` | number | married | 0 when single |
| `dependents` | whole number | Explorer | |
| `children_count` | whole number | short, long, Explorer | 0 when single |
| `child_N_name`, `child_N_dob` | text | when giving children | one pair per child, N = 1..children_count |
| `risk_appetite` | text | yes | `low`, `medium`, `high` |
| `investment_experience` | text | yes | `Beginner`, `Intermediate`, `Advance` |
| `monthly_income` | number | yes | at least 10000 |
| `monthly_expenses`, `monthly_savings` | number | yes | together not above income |
| `existing_life_term`, `existing_health`, `existing_critical`, `existing_personal` | yes/no | no | `yes`, `no`, `true`, `false`, `1`, `0` (also `y`, `n`) |
| `existing_*_cover` | number | no | above 0 when selected, 0 when not |
| `*_inflation` | number | no | 0-20 |
| `*_return` | number | no | 0-50 |
| `education_1_target_age`, `marriage_1_target_age` | whole number | no | 1-100 (0 means not set) |
| `selected_goals_json` | array (or array as text) | yes | at least one goal |

Numbers may be sent as JSON numbers or text, are never negative and have at
most 2 decimal places. Text fields must be JSON strings.

## Goals

Each item of `selected_goals_json`:

| Field | Type | Rule |
|---|---|---|
| `key` | text | from the catalog below; unique in the request |
| `label` | text | exactly the catalog label |
| `type` | text | `instant`, `short` or `long`, matching the catalog |
| `amount` | number | above 0 |
| `timeline` | text | `"N Months"` (instant) or `"N Years"`; must match `months` / `years` |
| `months` | whole number | instant goals only |
| `years` | whole number | short and long goals only |
| `customName` | text | required for `others` |
| `retirement`, `annualBudget` | true/false | optional |

| Key | Label | Type | Timeline |
|---|---|---|---|
"""


def write_validation_doc():
    # Mirrors GoalCatalog.java.
    catalog = [
        ("iphone", "Phone", "instant", "6-12 Months"), ("playstation", "PlayStation", "instant", "6-12 Months"),
        ("bike", "Bike", "instant", "6-12 Months"), ("tv", "TV", "instant", "6-12 Months"),
        ("fridge", "Fridge", "instant", "6-12 Months"),
        ("washing_machine", "Washing Machine", "instant", "6-12 Months"),
        ("vacation", "Vacation Plan", "instant", "6-12 Months"), ("others", "Others", "instant", "6-12 Months"),
        ("higher_education", "Higher Education", "short", "1-5 Years"),
        ("home_purchase", "Home Purchase / Home Upgrade", "short", "1-5 Years"),
        ("car_purchase", "Car Purchase", "short", "1-5 Years"),
        ("own_marriage", "Own Marriage Planning", "short", "1-5 Years"),
        ("retirement", "Retirement Planning", "long", "20-25 Years"),
        ("wealth", "Wealth Creation", "long", "20-25 Years"),
    ]
    lines = [VALIDATION_INTRO.rstrip("\n")]
    lines += [f"| `{k}` | {l} | {t} | {r} |" for k, l, t, r in catalog]
    lines += ["", "## Error messages, in checking order"]
    current = None
    for section, name, _body, message in CASES:
        if section != current:
            current = section
            lines += ["", f"### {section}", "", "| Rule broken | Message |", "|---|---|"]
        lines.append(f"| {name} | `{message.replace('|', '/')}` |")
    lines += ["", "Values such as the field name, index, key and limits in a message change with the request.",
              "Ages are worked out from the server's current date.", ""]
    logo = (ROOT / "src" / "main" / "resources" / "brand" / "tejas-logo.png").read_bytes()
    docx_writer.write(ROOT / "docs" / "Tejas_Financial_Planner_Validation.docx", "Tejas Financial Planner",
                      "Request validation rules and error messages", "\n".join(lines), logo)
    docx_writer.write(ROOT / "docs" / "Tejas_Financial_Planner_API.docx", api_document.TITLE,
                      api_document.SUBTITLE, api_document.TEXT, logo)


if __name__ == "__main__":
    build()
    write_validation_doc()
