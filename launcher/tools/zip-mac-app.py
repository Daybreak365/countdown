"""Zips a macOS .app bundle the way `ditto -c -k --keepParent` would, from Linux (WSL).

Unix permissions and symlinks are stored in each entry's external attributes, which
Archive Utility and ditto restore, so the framework links and executable bits survive.
Usage: python3 zip-mac-app.py <output.zip> <path/to/Name.app> [extra files placed beside the app...]
"""
import os
import stat
import sys
import time
import zipfile


def add(archive, path, name):
    st = os.lstat(path)
    info = zipfile.ZipInfo(name, time.localtime(st.st_mtime)[:6])
    info.create_system = 3  # Unix
    if stat.S_ISLNK(st.st_mode):
        info.external_attr = (stat.S_IFLNK | 0o755) << 16
        archive.writestr(info, os.readlink(path), zipfile.ZIP_STORED)
    elif stat.S_ISDIR(st.st_mode):
        info.filename = name.rstrip('/') + '/'
        info.external_attr = ((stat.S_IFDIR | 0o755) << 16) | 0x10
        archive.writestr(info, b'', zipfile.ZIP_STORED)
    else:
        mode = 0o755 if st.st_mode & 0o100 else 0o644
        info.external_attr = (stat.S_IFREG | mode) << 16
        info.compress_type = zipfile.ZIP_DEFLATED
        with open(path, 'rb') as source, archive.open(info, 'w', force_zip64=True) as target:
            while chunk := source.read(1 << 20):
                target.write(chunk)


def main(output, app, *extras):
    app = os.path.abspath(app).rstrip('/')
    base = os.path.dirname(app)
    temporary = output + '.partial'
    with zipfile.ZipFile(temporary, 'w', compresslevel=9) as archive:
        add(archive, app, os.path.basename(app))
        for root, dirs, files in os.walk(app):
            for name in sorted(dirs) + sorted(files):
                path = os.path.join(root, name)
                add(archive, path, os.path.relpath(path, base))
        for extra in extras:
            add(archive, extra, os.path.basename(extra))
    os.replace(temporary, output)


if __name__ == '__main__':
    main(*sys.argv[1:])
