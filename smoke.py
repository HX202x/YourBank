"""Run against the local Compose stack. Does not require extra Python packages."""
import http.cookiejar
import json
import urllib.error
import urllib.parse
import urllib.request
import uuid

BASE = "http://127.0.0.1:8090"


class Client:
    def __init__(self):
        self.browser = urllib.request.build_opener(
            urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar())
        )
        self.csrf = {}

    def send(self, path, body=None, form=False, expected=200):
        headers = dict(self.csrf) if body is not None else {}
        data = None
        if body is not None:
            headers["Content-Type"] = "application/x-www-form-urlencoded" if form else "application/json"
            data = (urllib.parse.urlencode(body) if form else json.dumps(body)).encode()
        request = urllib.request.Request(BASE + path, data=data, headers=headers)
        try:
            with self.browser.open(request, timeout=10) as response:
                assert response.status == expected, (path, response.status, expected)
                content = response.read()
                return json.loads(content) if content and response.headers.get_content_type() == "application/json" else content
        except urllib.error.HTTPError as error:
            assert error.code == expected, (path, error.code, error.read())
            return None

    def session(self):
        session = self.send("/api/session")
        self.csrf = {session["csrfHeader"]: session["csrfToken"]}
        return session

    def login(self, username, password, role):
        self.session()
        self.send("/api/login", {"username": username, "password": password}, form=True, expected=204)
        assert self.session()["role"] == role


bank = Client()
assert b"YourBank" in bank.send("/")
assert bank.session()["card"] is None
bank.send("/api/banking/dashboard", expected=401)
bank.login("mara.klein", "demo-banking-2026", "CUSTOMER")
assert bank.session()["card"] == {
    "holder": "Mara Klein", "product": "Demo-Girocard", "lastFour": "4821", "account": "giro"
}
before = bank.send("/api/banking/dashboard")
assert before["accounts"][0]["id"] == "giro"
result = bank.send("/api/banking/payee-check", {"iban": "DE89 3704 0044 0532 0130 00", "recipient": "Lina Becker"})
assert result["result"] == "MATCH"
draft = {
    "requestKey": str(uuid.uuid4()), "from": "giro", "recipient": "Lina Becker",
    "iban": "DE89370400440532013000", "reference": "CI Test", "cents": 1250,
}
order = bank.send("/api/banking/orders", draft)
assert order["status"] == "BOOKED"
assert bank.send("/api/banking/orders", draft)["id"] == order["id"]
after = bank.send("/api/banking/dashboard")
assert before["accounts"][0]["balance"] - after["accounts"][0]["balance"] == 1250
assert b"CI Test" in bank.send("/api/banking/accounts/giro/export")
print("OK: session, payee check, booking, idempotency, ledger and export")


def register_customer():
    customer = Client()
    username = "ci-" + uuid.uuid4().hex[:12]
    password = "Demo!9-" + uuid.uuid4().hex
    credentials = {"username": username, "password": password}
    customer.session()
    customer.send("/api/register", {**credentials, "password": "lowercaseonly"}, expected=400)
    customer.send("/api/register", credentials, expected=204)
    customer.send("/api/register", credentials, expected=400)
    customer.login(username, password, "CUSTOMER")
    assert customer.session()["needsCard"]
    customer.send("/api/banking/dashboard", expected=403)
    customer.send("/api/cards/link", {"card": "invalid"}, expected=400)
    customer.send("/api/cards/link", {"card": "girocard"}, expected=204)
    customer.send("/api/cards/link", {"card": "girocard"}, expected=204)
    customer.send("/api/cards/link", {"card": "debit"}, expected=400)
    customer = Client()
    customer.login(username, password, "CUSTOMER")
    assert not customer.session()["needsCard"]
    assert customer.session()["linkedCard"] == "girocard"
    assert customer.session()["card"] is None
    return customer


first, second = register_customer(), register_customer()
first_before = first.send("/api/banking/dashboard")
second_before = second.send("/api/banking/dashboard")
assert first.send("/api/banking/orders") == []
assert all(account["balance"] == 0 for account in first_before["accounts"])
assert all(account["balance"] == 0 for account in second_before["accounts"])
assert first.send("/api/banking/accounts/giro/transactions") == []
first.send("/api/banking/orders", {**draft, "reference": "Registration smoke test"}, expected=400)
assert first.send("/api/banking/orders") == []
assert second.send("/api/banking/orders") == []
assert first.send("/api/banking/dashboard") == first_before
assert second.send("/api/banking/dashboard") == second_before
assert b"Registration smoke test" not in second.send("/api/banking/accounts/giro/export")
print("OK: password rules, card linking, zero opening balances and customer isolation")
