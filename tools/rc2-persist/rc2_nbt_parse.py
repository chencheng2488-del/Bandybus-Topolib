import gzip
import pathlib
import struct
import sys

TAG_NAMES = {
    0: "END", 1: "BYTE", 2: "SHORT", 3: "INT", 4: "LONG", 5: "FLOAT",
    6: "DOUBLE", 7: "BYTE_ARRAY", 8: "STRING", 9: "LIST", 10: "COMPOUND",
    11: "INT_ARRAY", 12: "LONG_ARRAY",
}


class Reader:
    def __init__(self, data):
        self.data = data
        self.pos = 0

    def read(self, n):
        chunk = self.data[self.pos:self.pos + n]
        if len(chunk) < n:
            raise EOFError("short read")
        self.pos += n
        return chunk

    def u1(self):
        return self.read(1)[0]

    def i1(self):
        return struct.unpack(">b", self.read(1))[0]

    def i2(self):
        return struct.unpack(">h", self.read(2))[0]

    def u2(self):
        return struct.unpack(">H", self.read(2))[0]

    def i4(self):
        return struct.unpack(">i", self.read(4))[0]

    def i8(self):
        return struct.unpack(">q", self.read(8))[0]

    def f4(self):
        return struct.unpack(">f", self.read(4))[0]

    def f8(self):
        return struct.unpack(">d", self.read(8))[0]

    def string(self):
        length = self.u2()
        return self.read(length).decode("utf-8", "replace")


def read_payload(reader, tag_type):
    if tag_type == 1:
        return reader.i1()
    if tag_type == 2:
        return reader.i2()
    if tag_type == 3:
        return reader.i4()
    if tag_type == 4:
        return reader.i8()
    if tag_type == 5:
        return reader.f4()
    if tag_type == 6:
        return reader.f8()
    if tag_type == 7:
        length = reader.i4()
        return list(reader.read(length))
    if tag_type == 8:
        return reader.string()
    if tag_type == 9:
        element_type = reader.u1()
        length = reader.i4()
        return [read_payload(reader, element_type) for _ in range(length)]
    if tag_type == 10:
        result = {}
        while True:
            child_type = reader.u1()
            if child_type == 0:
                break
            name = reader.string()
            result[name] = read_payload(reader, child_type)
        return result
    if tag_type == 11:
        length = reader.i4()
        return [reader.i4() for _ in range(length)]
    if tag_type == 12:
        length = reader.i4()
        return [reader.i8() for _ in range(length)]
    raise ValueError(f"unknown tag {tag_type}")


def parse(path):
    data = pathlib.Path(path).read_bytes()
    raw = gzip.decompress(data)
    reader = Reader(raw)
    tag_type = reader.u1()
    name = reader.string()
    payload = read_payload(reader, tag_type)
    print("FILE", path, "root_tag", TAG_NAMES.get(tag_type), "root_name", repr(name))
    if isinstance(payload, dict):
        print("  root keys:", sorted(payload.keys()))
        wrap = payload.get("data", payload)
        print("  data keys:", sorted(wrap.keys()) if isinstance(wrap, dict) else type(wrap).__name__)
        inner = wrap.get("payload", wrap) if isinstance(wrap, dict) else {}
        if isinstance(inner, dict):
            print("  payload keys:", sorted(inner.keys()))
            nodes = inner.get("nodes")
            if isinstance(nodes, list):
                print("  nodes:", len(nodes))
                for node in nodes[:6]:
                    if isinstance(node, dict):
                        print("    node type:", node.get("type"),
                              "pos:", node.get("x"), node.get("y"), node.get("z"),
                              "dim:", node.get("dim"))
                    else:
                        print("    node:", node)
            print("  dataVersion:", inner.get("dataVersion"))
            links = inner.get("links")
            print("  links:", len(links) if isinstance(links, list) else links)
        else:
            print("  payload type:", type(inner).__name__)


if __name__ == "__main__":
    for arg in sys.argv[1:]:
        parse(arg)
