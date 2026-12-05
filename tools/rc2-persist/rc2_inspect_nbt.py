import gzip
import pathlib
import zlib

files = [
    r"topolib-neoforge-1.20.1\run\world\data\bandybus_topolib_topology_v1.dat",
    r"topolib-neoforge-1.20.4\run\topolib_persist_1204\data\bandybus_topolib_topology_v1.dat",
]

for name in files:
    path = pathlib.Path(name)
    if not path.exists():
        print("MISSING", name)
        continue
    data = path.read_bytes()
    print("FILE", name, "len", len(data), "head", data[:4].hex())
    try:
        raw = gzip.decompress(data)
    except Exception:
        try:
            raw = zlib.decompress(data)
        except Exception as exc:
            print("  decompress fail", exc)
            continue
    print(
        "  raw", len(raw),
        "source_in", b"source" in raw,
        "sink_in", b"sink" in raw,
        "test_type_occurrences", raw.count(b"bandybus_topolib_test"),
    )
    idx = raw.find(b"bandybus_topolib_test")
    if idx >= 0:
        print("  sample", raw[max(0, idx - 60):idx + 80])
