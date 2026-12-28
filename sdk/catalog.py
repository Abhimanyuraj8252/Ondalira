#!/usr/bin/env python3
"""Sign an offline action catalog with a separate publisher key."""
import argparse
import base64
import getpass
import hashlib
import json
import runpy
from pathlib import Path
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import padding, rsa

def sign(key, revision, packages):
    if not isinstance(key, rsa.RSAPrivateKey) or not 2048 <= key.key_size <= 4096:
        raise ValueError('Use a separate 2048–4096 bit RSA publisher key')
    if not 1 <= revision <= 2147483647 or not 1 <= len(packages) <= 12:
        raise ValueError('Use a positive 32-bit revision and 1–12 actions')
    inspect = runpy.run_path(str(Path(__file__).with_name('vqp')))['inspect_action']
    ids = [inspect(p)['id'] for p in packages]
    if len(set(ids)) != len(ids):
        raise ValueError('Duplicate action ID')
    public = key.public_key().public_bytes(serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo)
    body = json.dumps(dict(api=1, revision=revision, packages=[
        base64.b64encode(p.read_bytes()).decode() for p in packages
    ]), separators=(',', ':')).encode()
    signature = key.sign(body, padding.PKCS1v15(), hashes.SHA256())
    raw = b'\n'.join((base64.b64encode(public), base64.b64encode(signature), body))
    if len(raw) > 131072:
        raise ValueError('Catalog exceeds 128 KiB')
    return raw, hashlib.sha256(public).hexdigest()

if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('key', type=Path)
    parser.add_argument('revision', type=int)
    parser.add_argument('output', type=Path)
    parser.add_argument('packages', type=Path, nargs='+')
    args = parser.parse_args()
    key = serialization.load_pem_private_key(args.key.read_bytes(), getpass.getpass('Publisher key password: ').encode())
    data, fingerprint = sign(key, args.revision, args.packages)
    with args.output.open('xb') as out:
        out.write(data)
    print('Publisher SHA-256', fingerprint)
