# Poster Maker

A poster from a photo and a few words. Choose a photo of one person or a few, say how many people
are in it, pick a kind of poster
(action thriller, romantic comedy, western, magazine cover, ...), and type a title, and optionally a
tagline and a line of small print. The people in the photo are painted into the scene, and the
words are lettered on the picture exactly as typed.

Runs on defiant, port 8087, for the home network. It is not on the outside site.

## How a poster is made

1. **The picture.** `ArtClient` sends the photo and a prompt to the router's `POST /v1/images/art`
   with kind `poster`. The art server on the 64 GB Studio paints it with FLUX.2 klein 4B
   (`cluster-build/ops/art`), about a minute for 1024x1504; longer when its model has to load or
   the router first unloads that Studio's chat models. The prompt (`Catalog.prompt`) names the kind of
   poster, then exactly who is in it ("the two people from the photo: exactly these two people and
   nobody else ..."), then the style's scene, then anything the maker asked for, and always ends by
   asking for a picture with no words. The count comes from the maker: without it the model added
   and dropped people in half the styles (trial, 2026-12-13).
2. **The words.** Picture models can't spell small text (a trial on 2026-12-13 garbled every
   tagline), so `Lettering` draws the title, tagline and small print with Java2D: the title in the
   style's font and colour, as large as fits in at most three lines and a fifth of the height, at
   the head or the foot as the style says; the head and foot are shaded so light letters read on
   any picture. The fonts are ones macOS has (Impact, Futura, Didot, ...); elsewhere Java falls
   back to its own sans serif.
3. **Kept.** `PosterStore` keeps each poster in a folder of `poster-maker.posters-dir`:
   `poster.json` (the words), `art.png` (the painted picture) and `poster.png` (the lettered
   poster). Because the painted picture is kept, the words can be changed afterwards in a moment
   without painting again.

Posters are painted one at a time (`PosterJobs`); the page shows how many are ahead.

## Photos

The photo is used once. It is held in memory from the upload until its picture is painted and is
never written to disk by this app; the router and the art server pass it on in memory too (the art
server writes it to a temporary folder for the model and removes it straight after). JPEG and PNG
are taken, up to 10 MB.

Anyone who can reach the page can make, change and delete posters: there are no makers or
sign-ins, since it is only served at home. Before putting it on the outside site, give it Music
Maker's ownership (`Makers`) and think about people uploading photos of others.

## API

| | |
|---|---|
| `GET /api/choices` | the styles (`id`, `label`, `emoji`) and the fields' limits |
| `POST /api/posters` | multipart: `photo`, `style`, `people` (1 to 5; 5 means more), `title`, `tagline`?, `credit`?, `about`? → 202 `{id}`, or 400 `{error}` with a sentence for the maker |
| `GET /api/posters/{id}` | `stage` `WAITING` (with `ahead`), `PAINTING`, `DONE` (with the words) or `FAILED` (with `error`) |
| `GET /api/posters` | the posters made, newest first |
| `GET /api/posters/{id}/image` | the poster, PNG |
| `PUT /api/posters/{id}/words` | `{title, tagline?, credit?}`: letters the same picture again |
| `DELETE /api/posters/{id}` | removes it |

## Settings (`poster-maker.*`)

| | default | |
|---|---|---|
| `art-url` | `${cluster.router.url}/v1/images/art` | the router's picture endpoint |
| `art-timeout-seconds` | 900 | one picture, the wait in the router's line included |
| `width`, `height` | 1024, 1504 | the painted picture: multiples of 16, at most 1536 |
| `posters-dir` | `~/ai-env/poster-maker/posters` | where posters are kept |
| `max-posters` | 200 | a new one is refused when this many are kept |
| `max-waiting` | 10 | how many may wait to be painted |
| `max-photo-bytes` | 10485760 | the largest photo (also `spring.servlet.multipart.*`) |

## Build, run, deploy

```bash
./gradlew check            # Spotless, PMD, tests, 95% coverage (Java and the page)
./gradlew bootJar && ./run.sh
./deploy.sh                # checks, builds, releases to ~/ai-env/poster-maker, restarts, smoke test
```

It runs under launchd as the system daemon `com.lantz.poster-maker`; the one-time install steps
are in `deploy/com.lantz.poster-maker.plist`. `restart.sh` restarts it.

## Source layout

```
src/main/java/com/lantz/postermaker/
  Catalog, Style        the kinds of poster and their prompts
  ArtClient             the router's /v1/images/art
  Lettering             the words, drawn on the painted picture
  PosterJobs            the line: paint, letter, keep
  PosterStore, Poster   posters on disk
  PosterController      the API
frontend/               the page (plain JavaScript, Vite, Vitest)
```
