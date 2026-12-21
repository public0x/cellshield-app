# Contributing to CellShield

Thank you for your interest in improving CellShield.

CellShield is a research prototype. Contributions should preserve the project's conservative detection claims, offline-first design and privacy boundaries.

## Before making changes

1. Read the [README](README.md), [architecture notes](docs/architecture.md) and [release-readiness checklist](docs/release-readiness.md).
2. Check existing issues and pull requests to avoid duplicating work.
3. For substantial changes, open an issue or discussion before starting implementation.
4. Do not introduce remote services, analytics, account requirements or network permissions without an explicit design and privacy review.

## Development workflow

1. Create a focused branch from `master`.
2. Keep changes small and explain the reason for each meaningful change.
3. Add or update tests for behaviour changes, especially detection heuristics and service lifecycle rules.
4. Run the relevant checks before opening a pull request:

   ```bash
   ./gradlew testDebugUnitTest
   ./gradlew assembleDebug
   ```

5. Open a pull request against `master` and describe the change, test evidence, device/Android versions used and any known limitations.

## Detection and research claims

- Do not describe heuristic indicators as proof that a base station is fake.
- Do not present synthetic tests as field validation or measured detection accuracy.
- Include false-positive and false-negative considerations when changing detection logic.
- Use only authorised, controlled environments for cellular-network research.
- Document assumptions, data provenance and limitations.

## Code and privacy expectations

- Request only permissions needed for a clearly documented feature.
- Avoid collecting or storing personally identifying information or device location unless strictly necessary and explicitly reviewed.
- Never commit credentials, signing keys, private datasets or sensitive logs.
- Keep dependencies maintained and explain why new dependencies are required.

By submitting a contribution, you confirm that you have the right to submit the work under the project's applicable terms. This repository currently does not specify an open-source licence; please clarify licensing before proposing redistribution or relicensing.
