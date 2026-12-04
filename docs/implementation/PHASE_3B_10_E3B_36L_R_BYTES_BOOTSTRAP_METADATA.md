# Phase 3B.10 E3B.36L-R — Bytes-Decoded Bootstrap Metadata

## Status

`DONE_WITH_RESIDUAL_RISK`. Envelope revision 2 carries same-cut bootstrap metadata; production compile passed and independent Terra Max review returned `PASS_WITH_RESIDUAL` with no actionable P0-P3 findings. No tests were added or run. This phase does not enable source-free candidate restoration or Career save/load.

## Phase ID and Goal

**Phase ID:** `E3B.36L-R.BYTES-BOOTSTRAP-METADATA-1`  
**Goal:** Preserve the actual trusted Career seed, tick-zero bootstrap values, and EventFacts route capture state in a revision-2 Career envelope as immutable but source-unverified data.

## In Scope

- Upgrade only the Career typed envelope outer revision from 1 to 2; retain the fixed 37 owner keys and existing per-slot codec revisions.
- Capture the exact signed `randomSeed` passed to `createCareer` in private bootstrap evidence.
- Encode/decode seed, tick-zero bootstrap stamp values, and EventFacts source-route state in one fixed metadata section.
- Compare decoded metadata to the source's private trusted evidence before installing decoded owner values.
- Update this Phase, E3B ADR, owner inventory, `gaps.md`, and the E1–E4 status index.

## Out of Scope

- A bytes-only restore permit, detached target builder, candidate seal/execution, quarantine release, formal save/load, disk I/O, `CareerStorageCapability`, E3C durability, or publication.
- Reusing the trusted raw candidate constructor for decoded bytes, upgrading bootstrap/source coverage, or claiming historical `TRUSTED_FACTORY` origin from bytes/checksum.
- V1/V2, Legacy, Sandbox, gameplay, UI, or live trusted-origin semantics.

## Dependencies and Architecture Reference

- E3B.36L typed envelope and E3B.36L-R transaction identity payload Phase.
- Adopted E3B.36L-R Bytes-Decoded Bootstrap Metadata addendum.
- Current trusted `createCareer` origin capability, fixed 37-slot manifest, and same-cut raw candidate capture.

## Affected Contracts and Files

- `GameSessionRuntime.java`: `CareerOriginCapability`, `CareerBootstrapContinuityEvidence`, raw candidate `toTypedEnvelope` and decoded metadata readback.
- `CareerTypedEnvelope.java` and `CareerTypedEnvelopeBinaryCodec.java`: outer revision 2 and immutable bootstrap metadata section.
- E3B ADR, this Phase, owner inventory, `gaps.md`, and the E1–E4 status index.

## Acceptance Criteria

1. Envelope revision 2 carries the exact signed `long` seed, CareerId/generation/day/phase/trading-tick/phase-epoch/tick-zero/symbol bootstrap values, and EventFacts route capture boolean.
2. Trusted capture takes the seed only from `createCareer(randomSeed, clock)` and records bootstrap values only under the existing trusted origin/root-lock checks.
3. Decoder rejects unsupported revisions, invalid enums/boolean, inconsistent CareerId/generation/symbol, invalid counters/epochs, nonzero bootstrap simulation tick, malformed lengths, and trailing bytes.
4. Same-root round-trip compares all decoded metadata to the original private capture before any decoded owner state is installed; mismatch fails closed and discards the detached target.
5. Decoded metadata remains value-only and source-unverified. It cannot set `TRUSTED_FACTORY_PRE_TICK_BASELINE`, authorize a candidate, seal/publish/run a target, or enable storage.
6. Existing revision-1 envelope bytes are not silently migrated; the exact 37-slot manifest and all slot revisions (including slot 36 revision 2) remain unchanged.

## Test Strategy and Expected Evidence

- Under current user direction, add or run no tests.
- Run one production compile and obtain a narrow independent source review.
- Keep malformed metadata, mismatch, permit misuse, concurrency, and source-free restore behavior explicitly dynamically unverified.

## Risks and Rollback

- Missing or miscaptured seed can diverge future RNG behavior.
- Treating decoded bootstrap fields as proof of trusted origin can improperly authorize continuation.
- Rollback removes only the revision-2 metadata and capture/readback wiring; preserve V1/V2, the active root, and `CareerStorageCapability.UNSUPPORTED`.

## Open Questions

None for this metadata-only slice. Source-free restore authority and Career save/load require separate architecture decisions and phases.

## Implementer Boundary

Only envelope metadata framing, trusted capture of its values, and same-root decoded-value comparison may change. Do not create source-free restore authority or expose, seal, run, publish, or persist a partial candidate.

## Outcome

- The envelope now encodes the actual signed seed captured by `createCareer`, the full tick-zero bootstrap stamp, and EventFacts route capture state in its revision-2 metadata section.
- Decode validates enum/boolean/length/revision and outer identity consistency. Before owner installation, the same-root round-trip compares every metadata value against the private trusted capture.
- The decoded data is not historical source proof. No source-free restore authority or candidate route was added.
- Production compile passed. Independent Terra Max review returned `PASS_WITH_RESIDUAL` with no actionable P0-P3 findings. No tests were added or run; malformed/mismatch runtime behavior, permit misuse, concurrency, and source-free restore remain dynamically unverified.
