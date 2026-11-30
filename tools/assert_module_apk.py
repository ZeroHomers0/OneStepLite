#!/usr/bin/env python3
"""Verify a packaged module APK the way the Xposed loader will read it.

Checks the entry class, the Xposed assets, the licence bundle and, when asked,
the uncompressed ARM64 native library. Accepts either an APK file or a
directory holding exactly one APK, so Gradle can point it at the release
output directory before the signed or unsigned name is known.
"""
import argparse
import re
import sys
import zipfile
from pathlib import Path

ENTRY_CLASS = 'io.github.zerohomers0.onesteplite.LegacyEntry'
MODERN_ENTRY = 'io.github.zerohomers0.onesteplite.ModernEntry'
MODERN_METADATA = 'META-INF/xposed/'
NATIVE_ENTRY = 'libonesteplite_raw.so'
NATIVE_LIBRARY = 'lib/arm64-v8a/libonesteplite_raw.so'
LICENSES = (
    'LICENSE',
    'THIRD_PARTY_NOTICES.md',
    'SOURCE.txt',
    'APACHE-2.0.txt',
    'XposedBridge-NOTICE.txt',
    'libcxx-LICENSE.txt',
    'libcxxabi-LICENSE.txt',
)


def resolve(target):
    path = Path(target)
    if path.is_dir():
        found = sorted(path.glob('*.apk'))
        if len(found) != 1:
            raise SystemExit(f'{path}: expected exactly one APK, found {len(found)}')
        return found[0]
    if not path.is_file():
        raise SystemExit(f'{path}: no such APK')
    return path


def single(archive, name):
    entries = [entry for entry in archive.infolist() if entry.filename == name]
    if len(entries) != 1 or entries[0].file_size == 0:
        raise SystemExit(f'Module APK requires exactly one nonempty {name}')
    return entries[0]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('target', help='APK file, or a directory holding one APK')
    parser.add_argument('--require-native', action='store_true')
    parser.add_argument('--require-compressed-dex', action='store_true')
    parser.add_argument('--modern-xposed', action='store_true')
    options = parser.parse_args()

    apk = resolve(options.target)
    with zipfile.ZipFile(apk) as archive:
        entry_path = MODERN_METADATA + 'java_init.list' if options.modern_xposed else 'assets/xposed_init'
        expected_entry = MODERN_ENTRY if options.modern_xposed else ENTRY_CLASS
        for name in ('AndroidManifest.xml', 'classes.dex', entry_path):
            single(archive, name)

        entry_class = archive.read(entry_path).decode('utf-8').strip()
        if entry_class != expected_entry:
            raise SystemExit(f'Unexpected Xposed entry: {entry_class}')

        dex = single(archive, 'classes.dex')
        dex_entries = [entry for entry in archive.infolist()
                       if re.fullmatch(r'classes(?:[0-9]+)?\.dex', entry.filename)]
        if options.require_compressed_dex and any(
                entry.compress_type != zipfile.ZIP_DEFLATED for entry in dex_entries):
            raise SystemExit('Module release requires deflated dex files.')
        payloads = [archive.read(entry) for entry in dex_entries]
        descriptor = ('L' + expected_entry.replace('.', '/') + ';').encode('ascii')
        if not any(descriptor in payload for payload in payloads):
            raise SystemExit('The Xposed entry descriptor is missing from APK dex files.')
        if options.modern_xposed:
            verify_modern(archive, payloads)

        if options.require_native:
            native_path = MODERN_METADATA + 'native_init.list' if options.modern_xposed else 'assets/native_init'
            for name in (native_path, NATIVE_LIBRARY):
                single(archive, name)
            native_entry = archive.read(native_path).decode('utf-8').strip()
            if native_entry != NATIVE_ENTRY:
                raise SystemExit(f'Unexpected native entry: {native_entry}')
            library = single(archive, NATIVE_LIBRARY)
            if library.compress_type != zipfile.ZIP_STORED:
                raise SystemExit('Native library must be stored uncompressed for APK loading.')
            header = archive.read(NATIVE_LIBRARY)[:20]
            if len(header) != 20 or header[:5] != b'\x7fELF\x02' or int.from_bytes(header[18:20], 'little') != 183:
                raise SystemExit('Native library must be ELF64 ARM64.')

        for notice in LICENSES:
            single(archive, f'assets/onesteplite/licenses/{notice}')

        print(f'apk: {apk}')
        print(f'entryClass: {entry_class}')
        print(f'dexBytes: {dex.file_size}')
        print(f'dexPackedBytes: {dex.compress_size}')
        print('startupPackaging: passed')
        print(f"nativePackaging: {'passed' if options.require_native else 'not requested'}")


def verify_modern(archive, payloads):
    for name in ('module.prop', 'scope.list'):
        single(archive, MODERN_METADATA + name)
    properties = archive.read(MODERN_METADATA + 'module.prop').decode().splitlines()
    if 'targetApiVersion=102' not in properties:
        raise SystemExit('Modern module must target Xposed API 102.')
    if [line for line in properties if line.startswith('staticScope=')] != ['staticScope=true']:
        raise SystemExit('Modern module must declare static Xposed scope.')
    scopes = set(archive.read(MODERN_METADATA + 'scope.list').decode().splitlines())
    if scopes != {'system', 'com.android.systemui', 'com.android.settings',
                  'com.miui.contentcatcher', 'com.miui.contentextension', 'com.miui.home',
                  'com.xiaomi.type'}:
        raise SystemExit('Modern module scope differs from the seven declared packages.')
    if {'assets/xposed_init', 'assets/native_init'} & set(archive.namelist()):
        raise SystemExit('Legacy loader assets leaked into the modern module.')
    if any(b'Lde/robv/android/xposed/' in payload for payload in payloads):
        raise SystemExit('Legacy Xposed API references leaked into the modern module.')


if __name__ == '__main__':
    sys.exit(main())
