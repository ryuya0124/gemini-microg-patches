#!/usr/bin/env bash
set -euo pipefail

[[ "$(uname -s)" == Darwin ]] || { printf 'Run this on macOS.\n' >&2; exit 1; }
root="$(cd "$(dirname "$0")/.." && pwd -P)"
label=net.ryuya-dev.gemini-patch.apk-update-watch
domain="gui/$(id -u)"
plist="$HOME/Library/LaunchAgents/$label.plist"
state="$root/local/apk-updates"
/bin/launchctl print "$domain" >/dev/null
mkdir -p "$(dirname "$plist")" "$state"

node --input-type=module - "$root" "$state" "$label" "$plist" <<'JS'
import { writeFileSync, renameSync } from 'node:fs';
const [root, state, label, plist] = process.argv.slice(2);
const xml = value => '<string>' + value.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;') + '</string>';
const staging = plist + '.' + process.pid;
writeFileSync(staging, `<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>Label</key>${xml(label)}
  <key>ProgramArguments</key>
  <array>
    ${xml(process.execPath)}
    ${xml(root + '/scripts/watch-apk-updates.mjs')}
    ${xml('--notify')}
  </array>
  <key>StartCalendarInterval</key>
  <dict><key>Hour</key><integer>9</integer><key>Minute</key><integer>20</integer></dict>
  <key>RunAtLoad</key><true/>
  <key>StandardOutPath</key>${xml(state + '/watch.log')}
  <key>StandardErrorPath</key>${xml(state + '/watch-error.log')}
</dict>
</plist>
`, { mode: 0o600 });
renameSync(staging, plist);
JS

/usr/bin/plutil -lint "$plist"
if /bin/launchctl print "$domain/$label" >/dev/null 2>&1; then
  /bin/launchctl bootout "$domain/$label"
fi
/bin/launchctl bootstrap "$domain" "$plist"
printf 'Daily APK update check installed (09:20 local time). Logs: %s\n' "$state"
