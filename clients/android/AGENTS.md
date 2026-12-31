# Android Plus contributor notes

Keep the public build independent of personal assets, signing materials and machine-specific paths. Use the shared staging tasks. Never commit generated assets, user profiles, transcripts, credentials or local APKs.
Keep production code in app/src/main, offline doubles in offline. Run the offline checks and a clean demo build before release. Test mode isolation, image follow-ups and search fallback.
Use feature/plus-core for the common Android changes and feature/intimacy for the optional text mode. Keep Plus packaging separate from upstream. Update this file with each change.

1.18.4: initial public port of the Plus Android editor, image context, chat style, optional search, separate 18+ history and varied openings. Public demo art only. Device testing pending.

1.18.6: image notes are per slot, bounded by the last 18 messages. Share observations only, not ordinary captions or replies. Keep review opt-in, in memory and confirmed per resend. Run offline/check.ps1 with JDK 17+ and Python 3. Device and provider validation still required.

1.18.8: includes 1.18.7 opt-in actions and short-lived continuity hints. Keep model guidance informational only. Test SceneCheck, mode isolation and exact-output exceptions. Live providers and device layout unverified.

Image recall: screenshots and albums use a bounded shortlist from the existing normal fact store. This was the first port, before 1.18.16. Do not use OCR text to query memory. Run offline/check.ps1 and node ../windows/image-check.cjs.

1.18.16: Both clients support scoped image recall, layered memories, v2 exchange, summaries, reminders and a five-tap opt-in. See ../MEMORY.md. Keep Plus IDs separate from upstream and preserve the public profile loader.
