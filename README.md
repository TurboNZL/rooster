<img src="desktop/icon.png" width="96" alt="">

# Rooster

Use Claude Code on your Linux computers from any of your devices. Rooster puts all your chats on one private page, with apps for Linux, Windows and Android. Each computer running Claude Code is a **roost**, and one page can show all your roosts.

It runs the normal Claude Code you've already installed and signed in to, and never reads your password or sign-in keys.

## What it does

- **Chats:** see every Claude Code chat on a computer, read it, reply, attach files, or start a new one. A message waiting its turn can be taken back and edited. Sort them into groups, and change the folder a chat works in.
- **Roosts (devices):** switch between them at the top left, without the page reloading.
- **Files and terminal:** browse, edit, upload and download files, or open the chat's own terminal.
- **claude.ai inside:** the apps show claude.ai next to your chats, with a separate sign-in for each account. A browser can't do this, because claude.ai doesn't allow itself to be shown inside other websites.
- **Accounts:** add as many as you have, name them and give each a colour. Rooster never switches accounts for you, and Anthropic's terms still apply to all of them.
- **Moving chats:** send a chat to another account or another computer. It's copied and opened there, then the original stops and its messages are kept.
- **Chat manager:** archive, group, export, import and delete many chats at once. Deleted chats can be restored for 30 days.
- **Usage:** see your limits, what used them, how full each chat's context is, and how the computer is doing, with recommendations worked out on your own computer.
- **Models, effort and slash commands:** pick them under the message box, or type `/`.

The design is Material 3 Expressive, built on [TurboEngine](https://github.com/TurboNZL/turboengine). Rooster isn't a TurboSuite app.

## Set it up

You need Linux (or Windows with WSL), [Claude Code](https://claude.com/claude-code) signed in, and [Tailscale](https://tailscale.com/download) with [HTTPS turned on](https://tailscale.com/kb/1153/enabling-https).

1. On the computer that runs Claude Code, open a terminal and run:

   ```
   curl -fsSL https://raw.githubusercontent.com/TurboNZL/rooster/main/server/setup.sh | bash
   ```

   It says what it will do and asks before changing anything. At the end it gives you an address.
2. Open that address on any device signed in to the same Tailscale account.
3. To add another roost, press **+** at the top left of the page and follow the steps.

An exported chat is a `.tgz` file with one folder per chat. It holds everything Claude read in that chat, so share it with care.

Run the same command again to update. To remove it: `bash ~/.local/share/rooster/setup.sh --remove`

## Get the apps

| | |
| --- | --- |
| Android | [rooster-android.apk](https://github.com/TurboNZL/rooster/releases/latest/download/rooster-android.apk) |
| Debian, Ubuntu and similar | [rooster-linux.deb](https://github.com/TurboNZL/rooster/releases/latest/download/rooster-linux.deb) |
| Other Linux | [rooster-linux.AppImage](https://github.com/TurboNZL/rooster/releases/latest/download/rooster-linux.AppImage) |
| Windows | [rooster-windows.exe](https://github.com/TurboNZL/rooster/releases/latest/download/rooster-windows.exe) |

The app asks for your page's address the first time. It tells you when a new version is out, and updates from **Settings**. The .deb asks for your password to do that, and on Android you open the downloaded file. The AppImage has to be made executable before it opens, and needs FUSE 2 (on Ubuntu: `sudo apt install libfuse2t64`). The Windows app isn't signed, so Windows warns about it. On Android, sign in to claude.ai with an email code, because Google blocks its sign-in inside apps like this one. On an iPhone, open the page in Safari and use Share, then Add to Home Screen.

## Who can reach it

The page is only served through Tailscale, and only to the Tailscale account that set it up. Anyone with that account can control Claude Code, use a terminal as you and change your files on every roost you add, so protect it with two-step sign-in. Don't put the page on the public internet.

Files and chats deleted in the page go to `~/.local/state/rooster/trash` and are removed after 30 days.

## Settings

Settings are in `~/.local/share/rooster/config.json`. Restart with `systemctl --user restart rooster` after changing them.

| Setting | Meaning |
| --- | --- |
| `device` | This roost's name on the page |
| `work` | The folder the Files view starts in, and can't leave |
| `hideDots` | Hide files and folders that start with a dot, and refuse to open them |
| `accounts` | Claude Code settings folders, one per account, each named with one letter. Accounts added on the page are kept in `accounts.json` in the state folder |
| `owner` | The Tailscale sign-in that's allowed in |

## Working on it

`node test/demo.mjs` starts two pretend computers with made-up chats at http://127.0.0.1:7690. In `desktop`, `npm install` and `npm start` run the desktop app. The server has no dependencies. Every push to `main` is tested, built and released, unless it only changes documentation. Versions are year.month.counter, such as `v2026.12.3`, and the counter restarts each month. While a file named `release-hold` is in the repository, nothing is published.

## Licence

[PolyForm Noncommercial 1.0.0](LICENSE): free for any noncommercial use. `base.css` and `expressive.css` come from [TurboEngine](https://github.com/TurboNZL/turboengine), under the same licence. The Roboto font is by Google, under its own open licence.
