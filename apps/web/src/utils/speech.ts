/** 浏览器朗读工具：只读英文单词，不支持时调用方隐藏入口。 */
export function isSpeechSupported(): boolean {
  return (
    typeof window !== 'undefined' &&
    typeof window.speechSynthesis !== 'undefined' &&
    typeof SpeechSynthesisUtterance !== 'undefined'
  )
}

export function speakEnglishWord(word: string, rate = 0.9): void {
  if (!isSpeechSupported()) return
  const text = word.trim()
  if (!text) return
  window.speechSynthesis.cancel()
  const utterance = new SpeechSynthesisUtterance(text)
  utterance.lang = 'en-US'
  utterance.rate = rate
  window.speechSynthesis.speak(utterance)
}
