// Helpers for the GitHub release workflow (.github/workflows/release.yml).
//   node tools/release-mod.mjs bundle <jar>
//       put the freshly built countdown mod in app/server-mods (the launcher's offline fallback)
//       and refresh app/assets/submitted-file.json, which tests/bundled-mod.test.cjs checks
//   node tools/release-mod.mjs manifest <jar> <owner/repo> <tag> <out.json>
//       write countdown-mod.json: the release JAR the launcher downloads and its SHA-256
import fs from 'node:fs';
import path from 'node:path';
import {createRequire} from 'node:module';
import {fileURLToPath} from 'node:url';

const require = createRequire(import.meta.url);
const launcher = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const {inspectJar} = require(path.join(launcher, 'app', 'backend', 'jar.cjs'));
const {releaseManifest} = require(path.join(launcher, 'app', 'backend', 'engine.cjs'));
const AdmZip = require(path.join(launcher, 'app', 'node_modules', 'adm-zip'));
const MOD_ID = 'newyearcountdown';

function countdownJar(file) {
  const info = inspectJar(file);
  if (info.id !== MOD_ID) throw new Error(`${file} is not the countdown mod (id ${info.id})`);
  if (!/^[\w.-]+\.jar$/.test(info.fileName)) throw new Error(`Unexpected JAR name: ${info.fileName}`);
  return info;
}

function bundle(file) {
  const info = countdownJar(file);
  const mods = path.join(launcher, 'app', 'server-mods');
  for (const name of fs.readdirSync(mods).filter(n => /\.jar$/i.test(n))) {
    if (inspectJar(path.join(mods, name)).id === MOD_ID) fs.rmSync(path.join(mods, name));
  }
  fs.copyFileSync(file, path.join(mods, info.fileName));
  const zip = new AdmZip(file);
  const meta = JSON.parse(zip.readAsText('fabric.mod.json'));
  const metadataFile = path.join(launcher, 'app', 'assets', 'submitted-file.json');
  const metadata = JSON.parse(fs.readFileSync(metadataFile, 'utf8'));
  metadata.mod = {
    name: info.fileName, version: info.version, size: info.size, sha256: info.sha256,
    minecraft: String(meta.depends?.minecraft || '').replace(/^[~^= ]+/, ''),
    java: Number(String(meta.depends?.java || '').match(/\d+/)?.[0] || 0),
    classCount: zip.getEntries().filter(e => e.entryName.endsWith('.class')).length,
    bundledAsSubmitted: true,
  };
  fs.writeFileSync(metadataFile, JSON.stringify(metadata, null, 4) + '\n');
  console.log(`Bundled ${info.fileName} (${info.version}, sha256 ${info.sha256})`);
}

function manifest(file, repo, tag, out) {
  const info = countdownJar(file);
  const m = {
    schema: 1, id: info.id, version: info.version, fileName: info.fileName, size: info.size, sha256: info.sha256, tag,
    url: `https://github.com/${repo}/releases/download/${tag}/${info.fileName}`,
    commit: process.env.GITHUB_SHA || '', builtAt: new Date().toISOString(),
  };
  releaseManifest(m, repo);   // the launcher would reject anything else
  fs.writeFileSync(out, JSON.stringify(m, null, 2) + '\n');
  console.log(`Wrote ${out}: ${info.fileName} ${info.version} ${tag}`);
}

const [command, ...args] = process.argv.slice(2);
if (command === 'bundle' && args.length === 1) bundle(path.resolve(args[0]));
else if (command === 'manifest' && args.length === 4) manifest(path.resolve(args[0]), args[1], args[2], path.resolve(args[3]));
else {
  console.error('usage: release-mod.mjs bundle <jar> | manifest <jar> <owner/repo> <tag> <out.json>');
  process.exit(2);
}
