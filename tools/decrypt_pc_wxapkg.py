import sys, hashlib
from Crypto.Cipher import AES

def decrypt(path, appid, out):
    data = open(path, 'rb').read()
    assert data[:6] == b'V1MMWX', data[:6]
    key = hashlib.pbkdf2_hmac('sha1', appid.encode(), b'saltiest', 1000, 32)
    iv = b'the iv: 16 bytes'
    cipher = AES.new(key, AES.MODE_CBC, iv)
    first = cipher.decrypt(data[6:6 + 1024])
    xorkey = ord(appid[-2]) if len(appid) >= 2 else 0x66
    rest = bytes(b ^ xorkey for b in data[6 + 1024:])
    body = first[:1023] + rest
    open(out, 'wb').write(body)
    print('decrypted ->', out, len(body), 'head=%02x' % body[0])

if __name__ == '__main__':
    decrypt(sys.argv[1], sys.argv[2], sys.argv[3])