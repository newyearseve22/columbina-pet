# Android Plus contributor notes

Keep the public build independent of personal assets, signing materials and machine-specific paths. Use the shared staging tasks. Never commit generated assets, user profiles, transcripts, credentials or local APKs.
Keep production code in app/src/main, offline doubles in offline. Run the offline checks and a clean demo build before release. Test mode isolation, image follow-ups and search fallback.
Use feature/plus-core for the common Android changes and feature/intimacy for the optional text mode. Keep Plus packaging separate from upstream. Update this file with each change.

1.18.4: initial public port of the Plus Android editor, image context, chat style, optional search, separate 18+ history and varied openings. Public demo art only. Device testing pending.
