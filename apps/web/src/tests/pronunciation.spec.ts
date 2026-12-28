import { afterEach, describe, expect, it, vi } from 'vitest'

import {
  dictionaryAudioUrl,
  playWordPronunciation,
  pronunciationSources,
  stopPronunciation,
} from '../utils/pronunciation'
import { isSpeechSupported, pickEnglishVoice, speakEnglishWord } from '../utils/speech'

class FakeAudio {
  static instances: FakeAudio[] = []
  src: string
  play = vi.fn(() => Promise.resolve())
  pause = vi.fn()
  private handlers: Record<string, Array<() => void>> = {}

  constructor(src: string) {
    this.src = src
    FakeAudio.instances.push(this)
  }

  addEventListener(type: string, handler: () => void): void {
    const list = this.handlers[type] ?? []
    list.push(handler)
    this.handlers[type] = list
  }

  emitError(): void {
    for (const handler of this.handlers.error ?? []) handler()
  }

  static reset(): void {
    FakeAudio.instances = []
  }
}

function stubSpeech(options: { voices?: Array<{ lang: string; name: string }> } = {}) {
  const speak = vi.fn()
  const cancel = vi.fn()
  const voices = options.voices ?? [
    { lang: 'zh-CN', name: 'Microsoft Huihui' },
    { lang: 'en-US', name: 'Microsoft Zira' },
  ]
  const utterances: Array<{ text: string; lang: string; rate: number; voice?: unknown }> = []
  class FakeUtterance {
    lang = ''
    rate = 1
    voice: unknown = null
    constructor(public text: string) {
      utterances.push(this as unknown as (typeof utterances)[number])
    }
  }
  vi.stubGlobal('speechSynthesis', { speak, cancel, getVoices: () => voices })
  vi.stubGlobal('SpeechSynthesisUtterance', FakeUtterance)
  return { speak, cancel, utterances }
}

describe('单词发音工具 pronunciation', () => {
  afterEach(() => {
    FakeAudio.reset()
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('在线词典地址默认英音，单词里的字符会被转义', () => {
    expect(dictionaryAudioUrl('benefit')).toBe(
      'https://dict.youdao.com/dictvoice?audio=benefit&type=1',
    )
    expect(dictionaryAudioUrl('benefit', 'us')).toBe(
      'https://dict.youdao.com/dictvoice?audio=benefit&type=2',
    )
    expect(dictionaryAudioUrl("o'clock")).toBe(
      "https://dict.youdao.com/dictvoice?audio=o'clock&type=1",
    )
  })

  it('候选地址先词库自带音频，再在线词典，空单词不发音', () => {
    expect(
      pronunciationSources({
        word: 'benefit',
        audioUkUrl: '/audio/uk.mp3',
        audioUsUrl: '/audio/us.mp3',
      }),
    ).toEqual([
      '/audio/uk.mp3',
      '/audio/us.mp3',
      'https://dict.youdao.com/dictvoice?audio=benefit&type=1',
    ])
    expect(pronunciationSources({ word: 'benefit', audioUkUrl: null, audioUsUrl: null })).toEqual([
      'https://dict.youdao.com/dictvoice?audio=benefit&type=1',
    ])
    expect(pronunciationSources({ word: '   ' })).toEqual([])
  })

  it('自带音频加载失败会自动切到下一个地址', () => {
    vi.stubGlobal('Audio', FakeAudio)
    const onUnavailable = vi.fn()
    playWordPronunciation(
      { word: 'benefit', audioUkUrl: '/audio/uk.mp3', audioUsUrl: '/audio/us.mp3' },
      { onUnavailable },
    )

    expect(FakeAudio.instances.map((audio) => audio.src)).toEqual(['/audio/uk.mp3'])
    FakeAudio.instances[0]?.emitError()
    expect(FakeAudio.instances.map((audio) => audio.src)).toEqual([
      '/audio/uk.mp3',
      '/audio/us.mp3',
    ])
    FakeAudio.instances[1]?.emitError()
    expect(FakeAudio.instances[2]?.src).toBe(
      'https://dict.youdao.com/dictvoice?audio=benefit&type=1',
    )
    expect(onUnavailable).not.toHaveBeenCalled()
  })

  it('所有地址都失败时退回浏览器英文语音；没有英文语音包才报听不了', () => {
    vi.stubGlobal('Audio', FakeAudio)
    const speech = stubSpeech()
    const onUnavailable = vi.fn()
    playWordPronunciation({ word: 'benefit' }, { onUnavailable })
    FakeAudio.instances[0]?.emitError()

    expect(speech.speak).toHaveBeenCalledTimes(1)
    expect(speech.utterances[0]).toMatchObject({ text: 'benefit', lang: 'en-US' })
    expect(onUnavailable).not.toHaveBeenCalled()

    // 系统只有中文语音包：不用中文腔念英文，直接告诉页面听不了。
    const chineseOnly = stubSpeech({ voices: [{ lang: 'zh-CN', name: 'Microsoft Huihui' }] })
    FakeAudio.reset()
    playWordPronunciation({ word: 'benefit' }, { onUnavailable })
    FakeAudio.instances[0]?.emitError()

    expect(chineseOnly.speak).not.toHaveBeenCalled()
    expect(onUnavailable).toHaveBeenCalledTimes(1)
  })

  it('浏览器拦截自动播放不算加载失败，不弹「听不了」提示', async () => {
    class BlockedAudio extends FakeAudio {
      play = vi.fn(() =>
        Promise.reject(Object.assign(new Error('blocked'), { name: 'NotAllowedError' })),
      )
    }
    vi.stubGlobal('Audio', BlockedAudio)
    const onUnavailable = vi.fn()
    playWordPronunciation({ word: 'benefit' }, { onUnavailable })
    await Promise.resolve()
    await Promise.resolve()

    expect(BlockedAudio.instances).toHaveLength(1)
    expect(onUnavailable).not.toHaveBeenCalled()
  })

  it('切换单词时停掉上一个还在播的音频', () => {
    vi.stubGlobal('Audio', FakeAudio)
    playWordPronunciation({ word: 'benefit' })
    playWordPronunciation({ word: 'climate' })

    expect(FakeAudio.instances[0]?.pause).toHaveBeenCalled()
    expect(FakeAudio.instances[1]?.src).toContain('audio=climate')
    stopPronunciation()
    expect(FakeAudio.instances[1]?.pause).toHaveBeenCalled()
  })
})

describe('浏览器朗读 speech', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('优先挑英音/美音语音包', () => {
    const voices = [
      { lang: 'zh-CN', name: 'Huihui' },
      { lang: 'en-AU', name: 'Natasha' },
      { lang: 'en-US', name: 'Zira' },
      { lang: 'en-GB', name: 'Hazel' },
    ] as unknown as SpeechSynthesisVoice[]
    expect(pickEnglishVoice(voices)?.name).toBe('Hazel')
    expect(pickEnglishVoice(voices.slice(0, 2))?.name).toBe('Natasha')
    expect(pickEnglishVoice([voices[0] as SpeechSynthesisVoice])).toBeNull()
    expect(pickEnglishVoice([])).toBeNull()
  })

  it('没有 speechSynthesis 时判定为不支持且不朗读', () => {
    vi.stubGlobal('speechSynthesis', undefined)
    vi.stubGlobal('SpeechSynthesisUtterance', undefined)
    expect(isSpeechSupported()).toBe(false)
    expect(speakEnglishWord('benefit')).toBe(false)
  })
})
