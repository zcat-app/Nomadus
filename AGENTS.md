# Nomadus

Nomadus is an Android reader for people using a NOMAD server. Keep server administration out of the reader flow. Discover installed sources and use their existing read-only APIs and search indexes. Check API behavior against the neighboring project-nomad checkout and the available server when changing an integration.

## Android architecture and dependencies

- Use native Android UI for the main app. Agree on the native stack and migration scope with the user before implementing the migration. Approval of a design covers the design itself. Verify the implemented screens on Android.
- Inform the user before introducing a dependency. Give its name, proposed version and purpose, and say whether it ships in the APK or supports build or test work. Include newly resolved transitive dependencies in the handoff.

## Agent assignments

- Implementer — use `gpt-6.3-astra` with `low` reasoning effort. The new-theme exception below still applies.
- Independent reviewer — use a fresh, read-only `gpt-6.3-astra` agent with `high` reasoning effort.

## Develop one user journey at a time

- Give each feature slice one owner. Before coding, share the action a reader wants to complete, its entry point, the expected result, and how to verify it. For example, “From search results, open an article and return to the same search.” Identify existing behavior the change could break.
- Carry the slice through discovery, UI, data access, navigation and verification as needed. Keep unrelated features in their own slices. For a bug, reproduce the failure first when feasible and keep the reproduction for verification.
- For a new screen or a substantial redesign, show the user a phone-sized interactive preview or a walkthrough of the proposed flow before settling the design. Include the important transitions and let the user approve the version. Keep the approved preview as the reference. Show the resulting screen with real library data before engineering review. If the implementation departs visibly from the approved design, identify the difference and get the user’s visual decision on that revision.
- Build the changed app and exercise the real entry point. Choose checks based on the change. Search work should cover scoped results, empty results and an unavailable source. Connection work should cover denial, retry and returning to a saved server. Navigation work should cover Android Back and restoration of the reader's place.
- At handoff, record the slice, the version reviewed, checks that ran, the verdict, and any remaining device checks or user decisions. Use the existing slice record or the chat for small changes.

## Review a feature before calling it complete

Once the required checks pass, give a fresh, read-only reviewer the exact candidate revision or patch, its acceptance criteria, adjacent behavior at risk, and the verification evidence. Ask for all reproducible findings in one pass. Each finding should identify the file and line, entry point, expected and actual behavior, severity and reproduction. Report coverage gaps separately.

For a user-facing implementation, fidelity to the approved design is a blocking engineering criterion. Give the reviewer the approved design revision and captures of the candidate running on Android. Compare matching themes, viewport and text sizes, and the important states and transitions. Verify hierarchy, spacing, typography, artwork, controls and interaction against the approval. Keep the verdict **BLOCKED** if Android evidence or a required visual decision is missing. Return **REWORK** for reproducible departures from the approved design. A visible departure can pass only after the user approves that specific change.

Use **APPROVE** when the agreed checks are satisfied and blocking findings are resolved, **REWORK** for verified defects that need correction, and **BLOCKED** when required evidence or a decision is missing. Keep a pending review visible if an independent reviewer is unavailable. Fix confirmed issues together, repeat their reproductions, and have the reviewer recheck the complete candidate. The normal budget is one review and one re-review. After a second REWORK, stop, reassess the cause with the user, and get explicit approval for any further round. Integrate the reviewed candidate after APPROVE. For documentation-only and mechanical edits, verify the changed material and any referenced paths directly.

## Build the native skeleton first, then check TalkBack and themes once

Agreed with the user on 4 and 5 December 2026. The native app is built as a skeleton, one slice at a time. A routine native slice runs no TalkBack matrix and no per-theme ranking.

- **Built in from the start, because it costs nothing:** each new screen takes its colors and type from the selected palette (`ReaderTheme`). The three [themes](docs/themes.md) are palettes. Use plain Android widgets with labels, and keep the focus handling Home established: no page-sized focus stop, and focus returns to the control that opened a dialog or menu.
- **Per slice:** build, exercise the real entry point on Android, save one capture of the new screen in each theme without scoring it, then one independent review as described above.
- **After the skeleton:** run one TalkBack-and-themes pass over every native screen, with TalkBack on and in all three themes, before the real-phone walkthrough. Fix its findings as their own slice.
- **Unchanged:** a new screen or a substantial redesign still needs a phone-sized preview the user approves, fidelity to that approved design is still a blocking review criterion, and no dependency, host install, AVD or system image is added without the user's approval.

The per-theme design ranking (an independent reviewer scoring each theme of each subsection over up to three rounds) produced the approved browser previews. It is not part of the native build. If a new theme is ever designed or implemented, delegate that work to GPT-6.2-Sol at high reasoning effort.

## Android verification and disk use

- The app supports a minimum of API 26 and targets API 37. Use inexpensive host tests for iteration. Record browser previews, APK builds, emulator runs and physical-device runs accurately so the reader knows where a behavior was exercised.
- Schedule one real-phone walkthrough after all planned slices are implemented. Build and verify each slice on the host as it lands, keep its Android-only checks in the slice record, and run those checks together on the final APK.
- Reuse existing Android virtual devices across features. Before proposing another device, inventory the AVDs, connected devices, installed system images, hardware acceleration and free disk space.
- Get the user's approval before creating any AVD or downloading a system image for it. Explain which test needs it, why existing devices cannot cover it, the expected additional disk use, and how it will be reused. Get separate approval before deleting shared devices, images or snapshots.
