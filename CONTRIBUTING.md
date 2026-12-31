# Contributing to Terramax

Bug reports, fixes, features and documentation are welcome.

Everyone taking part is expected to follow the
[code of conduct](https://github.com/verycareful/.github/blob/main/CODE_OF_CONDUCT.md).

## Licence

Terramax is licensed under AGPL-3.0-only with an
[additional permission for Minecraft](LICENSE_EXCEPTION.txt), and contributions are
accepted under the same terms. By opening a pull request you agree to that, and you
confirm that you have the right to submit the change. You keep the copyright on what you
wrote.

Code copied from another project has to come under a compatible licence, and the pull
request has to say where it came from.

Every source file that can hold a comment starts with these two lines, in its own
comment syntax. CI checks them:

```
// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)
```

The year is the year the file is written, and it stays the same when the file is edited
later. If you want credit for a file you wrote, add your own copyright line beneath
these two.

## Reporting a bug

Open an issue with the **Bug report** form. It asks for the versions of Terramax,
Minecraft and Fabric, and for the **seed** and **coordinates**: the same seed and
version give the same ground, so with those I can go and look at the place.

One problem per issue. Write the title as the symptom and where it shows, for example
`River stands above its banks beside a lake`.

Do not open a public issue for a security problem. The repository's **Security** tab
says how to report one privately.

Bugs get one severity label:

- `severity:critical`: a world is lost or damaged, or the game crashes or hangs in normal play.
- `severity:high`: a main feature does not work and there is no reasonable workaround.
- `severity:medium`: a clear failure with a workaround, or terrain that is plainly wrong in one place.
- `severity:low`: cosmetic or minor.

## Requesting a feature

Open an issue with the **Feature request** form. Start from the problem: what is
missing or looks wrong. A proposed design is optional.

## Sending a change

1. Fork the repository and branch from `main`. Name the branch for the change:
   `fix/lake-rim`, `feat/salt-flats`.
2. A bug fix can go straight to a pull request. For a feature, or anything that changes
   the terrain, open an issue first, so that the design is agreed before you do the work.
3. Run the checks:

   ```
   ./gradlew build
   scripts/check-headers.sh
   scripts/check-jars.sh
   ```

   The terrain has no test suite, so look at the change in the game
   (`./gradlew :mod-26.3:runClient`) and say in the pull request which seed and coordinates
   you looked at. The build does test the taller worlds of the 1.12.2 mod.
4. Open the pull request. Say what changed and why, and link the issue.

Leave version numbers and `CHANGELOG.md` alone: I update them at the release.

Commit messages follow [Conventional Commits](https://www.conventionalcommits.org/),
for example `fix(core): keep lakes below their rim`.

### Where code goes

- `core/` holds all the terrain maths and never imports Minecraft.
- `mod-26.3/` is the Fabric mod for Minecraft 26.3. It hands questions about terrain to
  `core/`.
- `mod-1.12.2/` is the Forge mod for Minecraft 1.12.2. It is being built up and is not in a
  release yet.
- `sim/` is a desktop viewer for the terrain, built on `core/`.
- Files under `mod-26.3/src/main/generated` come from `./gradlew runDatagen`. Change the
  generator, not the files.

## AI tools

AI-assisted contributions are welcome on the terms in my
[general guidelines](https://github.com/verycareful/.github/blob/main/CONTRIBUTING.md#ai-tools):
a person is the author, answers for the change and makes the design decisions.
