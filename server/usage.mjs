// Status line: save this account's usage for the page, then show the person's own status line, if they have one.
import fs from 'node:fs'; import os from 'node:os'; import path from 'node:path'; import { spawnSync } from 'node:child_process';
const HOME = os.homedir(), input = fs.readFileSync(0, 'utf8'), dir = process.env.CLAUDE_CONFIG_DIR || HOME + '/.claude';
try { const cfg = JSON.parse(fs.readFileSync(process.env.ROOSTER_CONFIG || import.meta.dirname + '/config.json', 'utf8')), acc = cfg.accounts || { a: { dir: HOME + '/.claude' } }, k = Object.keys(acc).find(k => path.resolve(acc[k].dir) === path.resolve(dir)), d = JSON.parse(input);
  if (k && d.rate_limits) { const f = `${cfg.state || HOME + '/.local/state/rooster'}/usage-${k}.json`; let was = {}; try { was = JSON.parse(fs.readFileSync(f, 'utf8')).rate_limits } catch {}
    const out = { ...was }; let news = false; // idle chats repeat old numbers: within one window usage only goes up, and an older window never replaces a newer one
    for (const [n, w] of Object.entries(d.rate_limits)) { const o = was[n]; if (!o || !w || (w.resets_at || 0) > (o.resets_at || 0) + 60 || (Math.abs((w.resets_at || 0) - (o.resets_at || 0)) <= 60 && w.used_percentage >= o.used_percentage)) { out[n] = w; news = true } }
    if (news) { fs.writeFileSync(f + process.pid, JSON.stringify({ at: Date.now(), rate_limits: out })); fs.renameSync(f + process.pid, f) } } } catch {}
let cmd; try { cmd = JSON.parse(fs.readFileSync(dir + '/settings.json', 'utf8')).statusLine?.command } catch {}
if (cmd) process.stdout.write(spawnSync('/bin/sh', ['-c', cmd], { input, encoding: 'utf8' }).stdout || '');
