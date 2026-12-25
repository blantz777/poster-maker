// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Brian Lantz

// Poster Maker's page: a three-step wizard (the photo, what to make of it, the words), the wait
// while the picture is painted, the finished poster with its words to change, and the wall of
// posters made. Everyone sees every poster; only its maker changes or deletes one.

const PANELS = ['form', 'working', 'poster']
const PENDING_KEY = 'postermaker.pending'
const MAKER_KEY = 'postermaker.maker'
const MAKER_NAME = 'postermaker.makerName'
const STEPS = 3
export const POLL_MS = 3000

const el = id => document.getElementById(id)
const sleep = ms => new Promise(r => setTimeout(r, ms))

/**
 * A path of this app, from the folder its page is served in: "/api/posters" at the top of a
 * site, "/poster/api/posters" behind a reverse proxy that serves the app under "/poster/".
 */
export function api(path, base = document.baseURI) {
  const url = new URL(path, base)
  return url.pathname + url.search
}

function escHtml(s) {
  return String(s)
    .replace(/&/g, '&amp;').replace(/</g, '&lt;')
    .replace(/>/g, '&gt;').replace(/"/g, '&quot;')
}

/** "1:05" for 65 seconds. */
export function clock(seconds) {
  return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`
}

// ── The maker: who this browser is, without a sign-in ────────────────────────

let ownKey = null

/**
 * This browser's own random key, made once and kept. What the browser makes is stamped with it,
 * and only the browser holding it may change or delete that.
 */
export function makerKey() {
  try {
    const kept = localStorage.getItem(MAKER_KEY)
    if (kept) return kept
  } catch { /* a browser that keeps nothing has a key for this visit only */ }
  ownKey ||= [...crypto.getRandomValues(new Uint8Array(16))]
    .map(b => b.toString(16).padStart(2, '0')).join('')
  try { localStorage.setItem(MAKER_KEY, ownKey) } catch { /* as above */ }
  return ownKey
}

function makerName() {
  try { return localStorage.getItem(MAKER_NAME) || '' } catch { return '' }
}

function setMakerName(name) {
  try { localStorage.setItem(MAKER_NAME, name) } catch { /* then it is asked again next time */ }
}

let demo = null

/**
 * What a visitor from outside is told about making things (`given` is /api/choices' {open, link,
 * left}; at home there is none). At the plain address nothing is made: the page only shows the
 * wall, and points to the demo page. On the demo page it says so when the day's share is used up.
 */
function visiting(given) {
  demo = given || null
  if (!demo || (demo.open && demo.left > 0)) return
  const note = document.createElement('div')
  note.className = 'hint demo-note'
  if (demo.open) note.textContent = 'The demo has made all it makes today. Please come back tomorrow.'
  else {
    document.body.classList.add('view-only')
    note.textContent = 'Everything on the wall is yours to look at. To make a picture yourself, '
    const link = document.createElement('a')
    link.href = demo.link
    link.textContent = 'open the demo'
    note.append(link, '.')
  }
  el('panel-form').prepend(note)
}

/** How many zero bits a hash starts with. */
function zeroBits(hash) {
  let zeros = 0
  for (const b of hash) {
    if (b !== 0) return zeros + Math.clz32(b) - 24
    zeros += 8
  }
  return zeros
}

/** The work the server asks for: a number whose hash with the challenge starts with `bits` zero bits. */
export async function solve(challenge, bits) {
  const text = new TextEncoder()
  for (let n = 0; ; n++) {
    const answer = `${challenge}:${n}`
    const hash = new Uint8Array(await crypto.subtle.digest('SHA-256', text.encode(answer)))
    if (zeroBits(hash) >= bits) return answer
  }
}

/**
 * `headers` with the answer to a fresh challenge, for the request that starts a picture from
 * outside: a moment of work, so that a script can't start them as fast as it can ask. At home none
 * is asked for.
 */
async function proved(headers) {
  if (!demo) return headers
  const res = await fetch(api('api/proof'))
  if (!res.ok) throw new Error('The Poster Maker isn’t answering. Please try again in a minute.')
  const { challenge, bits } = await res.json()
  return { ...headers, 'X-Proof': await solve(challenge, bits) }
}

/** The headers that say who is asking, added to `headers`. */
function maker(headers = {}) {
  return {
    ...headers,
    'X-Maker-Key': makerKey(),
    'X-Maker-Name': encodeURIComponent(el('maker-name').value.trim()),
  }
}

let kind = null
let kinds = []
let posterStyles = []
let limits = {}
let style = null
let people = null
let animal = ''
let animals = '1'
let step = 1
let current = null
let run = 0
let ticker = null

function panel(name) {
  for (const p of PANELS) el(`panel-${p}`).classList.toggle('hidden', p !== name)
  // An error belongs to the page it came up on.
  el('error-box').classList.add('hidden')
  window.scrollTo(0, 0)
}

function showError(message) {
  el('error-box').textContent = `⚠ ${message}`
  el('error-box').classList.remove('hidden', 'note')
  window.scrollTo(0, 0)
}

/** Good news in the same place an error would be. */
function showNote(message) {
  el('error-box').textContent = message
  el('error-box').classList.remove('hidden')
  el('error-box').classList.add('note')
  window.scrollTo(0, 0)
}

function remember(id) {
  try {
    if (id) localStorage.setItem(PENDING_KEY, id)
    else localStorage.removeItem(PENDING_KEY)
  } catch { /* a browser that keeps nothing just doesn't pick the wait up again */ }
}

function pending() {
  try { return localStorage.getItem(PENDING_KEY) } catch { return null }
}

/** The body of a reply as JSON; an empty object when it has none. */
async function body(res) {
  try { return await res.json() || {} } catch { return {} }
}

// ── The form ─────────────────────────────────────────────────────────────────

/** Whether a kind asks for an age: the one to show, or for a sheet of ages how old they are now. */
function aged(id) {
  return id === 'age' || id === 'ages'
}

/** The highest age a kind takes: a sheet of ages needs room to grow older. */
function oldest(id) {
  return id === 'ages' ? limits.nowMax : limits.ageMax
}

/** Which steps are filled in: each "Next" needs its own, sending needs all three. */
function ready() {
  // Somebody has to be in it: at least one person, or an animal.
  const photo = Boolean((el('photo').files?.[0] || link()) && people !== null && (people !== '0' || animal))
  const age = Number(el('age').value)
  const what = Boolean(kind)
    && (kind !== 'poster' || Boolean(style))
    && (!aged(kind) || (Number.isInteger(age) && age >= limits.ageMin && age <= oldest(kind)))
  el('btn-next-1').disabled = !photo
  el('btn-next-2').disabled = !what
  // Only a poster needs its title.
  el('btn-make').disabled = !(photo && what && (kind !== 'poster' || el('title').value.trim()))
}

/** The link to a photo, when one that looks like a web link is typed. */
function link() {
  const url = el('photo-url').value.trim()
  return /^https?:\/\/\S+$/i.test(url) ? url : ''
}

/** Shows one step of the wizard; the wall is under the first only. */
function go(n) {
  step = n
  for (let i = 1; i <= STEPS; i++) el(`step-${i}`).classList.toggle('hidden', i !== n)
  for (const dot of el('steps').children) {
    dot.classList.toggle('current', Number(dot.dataset.step) === n)
    dot.classList.toggle('done', Number(dot.dataset.step) < n)
  }
  el('wall-box').classList.toggle('hidden', n !== 1 || posters.length === 0)
  el('error-box').classList.add('hidden')
  window.scrollTo(0, 0)
}

function preview() {
  const file = el('photo').files?.[0]
  const img = el('photo-preview')
  if (img.dataset.url) URL.revokeObjectURL(img.dataset.url)
  delete img.dataset.url
  // An uploaded photo wins over a link.
  img.classList.toggle('hidden', !file && !link())
  if (file) {
    img.dataset.url = URL.createObjectURL(file)
    img.src = img.dataset.url
  } else if (link()) {
    img.src = link()
  } else {
    img.removeAttribute('src')
  }
  ready()
}

/** Picks what to make: a poster (then its style is asked), a portrait, a puzzle, ... */
function pick(id) {
  kind = id
  const chosen = kinds.find(k => k.id === id)
  for (const b of el('kinds').children) b.classList.toggle('selected', b.dataset.id === id)
  el('styles-box').classList.toggle('hidden', id !== 'poster')
  el('age-box').classList.toggle('hidden', !aged(id))
  el('age-label').textContent = id === 'ages' ? 'How old are they now?' : 'At what age?'
  el('age').placeholder = id === 'ages' ? 'e.g. 40' : 'e.g. 85'
  el('age').max = oldest(id)
  // What the app makes itself from the photo takes no wishes for the painter.
  el('about-box').classList.toggle('hidden', !chosen.painted)
  el('kind-hint').textContent = chosen.hint
  el('kind-hint').classList.toggle('hidden', !chosen.hint)
  el('title-label').textContent = id === 'poster' ? 'The title' : 'A title (optional)'
  ready()
}

function choose(id) {
  style = id
  for (const b of el('styles').children) b.classList.toggle('selected', b.dataset.id === id)
  ready()
}

function count(n) {
  people = n
  for (const b of el('people').children) b.classList.toggle('selected', b.dataset.people === n)
  ready()
}

function pet(kind) {
  animal = kind
  for (const b of el('animal').children) b.classList.toggle('selected', b.dataset.animal === kind)
  el('animal-count-box').classList.toggle('hidden', !kind)
  ready()
}

function pets(n) {
  animals = n
  for (const b of el('animal-count').children) b.classList.toggle('selected', b.dataset.animals === n)
}

/** The picture the page's address names ("?poster=<id>"), if any. */
function linked() {
  return new URLSearchParams(window.location.search).get('poster')
}

function home() {
  run++
  rest()
  current = null
  panel('form')
  go(1)
  loadWall()
  // The address stops naming the picture. One opened from the wall added a step to the browser's
  // history, which is taken back; one opened by its link has no page before it here.
  if (window.history.state?.poster) window.history.back()
  else if (linked()) window.history.replaceState(null, '', api('./'))
}

/** The browser's Back and Forward: the address says which picture is open, or none. */
export function moved() {
  const id = linked()
  if (id) open(id)
  else if (current) home()
}

async function make(e) {
  e.preventDefault()
  const form = new FormData()
  if (el('photo').files?.[0]) form.append('photo', el('photo').files[0])
  else form.append('photoUrl', link())
  form.append('style', kind === 'poster' ? style : kind)
  if (aged(kind)) form.append('age', el('age').value)
  form.append('people', people)
  if (animal) {
    form.append('animal', animal)
    form.append('animals', animals)
  }
  form.append('hats', el('hats').checked)
  if (el('unlisted').checked) form.append('unlisted', true)
  for (const field of ['title', 'tagline', 'credit', 'about']) form.append(field, el(field).value.trim())
  el('btn-make').disabled = true
  try {
    setMakerName(el('maker-name').value.trim())
    const res = await fetch(api('api/posters'), { method: 'POST', headers: await proved(maker()), body: form })
    const made = await body(res)
    if (!res.ok) throw new Error(made.error || 'The picture couldn’t be started. Please try again.')
    remember(made.id)
    await wait(made.id)
  } catch (err) {
    ready()
    showError(err instanceof TypeError ? 'The Poster Maker isn’t answering. Please try again in a minute.' : err.message)
  }
}

// ── The wait ─────────────────────────────────────────────────────────────────

function working(job) {
  const ahead = job.ahead || 0
  el('working-title').textContent = job.stage === 'WAITING' && ahead > 0
    ? `Waiting for the painter… ${ahead} ahead of you`
    : 'Making your picture…'
  el('working-sub').textContent = 'About a minute, sometimes a few. You can leave this page open.'
  if (ticker === null) {
    const began = Date.now()
    el('elapsed').textContent = clock(0)
    ticker = setInterval(() => {
      el('elapsed').textContent = clock(Math.round((Date.now() - began) / 1000))
    }, 1000)
    panel('working')
  }
}

function rest() {
  clearInterval(ticker)
  ticker = null
}

/** Follows a poster until it is done or has failed. */
async function wait(id) {
  const mine = ++run
  working({ stage: 'WAITING' })
  let misses = 0
  while (mine === run) {
    let job = null
    try {
      const res = await fetch(api(`api/posters/${id}`), { headers: maker() })
      if (res.status === 404) job = { stage: 'FAILED', error: 'That poster is gone. Please make it again.' }
      else if (res.ok) job = await res.json()
    } catch { /* counted below */ }
    if (mine !== run) return
    if (!job) {
      // The service may be restarting: a few misses in a row are waited out.
      if (++misses >= 5) job = { stage: 'FAILED', error: 'The Poster Maker isn’t answering. Please try again in a minute.' }
    } else {
      misses = 0
    }
    if (job?.stage === 'DONE') {
      remember(null)
      rest()
      return show(job)
    }
    if (job?.stage === 'FAILED') {
      remember(null)
      rest()
      panel('form')
      go(STEPS)
      ready()
      return showError(job.error)
    }
    if (job) working(job)
    await sleep(POLL_MS)
  }
}

// ── A poster ─────────────────────────────────────────────────────────────────

/** What a picture is called: its title, or for an untitled one what it is. */
function name(poster) {
  return poster.title || poster.label || 'Untitled'
}

function show(poster) {
  current = poster
  const src = `${api(`api/posters/${poster.id}/image`)}?v=${Date.now()}`
  el('poster-image').src = src
  el('poster-image').alt = name(poster)
  el('poster-download').href = src
  el('poster-download').download = `${name(poster).replace(/[^\p{L}\p{N}]+/gu, '-').replace(/^-|-$/g, '') || 'poster'}.png`
  // A page to colour comes with its answer: the same page coloured in.
  el('poster-answer').href = api(`api/posters/${poster.id}/answer`)
  el('poster-answer').classList.toggle('hidden', poster.style !== 'colour')
  el('words-title').value = poster.title
  el('words-title-label').textContent = posterStyles.includes(poster.style) ? 'The title' : 'A title (optional)'
  el('words-tagline').value = poster.tagline
  el('words-credit').value = poster.credit
  el('btn-words').disabled = false
  el('btn-words').textContent = 'Change the words'
  // Only its maker (or the owner) changes or deletes a poster; everyone may download it.
  el('words-form').classList.toggle('hidden', !poster.mine)
  el('btn-delete').classList.toggle('hidden', !poster.mine)
  el('poster-by').textContent = poster.by ? `Made by ${poster.by}` : ''
  el('poster-by').classList.toggle('hidden', !poster.by)
  el('poster-wall').textContent = poster.unlisted ? 'Kept off the wall: only whoever has its link can open it.' : ''
  el('poster-link').href = `${api('./')}?poster=${encodeURIComponent(poster.id)}`
  // A reported picture is shown to the owner alone, who deletes it or puts it back.
  el('btn-report').classList.toggle('hidden', Boolean(poster.reported))
  el('poster-reported').classList.toggle('hidden', !poster.reported)
  el('btn-restore').classList.toggle('hidden', !poster.reported)
  panel('poster')
}

/** Opens the picture a link names; a link to one that is gone, or still being made, opens the page. */
async function open(id) {
  try {
    const res = await fetch(api(`api/posters/${encodeURIComponent(id)}`), { headers: maker() })
    const poster = res.ok ? await res.json() : null
    if (poster?.stage === 'DONE') show(poster)
    else showError('That picture isn’t here any more.')
  } catch {
    showError('The Poster Maker isn’t answering. Please try again in a minute.')
  }
}

async function reword(e) {
  e.preventDefault()
  const words = {
    title: el('words-title').value.trim(),
    tagline: el('words-tagline').value.trim(),
    credit: el('words-credit').value.trim(),
  }
  if (!words.title && posterStyles.includes(current.style)) return showError('Please give the poster a title.')
  el('btn-words').disabled = true
  el('btn-words').textContent = 'Lettering…'
  try {
    const res = await fetch(api(`api/posters/${current.id}/words`), {
      method: 'PUT',
      headers: maker({ 'Content-Type': 'application/json' }),
      body: JSON.stringify(words),
    })
    const changed = await body(res)
    if (res.status === 403) throw new Error('Only whoever made this poster can change its words.')
    if (!res.ok) throw new Error(changed.error || 'The words couldn’t be changed. Please try again.')
    show({ ...current, ...changed })
  } catch (err) {
    el('btn-words').disabled = false
    el('btn-words').textContent = 'Change the words'
    showError(err instanceof TypeError ? 'The Poster Maker isn’t answering. Please try again in a minute.' : err.message)
  }
}

async function remove() {
  if (!window.confirm(`Delete “${name(current)}”? This can’t be undone.`)) return
  try {
    const res = await fetch(api(`api/posters/${current.id}`), { method: 'DELETE', headers: maker() })
    if (!res.ok && res.status !== 404) throw new Error()
    home()
  } catch {
    showError('The poster couldn’t be deleted. Please try again.')
  }
}

/**
 * Reports the open picture: "this is me", "this shouldn't be here". No reason is needed. It is
 * hidden at once, so the page goes back to the wall, which no longer has it.
 */
async function report() {
  const reason = window.prompt('Why should this picture be removed? You can leave this empty.')
  if (reason === null) return
  try {
    const res = await fetch(api(`api/posters/${current.id}/report`), {
      method: 'POST',
      headers: maker({ 'Content-Type': 'application/json' }),
      body: JSON.stringify({ reason: reason.trim() }),
    })
    if (res.status === 429) throw new Error((await body(res)).error || 'Please try again later.')
    if (!res.ok && res.status !== 404) throw new Error('The picture couldn’t be reported. Please try again.')
    home()
    showNote('Thank you. The picture is hidden now, and the owner will look at it.')
  } catch (err) {
    showError(err instanceof TypeError ? 'The Poster Maker isn’t answering. Please try again in a minute.' : err.message)
  }
}

/** The owner puts a reported picture back on show. */
async function restore() {
  try {
    const res = await fetch(api(`api/posters/${current.id}/report`), { method: 'DELETE', headers: maker() })
    if (!res.ok && res.status !== 404) throw new Error()
    show({ ...current, reported: false })
  } catch {
    showError('The picture couldn’t be put back. Please try again.')
  }
}

// ── The wall ─────────────────────────────────────────────────────────────────

let posters = []

async function loadWall() {
  try {
    const res = await fetch(api('api/posters'), { headers: maker() })
    if (!res.ok) throw new Error()
    posters = await res.json()
  } catch {
    posters = []
  }
  el('wall-box').classList.toggle('hidden', step !== 1 || posters.length === 0)
  el('wall').innerHTML = posters.map(p => `
    <button type="button" class="wall-poster" data-id="${escHtml(p.id)}">
      <img loading="lazy" alt="" src="${escHtml(api(`api/posters/${p.id}/image`))}?v=${encodeURIComponent(p.title + p.tagline + p.credit)}" />
      <span>${escHtml(name(p))}${p.by ? `<small>by ${escHtml(p.by)}</small>` : ''}${p.unlisted ? '<small>off the wall</small>' : ''}${p.reported ? '<small>reported</small>' : ''}</span>
    </button>`).join('')
}

// ── Start ────────────────────────────────────────────────────────────────────

export async function start() {
  el('photo').addEventListener('change', preview)
  el('photo-url').addEventListener('input', preview)
  el('age').addEventListener('input', ready)
  el('kinds').addEventListener('click', e => {
    const b = e.target.closest('.choice')
    if (b) pick(b.dataset.id)
  })
  el('title').addEventListener('input', ready)
  el('poster-form').addEventListener('submit', make)
  el('words-form').addEventListener('submit', reword)
  el('btn-again').addEventListener('click', home)
  el('btn-back').addEventListener('click', home)
  el('btn-next-1').addEventListener('click', () => go(2))
  el('btn-next-2').addEventListener('click', () => go(3))
  el('btn-back-2').addEventListener('click', () => go(1))
  el('btn-back-3').addEventListener('click', () => go(2))
  el('maker-name').value = makerName()
  el('btn-delete').addEventListener('click', remove)
  el('btn-report').addEventListener('click', report)
  el('btn-restore').addEventListener('click', restore)
  el('styles').addEventListener('click', e => {
    const b = e.target.closest('.choice')
    if (b) choose(b.dataset.id)
  })
  el('people').addEventListener('click', e => {
    const b = e.target.closest('.choice')
    if (b) count(b.dataset.people)
  })
  el('animal').addEventListener('click', e => {
    const b = e.target.closest('.choice')
    if (b) pet(b.dataset.animal)
  })
  el('animal-count').addEventListener('click', e => {
    const b = e.target.closest('.choice')
    if (b) pets(b.dataset.animals)
  })
  el('wall').addEventListener('click', e => {
    const b = e.target.closest('.wall-poster')
    const poster = b && posters.find(p => p.id === b.dataset.id)
    if (!poster) return
    show(poster)
    // A step of its own, so the browser's Back button leads back here too.
    window.history.pushState({ poster: poster.id }, '', `${api('./')}?poster=${encodeURIComponent(poster.id)}`)
  })
  window.addEventListener('popstate', moved)
  ready()
  go(1)
  try {
    const res = await fetch(api('api/choices'))
    if (!res.ok) throw new Error()
    const choices = await res.json()
    kinds = choices.kinds
    limits = choices.limits
    posterStyles = choices.styles.map(s => s.id)
    el('age').min = limits.ageMin
    el('age').max = limits.ageMax
    el('kinds').innerHTML = kinds.map(k => `
      <button type="button" class="choice" data-id="${escHtml(k.id)}"><span class="choice-emoji">${escHtml(k.emoji)}</span>${escHtml(k.label)}</button>`).join('')
    el('styles').innerHTML = choices.styles.map(s => `
      <button type="button" class="choice" data-id="${escHtml(s.id)}"><span class="choice-emoji">${escHtml(s.emoji)}</span>${escHtml(s.label)}</button>`).join('')
    for (const field of ['title', 'tagline', 'credit', 'about']) {
      el(field).maxLength = choices.limits[field]
      if (el(`words-${field}`)) el(`words-${field}`).maxLength = choices.limits[field]
    }
    visiting(choices.demo)
    // A visitor from outside is told how long what they make is kept; at home there is no limit.
    for (const p of choices.keeping ? ['form', 'poster'] : []) {
      const note = document.createElement('div')
      note.className = 'hint keeping'
      note.textContent = 'Poster Maker is here to try out. What you make is kept for at least ' +
        `${choices.keeping.hours} hours and may be removed after that. Until it is deleted, anyone can see it.`
      el(`panel-${p}`).append(note)
    }
  } catch {
    showError('The Poster Maker isn’t answering. Please reload the page in a minute.')
    return
  }
  await loadWall()
  const waiting = pending()
  if (waiting) return wait(waiting)
  // A link to one picture ("?poster=<id>") opens it, on the wall or not.
  if (linked()) await open(linked())
}
