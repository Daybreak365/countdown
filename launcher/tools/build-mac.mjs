// Builds the macOS launcher: one ZIP for Apple silicon and one for Intel Macs.
// A .app bundle needs Unix permissions and symlinks, which NTFS cannot hold, so on Windows
// this script fetches the pinned PortableMC builds and then reruns itself inside WSL.
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import crypto from 'node:crypto';
import {spawnSync} from 'node:child_process';
import {fileURLToPath} from 'node:url';
import {ensurePortableMC, TARGETS} from './fetch-portablemc.mjs';

const electronVersion = '44.5.1';
const appName = '2027 Countdown';
const launcher = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const outputDir = path.join(launcher, 'mac-build');
const ARCHES = [{arch: 'arm64', target: 'macos-arm64', zip: '2027-Launcher-mac-AppleSilicon.zip'},
  {arch: 'x64', target: 'macos-x64', zip: '2027-Launcher-mac-Intel.zip'}];
const run = (command, args, options = {}) => {
  const result = spawnSync(command, args, {stdio: 'inherit', ...options});
  if (result.error) throw result.error;
  if (result.status !== 0) throw new Error(`${command} ${args[0] || ''} failed (exit ${result.status})`);
};
process.chdir(launcher);

if (process.platform === 'win32') {
  for (const {target} of ARCHES) await ensurePortableMC(target);
  const wsl = spawnSync('wsl.exe', ['-e', 'wslpath', '-a', launcher.replaceAll('\\', '/')], {encoding: 'utf8'});
  if (wsl.error || wsl.status !== 0) throw new Error('The macOS build runs in WSL. Install WSL with Ubuntu (wsl --install) and try again.');
  const wslLauncher = wsl.stdout.trim();
  const node = spawnSync('wsl.exe', ['-e', 'node', '-p', 'process.versions.node'], {encoding: 'utf8'});
  const [major, minor] = (node.stdout || '').trim().split('.').map(Number);
  if (node.status !== 0 || major < 22 || (major === 22 && minor < 12)) throw new Error('Node.js 22.12 or newer is required inside WSL (for example: sudo apt install nodejs, or nvm).');
  for (const tool of ['python3']) {
    if (spawnSync('wsl.exe', ['-e', 'sh', '-c', `command -v ${tool}`]).status !== 0) throw new Error(`${tool} is required inside WSL.`);
  }
  run('wsl.exe', ['--cd', wslLauncher, '-e', 'node', 'tools/build-mac.mjs']);
  process.exit(0);
}

// Linux (WSL) or macOS from here on.
const sha = file => crypto.createHash('sha256').update(fs.readFileSync(file)).digest('hex');
for (const {target} of ARCHES) await ensurePortableMC(target);
const work = fs.mkdtempSync(path.join(os.tmpdir(), 'countdown-mac-'));
try {
  // Stage the app on a Unix file system with plain permissions; /mnt/<drive> reports every file as 0777.
  const stage = path.join(work, 'app');
  const skip = new Set(Object.keys(TARGETS).map(t => path.join(launcher, 'app', 'vendor', 'portablemc', t)));
  fs.cpSync(path.join(launcher, 'app'), stage, {recursive: true, dereference: true,
    filter: source => !skip.has(source) || ARCHES.some(a => source.endsWith(path.sep + a.target))});
  (function normalize(dir) {
    fs.chmodSync(dir, 0o755);
    for (const entry of fs.readdirSync(dir, {withFileTypes: true})) {
      const p = path.join(dir, entry.name);
      if (entry.isDirectory()) normalize(p); else fs.chmodSync(p, 0o644);
    }
  })(stage);
  for (const {target} of ARCHES) fs.chmodSync(path.join(stage, 'vendor', 'portablemc', target, 'portablemc'), 0o755);
  // The icon and the instructions also come from /mnt/<drive>; give the copies in the package plain modes.
  const plain = (source, name) => { const p = path.join(work, name); fs.copyFileSync(source, p); fs.chmodSync(p, 0o644); return p; };
  const icon = plain(path.join(launcher, 'app', 'assets', 'launcher-icon.icns'), 'launcher-icon.icns');
  const guide = plain(path.join(launcher, '사용방법-Mac.txt'), '사용방법-Mac.txt');

  const {packager} = await import('@electron/packager');
  const cacheRoot = path.join(launcher, 'tools', 'electron-cache');
  const version = JSON.parse(fs.readFileSync(path.join(stage, 'package.json'), 'utf8')).version;
  fs.mkdirSync(outputDir, {recursive: true});
  for (const {arch, target, zip} of ARCHES) {
    const zipName = `electron-v${electronVersion}-darwin-${arch}.zip`;
    const cacheDirs = fs.existsSync(cacheRoot)
      ? [cacheRoot, ...fs.readdirSync(cacheRoot, {withFileTypes: true}).filter(e => e.isDirectory()).map(e => path.join(cacheRoot, e.name))] : [];
    const others = ARCHES.filter(a => a.arch !== arch).map(a => a.target).join('|');
    const [output] = await packager({dir: stage, out: path.join(work, 'out'), name: appName, platform: 'darwin', arch,
      electronVersion, electronZipDir: cacheDirs.find(dir => fs.existsSync(path.join(dir, zipName))), download: {cacheRoot},
      overwrite: true, prune: true, asar: {unpackDir: `vendor/portablemc/${target}`},
      ignore: [new RegExp(`^/vendor/portablemc/(${others})(/|$)`), /^\/assets\/launcher-icon\.ico$/],
      icon,
      appBundleId: 'dev.countdown.launcher2027', appCategoryType: 'public.app-category.games',
      appVersion: version, buildVersion: version, darwinDarkModeSupport: true,
      appCopyright: 'Custom launcher © Countdown Project 2026. Electron © OpenJS Foundation.'});
    const app = path.join(output, `${appName}.app`);
    const binary = path.join(app, 'Contents', 'Resources', 'app.asar.unpacked', 'vendor', 'portablemc', target, 'portablemc');
    if (!fs.existsSync(path.join(app, 'Contents', 'Resources', 'app.asar'))) throw new Error(`${arch}: app.asar is missing`);
    if (sha(binary) !== TARGETS[target].binarySha256 || !(fs.statSync(binary).mode & 0o100)) throw new Error(`${arch}: bundled PortableMC is not the verified executable`);
    const destination = path.join(outputDir, zip);
    run('python3', [path.join(launcher, 'tools', 'zip-mac-app.py'), destination, app, guide]);
    console.log(`macOS ${arch} package: ${destination}`);
  }
} finally {
  fs.rmSync(work, {recursive: true, force: true});
}
