# Seed media sources

Chatter Stream loads optional demo media from this directory on the first run
and copies it into `data/media`. The application never depends on a network
connection: if a file is missing or invalid it is skipped and the community
still seeds as text.

## Images

All images in `seed-media/images/` are original artwork generated locally for
this project by `seed-media/generate-assets.ps1` (Windows PowerShell +
`System.Drawing`). They contain no third-party photographs, logos or text. The
script is included so the artwork can be regenerated deterministically.

## Video clips

The eight clips are short, 10-second, H.264 MP4 samples used only as demo reel
content. Each is well under the application's 50 MB / 3 minute limits.

| File | Source | Notes |
|------|--------|-------|
| `clip-01.mp4` … `clip-05.mp4` | [test-videos.co.uk — Big Buck Bunny](https://test-videos.co.uk/bigbuckbunny/mp4-h264) | *Big Buck Bunny* © Blender Foundation, CC BY 3.0. Different 360p/720p encodes of the same 10-second excerpt. |
| `clip-06.mp4`, `clip-07.mp4` | [test-videos.co.uk — Jellyfish](https://test-videos.co.uk/) | Free test clip published by test-videos.co.uk. |
| `clip-08.mp4` | [test-videos.co.uk — Sintel](https://test-videos.co.uk/sintel/mp4-h264) | *Sintel* © Blender Foundation, CC BY 3.0. |

Original direct URLs used during setup:

- `https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/360/Big_Buck_Bunny_360_10s_1MB.mp4`
- `https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/720/Big_Buck_Bunny_720_10s_1MB.mp4`
- `https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/360/Big_Buck_Bunny_360_10s_2MB.mp4`
- `https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/720/Big_Buck_Bunny_720_10s_2MB.mp4`
- `https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/360/Big_Buck_Bunny_360_10s_5MB.mp4`
- `https://test-videos.co.uk/vids/jellyfish/mp4/h264/360/Jellyfish_360_10s_1MB.mp4`
- `https://test-videos.co.uk/vids/jellyfish/mp4/h264/360/Jellyfish_360_10s_2MB.mp4`
- `https://test-videos.co.uk/vids/sintel/mp4/h264/360/Sintel_360_10s_2MB.mp4`

To use different clips, drop any MP4 files with an `ftyp` box and a readable
`moov/mvhd` duration into this directory, delete `data/seed.version`, and
restart. If no clips are present the app simply seeds text and prints a short
instruction instead of failing.
