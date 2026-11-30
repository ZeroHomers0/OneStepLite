"""Select the modern hook backend while preserving the shared host source files."""

import argparse
import re
from pathlib import Path


BACKEND = {
    'XC_MethodHook': 'HookCallback',
    'XposedBridge': 'ModernHooks',
    'XposedHelpers': 'HostReflection',
}
IMPORT = re.compile(r'^import de\.robv\.android\.xposed\.(\w+);\n', re.MULTILINE)
TOKENS = re.compile(r'\b(' + '|'.join(BACKEND) + r')\b')


def sync(root, files):
    root.mkdir(parents=True, exist_ok=True)
    for path in root.rglob('*'):
        if path.is_file() and path.relative_to(root) not in files:
            path.unlink()
    for relative, data in files.items():
        target = root / relative
        target.parent.mkdir(parents=True, exist_ok=True)
        if not target.is_file() or target.read_bytes() != data:
            target.write_bytes(data)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('main', type=Path)
    parser.add_argument('output', type=Path)
    args = parser.parse_args()
    sources = args.main / 'java'
    files = {}
    for source in sources.rglob('*.java'):
        if source.name == 'LegacyEntry.java':
            continue
        java = source.read_text(encoding='utf-8-sig')
        java = IMPORT.sub(lambda match: '' if match[1] in BACKEND else match[0], java)
        java = TOKENS.sub(lambda match: BACKEND[match[0]], java)
        if 'de.robv.android.xposed' in java:
            raise SystemExit(f'Unmapped legacy API in {source}')
        files[Path('java') / source.relative_to(sources)] = java.encode()
    assets = args.main / 'assets'
    for source in assets.rglob('*'):
        if source.is_file() and source.name not in {'xposed_init', 'native_init'}:
            files[Path('assets') / source.relative_to(assets)] = source.read_bytes()
    manifest = (args.main / 'AndroidManifest.xml').read_text(encoding='utf-8')
    manifest = re.sub(r'^\s*<meta-data android:name="xposed[^"]+"[^\n]+\n', '\n',
                      manifest, flags=re.MULTILINE)
    manifest = manifest.replace('android:label="OneStepLite">', 'android:label="OneStepLite" '
                                'android:description="@string/module_description">', 1)
    files[Path('AndroidManifest.xml')] = manifest.encode()
    sync(args.output, files)


if __name__ == '__main__':
    main()
