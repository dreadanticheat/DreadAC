# Security Policy

## Supported versions

| Version | Supported |
| --- | --- |
| 1.0.x | Yes |
| Older | No |

Always use the latest release.

## Report a security problem

Do **not** open a public issue for a security problem.

Report it in private. Use the **Security** tab on the GitHub repository and select **Report a vulnerability**. This opens a private report that only the maintainers can see.

Please include:

- What the problem is and why it is a risk.
- Steps to reproduce it.
- The DreadAC version. Run `/dread version` and paste the output.
- The server software and Minecraft version (for example Paper 1.21.4 or Purpur 1.8.9).
- Any proof of concept or logs. Remove real player IPs, names and API keys.

## What counts as a security problem

- A way to run code on the server through DreadAC.
- A way for a player to bypass every check, or to remove their own flags or punishments, without the `dreadac.bypass` permission.
- A way for a player without permission to run a DreadAC command or open the GUI.
- Leaking the proxycheck.io API key, player IPs or other private data to players.
- A flaw in the client alert channel (`dreadac:alerts`) that lets a client fake flags to staff.
- A flaw in the download site or release files.

## What is not a security problem

- A check that misses a cheat or flags a normal player. Open a normal issue for this.
- A missing check.
- A problem that only happens with `dreadac.bypass` or OP permissions.
- Version numbers that are newer than 26.4.1 and are not tested yet.

## How we respond

- We reply to the private report within 7 days.
- We tell you if we accept the report and give a rough time for a fix.
- We credit you in the release notes when you ask for it.

## Keep your server safe

- Keep your `api-key` in `plugins/DreadAC/config.yml` private. Do not post your config file.
- Do not share full logs. Flag logs can contain player names and IP addresses.
- Flag alerts are sent only to players with `dreadac.alerts`. Keep that permission to trusted staff.
