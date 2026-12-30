#!/bin/bash
# Sets up Rooster on this computer, or updates it. Run it as yourself, not with sudo.
# Remove it again with: bash ~/.local/share/rooster/setup.sh --remove
main() {
set -uo pipefail; MAIN='@MAIN@'; case "$MAIN" in https://*) ;; *) MAIN='';; esac
SRC=https://github.com/TurboNZL/rooster/archive/refs/heads/main.tar.gz; A="$HOME/.local/share/rooster"; ST="$HOME/.local/state/rooster"; U="$HOME/.config/systemd/user"
die() { echo; echo "Stopped: $1"; exit 1; }; ask() { local a; read -rp "$1" a < /dev/tty || die "run this in a terminal window, so it can ask you questions."; echo "$a"; }; yes() { [[ "$(ask "$1 [y/N] ")" =~ ^[Yy] ]]; }
[ "$(uname -s)" = Linux ] || die "this only works on Linux for now (on Windows, use WSL)."; [ "$(id -u)" != 0 ] || die "run this as yourself, without sudo."
systemctl --user show-environment >/dev/null 2>&1 || die "this needs systemd. On WSL, turn systemd on in /etc/wsl.conf first."
if [ "${1:-}" = --remove ]; then tailscale serve --https=8444 off 2>/dev/null; systemctl --user disable --now rooster rooster-term 2>/dev/null; rm -f "$U/rooster.service" "$U/rooster-term.service"; systemctl --user daemon-reload; echo "Rooster is off on this computer. Your chats are untouched. Its settings are still in $A and $ST."; echo "If this computer is in another roost's list, right-click it there to take it off."; exit 0; fi
command -v curl >/dev/null || die "curl is missing."
get() { local t; t=$(mktemp -d); if [ -n "$MAIN" ]; then curl -fsS -m 60 "$MAIN/setup.tar" | tar xf - -C "$t" --no-same-owner; else curl -fsSL -m 120 "$SRC" | tar xzf - -C "$t" --no-same-owner --strip-components=2 --wildcards '*/server/*'; fi && [ -s "$t/server.mjs" ] && [ -s "$t/stats.mjs" ] && mkdir -p "$A" && cp -r "$t/." "$A/" && chmod 755 "$A/attach" || die "the download failed."; rm -r "$t"; }
if [ -s "$A/config.json" ] && [ -f "$U/rooster.service" ]; then
  yes "Rooster is already set up here. Update it? Open chats keep running." || die "nothing was changed."
  [ -n "$MAIN" ] || MAIN=$(sed -n 's/.*"main": "\(.*\)".*/\1/p' "$A/config.json"); get; systemctl --user restart rooster && echo "Updated." || die "it didn't restart. See: journalctl --user -u rooster -n 20"; exit 0; fi
CL=$(command -v claude || true); [ -n "$CL" ] || die "install Claude Code and sign in first: https://claude.com/claude-code"
[ -s "$HOME/.claude.json" ] || die "sign in to Claude Code first, by running: claude"
command -v tailscale >/dev/null || die "install Tailscale and sign in first: https://tailscale.com/download"
DNS=$(tailscale status --json 2>/dev/null | sed -n '/"Self"/,/}/s/.*"DNSName": "\(.*\)\.",*/\1/p' | head -1); [ -n "$DNS" ] || die "Tailscale isn't connected. Run: sudo tailscale up"
URL="https://$DNS:8444"; [ "$URL" != "$MAIN" ] || die "this is the main roost already."
[ -z "$MAIN" ] || curl -fsS -m 15 "$MAIN/api/state" -o /dev/null || die "can't reach $MAIN. Check that Tailscale here uses the same account."
USED=$(tailscale serve status 2>/dev/null | grep -A3 ":8444" | grep proxy || true); case "$USED" in ''|*127.0.0.1:7680*) ;; *) die "Tailscale already uses port 8444 on this computer for something else.";; esac
need=(); command -v tmux >/dev/null || need+=(tmux); [ -x /usr/bin/ttyd ] || need+=(ttyd); command -v node >/dev/null || need+=(nodejs)
OP=$(tailscale debug prefs 2>/dev/null | sed -n 's/.*"OperatorUser": "\(.*\)".*/\1/p')
echo; echo "This will share Claude Code on this computer with your other devices, as $URL"; echo
echo "  - Only devices signed in to your Tailscale account can open it."; echo "  - They can read and control your chats, use a terminal as you, and change files in $HOME."
[ ${#need[@]} = 0 ] || echo "  - It installs: ${need[*]} (asks for your password)"; [ "$OP" = "$USER" ] || echo "  - It lets your user manage Tailscale without a password (asks for your password)"
echo "  - It runs in the background while you're logged in, and also when you aren't if you agree below."; echo
yes "Go ahead?" || die "nothing was changed."
NAME=$(ask "Name for this roost (device) [$(hostname -s)]: "); NAME=${NAME:-$(hostname -s)}; TWO=; [ -n "$MAIN" ] || ! yes "Do you have a second Claude account you'll also use on this computer?" || TWO=1
if [ ${#need[@]} != 0 ]; then had=1; [ -x /usr/bin/ttyd ] || had=0
  if command -v apt-get >/dev/null; then sudo apt-get install -y "${need[@]}"; elif command -v dnf >/dev/null; then sudo dnf install -y "${need[@]}"; elif command -v pacman >/dev/null; then sudo pacman -S --needed --noconfirm "${need[@]}"; else die "install these yourself, then run this again: ${need[*]}"; fi || die "couldn't install ${need[*]}."
  # some systems start an open login terminal along with ttyd; it isn't needed
  [ $had = 1 ] || sudo systemctl disable --now ttyd >/dev/null 2>&1; fi
[ -x /usr/bin/ttyd ] && [ -x /usr/bin/tmux ] || die "tmux and ttyd need to be in /usr/bin."
NODE=$(command -v node); [ "$("$NODE" -p 'process.versions.node.split(".").slice(0,2).map((n,i)=>i?n.padStart(3,0):n).join("")')" -ge 20011 ] || die "Node.js 20.11 or newer is needed."
[ "$OP" = "$USER" ] || sudo tailscale set --operator="$USER" || die "couldn't set up Tailscale."
mkdir -p "$ST" "$U"; chmod 700 "$ST"; get
MAIN="$MAIN" URL="$URL" NAME="$NAME" A="$A" ST="$ST" CL="$CL" TWO="$TWO" "$NODE" --input-type=module - <<'N' || die "couldn't write the settings."
import fs from 'node:fs'; import { execFileSync } from 'node:child_process'; const { MAIN, URL: url, NAME, A, ST, CL, TWO, HOME } = process.env, w = (f, o) => fs.writeFileSync(`${A}/${f}`, JSON.stringify(o, null, 1), { mode: 0o600 });
const s = MAIN ? await (await fetch(MAIN + '/api/state')).json() : null, mail = JSON.parse(fs.readFileSync(HOME + '/.claude.json')).oauthAccount?.emailAddress, ts = JSON.parse(execFileSync('tailscale', ['status', '--json'])), owner = ts.User[ts.Self.UserID].LoginName;
const k = s && Object.entries(s.accounts).find(([, v]) => v.email && v.email === mail)?.[0] || 'a', accounts = { [k]: { dir: HOME + '/.claude', json: HOME + '/.claude.json' } }; // the same account gets the same colour on every computer
if (TWO) { const b = HOME + '/.claude-b'; fs.mkdirSync(b, { recursive: true, mode: 0o700 }); accounts.b = { dir: b, json: b + '/.claude.json', env: true } }
w('config.json', { owner, origin: url, ...(MAIN && { main: MAIN }), listen: '127.0.0.1', proxyIp: '127.0.0.1', home: HOME, state: ST, work: HOME, hideDots: true, device: NAME, devices: [...(s ? [{ name: s.device, url: MAIN }] : []), { name: NAME, url }], termSocket: ST + '/term.sock', claude: CL, accounts });
w('settings.json', { statusLine: { type: 'command', command: `'${process.execPath}' '${A}/usage.mjs'` } });
N
E="Environment=TERM=xterm-256color LANG=C.UTF-8 PATH=$(dirname "$CL"):$(dirname "$NODE"):/usr/local/bin:/usr/bin:/bin"
printf '%s\n' '[Unit]' 'Description=Rooster, a page for Claude Code on this computer' '[Service]' "$E" "ExecStart=\"$NODE\" \"$A/server.mjs\"" Restart=always RestartSec=3 '# open chats keep running when the page restarts' KillMode=process '[Install]' WantedBy=default.target > "$U/rooster.service"
printf '%s\n' '[Unit]' 'Description=Terminal for Rooster (private socket)' '[Service]' "$E" UMask=0077 "ExecStartPre=/usr/bin/rm -f %h/.local/state/rooster/term.sock" "ExecStart=/usr/bin/ttyd -W -a -i %h/.local/state/rooster/term.sock -b /term -t disableLeaveAlert=true -t fontSize=14 -t 'theme={\"background\":\"#171412\",\"foreground\":\"#eeebe3\"}' \"$A/attach\"" Restart=always RestartSec=3 KillMode=process '[Install]' WantedBy=default.target > "$U/rooster-term.service"
systemctl --user daemon-reload; systemctl --user enable rooster rooster-term >/dev/null 2>&1; systemctl --user restart rooster-term rooster && sleep 2 && systemctl --user is-active --quiet rooster rooster-term || die "it didn't start. See: journalctl --user -u rooster -n 20"
tailscale serve --bg --https=8444 http://127.0.0.1:7680 >/dev/null || { systemctl --user disable --now rooster rooster-term; die "Tailscale couldn't share it. If it mentioned HTTPS, turn that on at https://login.tailscale.com/admin/dns and run this again."; }
[ "$(loginctl show-user "$USER" -p Linger --value 2>/dev/null)" = yes ] || ! yes "Keep it available when nobody is logged in here?" || sudo loginctl enable-linger "$USER"
[ -z "$MAIN" ] || "$NODE" -e 'const [,m,name,url]=process.argv;fetch(m+"/api/device",{method:"POST",headers:{origin:m},body:JSON.stringify({name,url})}).then(async r=>{if(!r.ok)throw Error((await r.json()).error)}).catch(e=>{console.log("Could not add it to the list: "+e.message);process.exit(1)})' "$MAIN" "$NAME" "$URL" || die "the page works at $URL, but it isn't in the list."
echo; echo "Done. Open this on any of your devices: ${MAIN:-$URL}"
}
main "$@"
