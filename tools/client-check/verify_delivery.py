#!/usr/bin/env python3
"""Read-only Descrycraft release checks. Python 3.11+, no extra packages or extraction."""
import argparse
import hashlib
import io
from pathlib import Path
import re
import sys
import tomllib
from zipfile import BadZipFile, ZipFile


def check(ok, reason):
    if not ok:
        raise ValueError(reason)


def digest(path):
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()


def manifest(archive):
    entries = archive.namelist()
    check(len(entries) == len(set(entries)), 'duplicate ZIP member')
    hashes = {}
    for line in archive.read('SHA256SUMS').decode().splitlines():
        value, name = line.split('  ', 1)
        check(re.fullmatch('[0-9a-f]{64}', value) and name not in hashes, 'bad checksum line: ' + line)
        check(name != 'SHA256SUMS', 'manifest includes itself')
        with archive.open(name) as stream:
            actual = hashlib.file_digest(stream, 'sha256').hexdigest()
        check(value == actual, 'checksum mismatch: ' + name)
        hashes[name] = actual
    check(set(entries) == set(hashes) | {'SHA256SUMS'}, 'unexpected member outside checksum list')
    return hashes


def verify(archive, copies):
    hashes = manifest(archive)
    jars = [name for name in hashes if name.endswith('.jar') and '/' not in name]
    check(len(jars) == 1, 'expected one mod JAR')
    name = jars[0][:-4]
    check(re.fullmatch(r'Descrycraft-[0-9][a-zA-Z0-9._+-]*', name), 'unexpected mod filename')
    head = archive.read('CHECKS.txt').decode().splitlines()[0]
    check(re.fullmatch('[0-9a-f]{40}', head), 'missing commit in CHECKS.txt')
    header = archive.read(name + '.bundle').split(b'\n\n', 1)[0].splitlines()
    check(any(line.startswith(head.encode() + b' refs/heads/') for line in header), 'bundle commit mismatch')
    for suffix in ('.jar', '-source.zip', '.patch'):
        check(name + suffix in hashes, 'missing ' + name + suffix)
        if copies.get(suffix):
            check(digest(copies[suffix]) == hashes[name + suffix], 'different local file: ' + str(copies[suffix]))
    with ZipFile(io.BytesIO(archive.read(name + '-source.zip'))) as src, \
            ZipFile(io.BytesIO(archive.read(name + '.jar'))) as jar:
        check(src.comment == head.encode(), 'source archive commit mismatch')
        for nested in (src, jar):
            check(len(nested.namelist()) == len(set(nested.namelist())), 'duplicate nested ZIP member')
            check(nested.testzip() is None, 'unreadable nested ZIP member')
        lines = src.read(name + '/gradle.properties').decode().splitlines()
        props = dict(line.split('=', 1) for line in lines if '=' in line and not line.startswith('#'))
        metadata = tomllib.loads(jar.read('META-INF/neoforge.mods.toml').decode())
        mod, = metadata['mods']
        check(mod['modId'] == props['mod_id'] == 'descrycraft', 'wrong mod ID')
        check(mod['version'] == props['mod_version'] and name == 'Descrycraft-' + mod['version'],
              'JAR version differs from source or name')
        deps = {dep['modId']: dep for dep in metadata['dependencies']['descrycraft']}
        check(deps['minecraft']['versionRange'] == props['minecraft_version_range'], 'Minecraft range mismatch')
        for locale in ['en_us', 'zh_cn']:
            path = 'assets/descrycraft/lang/' + locale + '.json'
            check(jar.read(path) == src.read(name + '/src/main/resources/' + path), 'language mismatch: ' + locale)
        check(('+mod_version=' + mod['version']) in archive.read(name + '.patch').decode().splitlines(),
              'version missing from base patch')
    return (f"OK  {name}  Minecraft {props['minecraft_version']}  NeoForge {props['neo_version']}  {head}\n"
            f"OK  {len(hashes)} files checked  JAR SHA-256 {hashes[jars[0]]}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('delivery', type=Path, help='the complete delivery ZIP')
    parser.add_argument('--sha256', help='expected delivery SHA-256 from a trusted source')
    parser.add_argument('--jar', type=Path, help='also compare a separate mod JAR')
    parser.add_argument('--source', type=Path, help='also compare a separate source ZIP')
    parser.add_argument('--patch', type=Path, help='also compare a separate base patch')
    args = parser.parse_args()
    try:
        value = digest(args.delivery)
        if args.sha256 is not None:
            check(value == args.sha256.lower(), 'delivery SHA-256 mismatch')
        else:
            print('No expected digest supplied. Checking internal consistency only.')
        print('Delivery SHA-256', value)
        with ZipFile(args.delivery) as archive:
            print(verify(archive, {'.jar': args.jar, '-source.zip': args.source, '.patch': args.patch}))
    except (OSError, ValueError, KeyError, BadZipFile, RuntimeError, IndexError, TypeError) as error:
        sys.exit(f'FAILED: {error}')


if __name__ == '__main__':
    main()
