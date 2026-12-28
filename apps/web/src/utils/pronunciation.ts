import { isSpeechSupported, speakEnglishWord } from './speech'

/** 词库没有自带音频时的在线词典发音（有道公开接口：type=1 英音，type=2 美音）。 */
export const DICT_AUDIO_BASE = 'https://dict.youdao.com/dictvoice'

export interface PronunciationSource {
  word: string
  audioUkUrl?: string | null
  audioUsUrl?: string | null
}

export interface PronounceOptions {
  /** 所有发音地址都播不出来、浏览器也读不了时回调，调用方据此提示换题型。 */
  onUnavailable?: () => void
}

/** 雅思以英音为主：默认英音。 */
export function dictionaryAudioUrl(word: string, accent: 'uk' | 'us' = 'uk'): string {
  const type = accent === 'uk' ? 1 : 2
  return `${DICT_AUDIO_BASE}?audio=${encodeURIComponent(word.trim())}&type=${type}`
}

/** 依次尝试的发音地址：词库自带音频优先，没有再走在线词典发音。 */
export function pronunciationSources(source: PronunciationSource): string[] {
  const word = source.word.trim()
  if (!word) return []
  const urls: string[] = []
  if (source.audioUkUrl) urls.push(source.audioUkUrl)
  if (source.audioUsUrl && source.audioUsUrl !== source.audioUkUrl) urls.push(source.audioUsUrl)
  urls.push(dictionaryAudioUrl(word, 'uk'))
  return urls
}

/** 任何非空英文单词都能发音（在线词典兜底），所以只判空。 */
export function canPronounce(source: PronunciationSource | null | undefined): boolean {
  return Boolean(source && source.word.trim())
}

let activeAudio: HTMLAudioElement | null = null

/** 停掉上一次还没播完的发音，避免快速切卡时几个声音叠在一起。 */
export function stopPronunciation(): void {
  if (activeAudio) {
    try {
      activeAudio.pause()
    } catch {
      // 忽略暂停失败
    }
    activeAudio = null
  }
  if (typeof window !== 'undefined' && typeof window.speechSynthesis?.cancel === 'function') {
    window.speechSynthesis.cancel()
  }
}

/**
 * 播放单词发音：按候选地址逐个尝试（词库音频 → 在线词典），全部失败再退回浏览器英文语音；
 * 还是不行就回调 onUnavailable，让页面提示换题型，而不是让学员对着没声音的卡片干等。
 */
export function playWordPronunciation(
  source: PronunciationSource,
  options: PronounceOptions = {},
): void {
  if (typeof window === 'undefined' || typeof window.Audio === 'undefined') {
    options.onUnavailable?.()
    return
  }
  const word = source.word.trim()
  if (!word) return
  stopPronunciation()
  const candidates = pronunciationSources(source)
  const tryAt = (index: number): void => {
    if (index >= candidates.length) {
      if (isSpeechSupported() && speakEnglishWord(word)) return
      options.onUnavailable?.()
      return
    }
    const audio = new window.Audio(candidates[index] as string)
    activeAudio = audio
    let moved = false
    const fallback = (): void => {
      if (moved) return
      moved = true
      if (activeAudio === audio) activeAudio = null
      tryAt(index + 1)
    }
    audio.addEventListener('error', fallback, { once: true })
    try {
      const started = audio.play()
      if (started && typeof started.catch === 'function') {
        started.catch((error: unknown) => {
          // 浏览器拦截自动播放不算加载失败：学员点喇叭时还能正常播，不要误报「听不了」。
          const name = (error as { name?: string } | null)?.name
          if (name === 'NotAllowedError') {
            if (activeAudio === audio) activeAudio = null
            return
          }
          fallback()
        })
      }
    } catch {
      fallback()
    }
  }
  tryAt(0)
}
