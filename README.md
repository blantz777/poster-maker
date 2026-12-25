# Poster Maker

![Poster Maker: the wall of pictures made, among them two watercolours, a western poster, a photo booth strip, a postcard and an unfinished puzzle](docs/wall.jpg)

A picture from a photo and a few words, in three steps: choose a photo of one person or a few, a
pet, or both (a file, or a link to one on the web), and say how many people and which animals are
in it; pick what to make of it; type a title, and optionally a tagline and a line of small print.
The words are lettered on the picture exactly as typed.

**Try it: [www.blantz.net/demo/posters](https://www.blantz.net/demo/posters/)**

![Step two of the wizard: what the picture should be, and for a poster which kind](docs/wizard.jpg)

The pictures above were made from invented sample photos.

What it makes (`Catalog.kinds()`):

| Kind | How |
|---|---|
| Poster | painted, in one of ten styles (action thriller, romantic comedy, western, magazine cover, ...); the one kind that needs a title |
| Watercolour portrait | painted, but redrawn like the animated and travel poster styles instead of kept: asked to keep the heads and change the rest, the painter moved a dog in front of its owner in a trial (2026-12-14); asked to redraw the photo, it kept it as composed, likeness included. It sometimes scribbles a signature in a corner. Its words go under the picture, in a band of the paper's colour lettered in dark ink (`Montage.caption`): shaded across pale paper they looked muddy |
| Colour by number | painted as a flat cartoon with black outlines, then cut into a page to print and colour by `ColourByNumber` (Java2D, no model): the painter's line work is lifted off and printed as it is, the painting's colours are gathered into at most 12 and each moved to one of 29 named crayons, areas too small or thin to colour go to their neighbours, and every area left gets its crayon's number where it has most room clear of its edge and of line work; a thin line runs between areas and round the picture, and under it is a legend of swatch, number and name. The kept picture is the painting, so the answer (the same page coloured in) is made from it when asked for. Only a title is printed, at the head of the page. Straight from a photo the areas were specks and patches in a trial (2026-12-14), hence the painting first |
| Painted portrait, mug shot, old photograph | painted like a poster: the heads kept, the background and clothes changed |
| Postcard | the same, lying on its side (the settings' width and height swapped) |
| Another age | painted: the people shown at an age from 5 to 100, everything else as photographed. Older works well; younger is a guess (a trial made a 25-year-old who was someone else) |
| Through the years | the photo beside three paintings of the same people, older each time: evenly from the age they are now (5 to 85, asked for) to 95, two to a row with the age under each (`Montage`). Three paintings at 704x1024, about half a minute each |
| Photo booth strip | four square paintings (640 pixels, about half a minute each), one under the other on dark paper, each with another face: a grin, a surprised look, a silly face, a laugh. A frame can go wrong on its own (see below) |
| Black and white, negative, unfinished puzzle | made by the app itself from the photo (`Effects`), at once and without the painter, so the faces are exactly the photo's |

A strip or a sheet of ages is several paintings put together, since one picture of four frames
lost the faces in a trial (2026-12-14). Their words go in a room left at the foot (`Montage.words`),
not across the pictures. Each frame of a strip is its own painting, so one can go wrong alone: with
a dog in the photo, "change only the expression" gave a second dog in place of the man, or the two
in one, in 3 frames of 12; "change only the person's expression ... while the dog stays as it is"
gave none in 8. The ages are not always in step: 85 has come out looking older than 95.

Runs as a container on `mini1` (since 2026-12-17), port 8087. Since 2026-12-14 it is also public, without a sign-in, at
`https://www.blantz.net/posters/` (Apache there passes `/posters/` on; the page's paths are
relative, so nothing is set here).

## How a poster is made

1. **The picture.** `ArtClient` sends the photo and a prompt to the router's `POST /v1/images/art`
   with kind `poster`. The art server on the 64 GB Studio paints it with FLUX.2 klein 4B
   (`cluster-build/ops/art`), about a minute for 1024x1504; longer when its model has to load or
   the router first unloads that Studio's chat models. The prompt (`Catalog.prompt`) is worded as an
   edit of the photo: keep the heads exactly as photographed, show exactly these N people and
   nobody else, and change only the background and the clothes below the neck, in the style of the
   chosen kind of poster (the two drawn styles, cartoon and travel, redraw the people instead).
   Then anything the maker asked for, and always a picture with no words. Three things come from
   trials and should not be undone lightly: the count comes from the maker, since without it the
   model added and dropped people (2026-12-13); a hat is kept on when the maker says someone
   wears one, since a model that takes a hat off makes up the hair under it and a different face
   with it, while naming hats when nobody wears one puts one on somebody; and glasses are never
   named, since that puts a pair on everyone (2026-12-14). An animal has to be named too, with how
   many: the model leaves out whatever "exactly this one person and nobody else" does not cover, and
   a dog and a parrot both went that way; named, they were kept in every style tried. An animal on
   its own (no people) is dressed in the style's clothes.
2. **The words.** Picture models can't spell small text (a trial on 2026-12-13 garbled every
   tagline), so `Lettering` draws the title, tagline and small print with Java2D (`Sheet` leaves a picture
   without words as it is): the title in the
   style's font and colour, as large as fits in at most three lines and a fifth of the height, at
   the head or the foot as the style says; the head and foot are shaded so light letters read on
   any picture. The fonts are ones macOS has (Impact, Futura, Didot, ...); elsewhere Java falls
   back to its own sans serif.
3. **Kept.** `PosterStore` keeps each poster in a folder of `poster-maker.posters-dir`:
   `poster.json` (the words), `art.png` (the painted picture) and `poster.png` (the lettered
   poster). Because the painted picture is kept, the words can be changed afterwards in a moment
   without painting again.

Posters are painted one at a time (`PosterJobs`); the page shows how many are ahead. What the app
makes itself (black and white, negative, puzzle) does not wait in that line: it is made while the
request is answered. `Effects` turns a phone's photo upright first (the JPEG's EXIF orientation,
which Java's own reader ignores) and makes it no larger than a painted picture.

## Photos

The photo is used once. It is held in memory from the upload until its picture is painted and is
never written to disk by this app (`spring.servlet.multipart.file-size-threshold` is above the
largest upload, so Tomcat keeps the part in memory too, and `Shared` turns off ImageIO's
temporary-file cache, which copied every picture it decoded to `imageio*.tmp` meanwhile); the router and the art server pass it on
in memory, except that the art server writes it to a temporary folder for the model and removes
that folder when the painting ends or fails. JPEG and PNG are taken, up to 10 MB. The page says
the same: the photo is kept only while its picture is made.

A photo can also be given as a web link (`photoUrl`). app-commons' `GuardedFetcher` downloads it into memory,
with the same size limit, and only from the public internet: an `http` or `https` link whose host
resolves to nothing on this machine or a private network, with every redirect (at most three)
checked the same way, since the page is open to anyone.

What is kept is the picture made, not the photo. For black and white, negative and the puzzle
that picture is the photo itself with the effect on it.

## Who sees what

Every picture is on the wall, with its likeness and words, for anyone who opens the page; the page
says so beside the photo. A maker can keep one off the wall (`unlisted`, a box in the last step):
it is then listed to its maker and the owner only. Its own address still answers anyone
(`GET /api/posters/{id}` and its image), so its maker can pass on a link to it: the page opens
`?poster=<id>` on that picture, and every picture shows its link.

## Who may change what

Everyone who can open the page sees and downloads every poster, but only its maker changes its
words or deletes it (`Makers`, the same as Music Maker's). There is no sign-in:

- A browser makes itself a random key, keeps it (`localStorage`), and sends it with each request
  (`X-Maker-Key`). A poster is stamped with the key's SHA-256 and the name typed into "Your name"
  (`X-Maker-Name`, shown as "by ..."), in `poster-maker.makers-dir`.
- The lists say which posters are the visitor's (`mine`); the page shows the words form and
  Delete only for those. The server answers 403 to anyone else.
- A request from defiant itself (not through the reverse proxy, and not from another machine on
  the home network) is the owner's and may change anything, including posters made before there
  were makers. To manage the wall, open `http://10.0.1.252:8087/` in a browser on defiant: since
  2026-12-17 the app runs on `mini1`, and defiant counts as the owner through `cluster.web.trusted`
  (cluster-build#69). Every other machine at
  home is an ordinary visitor (cluster-build#44).
- A key lives in one browser: another device or a private window is another maker.
- Each maker keeps their newest `max-per-maker` (10) posters, making one more drops their own
  oldest, and may have `max-waiting-per-maker` (2) in line at once (the owner is not held
  to that one). `max-posters` and `max-waiting` are the limits for everyone together.
- A request without a key, other than the owner's, is refused a poster (the page always sends one), so every
  poster made from outside has a maker who can delete it.
- A key is the browser's own word: a new key for every poster would slip past the limits per
  maker. So an outside address (the one the proxy saw, the last in `X-Forwarded-For`) starts at
  most `max-per-address-per-hour` (12) posters in an hour, whatever keys it sends. The count is in
  memory, so a restart forgets it. At `max-posters` the wall refuses everyone unless an outside
  picture past its day can give way ("Open for demonstrations"): nothing made at home, and nothing
  under a day old, is dropped to make room for another maker's.

The proxy has to leave `X-Forwarded-For` on what it passes (Apache's `mod_proxy` adds it by
default): its last entry is the visitor's address, which the limit per address counts by.

## What may be made, and getting a picture removed

Since cluster-build#51 (`Safety`, on app-commons' `SafetyCheck`, `Reports` and `MakerRecords`):

- **Checked.** What a visitor from outside the home network sends is checked before it is used:
  the words (title, tagline, credit, the wish; also new words for a kept picture) by the router's
  `fast` model as the request comes in, the photo and every picture painted from it by the
  router's `vision` model in the line. Sexual content, graphic violence, hate, and anything that
  puts a child at risk are refused, with a sentence saying so; a refusal costs none of the day's
  share. A check that can't be made (the router or the model is down) refuses too. The pictures
  the app makes from the photo itself (black and white, negative, puzzle) are covered by the
  photo's check. The home network isn't checked. Each check is a few seconds (words 1 to 2,
  a picture 2 to 5), longer when the vision model is busy reviewing.
- **Said on the page.** The first step says that pictures are shared, that only photos of people
  who agreed may be used, and how to get a picture removed.
- **Reported.** Anyone may report any picture ("Report or remove this picture", a reason is
  optional). It is hidden at once from everyone but the owner (the home network): off the wall,
  and its address, image and answer page answer 404. The owner sees it marked "reported" and
  deletes it or puts it back. One outside address reports 10 an hour. Each report is counted
  (`creations_reported_total{app="poster-maker"}`), and Grafana's "Creation reported" alert mails
  the owner (`cluster-build/ops/monitoring/grafana/alerts.py`).
- **Recorded.** For each picture asked for: its id, the time, the address it came from, the
  maker's hashed key and the kind, one line in `safety.records-file`, kept 30 days and served by
  no page except the owner's list of reports. Refusals are counted
  (`creations_refused_total{app, what, why}`) and logged with what was found, never with the
  visitor's words.

What it does not do: the checking models are general ones, not a dedicated image-safety
classifier, and no one has measured how well the vision model catches nudity in a photograph
(it flagged a drawn hate symbol and passed ordinary pictures in `SafetyCheckLiveTest`). The report
link is the backstop.

## Open for demonstrations

From outside the home network Poster Maker is there to try out, not to keep things in
(poster-maker#5). It works as Music Maker's does:

- **Making is through the demo address.** At `/posters/` an outside visitor looks at the wall;
  the page hides the wizard, without a word about `/demo/posters/`. Apache passes that on to the same app
  with the header `X-Demo`, and removes the header from everything else it receives
  (`cluster-build/ops/apache/demo.conf`). A picture asked for from outside without it is refused.
- **A day's share.** All outside visitors together start `demo.per-day` (40) pictures a day,
  counted in `demo-day` beside the makers' folder. 0 closes making from outside.
- **A moment of work.** Before a picture from outside the page asks `GET /api/proof` for a
  challenge, finds a number whose SHA-256 with it starts with `demo.proof-bits` (18) zero bits,
  and sends it as `X-Proof`. Good once, for ten minutes.
- **Kept a day for sure.** An outside picture is safe for `keep.safe-hours` (24). After that it
  gives way, oldest first, when the wall is full and a new one needs the room, and it goes after
  `keep.longest-days` (7) in any case (`Shelf`, every hour).
- **The page says so**, on the wizard and under a finished picture: how long it is kept, and that
  anyone can see it until it is deleted (a picture kept off the wall is still open to anyone with
  its link).

None of this applies to the home network, and what is made there (and everything made before
2026-12-16) is kept until someone deletes it.

## API

| | |
|---|---|
| `GET /api/choices` | the kinds (`id`, `label`, `emoji`, `painted`, `hint`), the poster styles (`id`, `label`, `emoji`) and the fields' limits |
| `POST /api/posters` | multipart: `photo` or `photoUrl` (a public web link), `style` (a poster style, or a kind other than the poster), `age`? (the age to show, 5 to 100, for the kind `age`; how old they are now, 5 to 85, for the kind `ages`), `people` (0 to 5; 5 means more; 0 only with an animal), `animal`? (`dog`, `cat`, `bird`, or `pet` for any other), `animals`? (how many, 1 to 3; 3 means more), `hats`? (true when someone wears a hat that should stay on), `title`, `tagline`?, `credit`?, `about`?, `unlisted`? (true keeps it off the wall) → 202 `{id}`, or 400 `{error}` with a sentence for the maker |
| `GET /api/posters/{id}` | `stage` `WAITING` (with `ahead`), `PAINTING`, `DONE` (with the words) or `FAILED` (with `error`) |
| `GET /api/posters` | the wall: the posters made, newest first, each with `by`, `mine` and `unlisted`; one kept off the wall is listed to its maker and the home network only |
| `GET /api/posters/{id}/image` | the poster, PNG |
| `GET /api/posters/{id}/answer` | a page to colour by number, coloured in, PNG; 404 for any other kind |
| `PUT /api/posters/{id}/words` | `{title, tagline?, credit?}`: letters the same picture again; 403 unless its maker or the owner |
| `DELETE /api/posters/{id}` | removes it; 403 unless its maker or the owner |
| `POST /api/posters/{id}/report` | `{reason?}`: hides it at once, 204; 404 when it isn't there or is hidden already; 429 past an address's hourly reports |
| `DELETE /api/posters/{id}/report` | the owner puts it back; 403 for anyone else |
| `GET /api/reports` | the owner's list: each report (`id`, `reported`, `from`, `reason`), the picture's `title`, and who made it when still recorded (`madeFrom`, `madeAt`, `maker`); 403 for anyone else |

## Settings (`poster-maker.*`)

| | default | |
|---|---|---|
| `art-url` | `${cluster.router.url}/v1/images/art` | the router's picture endpoint |
| `art-timeout-seconds` | 900 | one picture, the wait in the router's line included |
| `width`, `height` | 1024, 1504 | the painted picture: multiples of 16, at most 1536 |
| `posters-dir` | `~/ai-env/poster-maker/posters` | where posters are kept |
| `max-posters` | 200 | a new one is refused when this many are kept, for everyone together |
| `max-waiting` | 10 | how many may wait to be painted |
| `max-waiting-per-maker` | 2 | how many of those may be one maker's |
| `max-per-address-per-hour` | 12 | how many posters one outside address may start in an hour, whatever keys it sends |
| `makers-dir` | `~/ai-env/poster-maker/makers` | who made what (`<id>.json`: the key's hash and the name) |
| `max-per-maker` | 10 | how many posters one maker keeps |
| `keep.safe-hours`, `keep.longest-days` | 24, 7 | how long an outside picture is guaranteed, and kept at most |
| `demo.per-day` | 40 | how many pictures all outside visitors start in a day; 0 closes it |
| `demo.proof-bits` | 18 | the browser's work before a picture from outside; 0 asks for none |
| `demo.link` | `../demo/posters/` | where the demo address is, as `/api/choices` gives it; the page no longer shows it at the plain address |
| `safety.enabled` | true | false makes no checks; reports and records work all the same |
| `safety.url` | `${cluster.router.url}/v1/chat/completions` | where the checks are asked |
| `safety.words-timeout-seconds`, `safety.picture-timeout-seconds` | 30, 300 | the wait for one check; past it the check counts as not made |
| `safety.reports-dir` | `~/ai-env/poster-maker/reports` | the reported pictures (`<id>.json`) |
| `safety.records-file`, `safety.record-days` | `~/ai-env/poster-maker/records/records.jsonl`, 30 | who made what, and for how many days |
| `safety.reports-per-address-per-hour` | 10 | how many pictures one outside address may report in an hour |
| `max-photo-bytes` | 10485760 | the largest photo (also `spring.servlet.multipart.*`) |
| `max-photo-pixels` | 50000000 | the most pixels (width × height) a photo may declare, read from its header before decoding |

## Build, run, deploy

```bash
./gradlew check            # Spotless, PMD, tests, 95% coverage (Java and the page)
./gradlew bootJar && ./run.sh
../cluster-build/ops/container-deploy.sh poster-maker   # checks, image, mini1, smoke test
```

A container on `mini1` since 2026-12-17 (cluster-build#56): `cluster-build/ops/container-deploy.sh poster-maker` checks, builds the image if it isn't in the registry, starts it and smoke-tests it (`smoke.sh poster-maker`); `--rollback` goes back one image, `--list` shows them. The stack is `cluster-build/ops/containers/mini1/poster-maker/compose.yml`. The original on defiant is stopped; its `deploy.sh`, `restart.sh` and `deploy/` plist stay only until the week-later clean-up, and `deploy.sh` no longer works.

## Source layout

```
src/main/java/net/blantz/postermaker/
  Catalog, Kind, Style  the kinds of picture, the poster styles and their prompts
  Effects               black and white, negative, puzzle: made from the photo itself
  Montage               a strip or a sheet of ages from several paintings, and their words
  ColourByNumber        a page to colour by number, and its answer, from a flat painting
  ArtClient             the router's /v1/images/art
  Lettering             the words, drawn on the painted picture
  PosterJobs            the line: paint, letter, keep
  Safety, SafetyUse     what may be made (the checks), reports, and the record of who made what
  Shared                beans from net.blantz:app-commons: Makers (who made each poster) and the
                        GuardedFetcher (a photo from a web link, public addresses only)
  PosterStore, Poster   posters on disk
  Shelf, Keep           how long an outside picture is kept, and the hourly sweep
  DemoGate, DemoUse     the demo address, the day's share and the browser's work
  PosterController      the API
  ColourController      the answer to a page to colour
frontend/               the page (plain JavaScript, Vite, Vitest)
```

## Licence

This project is licensed under the GNU General Public License, version 3 or later (GPL-3.0-or-later). See [LICENSE](LICENSE).
