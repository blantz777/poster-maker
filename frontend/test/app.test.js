import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { $, boot, calls, choosePhoto, flush, pick, reply, submit, text, type, visible } from './helpers.js'

const DONE = { id: 'p1', stage: 'DONE', style: 'action', title: 'The Last Gardener', tagline: 'She finishes.', credit: 'A film', created: '2026-12-13T12:00:00Z' }
const KEPT = [
  { id: 'p1', style: 'action', title: 'The Last Gardener', tagline: 'She finishes.', credit: 'A film', created: '2026-12-13T12:00:00Z' },
  { id: 'p2', style: 'western', title: 'Tulips & <Spurs>', tagline: '', credit: '', created: '2026-12-12T12:00:00Z' },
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
  it('offers the styles and the field limits', async () => {
    await boot()
    expect(visible('panel-form')).toBe(true)
    expect([...document.querySelectorAll('#styles .choice')].map(b => b.dataset.id)).toEqual(['action', 'western'])
    expect([...document.querySelectorAll('#people .choice')].map(b => b.dataset.people)).toEqual(['1', '2', '3', '4', '5'])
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

describe('making a poster', () => {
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
    expect(text('working-title')).toBe('Painting your poster…')
    expect(text('elapsed')).toBe('0:03')
    await vi.advanceTimersByTimeAsync(3000)
    expect(text('working-title')).toBe('Painting your poster…')
    await vi.advanceTimersByTimeAsync(3000)
    expect(visible('panel-poster')).toBe(true)
    expect($('poster-image').getAttribute('src')).toMatch(/^\/api\/posters\/p1\/image\?v=\d+$/)
    expect($('poster-image').alt).toBe('Poster: The Last Gardener')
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
    await boot({
      'POST /api/posters': reply({ id: 'p1' }, { status: 202 }),
      'GET /api/posters/p1': reply(DONE),
    })
    fill()
    submit('poster-form')
    await flush()
    expect(visible('panel-poster')).toBe(true)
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
    expect(made.map(b => b.querySelector('span').textContent)).toEqual(['The Last Gardener', 'Tulips & <Spurs>'])
    expect(made[1].querySelector('img').getAttribute('src')).toBe('/api/posters/p2/image?v=Tulips%20%26%20%3CSpurs%3E')
    // A click on the wall between posters opens nothing.
    $('wall').click()
    expect(visible('panel-form')).toBe(true)
    made[1].click()
    expect(visible('panel-poster')).toBe(true)
    expect($('poster-download').getAttribute('download')).toBe('Tulips-Spurs.png')
    expect($('words-tagline').value).toBe('')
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
    expect(sent.headers).toEqual({ 'Content-Type': 'application/json' })
    expect(JSON.parse(sent.body)).toEqual({ title: 'The First Gardener', tagline: '', credit: 'A film' })
    expect($('words-title').value).toBe('The First Gardener')
    expect($('poster-image').alt).toBe('Poster: The First Gardener')
    expect($('poster-image').getAttribute('src')).not.toBe(before)
    expect($('btn-words').disabled).toBe(false)
    expect(text('btn-words')).toBe('Change the words')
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

describe('paths and clocks', () => {
  it('builds paths from the folder the page is served in', async () => {
    const { app } = await boot()
    expect(app.api('api/posters', 'https://example.com/poster/')).toBe('/poster/api/posters')
    expect(app.api('api/posters?x=1', 'http://localhost:8087/')).toBe('/api/posters?x=1')
    expect(app.clock(65)).toBe('1:05')
    expect(app.POLL_MS).toBe(3000)
  })
})
