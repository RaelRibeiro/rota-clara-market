import json
import os
import time
from concurrent.futures import ThreadPoolExecutor
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode
from urllib.request import Request, urlopen
from uuid import uuid4

BASE = os.environ.get("MARKET_URL", "http://127.0.0.1:4180").rstrip("/")


def request(path, body=None, key=None):
    accept = "application/json" if path.startswith("/api/") else "*/*"
    headers = {"Accept": accept}
    if body is not None:
        headers.update({"Content-Type": "application/json", "Idempotency-Key": str(key)})
    payload = json.dumps(body).encode() if body is not None else None
    try:
        response = urlopen(Request(BASE + path, data=payload, headers=headers), timeout=8)
    except HTTPError as error:
        response = error
    with response:
        if "json" in response.headers.get("Content-Type", ""):
            return response.status, json.load(response)
        return response.status, response.read()


def products(**filters):
    status, data = request("/api/products?" + urlencode(filters))
    assert status == 200, (status, data)
    return data


def inventory():
    return {product["sku"]: product["stock"] for product in products()}


def order(*items, key=None):
    lines = [{"sku": sku, "quantity": quantity} for sku, quantity in items]
    return request("/api/orders", {"items": lines}, key or uuid4())


def assert_status(result, expected):
    status, body = result
    assert status == expected, (expected, status, body)
    return body


def wait_for_store():
    deadline = time.monotonic() + 90
    while time.monotonic() < deadline:
        try:
            status, body = request("/api/categories")
            if status == 200 and isinstance(body, list):
                status, document = request("/")
                if status == 200 and b"rota-store" in document:
                    return
        except (URLError, TimeoutError):
            pass
        time.sleep(1)
    raise AssertionError("The storefront and catalog did not both start")


def main():
    wait_for_store()
    home = assert_status(request("/"), 200)
    assert b"rota-store" in home and b'lang="en"' in home
    catalog = products(sort="price-asc")
    assert [item["sku"] for item in catalog] == ["bottle", "lantern", "backpack", "tent"], catalog
    assert [item["name"] for item in catalog] == ["Reusable water bottle", "Camping lantern", "Hiking backpack", "Camping tent"]
    assert [item["sku"] for item in products(q="LANTERN", category="Camping")] == ["lantern"]
    assert products(q="nonexistent-product") == []
    assert products(q="%") == []
    assert products(q="_") == []
    assert_status(request("/api/products?sort=unsupported"), 400)
    for item in catalog:
        data = assert_status(request(item["image"]), 200)
        assert data[:4] == b"RIFF" and data[8:12] == b"WEBP", item["image"]
    print("Storefront, catalog filters, ordering and product images passed")

    original = inventory()
    assert_status(order(("bottle", 0)), 400)
    assert_status(order(("bottle", 6), ("bottle", 5)), 400)
    assert inventory() == original

    key = uuid4()
    receipt = assert_status(order(("lantern", 2), ("bottle", 1), key=key), 201)
    assert receipt["totalCents"] == 30_700, receipt
    assert assert_status(order(("bottle", 1), ("lantern", 2), key=key), 200) == receipt
    assert_status(order(("bottle", 2), key=key), 409)
    assert assert_status(request("/api/orders/" + receipt["id"]), 200) == receipt
    assert inventory() == {**original, "bottle": original["bottle"] - 1, "lantern": original["lantern"] - 2}
    print("Validation, integer-cent totals, idempotency and receipt lookup passed")

    with ThreadPoolExecutor(max_workers=8) as pool:
        retries = list(pool.map(lambda _: order(("bottle", 1), ("lantern", 2), key=key), range(32)))
    assert all(status == 200 and value == receipt for status, value in retries)
    assert inventory()["bottle"] == original["bottle"] - 1

    before = inventory()
    rollback_key = uuid4()
    assert_status(order(("backpack", 1), ("tent", 9), key=rollback_key), 409)
    assert inventory() == before
    assert_status(order(("backpack", 1), ("tent", 9), key=rollback_key), 409)

    with ThreadPoolExecutor(max_workers=2) as pool:
        results = list(pool.map(lambda _: order(("tent", 8)), range(2)))
    assert sorted(status for status, _ in results) == [201, 409], results
    assert inventory() == {**before, "tent": 0}
    print("Transaction rollback and concurrent protection against overselling passed")


if __name__ == "__main__":
    main()
