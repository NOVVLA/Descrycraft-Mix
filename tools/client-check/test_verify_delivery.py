"""Exercise the offline verifier using small, in-memory archives."""
import hashlib
from io import BytesIO
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from zipfile import ZipFile

from verify_delivery import verify


NAME = 'Descrycraft-1.1.11-dev'
HEAD = b'1' * 40
LANG = {f'assets/descrycraft/lang/{lang}.json': b'{}' for lang in ('en_us', 'zh_cn')}


def pack(files, comment=b''):
    data = BytesIO()
    with ZipFile(data, 'w') as archive:
        for name, body in files.items():
            archive.writestr(name, body)
        archive.comment = comment
    return data.getvalue()


def sample():
    properties = b"""mod_id=descrycraft
mod_version=1.1.11-dev
minecraft_version=26.3
minecraft_version_range=[26.3,26.4)
neo_version=26.3.0.115
"""
    metadata = b"""[[mods]]
modId="descrycraft"
version="1.1.11-dev"
[[dependencies.descrycraft]]
modId="minecraft"
versionRange="[26.3,26.4)"
"""
    jar = pack({**LANG, 'META-INF/neoforge.mods.toml': metadata})
    resources = {NAME + '/src/main/resources/' + k: v for k, v in LANG.items()}
    src = pack({**resources, NAME + '/gradle.properties': properties}, HEAD)
    # The verifier only checks the advertised commit and version. Restoring Git
    # history and compiling from source are separate, full integration checks.
    return {
        NAME + '.jar': jar,
        NAME + '-source.zip': src,
        NAME + '.patch': b'+mod_version=1.1.11-dev\n',
        NAME + '.bundle': b'# v2 git bundle\n' + HEAD + b' refs/heads/local\n\n',
        'CHECKS.txt': HEAD + b'\n',
    }


def delivery(files, manifest=None):
    if manifest is None:
        manifest = ''.join(hashlib.sha256(v).hexdigest() + '  ' + k + '\n' for k, v in files.items())
    return ZipFile(BytesIO(pack({**files, 'SHA256SUMS': manifest})))


class DeliveryTest(unittest.TestCase):
    def test_matching_and_mixed_downloads(self):
        files = sample()
        with TemporaryDirectory() as folder, delivery(files) as archive:
            copies = {}
            for suffix in ['.jar', '-source.zip', '.patch']:
                path = Path(folder) / ('download' + suffix)
                path.write_bytes(files[NAME + suffix])
                copies[suffix] = path
            verify(archive, copies)
            for suffix, path in copies.items():
                with self.subTest(suffix=suffix):
                    path.write_bytes(b'other version')
                    with self.assertRaisesRegex(ValueError, 'different local file'):
                        verify(archive, copies)
                    path.write_bytes(files[NAME + suffix])

    def test_manifest_membership_and_digest(self):
        files = sample()
        for manifest, message in [('', 'unexpected member'), ('0' * 64 + '  CHECKS.txt\n', 'checksum mismatch')]:
            with self.subTest(message=message), delivery(files, manifest) as archive:
                with self.assertRaisesRegex(ValueError, message):
                    verify(archive, {})

    def test_manifest_alone_cannot_hide_mixed_versions(self):
        files = sample()
        for key, old, new, reason in [
            ('CHECKS.txt', HEAD, b'2' * 40, 'bundle commit'),
            (NAME + '-source.zip', HEAD, b'2' * 40, 'source archive commit'),
            (NAME + '.patch', b'11-dev', b'10-dev', 'version missing'),
        ]:
            wrong = {**files, key: files[key].replace(old, new)}
            with self.subTest(member=key), delivery(wrong) as archive:
                with self.assertRaisesRegex(ValueError, reason):
                    verify(archive, {})

    def test_metadata_and_resource_checks(self):
        files = sample()
        with ZipFile(BytesIO(files[NAME + '.jar'])) as jar:
            original = {k: jar.read(k) for k in jar.namelist()}
        for name, old, new, reason in [
            ('META-INF/neoforge.mods.toml', b'11-dev', b'10-dev', 'JAR version'),
            ('META-INF/neoforge.mods.toml', b'26.4', b'26.5', 'Minecraft range'),
            ('assets/descrycraft/lang/zh_cn.json', b'{}', b'{"new":"text"}', 'language mismatch'),
        ]:
            jar = pack({**original, name: original[name].replace(old, new)})
            with self.subTest(reason=reason), delivery({**files, NAME + '.jar': jar}) as archive:
                with self.assertRaisesRegex(ValueError, reason):
                    verify(archive, {})


if __name__ == '__main__':
    unittest.main()
