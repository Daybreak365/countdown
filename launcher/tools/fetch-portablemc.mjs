import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import zlib from 'node:zlib';
import {createRequire} from 'node:module';

const require = createRequire(path.resolve('app/package.json'));
const AdmZip = require('adm-zip');
const version = '5.0.5';
const release = `https://github.com/theorzr/portablemc/releases/download/v${version}`;
// Official, unmodified release archives. Each archive and the executable inside it are pinned.
export const TARGETS = {
  'windows-x64': {archive: `portablemc-${version}-windows-x86_64-msvc.zip`, binary: 'portablemc.exe',
    archiveSha256: 'c1ad577e9441040e65a55b521c6ab0fc4c32ec0c6f114d169ae6eee7d3d9fda6',
    binarySha256: '1af06cedeaa17432047e76c04b73b9af4e3161c90a8b91324aeb3ad288604f41',
    runtime: {name: 'vcruntime140.dll', sha256: 'd1f4225df2cd877dbf130d5668a021dce3f94118455ff5ec952061c30afc9ce7',
      source: 'https://aka.ms/vc14/vc_redist.x64.exe', packageSha256: '843068991daaa1f73ad9f6239bce4d0f6a07a51f18c37ea2a867e9beca71295c', packageVersion: '14.51.36247.0'}},
  'macos-arm64': {archive: `portablemc-${version}-macos-aarch64.tar.gz`, binary: 'portablemc',
    archiveSha256: '339102c5f72bb5463c707d08c35c808280bbf4aa0eca0684dcdfb482bc545cf7',
    binarySha256: '62b01f25645ad299ea21e52de703d308bc6d4342f96b45e6910705771534bbae'},
  'macos-x64': {archive: `portablemc-${version}-macos-x86_64.tar.gz`, binary: 'portablemc',
    archiveSha256: '6fcd13eb64a05e3af31bd6ca6cda95c7ebf55ad760297d7d710ff713ad46ac4b',
    binarySha256: '065c01dc7b5a3166febbe9dc9a4893a0db981a2cc0aabfdf2da665c5d55101a2'}
};
const sha = b => crypto.createHash('sha256').update(b).digest('hex');

// Reads one regular file out of a gzip-compressed ustar archive.
function tarEntry(archive, name) {
  const tar = zlib.gunzipSync(archive);
  const found = [];
  for (let offset = 0; offset + 512 <= tar.length;) {
    const header = tar.subarray(offset, offset + 512);
    if (header.every(b => b === 0)) break;
    const field = (start, length) => header.subarray(start, start + length).toString('utf8').replace(/\0.*$/s, '');
    const prefix = field(345, 155), entry = (prefix ? prefix + '/' : '') + field(0, 100);
    const size = parseInt(field(124, 12).trim() || '0', 8), type = field(156, 1) || '0';
    if (!Number.isFinite(size) || size < 0) throw new Error('Unexpected PortableMC archive contents');
    if (type === '0' && path.posix.basename(entry) === name) found.push(tar.subarray(offset + 512, offset + 512 + size));
    offset += 512 + Math.ceil(size / 512) * 512;
  }
  if (found.length !== 1) throw new Error('Unexpected PortableMC archive contents');
  return Buffer.from(found[0]);
}

export async function ensurePortableMC(target) {
  const t = TARGETS[target];
  if (!t) throw new Error(`Unknown PortableMC target: ${target}`);
  const destination = path.resolve('app/vendor/portablemc', target);
  const binary = path.join(destination, t.binary);
  if (!fs.existsSync(binary) || sha(fs.readFileSync(binary)) !== t.binarySha256) {
    const source = `${release}/${t.archive}`;
    const response = await fetch(source, {signal: AbortSignal.timeout(90000)});
    if (!response.ok) throw new Error(`PortableMC download failed: ${response.status}`);
    const archive = Buffer.from(await response.arrayBuffer());
    if (sha(archive) !== t.archiveSha256) throw new Error('PortableMC archive checksum mismatch');
    let contents;
    if (t.archive.endsWith('.zip')) {
      const entries = new AdmZip(archive).getEntries().filter(e => !e.isDirectory && path.posix.basename(e.entryName) === t.binary);
      if (entries.length !== 1) throw new Error('Unexpected PortableMC archive contents');
      contents = entries[0].getData();
    } else contents = tarEntry(archive, t.binary);
    if (sha(contents) !== t.binarySha256) throw new Error('PortableMC executable checksum mismatch');
    fs.mkdirSync(destination, {recursive: true});
    fs.writeFileSync(binary, contents, {mode: 0o755});
  }
  if (t.runtime) {
    const runtimeFile = path.join(destination, t.runtime.name);
    if (!fs.existsSync(runtimeFile) || sha(fs.readFileSync(runtimeFile)) !== t.runtime.sha256) throw new Error('The source package must contain the verified Microsoft runtime DLL');
  }
  const metadata = {version, source: `${release}/${t.archive}`, archiveSha256: t.archiveSha256, binary: t.binary, binarySha256: t.binarySha256};
  if (t.runtime) metadata.runtime = t.runtime;
  fs.writeFileSync(path.join(destination, 'metadata.json'), JSON.stringify(metadata, null, 2) + '\n');
  console.log(`PortableMC ${version} ${target}: official executable verified`);
  return destination;
}
