/** 浏览器朗读工具：只读英文单词，只在系统有英文语音包时使用，避免用中文语音把英文词读成“乱码”。 */
const ENGLISH_VOICE_PREFIX = 'en'

export function isSpeechSupported(): boolean {
  return (
    typeof window !== 'undefined' &&
    typeof window.speechSynthesis !== 'undefined' &&
    typeof SpeechSynthesisUtterance !== 'undefined'
  )
}

/** 从系统语音列表里挑一个英文语音包：优先英音、美音，其次任意英文；没有就返回 null。 */
export function pickEnglishVoice(
  voices: SpeechSynthesisVoice[] | null | undefined,
): SpeechSynthesisVoice | null {
  if (!voices || voices.length === 0) return null
  const preferred = ['en-gb', 'en-us']
  for (const lang of preferred) {
    const hit = voices.find((voice) => (voice.lang ?? '').toLowerCase() === lang)
    if (hit) return hit
  }
  return (
    voices.find((voice) => (voice.lang ?? '').toLowerCase().startsWith(ENGLISH_VOICE_PREFIX)) ??
    null
  )
}

/**
 * 用浏览器自带语音朗读英文单词。
 * 返回是否真的开始朗读：系统只有中文语音包时宁可不读，交给调用方用在线发音兜底。
 */
export function speakEnglishWord(word: string, rate = 0.9): boolean {
  if (!isSpeechSupported()) return false
  const text = word.trim()
  if (!text) return false
  const synth = window.speechSynthesis
  const voices = typeof synth.getVoices === 'function' ? synth.getVoices() : []
  const voice = pickEnglishVoice(voices)
  // 已经拿到语音列表但没有英文语音包：读了也是中文腔，直接放弃。
  if (voices && voices.length > 0 && !voice) return false
  synth.cancel()
  const utterance = new SpeechSynthesisUtterance(text)
  utterance.lang = voice?.lang ?? 'en-US'
  if (voice) utterance.voice = voice
  utterance.rate = rate
  synth.speak(utterance)
  return true
}
