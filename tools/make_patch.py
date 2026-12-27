#!/usr/bin/env python3
"""Build a Dalil delta patch: the stream that turns one APK into another.

Format (all integers little-endian):

    magic  b"DALP"
    version 1 byte (1)
    oldSize  int64
    newSize  int64
    newSha256  32 bytes
    ops     a zlib stream of records until END:
            0x00 COPY     int64 offset in the old file, int32 length
            0x01 LITERAL  int32 length, then the bytes
            0x02 END

Usage:
    make_patch.py OLD NEW OUT
    make_patch.py --fixture DIR      # write old.bin, new.bin and patch.bin for the unit tests
"""
import hashlib
import os
import struct
import sys
import zlib

BLOCK = 8192
MAGIC = b"DALP"
VERSION = 1
MASK = 0xFFFF


def window_checksum(buf, start):
    a = 0
    b = 0
    for i in range(BLOCK):
        v = buf[start + i]
        a += v
        b += (BLOCK - i) * v
    return (b & MASK) << 16 | (a & MASK)


def index_old(old):
    table = {}
    for start in range(0, len(old) - BLOCK + 1, BLOCK):
        key = window_checksum(old, start)
        table.setdefault(key, []).append((start, hashlib.sha1(old[start:start + BLOCK]).digest()))
    return table


def diff(old, new):
    """Yields ("copy", offset, length) and ("literal", bytes) records."""
    n = len(new)
    if n < BLOCK:
        yield ("literal", new)
        return
    table = index_old(old)
    pos = 0
    lit_start = 0
    a = 0
    b = 0
    for i in range(BLOCK):
        v = new[i]
        a += v
        b += (BLOCK - i) * v
    a &= MASK
    b &= MASK
    while True:
        hit = None
        for start, digest in table.get((b << 16) | a, ()):
            if digest == hashlib.sha1(new[pos:pos + BLOCK]).digest():
                hit = start
                break
        if hit is None:
            if pos + BLOCK >= n:
                break
            out = new[pos]
            inn = new[pos + BLOCK]
            a = (a - out + inn) & MASK
            b = (b - BLOCK * out + a) & MASK
            pos += 1
            continue
        length = BLOCK
        while hit + length < len(old) and pos + length < n and old[hit + length] == new[pos + length]:
            length += 1
        if pos > lit_start:
            yield ("literal", new[lit_start:pos])
        yield ("copy", hit, length)
        pos += length
        lit_start = pos
        if pos + BLOCK > n:
            break
        a = 0
        b = 0
        for i in range(BLOCK):
            v = new[pos + i]
            a += v
            b += (BLOCK - i) * v
        a &= MASK
        b &= MASK
    if lit_start < n:
        yield ("literal", new[lit_start:])


def build(old_path, new_path, out_path):
    old = open(old_path, "rb").read()
    new = open(new_path, "rb").read()
    ops = bytearray()
    for rec in diff(old, new):
        if rec[0] == "copy":
            ops += b"\x00" + struct.pack("<qi", rec[1], rec[2])
        else:
            data = rec[1]
            ops += b"\x01" + struct.pack("<i", len(data)) + data
    ops += b"\x02"
    body = zlib.compress(bytes(ops), 9)
    header = MAGIC + bytes([VERSION]) + struct.pack("<qq", len(old), len(new)) + hashlib.sha256(new).digest()
    with open(out_path, "wb") as f:
        f.write(header)
        f.write(body)
    return len(header) + len(body), len(new)


def apply_patch(old_path, patch_path, out_path):
    """The same steps the app takes, so the generator can be checked in CI."""
    old = open(old_path, "rb").read()
    blob = open(patch_path, "rb").read()
    assert blob[:4] == MAGIC and blob[4] == VERSION, "bad magic"
    old_size, new_size = struct.unpack("<qq", blob[5:21])
    digest = blob[21:53]
    assert old_size == len(old), "wrong base file"
    ops = zlib.decompress(blob[53:])
    out = bytearray()
    i = 0
    while True:
        op = ops[i]
        i += 1
        if op == 0:
            offset, length = struct.unpack("<qi", ops[i:i + 12])
            i += 12
            out += old[offset:offset + length]
        elif op == 1:
            (length,) = struct.unpack("<i", ops[i:i + 4])
            i += 4
            out += ops[i:i + length]
            i += length
        elif op == 2:
            break
        else:
            raise ValueError("bad op %d" % op)
    assert len(out) == new_size, "size mismatch"
    assert hashlib.sha256(bytes(out)).digest() == digest, "digest mismatch"
    open(out_path, "wb").write(out)
    return hashlib.sha256(bytes(out)).hexdigest()


def fixture(directory):
    os.makedirs(directory, exist_ok=True)
    old = bytearray()
    seed = hashlib.sha256(b"dalil-fixture").digest()
    while len(old) < 96 * 1024:
        seed = hashlib.sha256(seed).digest()
        old += seed
    new = bytearray(old)
    new[1000:1010] = b"0123456789"
    del new[40000:42000]
    new[20000:20000] = b"inserted block" * 100
    new += b"appended tail for the fixture" * 40
    open(os.path.join(directory, "old.bin"), "wb").write(bytes(old))
    open(os.path.join(directory, "new.bin"), "wb").write(bytes(new))
    size, new_size = build(os.path.join(directory, "old.bin"), os.path.join(directory, "new.bin"),
                           os.path.join(directory, "patch.bin"))
    got = apply_patch(os.path.join(directory, "old.bin"), os.path.join(directory, "patch.bin"),
                      os.path.join(directory, "check.bin"))
    assert open(os.path.join(directory, "check.bin"), "rb").read() == bytes(new), "fixture round trip failed"
    os.remove(os.path.join(directory, "check.bin"))
    print("fixture: old=%d new=%d patch=%d (%.1f%% of new), sha256=%s" % (
        len(old), new_size, size, 100.0 * size / new_size, got))


if __name__ == "__main__":
    if sys.argv[1] == "--fixture":
        fixture(sys.argv[2])
    else:
        size, new_size = build(sys.argv[1], sys.argv[2], sys.argv[3])
        print("patch %s: %d bytes for a %d byte APK (%.1f%%)" % (sys.argv[3], size, new_size, 100.0 * size / new_size))
