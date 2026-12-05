# Runtime data

This directory is created and populated automatically on first run. It is not
meant to be committed.

- `users.tsv`, `posts.tsv`, `notifications.tsv` — atomic TSV snapshots
- `seed.version` — demo seed marker; delete it to reseed
- `media/` — uploaded and seeded MP4 files (UUID names)
- `media/images/` — uploaded and seeded JPEG/PNG/WebP photos (UUID names)

To reset the demo, stop the server and delete the TSV files, `seed.version` and
the `media/` directory. The next start recreates the community and re-imports
bundled media from `seed-media/`.
