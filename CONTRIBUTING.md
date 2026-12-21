# Contributing to DreadAC

Thanks for your interest in DreadAC. Bug reports, fixes and new checks are welcome.

## Report a bug

Open an issue and include:

- The Minecraft version and server software (Paper, Purpur, Spigot or Bukkit).
- The DreadAC version. Run `/dread version` and paste the output.
- Steps that show the problem.
- Any errors from the server console.

## Suggest a check

Open an issue first. Say what cheat the check should find and how it can detect it. Wait for a reply before you write the code.

## Set up the code

DreadAC is in the `Plugin/` folder. You only need a JDK (version 8 or newer) and `bash`.

```bash
cd Plugin
bash build.sh
```

The script downloads the API jars and creates `Plugin/build/DreadAC-1.0.0.jar`.

Put the jar in the `plugins` folder of a test server and start the server.

## Code rules

DreadAC runs on **1.8.x to 26.4.1** from one jar. Keep these rules when you change the code:

- **Use the 1.8.8 API for main code.** Compile main classes against `spigot-api-1.8.8.jar` only.
- **Call newer API methods by reflection.** Put the call in `compat/Compat.java`. Look at `ping` or `clientBrand` for an example.
- **Put new events in a separate listener.** If an event or class exists only on newer versions, add a listener in `checks/modern/`. Register it with `registerOptional` in `DreadAC.java` and give it the minimum version.
- **Keep file and folder names.** The build script finds sources by path.
- **Do not add libraries.** Use the JDK and the Bukkit API.
- **Keep text messages short and plain.** Use the same color code style as the other messages: `&8`, `&c`, `&f`, `&7`.
- **Test on old and new versions.** Test a 1.8.x server and a newer server, for example Paper 1.21.x or 26.x.

## Add a check

1. Add the check in `checks/Checks.java`. Use the right group: `c` for Combat, `m` for Movement, `w` for World, `p` for Player, `x` for Misc.
2. Add a default value for `min-violations` in `CheckTrigger.defaultMin`. Add default punishments in `Checks.defaultPunishments` if you need them.
3. Add the detector to the listener for the group: `CombatCheck`, `MovementCheck`, `WorldCheck`, `PlayerCheck` or `MiscCheck`.
4. Call `flag(player, "<check-id>", "<detail>")` when the check finds a cheat.
5. Add tuning values to `CheckDefaults`. `Checks.syncConfig` adds them to `config.yml` on first start.
6. Test that the check does not flag normal play, high ping or normal game mechanics.

## Pull requests

- One pull request for one fix or one feature.
- Say what the change does and why. Link the issue if there is one.
- Tell us what you tested: server software and Minecraft version.
- Keep your change small. Do not change formatting or rename code that is not part of your fix.
- Do not commit build output, jar files or `lib/` jars.

## Commits and branches

- Use short commit messages in the present tense, for example `Add reach ping buffer` or `Fix velocity check on 1.8`.
- Keep `master` working.

## License

When you contribute, your code is released under the same license as DreadAC: GPL-3.0-or-later.
