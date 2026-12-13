import struct, os, sys

def unpack(path, outdir):
    data = open(path, 'rb').read()
    if data[0] != 0xBE:
        print("bad magic:", hex(data[0]))
        return False
    info1, idx_len, body_len = struct.unpack('>III', data[1:13])
    mark = data[13]
    print("magic ok, info1=%d idx=%d body=%d mark=%02x filesize=%d" % (info1, idx_len, body_len, mark, len(data)))
    idx = data[14:14 + idx_len]
    body = data[14 + idx_len:14 + idx_len + body_len]
    count = struct.unpack('>I', idx[0:4])[0]
    print("declared file count:", count)
    p = 4
    n = 0
    while p < len(idx):
        name_len = struct.unpack('>I', idx[p:p+4])[0]; p += 4
        name = idx[p:p+name_len].decode('utf-8', 'replace'); p += name_len
        off, sz = struct.unpack('>II', idx[p:p+8]); p += 8
        name = name.lstrip('/')
        target = os.path.join(outdir, name.replace('/', os.sep))
        os.makedirs(os.path.dirname(target), exist_ok=True)
        open(target, 'wb').write(body[off:off+sz])
        n += 1
    print("extracted %d files to %s" % (n, outdir))
    return True

if __name__ == '__main__':
    ok = unpack(sys.argv[1], sys.argv[2])
    sys.exit(0 if ok else 1)