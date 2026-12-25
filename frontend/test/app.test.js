// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Brian Lantz

import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { $, CHOICES, boot, calls, choosePhoto, flush, make, pick, reply, submit, text, type, visible } from './helpers.js'

const DONE = { id: 'p1', stage: 'DONE', style: 'action', title: 'The Last Gardener', tagline: 'She finishes.', credit: 'A film', created: '2026-12-13T12:00:00Z', by: '', mine: true }
const KEPT = [
  { id: 'p1', style: 'action', title: 'The Last Gardener', tagline: 'She finishes.', credit: 'A film', created: '2026-12-13T12:00:00Z', by: '', mine: true },
  { id: 'p2', style: 'western', title: 'Tulips & <Spurs>', tagline: '', credit: '', created: '2026-12-12T12:00:00Z', by: 'Bo <b>', mine: false },
]

/** Fills the form in: a photo, a style, a title. */
function fill() {
  choosePhoto('us.jpg')
  document.querySelector('[data-people="2"]').click()
  pick('Western')
  type('title', ' A Fistful of Tulips ')
}

beforeEach(() => vi.useFakeTimers())
afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

describe('the form', () => {
  it('only shows the wall at the plain address from outside, and points to the demo page', async () => {
    await boot()
    expect(document.body.classList.contains('view-only')).toBe(false)
    expect(document.querySelector('.demo-note')).toBeNull()
    await boot({ 'GET /api/choices': reply({ ...CHOICES, demo: { open: false, link: '../demo/posters/', left: 5 } }) })
    expect(document.body.classList.contains('view-only')).toBe(true)
    const note = document.querySelector('#panel-form > .demo-note')
    expect(note.textContent).toBe('Everything on the wall is yours to look at. To make a picture yourself, open the demo.')
    expect(note.querySelector('a').getAttribute('href')).toBe('../demo/posters/')
    document.body.classList.remove('view-only')
  })

  it('says so on the demo page when the day’s share is used up', async () => {
    await boot({ 'GET /api/choices': reply({ ...CHOICES, demo: { open: true, link: '../demo/posters/', left: 3 } }) })
    expect(document.querySelector('.demo-note')).toBeNull()
    await boot({ 'GET /api/choices': reply({ ...CHOICES, demo: { open: true, link: '../demo/posters/', left: 0 } }) })
    expect(document.body.classList.contains('view-only')).toBe(false)
    expect(document.querySelector('.demo-note').textContent)
      .toBe('The demo has made all it makes today. Please come back tomorrow.')
  })

  it('finds a number whose hash starts with as many zero bits as asked', async () => {
    const { app } = await boot()
    const answer = await app.solve('abc.123.sig', 9)
    expect(answer).toMatch(/^abc\.123\.sig:\d+$/)
    const hash = new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(answer)))
    expect(hash[0]).toBe(0)
    expect(hash[1]).toBeLessThan(128)
    expect(await app.solve('x', 0)).toBe('x:0')
  })

  it('tells a visitor from outside how long things are kept, and nobody at home', async () => {
    await boot()
    expect(document.querySelectorAll('.keeping').length).toBe(0)
    await boot({ 'GET /api/choices': reply({ ...CHOICES, keeping: { hours: 24 } }) })
    const notes = [...document.querySelectorAll('.keeping')]
    expect(notes.map(n => n.parentElement.id)).toEqual(['panel-form', 'panel-poster'])
    expect(notes[1].textContent).toBe('Poster Maker is here to try out. What you make is kept for at least ' +
      '24 hours and may be removed after that. Until it is deleted, anyone can see it.')
  })

  it('offers the styles and the field limits', async () => {
    await boot()
    expect(visible('panel-form')).toBe(true)
    expect([...document.querySelectorAll('#styles .choice')].map(b => b.dataset.id)).toEqual(['action', 'western'])
    expect([...document.querySelectorAll('#people .choice')].map(b => b.dataset.people)).toEqual(['0', '1', '2', '3', '4', '5'])
    expect($('styles').textContent).toContain('🤠')
    expect($('title').maxLength).toBe(60)
    expect($('about').maxLength).toBe(400)
    expect($('words-tagline').maxLength).toBe(120)
    expect(visible('wall-box')).toBe(false)
  })

  it('says so when the service does not answer', async () => {
    await boot({ 'GET /api/choices': reply(null, { status: 503 }) })
    expect(text('error-box')).toContain('isn’t answering. Please reload')
    await boot({ 'GET /api/choices': new TypeError('down') })
    expect(visible('error-box')).toBe(true)
  })

  it('needs a photo, a style and a title before it can be sent', async () => {
    await boot()
    expect($('btn-make').disabled).toBe(true)
    choosePhoto('us.jpg')
    expect($('btn-make').disabled).toBe(true)
    pick('Western')
    expect(document.querySelector('#styles .choice.selected').dataset.id).toBe('western')
    expect($('btn-make').disabled).toBe(true)
    type('title', 'Tulips')
    expect($('btn-make').disabled).toBe(true)
    document.querySelector('[data-people="5"]').click()
    expect($('btn-make').disabled).toBe(false)
    document.querySelector('[data-people="1"]').click()
    expect([...document.querySelectorAll('#people .selected')].map(b => b.textContent)).toEqual(['1'])
    type('title', '   ')
    expect($('btn-make').disabled).toBe(true)
    type('title', 'Tulips')
    pick('Action')
    expect(document.querySelectorAll('#styles .choice.selected').length).toBe(1)
    // A click between the buttons chooses nothing.
    $('styles').click()
    $('people').click()
    expect(document.querySelector('#styles .choice.selected').dataset.id).toBe('action')
    expect(document.querySelector('#people .selected').dataset.people).toBe('1')
  })

  it('previews the photo, and forgets it when the choice is cleared', async () => {
    await boot()
    choosePhoto('us.jpg')
    expect(visible('photo-preview')).toBe(true)
    expect($('photo-preview').getAttribute('src')).toBe('blob:photo')
    choosePhoto('other.jpg')
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:photo')
    choosePhoto()
    expect(visible('photo-preview')).toBe(false)
    expect($('photo-preview').hasAttribute('src')).toBe(false)
    expect($('btn-make').disabled).toBe(true)
  })
})

describe('the wizard', () => {
  const shown = () => [1, 2, 3].filter(n => visible(`step-${n}`))
  const dots = cls => [...document.querySelectorAll(`.step-dot.${cls}`)].map(d => d.dataset.step)

  it('goes photo, poster, words, each step needing its own answers', async () => {
    await boot({ 'GET /api/posters': reply(KEPT) })
    expect(shown()).toEqual([1])
    expect(dots('current')).toEqual(['1'])
    expect(visible('wall-box')).toBe(true)
    expect($('btn-next-1').disabled).toBe(true)
    choosePhoto('us.jpg')
    expect($('btn-next-1').disabled).toBe(true)
    document.querySelector('[data-people="2"]').click()
    expect($('btn-next-1').disabled).toBe(false)

    $('btn-next-1').click()
    expect(shown()).toEqual([2])
    expect(dots('current')).toEqual(['2'])
    expect(dots('done')).toEqual(['1'])
    // The wall belongs to the first step.
    expect(visible('wall-box')).toBe(false)
    expect($('btn-next-2').disabled).toBe(true)
    pick('Action')
    expect($('btn-next-2').disabled).toBe(false)

    $('btn-next-2').click()
    expect(shown()).toEqual([3])
    expect(dots('done')).toEqual(['1', '2'])
    expect($('btn-make').disabled).toBe(true)
    type('title', 'Tulips')
    expect($('btn-make').disabled).toBe(false)

    $('btn-back-3').click()
    expect(shown()).toEqual([2])
    // What was chosen is still chosen.
    expect(document.querySelector('#styles .selected').dataset.id).toBe('action')
    $('btn-back-2').click()
    expect(shown()).toEqual([1])
    expect(visible('wall-box')).toBe(true)
    expect($('photo-preview').getAttribute('src')).toBe('blob:photo')
  })

  it('clears an error when the step changes', async () => {
    await boot({ 'POST /api/posters': reply({ error: 'No.' }, { status: 400 }) })
    fill()
    submit('poster-form')
    await flush()
    expect(visible('error-box')).toBe(true)
    $('btn-back-3').click()
    expect(visible('error-box')).toBe(false)
  })

  it('returns to the words when a poster fails, and to the photo for another', async () => {
    await boot({
      'POST /api/posters': reply({ id: 'p1' }, { status: 202 }),
      'GET /api/posters/p1': [reply({ id: 'p1', stage: 'FAILED', error: 'Sorry.' }), reply(DONE)],
    })
    fill()
    $('btn-next-1').click()
    $('btn-next-2').click()
    submit('poster-form')
    await flush()
    expect(shown()).toEqual([3])
    expect(text('error-box')).toContain('Sorry.')
    expect($('title').value).toBe(' A Fistful of Tulips ')
    submit('poster-form')
    await flush()
    expect(visible('panel-poster')).toBe(true)
    $('btn-again').click()
    await flush()
    expect(shown()).toEqual([1])
  })
})

describe('what to make', () => {
  it('offers the kinds, and asks a poster for its style', async () => {
    await boot()
    expect([...document.querySelectorAll('#kinds .choice')].map(b => b.dataset.id)).toEqual(['poster', 'portrait', 'age', 'ages', 'bw'])
    expect($('kinds').textContent).toContain('🖼️')
    expect(visible('styles-box')).toBe(false)
    expect(visible('age-box')).toBe(false)
    choosePhoto('us.jpg')
    document.querySelector('[data-people="1"]').click()
    expect($('btn-next-2').disabled).toBe(true)

    make('poster')
    expect(visible('styles-box')).toBe(true)
    expect(visible('about-box')).toBe(true)
    expect(visible('kind-hint')).toBe(false)
    expect(text('title-label')).toBe('The title')
    // A poster needs its style, and then its title.
    expect($('btn-next-2').disabled).toBe(true)
    pick('Western')
    expect($('btn-next-2').disabled).toBe(false)
    expect($('btn-make').disabled).toBe(true)

    make('portrait')
    expect([...document.querySelectorAll('#kinds .selected')].map(b => b.dataset.id)).toEqual(['portrait'])
    expect(visible('styles-box')).toBe(false)
    expect(text('title-label')).toBe('A title (optional)')
    expect($('btn-next-2').disabled).toBe(false)
    // Anything but a poster can go without words.
    expect($('btn-make').disabled).toBe(false)
    // A click between the buttons picks nothing.
    $('kinds').click()
    expect(document.querySelector('#kinds .selected').dataset.id).toBe('portrait')
  })

  it('sends a kind as the style, without a title', async () => {
    const { fetchMock } = await boot({ 'POST /api/posters': reply({ error: 'No.' }, { status: 400 }) })
    choosePhoto('us.jpg')
    document.querySelector('[data-people="1"]').click()
    pick('Western')
    make('portrait')
    submit('poster-form')
    await flush()
    const sent = calls(fetchMock, 'POST', '/api/posters')[0][1].body
    expect(sent.get('style')).toBe('portrait')
    expect(sent.get('title')).toBe('')
    expect(sent.has('age')).toBe(false)
    expect(sent.has('photoUrl')).toBe(false)
  })

  it('asks another age for the age, within its limits', async () => {
    const { fetchMock } = await boot({ 'POST /api/posters': reply({ error: 'No.' }, { status: 400 }) })
    expect($('age').min).toBe('5')
    expect($('age').max).toBe('100')
    choosePhoto('us.jpg')
    document.querySelector('[data-people="1"]').click()
    make('age')
    expect(visible('age-box')).toBe(true)
    expect(text('kind-hint')).toBe('Older works well.')
    expect(visible('kind-hint')).toBe(true)
    for (const [age, ok] of [['', false], ['4', false], ['5', true], ['100', true], ['101', false], ['7.5', false], ['85', true]]) {
      type('age', age)
      expect($('btn-next-2').disabled, age).toBe(!ok)
      expect($('btn-make').disabled, age).toBe(!ok)
    }
    submit('poster-form')
    await flush()
    const sent = calls(fetchMock, 'POST', '/api/posters')[0][1].body
    expect(sent.get('style')).toBe('age')
    expect(sent.get('age')).toBe('85')
    make('portrait')
    expect(visible('age-box')).toBe(false)
  })

  it('asks a sheet of ages how old they are now, with room to grow older', async () => {
    const { fetchMock } = await boot({ 'POST /api/posters': reply({ error: 'No.' }, { status: 400 }) })
    choosePhoto('us.jpg')
    document.querySelector('[data-people="1"]').click()
    make('age')
    expect(text('age-label')).toBe('At what age?')
    expect($('age').placeholder).toBe('e.g. 85')
    type('age', '90')
    expect($('btn-next-2').disabled).toBe(false)
    // The same box, another question and a lower limit: 90 is too old to grow older from.
    make('ages')
    expect(visible('age-box')).toBe(true)
    expect(text('age-label')).toBe('How old are they now?')
    expect($('age').placeholder).toBe('e.g. 40')
    expect($('age').max).toBe('85')
    expect(text('kind-hint')).toBe('Three are painted.')
    expect($('btn-next-2').disabled).toBe(true)
    for (const [age, ok] of [['4', false], ['5', true], ['86', false], ['85', true], ['40', true]]) {
      type('age', age)
      expect($('btn-next-2').disabled, age).toBe(!ok)
    }
    submit('poster-form')
    await flush()
    const sent = calls(fetchMock, 'POST', '/api/posters')[0][1].body
    expect(sent.get('style')).toBe('ages')
    expect(sent.get('age')).toBe('40')
    make('age')
    expect(text('age-label')).toBe('At what age?')
    expect($('age').max).toBe('100')
  })

  it('has no wishes for the painter when the app makes it itself', async () => {
    await boot()
    make('bw')
    expect(visible('about-box')).toBe(false)
    expect(text('kind-hint')).toBe('Made from the photo itself.')
    make('portrait')
    expect(visible('about-box')).toBe(true)
    expect(visible('kind-hint')).toBe(false)
  })
})

describe('a photo from a link', () => {
  it('stands in for a chosen photo, and is shown', async () => {
    const { fetchMock } = await boot({ 'POST /api/posters': reply({ error: 'No.' }, { status: 400 }) })
    document.querySelector('[data-people="1"]').click()
    expect($('btn-next-1').disabled).toBe(true)
    for (const bad of ['us.jpg', 'ftp://example.com/us.jpg', 'https://exa mple.com/us.jpg', 'see https://example.com/us.jpg']) {
      type('photo-url', bad)
      expect($('btn-next-1').disabled, bad).toBe(true)
      expect(visible('photo-preview'), bad).toBe(false)
    }
    type('photo-url', '  HTTPS://example.com/us.jpg ')
    expect($('btn-next-1').disabled).toBe(false)
    expect(visible('photo-preview')).toBe(true)
    expect($('photo-preview').getAttribute('src')).toBe('HTTPS://example.com/us.jpg')
    make('portrait')
    submit('poster-form')
    await flush()
    const sent = calls(fetchMock, 'POST', '/api/posters')[0][1].body
    expect(sent.get('photoUrl')).toBe('HTTPS://example.com/us.jpg')
    expect(sent.has('photo')).toBe(false)

    // A chosen photo wins over the link.
    choosePhoto('us.jpg')
    expect($('photo-preview').getAttribute('src')).toBe('blob:photo')
    submit('poster-form')
    await flush()
    const again = calls(fetchMock, 'POST', '/api/posters')[1][1].body
    expect(again.has('photoUrl')).toBe(false)
    expect(again.get('photo').name).toBe('us.jpg')
    type('photo-url', '')
    expect(visible('photo-preview')).toBe(true)
  })
})

describe('a page to colour by number', () => {
  it('comes with a link to its answer', async () => {
    const PAGE = { id: 'p5', style: 'colour', label: 'Colour by number', title: 'Us', tagline: '', credit: '', created: '2026-12-14T12:00:00Z', by: '', mine: true }
    await boot({ 'GET /api/posters': reply([PAGE]) })
    document.querySelector('.wall-poster[data-id="p5"]').click()
    expect(visible('poster-answer')).toBe(true)
    expect($('poster-answer').getAttribute('href')).toBe('/api/posters/p5/answer')
    expect($('poster-answer').target).toBe('_blank')
  })
})

describe('a picture without a title', () => {
  const BW = { id: 'p3', style: 'bw', label: 'Black and white', title: '', tagline: '', credit: '', created: '2026-12-14T12:00:00Z', by: '', mine: true }

  it('goes by what it is, and may stay untitled', async () => {
    const { fetchMock } = await boot({
      'GET /api/posters': reply([BW, { ...BW, id: 'p4', label: undefined }]),
      'PUT /api/posters/p3/words': reply({ ...BW, tagline: 'Us' }),
    })
    expect($('wall').textContent).toContain('Black and white')
    expect($('wall').textContent).toContain('Untitled')
    document.querySelector('.wall-poster[data-id="p3"]').click()
    expect($('poster-image').alt).toBe('Black and white')
    expect($('poster-download').download).toBe('Black-and-white.png')
    expect(visible('poster-answer')).toBe(false)
    expect(text('words-title-label')).toBe('A title (optional)')
    type('words-tagline', 'Us')
    submit('words-form')
    await flush()
    expect(visible('error-box')).toBe(false)
    expect(JSON.parse(calls(fetchMock, 'PUT', '/api/posters/p3/words')[0][1].body)).toEqual({ title: '', tagline: 'Us', credit: '' })
    vi.stubGlobal('confirm', vi.fn(() => false))
    $('btn-delete').click()
    expect(window.confirm).toHaveBeenCalledWith('Delete “Black and white”? This can’t be undone.')
  })

  it('still needs one on a poster', async () => {
    await boot({ 'GET /api/posters': reply(KEPT) })
    document.querySelector('.wall-poster[data-id="p1"]').click()
    expect(text('words-title-label')).toBe('The title')
  })
})

describe('animals', () => {
  it('asks how many only when there is one, and sends both', async () => {
    const { fetchMock } = await boot({ 'POST /api/posters': reply({ error: 'No.' }, { status: 400 }) })
    fill()
    expect(document.querySelector('#animal .selected').dataset.animal).toBe('')
    expect(visible('animal-count-box')).toBe(false)
    submit('poster-form')
    await flush()
    // No animal: nothing about animals is sent.
    const plain = calls(fetchMock, 'POST', '/api/posters')[0][1].body
    expect(plain.has('animal')).toBe(false)
    expect(plain.has('animals')).toBe(false)

    document.querySelector('[data-animal="dog"]').click()
    expect(visible('animal-count-box')).toBe(true)
    expect([...document.querySelectorAll('#animal .selected')].map(b => b.dataset.animal)).toEqual(['dog'])
    document.querySelector('[data-animals="2"]').click()
    expect([...document.querySelectorAll('#animal-count .selected')].map(b => b.dataset.animals)).toEqual(['2'])
    // A click between the buttons changes nothing.
    $('animal').click()
    $('animal-count').click()
    submit('poster-form')
    await flush()
    const sent = calls(fetchMock, 'POST', '/api/posters')[1][1].body
    expect(sent.get('animal')).toBe('dog')
    expect(sent.get('animals')).toBe('2')

    document.querySelector('[data-animal=""]').click()
    expect(visible('animal-count-box')).toBe(false)
  })

  it('takes a photo of an animal alone, but not of nobody', async () => {
    await boot()
    choosePhoto('rex.jpg')
    document.querySelector('[data-people="0"]').click()
    expect($('btn-next-1').disabled).toBe(true)
    document.querySelector('[data-animal="cat"]').click()
    expect($('btn-next-1').disabled).toBe(false)
    document.querySelector('[data-animal=""]').click()
    expect($('btn-next-1').disabled).toBe(true)
    document.querySelector('[data-people="1"]').click()
    expect($('btn-next-1').disabled).toBe(false)
  })
})

describe('the maker', () => {
  it('sends this browser’s own key and the name given, and keeps both', async () => {
    const { fetchMock } = await boot({ 'POST /api/posters': reply({ error: 'No.' }, { status: 400 }) })
    fill()
    type('maker-name', ' Zoë B ')
    submit('poster-form')
    await flush()
    const key = localStorage.getItem('postermaker.maker')
    expect(key).toMatch(/^[0-9a-f]{32}$/)
    expect(calls(fetchMock, 'POST', '/api/posters')[0][1].headers).toEqual({
      'X-Maker-Key': key,
      'X-Maker-Name': 'Zo%C3%AB%20B',
    })
    // The list is asked for as this maker too, so it can say which posters are theirs.
    expect(calls(fetchMock, 'GET', '/api/posters')[0][1].headers['X-Maker-Key']).toBe(key)
    expect(localStorage.getItem('postermaker.makerName')).toBe('Zoë B')

    // A reload is the same maker, with the name filled in again.
    const again = await boot()
    expect($('maker-name').value).toBe('Zoë B')
    expect(calls(again.fetchMock, 'GET', '/api/posters')[0][1].headers['X-Maker-Key']).toBe(key)
  })
})

describe('making a poster', () => {
  it('does a moment of work first when asked from outside, and says so when it can’t', async () => {
    const { fetchMock } = await boot({
      'GET /api/choices': reply({ ...CHOICES, demo: { open: true, link: '../demo/posters/', left: 3 } }),
      'GET /api/proof': [reply({ challenge: 'abc.123.sig', bits: 5 }), reply({}, { status: 500 })],
      'POST /api/posters': reply({ error: 'No.' }, { status: 400 }),
    })
    fill()
    submit('poster-form')
    await vi.waitFor(() => expect(calls(fetchMock, 'POST', '/api/posters').length).toBe(1))
    expect(calls(fetchMock, 'POST', '/api/posters')[0][1].headers['X-Proof']).toMatch(/^abc\.123\.sig:\d+$/)
    await flush()
    // The next time no challenge can be had: nothing is sent, and the page says why.
    submit('poster-form')
    await vi.waitFor(() => expect(calls(fetchMock, 'GET', '/api/proof').length).toBe(2))
    await flush()
    expect(calls(fetchMock, 'POST', '/api/posters').length).toBe(1)
    expect(document.body.textContent).toContain('The Poster Maker isn’t answering. Please try again in a minute.')
  })

  it('sends the photo and words, waits, and shows the poster', async () => {
    const { fetchMock } = await boot({
      'POST /api/posters': reply({ id: 'p1' }, { status: 202 }),
      'GET /api/posters/p1': [
        reply({ id: 'p1', stage: 'WAITING', ahead: 2 }),
        reply({ id: 'p1', stage: 'WAITING', ahead: 0 }),
        reply({ id: 'p1', stage: 'PAINTING' }),
        reply(DONE),
      ],
    })
    fill()
    type('tagline', ' Bloom or bust ')
    submit('poster-form')
    await flush()
    const form = calls(fetchMock, 'POST', '/api/posters')[0][1].body
    expect(form.get('photo').name).toBe('us.jpg')
    expect(form.get('style')).toBe('western')
    expect(form.get('people')).toBe('2')
    expect(form.get('hats')).toBe('false')
    expect(form.get('title')).toBe('A Fistful of Tulips')
    expect(form.get('tagline')).toBe('Bloom or bust')
    expect(form.get('credit')).toBe('')
    expect(visible('panel-working')).toBe(true)
    expect(text('working-title')).toBe('Waiting for the painter… 2 ahead of you')
    expect(text('elapsed')).toBe('0:00')
    expect(localStorage.getItem('postermaker.pending')).toBe('p1')
    await vi.advanceTimersByTimeAsync(3000)
    expect(text('working-title')).toBe('Making your picture…')
    expect(text('elapsed')).toBe('0:03')
    await vi.advanceTimersByTimeAsync(3000)
    expect(text('working-title')).toBe('Making your picture…')
    await vi.advanceTimersByTimeAsync(3000)
    expect(visible('panel-poster')).toBe(true)
    expect($('poster-image').getAttribute('src')).toMatch(/^\/api\/posters\/p1\/image\?v=\d+$/)
    expect($('poster-image').alt).toBe('The Last Gardener')
    expect($('poster-download').getAttribute('download')).toBe('The-Last-Gardener.png')
    expect($('words-title').value).toBe('The Last Gardener')
    expect($('words-tagline').value).toBe('She finishes.')
    expect($('words-credit').value).toBe('A film')
    expect(localStorage.getItem('postermaker.pending')).toBe(null)
    // The clock has stopped.
    await vi.advanceTimersByTimeAsync(5000)
    expect(text('elapsed')).toBe('0:09')
  })

  it('shows what the server says is wrong, and lets it be sent again', async () => {
    await boot({ 'POST /api/posters': reply({ error: 'That photo is too large.' }, { status: 400 }) })
    fill()
    submit('poster-form')
    await flush()
    expect(text('error-box')).toBe('⚠ That photo is too large.')
    expect(visible('panel-form')).toBe(true)
    expect($('btn-make').disabled).toBe(false)
  })

  it('has its own words for a refusal without any, and for no answer', async () => {
    await boot({ 'POST /api/posters': reply(new Error('not json'), { status: 500 }) })
    fill()
    submit('poster-form')
    await flush()
    expect(text('error-box')).toContain('couldn’t be started')
    await boot({ 'POST /api/posters': reply(null, { status: 500 }) })
    fill()
    submit('poster-form')
    await flush()
    expect(text('error-box')).toContain('couldn’t be started')
    await boot({ 'POST /api/posters': new TypeError('down') })
    fill()
    submit('poster-form')
    await flush()
    expect(text('error-box')).toContain('isn’t answering. Please try again')
  })

  it('says why a poster failed, back on the form', async () => {
    await boot({
      'POST /api/posters': reply({ id: 'p1' }, { status: 202 }),
      'GET /api/posters/p1': reply({ id: 'p1', stage: 'FAILED', error: 'It couldn’t be painted.' }),
    })
    fill()
    submit('poster-form')
    await flush()
    expect(visible('panel-form')).toBe(true)
    expect(text('error-box')).toBe('⚠ It couldn’t be painted.')
    expect($('btn-make').disabled).toBe(false)
    expect(localStorage.getItem('postermaker.pending')).toBe(null)
  })

  it('says a poster is gone when the server no longer knows it', async () => {
    localStorage.setItem('postermaker.pending', 'p9')
    await boot({ 'GET /api/posters/p9': reply(null, { status: 404 }) })
    expect(text('error-box')).toContain('That poster is gone')
    expect(localStorage.getItem('postermaker.pending')).toBe(null)
  })

  it('waits out a few misses, then gives up', async () => {
    localStorage.setItem('postermaker.pending', 'p1')
    const page = boot({
      'GET /api/posters/p1': [new TypeError('down'), reply(null, { status: 502 }), reply({ id: 'p1', stage: 'PAINTING' }),
        new TypeError('down'), new TypeError('down'), new TypeError('down'), new TypeError('down'), new TypeError('down')],
    })
    await vi.advanceTimersByTimeAsync(6000)
    expect(visible('panel-working')).toBe(true)
    expect(visible('error-box')).toBe(false)
    await vi.advanceTimersByTimeAsync(12000)
    expect(visible('panel-working')).toBe(true)
    await vi.advanceTimersByTimeAsync(3000)
    await page
    expect(visible('panel-form')).toBe(true)
    expect(text('error-box')).toContain('isn’t answering')
  })

  it('picks a wait up again after a reload', async () => {
    localStorage.setItem('postermaker.pending', 'p1')
    await boot({ 'GET /api/posters/p1': reply(DONE) })
    expect(visible('panel-poster')).toBe(true)
  })

  it('works in a browser that keeps nothing', async () => {
    const broken = { getItem: () => { throw new Error('no') }, setItem: () => { throw new Error('no') }, removeItem: () => { throw new Error('no') } }
    vi.stubGlobal('localStorage', broken)
    const { fetchMock } = await boot({
      'POST /api/posters': reply({ id: 'p1' }, { status: 202 }),
      'GET /api/posters/p1': reply(DONE),
    })
    fill()
    submit('poster-form')
    await flush()
    expect(visible('panel-poster')).toBe(true)
    // It is one maker for the visit, with the same key on every request.
    const keys = fetchMock.mock.calls.map(c => c[1]?.headers?.['X-Maker-Key']).filter(Boolean)
    expect(new Set(keys).size).toBe(1)
    expect(keys[0]).toMatch(/^[0-9a-f]{32}$/)
    expect($('maker-name').value).toBe('')
  })
})

describe('a poster', () => {
  const open = async (routes = {}) => {
    const page = await boot({ 'GET /api/posters': reply(KEPT), ...routes })
    document.querySelector('.wall-poster').click()
    return page
  }

  it('opens from the wall, which lists every poster with its title made safe', async () => {
    await boot({ 'GET /api/posters': reply(KEPT) })
    expect(visible('wall-box')).toBe(true)
    const made = [...document.querySelectorAll('.wall-poster')]
    expect(made.map(b => b.querySelector('span').textContent)).toEqual(['The Last Gardener', 'Tulips & <Spurs>by Bo <b>'])
    expect(made[1].querySelector('small').innerHTML).toBe('by Bo &lt;b&gt;')
    expect(made[0].querySelector('small')).toBe(null)
    expect(made[1].querySelector('img').getAttribute('src')).toBe('/api/posters/p2/image?v=Tulips%20%26%20%3CSpurs%3E')
    // A click on the wall between posters opens nothing.
    $('wall').click()
    expect(visible('panel-form')).toBe(true)
    made[1].click()
    expect(visible('panel-poster')).toBe(true)
    expect($('poster-download').getAttribute('download')).toBe('Tulips-Spurs.png')
    expect($('words-tagline').value).toBe('')
    // Someone else's: it can be downloaded, not changed or deleted.
    expect(visible('words-form')).toBe(false)
    expect(visible('btn-delete')).toBe(false)
    expect(text('poster-by')).toBe('Made by Bo <b>')
    expect(visible('poster-by')).toBe(true)
    $('btn-again').click()
    await flush()
    document.querySelector('.wall-poster').click()
    expect(visible('words-form')).toBe(true)
    expect(visible('btn-delete')).toBe(true)
    expect(visible('poster-by')).toBe(false)
  })

  it('names a download "poster" when the title has no letters', async () => {
    await open({ 'GET /api/posters': reply([{ ...KEPT[0], title: '!!!' }]) })
    expect($('poster-download').getAttribute('download')).toBe('poster.png')
  })

  it('shows no wall when the list can’t be read', async () => {
    await boot({ 'GET /api/posters': reply(null, { status: 500 }) })
    expect(visible('wall-box')).toBe(false)
  })

  it('changes the words and shows the poster lettered again', async () => {
    const { fetchMock } = await open({
      'PUT /api/posters/p1/words': reply({ ...KEPT[0], title: 'The First Gardener', tagline: '' }),
    })
    const before = $('poster-image').getAttribute('src')
    vi.setSystemTime(Date.now() + 1000)
    type('words-title', ' The First Gardener ')
    type('words-tagline', '')
    submit('words-form')
    expect($('btn-words').disabled).toBe(true)
    expect(text('btn-words')).toBe('Lettering…')
    await flush()
    const sent = calls(fetchMock, 'PUT', '/api/posters/p1/words')[0][1]
    expect(sent.headers).toEqual({
      'Content-Type': 'application/json',
      'X-Maker-Key': localStorage.getItem('postermaker.maker'),
      'X-Maker-Name': '',
    })
    expect(JSON.parse(sent.body)).toEqual({ title: 'The First Gardener', tagline: '', credit: 'A film' })
    expect($('words-title').value).toBe('The First Gardener')
    expect($('poster-image').alt).toBe('The First Gardener')
    expect($('poster-image').getAttribute('src')).not.toBe(before)
    expect($('btn-words').disabled).toBe(false)
    expect(text('btn-words')).toBe('Change the words')
  })

  it('says so when the words are someone else’s to change', async () => {
    await open({ 'PUT /api/posters/p1/words': reply(null, { status: 403 }) })
    submit('words-form')
    await flush()
    expect(text('error-box')).toContain('Only whoever made this poster can change its words.')
    expect($('btn-words').disabled).toBe(false)
  })

  it('needs a title, and says what went wrong', async () => {
    const { fetchMock } = await open({
      'PUT /api/posters/p1/words': [reply({ error: 'Please give the poster a title.' }, { status: 400 }),
        reply({}, { status: 500 }), new TypeError('down')],
    })
    type('words-title', '  ')
    submit('words-form')
    await flush()
    expect(text('error-box')).toBe('⚠ Please give the poster a title.')
    expect(calls(fetchMock, 'PUT', '/api/posters/p1/words').length).toBe(0)
    type('words-title', 'T')
    submit('words-form')
    await flush()
    expect(text('error-box')).toBe('⚠ Please give the poster a title.')
    expect($('btn-words').disabled).toBe(false)
    expect(text('btn-words')).toBe('Change the words')
    submit('words-form')
    await flush()
    expect(text('error-box')).toContain('couldn’t be changed')
    submit('words-form')
    await flush()
    expect(text('error-box')).toContain('isn’t answering')
  })

  it('goes back to the form for another, with the wall read again', async () => {
    const { fetchMock } = await open()
    $('btn-again').click()
    await flush()
    expect(visible('panel-form')).toBe(true)
    expect(calls(fetchMock, 'GET', '/api/posters').length).toBe(2)
  })

  it('deletes once confirmed', async () => {
    const confirm = vi.fn(() => false)
    vi.stubGlobal('confirm', confirm)
    const { fetchMock } = await open({
      'DELETE /api/posters/p1': [reply(null, { status: 500 }), new TypeError('down'), reply(null, { status: 204 })],
    })
    $('btn-delete').click()
    await flush()
    expect(confirm).toHaveBeenCalledWith('Delete “The Last Gardener”? This can’t be undone.')
    expect(calls(fetchMock, 'DELETE', '/api/posters/p1').length).toBe(0)
    confirm.mockReturnValue(true)
    $('btn-delete').click()
    await flush()
    expect(text('error-box')).toContain('couldn’t be deleted')
    expect(visible('panel-poster')).toBe(true)
    $('btn-delete').click()
    await flush()
    expect(text('error-box')).toContain('couldn’t be deleted')
    $('btn-delete').click()
    await flush()
    expect(visible('panel-form')).toBe(true)
  })

  it('treats an already deleted poster as deleted', async () => {
    vi.stubGlobal('confirm', () => true)
    await open({ 'DELETE /api/posters/p1': reply(null, { status: 404 }) })
    $('btn-delete').click()
    await flush()
    expect(visible('panel-form')).toBe(true)
  })

  it('stops following a poster once the page moves on', async () => {
    const { fetchMock } = await boot({
      'GET /api/posters': reply(KEPT),
      'POST /api/posters': reply({ id: 'p3' }, { status: 202 }),
      'GET /api/posters/p3': reply({ id: 'p3', stage: 'PAINTING' }),
    })
    fill()
    submit('poster-form')
    await flush()
    expect(visible('panel-working')).toBe(true)
    document.querySelector('.wall-poster').click()
    $('btn-again').click()
    await vi.advanceTimersByTimeAsync(9000)
    expect(calls(fetchMock, 'GET', '/api/posters/p3').length).toBe(1)
    expect(visible('panel-form')).toBe(true)
  })
})

describe('the way back from a picture', () => {
  // jsdom moves through the history on a timer, and the timers here are fake.
  const moved = async () => {
    await vi.runAllTimersAsync()
    await flush()
  }

  it('is a button on the picture, also for a visitor who can make nothing', async () => {
    await boot({
      'GET /api/choices': reply({ ...CHOICES, demo: { open: false, link: '../demo/posters/', left: 5 } }),
      'GET /api/posters': reply(KEPT),
    })
    document.body.classList.remove('view-only')
    $('wall').click()
    expect(visible('panel-form')).toBe(true)
    document.querySelector('.wall-poster[data-id="p1"]').click()
    expect(visible('panel-poster')).toBe(true)
    expect($('panel-poster').firstElementChild).toBe($('btn-back'))
    expect(text('btn-back')).toBe('← Back to the start')
    expect(window.location.search).toBe('?poster=p1')
    $('btn-back').click()
    expect(visible('panel-form')).toBe(true)
    expect(visible('wall-box')).toBe(true)
    await moved()
    expect(window.location.search).toBe('')
    expect(visible('panel-form')).toBe(true)
  })

  it('is the browser’s Back button too, and Forward opens the picture again', async () => {
    const { fetchMock } = await boot({ 'GET /api/posters': reply(KEPT), 'GET /api/posters/p1': reply(DONE) })
    window.dispatchEvent(new PopStateEvent('popstate'))
    expect(visible('panel-form')).toBe(true)
    document.querySelector('.wall-poster[data-id="p1"]').click()
    window.history.back()
    await moved()
    expect(visible('panel-form')).toBe(true)
    expect(window.location.search).toBe('')
    expect(calls(fetchMock, 'GET', '/api/posters/p1')).toHaveLength(0)
    window.history.forward()
    await moved()
    expect(visible('panel-poster')).toBe(true)
    expect($('poster-image').alt).toBe(KEPT[0].title)
    expect(calls(fetchMock, 'GET', '/api/posters/p1')).toHaveLength(1)
  })

  it('takes the picture out of the address when it was opened by its link', async () => {
    window.history.pushState({}, '', '/?poster=p1')
    await boot({ 'GET /api/posters': reply(KEPT), 'GET /api/posters/p1': reply(DONE) })
    expect(visible('panel-poster')).toBe(true)
    $('btn-back').click()
    expect(visible('panel-form')).toBe(true)
    expect(window.location.search).toBe('')
    expect(window.location.pathname).toBe('/')
  })
})

describe('off the wall', () => {
  const HIDDEN = { ...DONE, id: 'p9', title: 'Ours', unlisted: true }

  afterEach(() => window.history.pushState({}, '', '/'))

  it('is asked for only when the box is ticked', async () => {
    const { fetchMock } = await boot({
      'POST /api/posters': reply({ id: 'p9' }, { status: 202 }),
      'GET /api/posters/p9': reply(HIDDEN),
    })
    fill()
    submit('poster-form')
    await flush()
    expect(calls(fetchMock, 'POST', '/api/posters')[0][1].body.has('unlisted')).toBe(false)
    $('btn-again').click()
    await flush()
    fill()
    $('unlisted').checked = true
    submit('poster-form')
    await flush()
    expect(calls(fetchMock, 'POST', '/api/posters')[1][1].body.get('unlisted')).toBe('true')
    expect(text('poster-wall')).toContain('Kept off the wall')
    expect($('poster-link').getAttribute('href')).toBe('/?poster=p9')
  })

  it('is marked on its maker’s wall, and a poster on the wall says nothing of it', async () => {
    await boot({ 'GET /api/posters': reply([HIDDEN, KEPT[1]]) })
    const made = [...document.querySelectorAll('.wall-poster')]
    expect(made[0].querySelector('span').textContent).toBe('Oursoff the wall')
    expect(made[1].querySelector('span').textContent).not.toContain('off the wall')
    made[1].click()
    expect(text('poster-wall')).toBe('')
    expect($('poster-link').getAttribute('href')).toBe('/?poster=p2')
  })

  it('opens from its link', async () => {
    window.history.pushState({}, '', '/?poster=p9')
    await boot({ 'GET /api/posters/p9': reply(HIDDEN) })
    expect(visible('panel-poster')).toBe(true)
    expect($('poster-image').alt).toBe('Ours')
    expect($('poster-link').getAttribute('href')).toBe('/?poster=p9')
  })

  it('says so when the link’s picture is gone, unfinished or can’t be asked for', async () => {
    window.history.pushState({}, '', '/?poster=p9')
    await boot({ 'GET /api/posters/p9': reply(null, { status: 404 }) })
    expect(visible('panel-form')).toBe(true)
    expect(text('error-box')).toContain('isn’t here any more')
    await boot({ 'GET /api/posters/p9': reply({ id: 'p9', stage: 'PAINTING' }) })
    expect(text('error-box')).toContain('isn’t here any more')
    await boot({ 'GET /api/posters/p9': new TypeError('down') })
    expect(text('error-box')).toContain('isn’t answering')
  })
})

describe('paths and clocks', () => {
  it('builds paths from the folder the page is served in', async () => {
    const { app } = await boot()
    expect(app.api('api/posters', 'https://example.com/poster/')).toBe('/poster/api/posters')
    expect(app.api('api/posters?x=1', 'http://localhost:8087/')).toBe('/api/posters?x=1')
    expect(app.clock(65)).toBe('1:05')
    expect(app.POLL_MS).toBe(3000)
  })
})

describe('reporting a picture', () => {
  const open = async (routes = {}, kept = KEPT) => {
    const page = await boot({ 'GET /api/posters': reply(kept), ...routes })
    document.querySelectorAll('.wall-poster')[1].click()
    return page
  }

  it('says on the first step whose photos may be used and how a picture is removed', async () => {
    await boot()
    expect(text('consent')).toContain('Only use a photo of people who agreed to it.')
    expect(text('consent')).toContain('Report or remove this picture')
  })

  it('hides it at once, with or without a reason, and says so on the wall page', async () => {
    const prompt = vi.fn(() => null)
    vi.stubGlobal('prompt', prompt)
    const { fetchMock } = await open({ 'POST /api/posters/p2/report': reply(null, { status: 204 }) })
    // Anyone may report a picture, their own or not.
    expect(visible('btn-report')).toBe(true)
    expect(visible('btn-restore')).toBe(false)
    expect(visible('poster-reported')).toBe(false)
    $('btn-report').click()
    await flush()
    // Cancelled: nothing is sent.
    expect(prompt).toHaveBeenCalledWith('Why should this picture be removed? You can leave this empty.')
    expect(calls(fetchMock, 'POST', '/api/posters/p2/report').length).toBe(0)
    expect(visible('panel-poster')).toBe(true)

    prompt.mockReturnValue('  that is me ')
    $('btn-report').click()
    await flush()
    const sent = calls(fetchMock, 'POST', '/api/posters/p2/report')
    expect(sent.length).toBe(1)
    expect(JSON.parse(sent[0][1].body)).toEqual({ reason: 'that is me' })
    expect(sent[0][1].headers['Content-Type']).toBe('application/json')
    expect(sent[0][1].headers['X-Maker-Key']).toMatch(/^[0-9a-f]{32}$/)
    expect(visible('panel-form')).toBe(true)
    expect(visible('error-box')).toBe(true)
    expect(text('error-box')).toBe('Thank you. The picture is hidden now, and the owner will look at it.')
    expect($('error-box').classList.contains('note')).toBe(true)
    // The wall was read again.
    expect(calls(fetchMock, 'GET', '/api/posters').length).toBe(2)
  })

  it('takes an empty reason, and a picture already gone counts as done', async () => {
    vi.stubGlobal('prompt', vi.fn(() => ''))
    const { fetchMock } = await open({ 'POST /api/posters/p2/report': reply(null, { status: 404 }) })
    $('btn-report').click()
    await flush()
    expect(JSON.parse(calls(fetchMock, 'POST', '/api/posters/p2/report')[0][1].body)).toEqual({ reason: '' })
    expect(text('error-box')).toContain('hidden now')
  })

  it('says why a report didn’t go through, as an error', async () => {
    vi.stubGlobal('prompt', vi.fn(() => ''))
    await open({
      'POST /api/posters/p2/report': [
        reply({ error: 'That’s a lot of reports from one place.' }, { status: 429 }),
        reply(null, { status: 429 }),
        reply(null, { status: 500 }),
        new TypeError('down'),
        reply(null, { status: 204 }),
      ],
    })
    const expected = [
      '⚠ That’s a lot of reports from one place.',
      '⚠ Please try again later.',
      '⚠ The picture couldn’t be reported. Please try again.',
      '⚠ The Poster Maker isn’t answering. Please try again in a minute.',
    ]
    for (const message of expected) {
      $('btn-report').click()
      await flush()
      expect(text('error-box')).toBe(message)
      expect($('error-box').classList.contains('note')).toBe(false)
      expect(visible('panel-poster')).toBe(true)
    }
    // After a note, an error is an error again.
    $('btn-report').click()
    await flush()
    expect($('error-box').classList.contains('note')).toBe(true)
  })

  it('shows the owner a reported picture marked, to delete or put back', async () => {
    const kept = [KEPT[0], { ...KEPT[1], mine: true, reported: true }]
    const { fetchMock } = await open({
      'DELETE /api/posters/p2/report': [reply(null, { status: 500 }), new TypeError('down'), reply(null, { status: 204 })],
    }, kept)
    const marks = [...document.querySelectorAll('.wall-poster')].map(b => [...b.querySelectorAll('small')].map(m => m.textContent))
    expect(marks).toEqual([[], ['by Bo <b>', 'reported']])
    expect(visible('btn-report')).toBe(false)
    expect(visible('poster-reported')).toBe(true)
    expect(visible('btn-restore')).toBe(true)
    expect(visible('btn-delete')).toBe(true)
    for (let i = 0; i < 2; i++) {
      $('btn-restore').click()
      await flush()
      expect(text('error-box')).toBe('⚠ The picture couldn’t be put back. Please try again.')
      expect(visible('btn-restore')).toBe(true)
    }
    $('btn-restore').click()
    await flush()
    expect(calls(fetchMock, 'DELETE', '/api/posters/p2/report').length).toBe(3)
    expect(visible('btn-restore')).toBe(false)
    expect(visible('poster-reported')).toBe(false)
    expect(visible('btn-report')).toBe(true)
    expect(visible('error-box')).toBe(false)
  })

  it('counts a report already cleared as put back', async () => {
    await open({ 'DELETE /api/posters/p2/report': reply(null, { status: 404 }) }, [KEPT[0], { ...KEPT[1], reported: true }])
    $('btn-restore').click()
    await flush()
    expect(visible('btn-restore')).toBe(false)
  })
})
