import json
import math
import os
from pathlib import Path
import time

import psycopg


def sample(db, where):
    times = []
    for step in range(110):
        start = time.perf_counter()
        rows = db.execute("SELECT sku FROM catalog_sample WHERE " + where + " ORDER BY sku").fetchall()
        duration = 1000 * (time.perf_counter() - start)
        if len(rows) != 100:
            raise AssertionError("Search returned incorrect results")
        if step >= 10:
            times.append(round(duration, 4))
    return {"samples_ms": times, "percentiles_ms": {p: sorted(times)[math.ceil(p*len(times)/100)-1] for p in (50,95,99)}}


with psycopg.connect(os.environ["BENCH_DB"]) as db:
    db.execute("CREATE EXTENSION IF NOT EXISTS pg_trgm")
    db.execute("CREATE TEMPORARY TABLE catalog_sample AS SELECT i AS sku, "
               "CASE WHEN i % 500 = 0 THEN 'Lantern' ELSE 'Backpack' END AS name, "
               "'Camping'::text AS category, 'Outdoor product ' || i AS description "
               "FROM generate_series(1,50000) i")
    expr = "lower(name || ' ' || category || ' ' || description)"
    db.execute("ANALYZE catalog_sample")
    before = sample(db, f"position('lantern' IN {expr}) > 0")
    db.execute(f"CREATE INDEX sample_trgm ON catalog_sample USING gin (({expr}) gin_trgm_ops)")
    db.execute("ANALYZE catalog_sample")
    after = sample(db, f"{expr} LIKE '%lantern%'")
    print(json.dumps({"postgres": db.info.server_version, "rows":50000, "before":before, "after":after}, indent=2))
    db.rollback()
