// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Brian Lantz

import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { vi } from 'vitest'

const html = readFileSync(resolve(__dirname, '../index.html'), 'utf8')
const markup = html.slice(html.indexOf('<body>') + 6, html.indexOf('<script'))

export const CHOICES = {
  styles: [{ id: 'action', label: 'Action thriller', emoji: '🕶️' }, { id: 'western', label: 'Western', emoji: '🤠' }],
  kinds: [
    { id: 'poster', label: 'Poster', emoji: '🎬', painted: true, hint: '' },
    { id: 'portrait', label: 'Painted portrait', emoji: '🖼️', painted: true, hint: '' },
    { id: 'age', label: 'Another age', emoji: '⏳', painted: true, hint: 'Older works well.' },
    { id: 'ages', label: 'Through the years', emoji: '🕰️', painted: true, hint: 'Three are painted.' },
    { id: 'bw', label: 'Black and white', emoji: '⚫', painted: false, hint: 'Made from the photo itself.' },
  ],
  limits: { title: 60, tagline: 120, credit: 80, about: 400, ageMin: 5, ageMax: 100, nowMax: 85, photoBytes: 10485760 },
}

/** A fetch Response stand-in. */
export function reply(body, { status = 200 } = {}) {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: () => (body instanceof Error ? Promise.reject(body) : Promise.resolve(body)),
  }
}

/**
 * Fresh page + fresh module state. `routes` maps "METHOD path" to a reply, an Error (the fetch
 * fails), an array of those used in turn (the last one repeats), or a function (url, init) => reply.
 * /api/choices and an empty /api/posters are answered unless a route says otherwise.
 */
let booted = null

export async function boot(routes = {}) {
  document.body.innerHTML = markup
  const all = { 'GET /api/choices': reply(CHOICES), 'GET /api/posters': reply([]), ...routes }
  const turns = {}
  const fetchMock = vi.fn(async (url, init = {}) => {
    const key = `${init.method || 'GET'} ${url}`
    if (!(key in all)) throw new Error(`unexpected fetch ${key}`)
    let r = all[key]
    if (Array.isArray(r)) {
      turns[key] = turns[key] ?? 0
      r = r[Math.min(turns[key]++, r.length - 1)]
    }
    if (r instanceof Error) throw r
    return typeof r === 'function' ? r(url, init) : r
  })
  vi.stubGlobal('fetch', fetchMock)
  window.scrollTo = vi.fn()
  URL.createObjectURL = vi.fn(() => 'blob:photo')
  URL.revokeObjectURL = vi.fn()
  vi.resetModules()
  // Each boot is a page of its own: the one before no longer hears the browser's Back button.
  if (booted) window.removeEventListener('popstate', booted.moved)
  const app = await import('../src/app.js')
  booted = app
  await app.start()
  return { app, fetchMock }
}

export const $ = id => document.getElementById(id)
export const visible = id => !$(id).classList.contains('hidden')
export const text = id => $(id).textContent

export function type(id, value) {
  $(id).value = value
  $(id).dispatchEvent(new Event('input', { bubbles: true }))
}

export const submit = id => $(id).dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))

/** Lets pending promise callbacks run. */
export const flush = async () => {
  for (let i = 0; i < 20; i++) await Promise.resolve()
}

/** Puts files in the photo input, as choosing them would. */
export function choosePhoto(...names) {
  const files = names.map(n => new File(['x'], n))
  Object.defineProperty($('photo'), 'files', { value: files, configurable: true })
  $('photo').dispatchEvent(new Event('change', { bubbles: true }))
  return files
}

/** Picks what to make, by its id. */
export const make = id => document.querySelector(`#kinds [data-id="${id}"]`).click()

/** Picks a poster style by its label, choosing the poster first. */
export const pick = label => {
  make('poster')
  ;[...document.querySelectorAll('#styles .choice')].find(b => b.textContent.includes(label)).click()
}

/** The calls made to a "METHOD path". */
export const calls = (fetchMock, method, url) =>
  fetchMock.mock.calls.filter(c => c[0] === url && (c[1]?.method || 'GET') === method)
