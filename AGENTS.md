# Working on Stickler

Read the [product brief](docs/product.md), [glossary](GLOSSARY.md), [architecture](docs/architecture.md) and [roadmap](docs/roadmap.md) before changing product behavior. Check [architecture decisions](docs/adr/) for the reasoning behind constraints.

## Implementation conventions

- Use Kotlin and Compose. Keep media conversion independent of UI and WhatsApp. Start with constructor injection and add abstractions only for demonstrated needs.
- Keep the share flow short. A person can create a sticker without naming, editing or choosing a pack. Get consent before adding temporary stickers.
- Preserve the one-to-one relationship between Stickler and WhatsApp packs. Keep personal media on the device. Check the merged manifest for accidental INTERNET permission.
- Keep original user files untouched. Do not retain source copies after an editing session. Use reproducible test fixtures that can be shared in the repository.
- Test affected scenarios from the roadmap. Report local checks separately from observed WhatsApp behavior. Record device and app versions for integration findings.
- Update the brief and glossary when behavior or vocabulary changes. Record significant architectural trade-offs in short, numbered decisions under docs/adr.

## Current milestone

Milestone 0 was reviewed and the [foundation](docs/foundation-results.md) is in place. Keep the disposable Lab screen separate from reusable components. Use `scripts/check-device.sh` for isolated device verification. Leave publishing out of scope.
