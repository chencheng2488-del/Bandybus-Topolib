import socket
import struct
import sys


def pack_packet(request_id: int, packet_type: int, body: str) -> bytes:
    payload = body.encode("utf-8")
    return (
        struct.pack("<iii", len(payload) + 10, request_id, packet_type)
        + payload
        + b"\x00\x00"
    )


def read_packet(sock: socket.socket):
    header = b""
    while len(header) < 4:
        chunk = sock.recv(4 - len(header))
        if not chunk:
            return None
        header += chunk
    (length,) = struct.unpack("<i", header)
    data = b""
    while len(data) < length:
        chunk = sock.recv(length - len(data))
        if not chunk:
            break
        data += chunk
    if len(data) < 8:
        return None
    request_id, packet_type = struct.unpack("<ii", data[:8])
    body = data[8:-2].decode("utf-8", "replace")
    return request_id, packet_type, body


def main() -> int:
    host = sys.argv[1] if len(sys.argv) > 1 else "127.0.0.1"
    port = int(sys.argv[2]) if len(sys.argv) > 2 else 25575
    password = sys.argv[3] if len(sys.argv) > 3 else "topolib"
    command = sys.argv[4] if len(sys.argv) > 4 else ""
    sock = socket.create_connection((host, port), timeout=10)
    try:
        sock.sendall(pack_packet(1, 3, password))
        auth = read_packet(sock)
        if not auth or auth[0] == -1:
            print("AUTH_FAILED")
            return 2
        if command:
            sock.sendall(pack_packet(2, 2, command))
            out = []
            sock.settimeout(3)
            try:
                while True:
                    packet = read_packet(sock)
                    if not packet:
                        break
                    out.append(packet[2])
            except socket.timeout:
                pass
            print("\n".join(part.rstrip("\n") for part in out).strip())
        else:
            print("AUTH_OK")
        return 0
    finally:
        sock.close()


if __name__ == "__main__":
    raise SystemExit(main())
