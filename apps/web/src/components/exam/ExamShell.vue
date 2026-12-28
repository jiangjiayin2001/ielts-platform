<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'

import { PAPER_EXAM_TEXT } from '../../constants/papers'

const props = withDefaults(
  defineProps<{
    title: string
    subtitle?: string
    remainingSeconds: number
    paused: boolean
    showPause?: boolean
    showSubmit?: boolean
    showQuit?: boolean
    audioSrc?: string
    singleColumn?: boolean
    submitDisabled?: boolean
    submitLoading?: boolean
  }>(),
  {
    subtitle: '',
    showPause: false,
    showSubmit: false,
    showQuit: false,
    audioSrc: '',
    singleColumn: false,
    submitDisabled: false,
    submitLoading: false,
  },
)

const emit = defineEmits<{
  quit: []
  'toggle-pause': []
  submit: []
}>()

const AUDIO_RATES = [0.75, 1, 1.25, 1.5] as const
const WARNING_SECONDS = 300
const CRITICAL_SECONDS = 60
const FONT_SCALE_STEP = 0.15
const FONT_SCALE_MIN = 0.75
const FONT_SCALE_MAX = 1.5

const activePane = ref<'material' | 'questions'>('material')
const materialPaneRef = ref<HTMLElement | null>(null)
const questionsPaneRef = ref<HTMLElement | null>(null)

const helpOpen = ref(false)
const fontScale = ref(1)

const audioRef = ref<HTMLAudioElement | null>(null)
const isPlaying = ref(false)
const currentTime = ref(0)
const duration = ref(0)
const playbackRate = ref(1)
const audioFailed = ref(false)

const timerDisplay = computed(() => formatHhMmSs(props.remainingSeconds))
const timerLevel = computed<'normal' | 'low' | 'critical'>(() => {
  if (props.remainingSeconds <= CRITICAL_SECONDS) return 'critical'
  if (props.remainingSeconds <= WARNING_SECONDS) return 'low'
  return 'normal'
})
const timerHint = computed(() =>
  timerLevel.value === 'critical' ? PAPER_EXAM_TEXT.timeCriticalWarning : '',
)
const canDecreaseFont = computed(() => fontScale.value > FONT_SCALE_MIN)
const canIncreaseFont = computed(() => fontScale.value < FONT_SCALE_MAX)
const progressMax = computed(() =>
  Number.isFinite(duration.value) && duration.value > 0 ? duration.value : 1,
)
const audioTimeLabel = computed(
  () => `${formatClock(currentTime.value)} / ${formatClock(duration.value)}`,
)

function formatHhMmSs(seconds: number): string {
  const total = Math.max(0, Math.floor(Number.isFinite(seconds) ? seconds : 0))
  const hours = Math.floor(total / 3600)
  const minutes = Math.floor((total % 3600) / 60)
  const remainder = total % 60
  return [hours, minutes, remainder].map((part) => String(part).padStart(2, '0')).join(':')
}

function formatClock(seconds: number): string {
  const total = Math.max(0, Math.floor(Number.isFinite(seconds) ? seconds : 0))
  const minutes = Math.floor(total / 60)
  const remainder = total % 60
  return `${String(minutes).padStart(2, '0')}:${String(remainder).padStart(2, '0')}`
}

function resetAudioState(): void {
  isPlaying.value = false
  currentTime.value = 0
  duration.value = 0
  audioFailed.value = false
  playbackRate.value = 1
}

async function togglePlay(): Promise<void> {
  const audio = audioRef.value
  if (!audio || audioFailed.value) return
  if (isPlaying.value) {
    audio.pause()
    isPlaying.value = false
    return
  }
  try {
    audio.playbackRate = playbackRate.value
    await audio.play()
    isPlaying.value = true
  } catch {
    isPlaying.value = false
  }
}

function onLoadedMetadata(): void {
  const audio = audioRef.value
  if (!audio) return
  duration.value = Number.isFinite(audio.duration) ? audio.duration : 0
}

function onTimeUpdate(): void {
  const audio = audioRef.value
  if (!audio) return
  currentTime.value = Number.isFinite(audio.currentTime) ? audio.currentTime : 0
}

function onProgressInput(event: Event): void {
  const value = Number((event.target as HTMLInputElement).value)
  if (!Number.isFinite(value)) return
  currentTime.value = Math.max(0, value)
  const audio = audioRef.value
  if (audio) audio.currentTime = currentTime.value
}

function setRate(rate: number): void {
  playbackRate.value = rate
  const audio = audioRef.value
  if (audio) audio.playbackRate = rate
}

function onAudioError(): void {
  audioFailed.value = true
  isPlaying.value = false
}

function decreaseFont(): void {
  fontScale.value = Math.max(FONT_SCALE_MIN, fontScale.value - FONT_SCALE_STEP)
}

function increaseFont(): void {
  fontScale.value = Math.min(FONT_SCALE_MAX, fontScale.value + FONT_SCALE_STEP)
}

function focusPane(pane: 'material' | 'questions'): void {
  activePane.value = pane
  const target = pane === 'material' ? materialPaneRef.value : questionsPaneRef.value
  target?.scrollIntoView?.({ block: 'start', behavior: 'smooth' })
}

watch(
  () => props.audioSrc,
  async () => {
    resetAudioState()
    await nextTick()
    const audio = audioRef.value
    if (audio) audio.playbackRate = playbackRate.value
  },
)
</script>

<template>
  <div class="exam-shell" :style="{ '--exam-text-scale': fontScale }" data-testid="exam-shell">
    <header class="exam-shell__header" data-testid="exam-shell-header">
      <div class="exam-shell__title-group">
        <span class="exam-shell__title" data-testid="exam-paper-title">{{ title }}</span>
        <span v-if="subtitle" class="exam-shell__subtitle" data-testid="exam-current-part">
          {{ subtitle }}
        </span>
        <slot name="header-meta" />
      </div>

      <div class="exam-shell__timer-wrap">
        <span
          class="exam-shell__timer"
          :class="`exam-shell__timer--${timerLevel}`"
          role="timer"
          :aria-live="timerLevel === 'critical' ? 'assertive' : 'polite'"
          data-testid="exam-countdown"
        >
          {{ timerDisplay }}
        </span>
        <span
          v-if="timerHint"
          class="exam-shell__timer-hint"
          role="alert"
          data-testid="exam-countdown-hint"
        >
          {{ timerHint }}
        </span>
      </div>

      <div class="exam-shell__actions">
        <div
          class="exam-shell__font"
          role="group"
          :aria-label="PAPER_EXAM_TEXT.fontIncrease"
          data-testid="exam-font-controls"
        >
          <button
            type="button"
            class="exam-shell__button exam-shell__button--ghost exam-shell__font-btn"
            :disabled="!canDecreaseFont"
            :aria-label="PAPER_EXAM_TEXT.fontDecrease"
            data-testid="font-decrease"
            @click="decreaseFont"
          >
            A-
          </button>
          <button
            type="button"
            class="exam-shell__button exam-shell__button--ghost exam-shell__font-btn"
            :disabled="!canIncreaseFont"
            :aria-label="PAPER_EXAM_TEXT.fontIncrease"
            data-testid="font-increase"
            @click="increaseFont"
          >
            A+
          </button>
        </div>
        <slot name="header-actions" />
        <button
          v-if="showPause"
          type="button"
          class="exam-shell__button exam-shell__button--ghost"
          data-testid="pause-toggle"
          @click="emit('toggle-pause')"
        >
          {{ paused ? PAPER_EXAM_TEXT.resume : PAPER_EXAM_TEXT.pause }}
        </button>
        <button
          v-if="showSubmit"
          type="button"
          class="exam-shell__button exam-shell__button--primary"
          :disabled="submitDisabled || submitLoading"
          :aria-busy="submitLoading"
          data-testid="submit-paper-button"
          @click="emit('submit')"
        >
          {{ PAPER_EXAM_TEXT.submitButton }}
        </button>
        <button
          v-if="showQuit"
          type="button"
          class="exam-shell__button exam-shell__button--ghost"
          data-testid="quit-button"
          @click="emit('quit')"
        >
          {{ PAPER_EXAM_TEXT.quit }}
        </button>
        <button
          type="button"
          class="exam-shell__button exam-shell__button--ghost"
          data-testid="help-button"
          @click="helpOpen = true"
        >
          {{ PAPER_EXAM_TEXT.help }}
        </button>
      </div>
    </header>

    <div v-if="audioSrc" class="exam-shell__audio" data-testid="exam-audio-bar">
      <audio
        ref="audioRef"
        class="exam-shell__audio-el"
        :src="audioSrc"
        preload="metadata"
        hidden
        data-testid="exam-audio"
        @loadedmetadata="onLoadedMetadata"
        @timeupdate="onTimeUpdate"
        @ended="isPlaying = false"
        @play="isPlaying = true"
        @pause="isPlaying = false"
        @error="onAudioError"
      />
      <button
        type="button"
        class="exam-shell__audio-play"
        :disabled="audioFailed"
        :aria-label="isPlaying ? PAPER_EXAM_TEXT.audioTogglePause : PAPER_EXAM_TEXT.audioTogglePlay"
        data-testid="audio-play-toggle"
        @click="togglePlay"
      >
        {{ isPlaying ? PAPER_EXAM_TEXT.audioTogglePause : PAPER_EXAM_TEXT.audioTogglePlay }}
      </button>
      <input
        class="exam-shell__audio-progress"
        type="range"
        min="0"
        :max="progressMax"
        step="0.1"
        :value="currentTime"
        :disabled="audioFailed"
        :aria-label="PAPER_EXAM_TEXT.audioProgressLabel"
        data-testid="audio-progress"
        @input="onProgressInput"
      />
      <span class="exam-shell__audio-time" data-testid="audio-time">{{ audioTimeLabel }}</span>
      <div
        class="exam-shell__audio-rates"
        role="group"
        :aria-label="PAPER_EXAM_TEXT.audioSpeedLabel"
      >
        <button
          v-for="rate in AUDIO_RATES"
          :key="rate"
          type="button"
          class="exam-shell__audio-rate"
          :class="{ 'exam-shell__audio-rate--active': playbackRate === rate }"
          :aria-pressed="playbackRate === rate"
          :disabled="audioFailed"
          :data-testid="`audio-rate-${rate}`"
          @click="setRate(rate)"
        >
          {{ rate }}
        </button>
      </div>
      <p
        v-if="audioFailed"
        class="exam-shell__audio-error"
        role="alert"
        data-testid="exam-audio-error"
      >
        {{ PAPER_EXAM_TEXT.audioLoadFailed }}
      </p>
    </div>

    <div class="exam-shell__main">
      <div
        v-if="!singleColumn && $slots.material && $slots.questions"
        class="exam-shell__tabs"
        role="tablist"
        aria-label="材料与题目切换"
        data-testid="exam-shell-tabs"
      >
        <button
          type="button"
          role="tab"
          class="exam-shell__tab"
          :class="{ 'exam-shell__tab--active': activePane === 'material' }"
          :aria-selected="activePane === 'material'"
          data-testid="exam-tab-material"
          @click="focusPane('material')"
        >
          {{ PAPER_EXAM_TEXT.materialTab }}
        </button>
        <button
          type="button"
          role="tab"
          class="exam-shell__tab"
          :class="{ 'exam-shell__tab--active': activePane === 'questions' }"
          :aria-selected="activePane === 'questions'"
          data-testid="exam-tab-questions"
          @click="focusPane('questions')"
        >
          {{ PAPER_EXAM_TEXT.questionsTab }}
        </button>
      </div>

      <div
        class="exam-shell__body"
        :class="{ 'exam-shell__body--single': singleColumn }"
        :inert="paused ? 'true' : undefined"
        :aria-hidden="paused ? 'true' : undefined"
      >
        <section
          v-if="$slots.material"
          ref="materialPaneRef"
          class="exam-shell__pane exam-shell__pane--material"
          :data-pane="'material'"
        >
          <slot name="material" />
        </section>
        <section
          v-if="$slots.questions"
          ref="questionsPaneRef"
          class="exam-shell__pane exam-shell__pane--questions"
          :data-pane="'questions'"
        >
          <slot name="questions" />
        </section>
        <slot v-if="!$slots.material && !$slots.questions" />
      </div>

      <footer
        v-if="$slots.footer"
        class="exam-shell__footer"
        :inert="paused ? 'true' : undefined"
        :aria-hidden="paused ? 'true' : undefined"
      >
        <slot name="footer" />
      </footer>

      <button
        v-if="paused"
        type="button"
        class="exam-shell__pause"
        data-testid="exam-pause-overlay"
        @click="emit('toggle-pause')"
      >
        <span>{{ PAPER_EXAM_TEXT.pausedOverlay }}</span>
      </button>
    </div>

    <div
      v-if="helpOpen"
      class="exam-shell__help-backdrop"
      role="dialog"
      aria-modal="true"
      :aria-label="PAPER_EXAM_TEXT.helpTitle"
      data-testid="exam-help-dialog"
      @click.self="helpOpen = false"
    >
      <section class="exam-shell__help">
        <header class="exam-shell__help-header">
          <h2 class="exam-shell__help-title">{{ PAPER_EXAM_TEXT.helpTitle }}</h2>
          <button
            type="button"
            class="exam-shell__help-close"
            data-testid="exam-help-close"
            @click="helpOpen = false"
          >
            ×
          </button>
        </header>
        <div class="exam-shell__help-body">
          <p class="exam-shell__help-line">
            顶部显示科目、当前部分与剩余时间；时间不足会变色提醒。
          </p>
          <p class="exam-shell__help-line">
            左侧是材料（文章或音频），右侧是题目；阅读/听力按部分翻页作答。
          </p>
          <p class="exam-shell__help-line">
            底部答题卡可跳题，「Review」可标记题目待回看，答案会自动保存。
          </p>
          <p class="exam-shell__help-line">
            选中文字可以高亮或记笔记；「A- / A+」可调整材料与题目的字号。
          </p>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.exam-shell {
  position: relative;
  display: flex;
  flex-direction: column;
  height: 100vh;
  height: 100dvh;
  min-height: 0;
  overflow: hidden;
  background: var(--color-bg);
  color: var(--color-text);
}

/* 机考页占满整屏（不套站内顶栏），顶部操作条固定在壳体内，不再叠加站内顶栏的偏移。 */
.exam-shell__header {
  position: relative;
  z-index: 30;
  display: flex;
  flex: 0 0 56px;
  gap: 0.65rem;
  align-items: center;
  justify-content: space-between;
  height: 56px;
  padding: 0 clamp(0.65rem, 2vw, 1.25rem);
  background: var(--color-exam-header);
  color: var(--color-exam-bar-text);
  box-shadow: 0 4px 14px rgba(15, 23, 42, 0.16);
}

.exam-shell__title-group {
  display: flex;
  flex: 1 1 auto;
  gap: 0.55rem;
  align-items: center;
  min-width: 0;
}

.exam-shell__title {
  overflow: hidden;
  color: var(--color-exam-bar-text);
  font-size: 0.95rem;
  font-weight: 700;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.exam-shell__subtitle {
  overflow: hidden;
  color: var(--color-exam-bar-muted);
  font-size: 0.82rem;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.exam-shell__timer-wrap {
  display: flex;
  flex: 0 0 auto;
  gap: 0.4rem;
  align-items: center;
}

.exam-shell__timer {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 5.4rem;
  padding: 0.22rem 0.55rem;
  background: var(--color-exam-divider);
  border-radius: var(--radius-sm);
  color: var(--color-exam-bar-text);
  font-size: 0.95rem;
  font-variant-numeric: tabular-nums;
  font-weight: 700;
  letter-spacing: 0.04em;
}

.exam-shell__timer--low {
  background: #b45309;
}

.exam-shell__timer--critical {
  background: #b91c1c;
}

.exam-shell__timer-hint {
  color: var(--color-exam-bar-text);
  font-size: 0.78rem;
  font-weight: 600;
  white-space: nowrap;
}

.exam-shell__actions {
  display: flex;
  flex: 0 0 auto;
  flex-wrap: wrap;
  gap: 0.35rem;
  align-items: center;
  justify-content: flex-end;
  min-width: 0;
}

.exam-shell__button,
.exam-shell__audio-play,
.exam-shell__audio-rate {
  padding: 0.3rem 0.65rem;
  border: 1px solid var(--color-exam-divider);
  border-radius: var(--radius-sm);
  color: var(--color-exam-bar-text);
  font-size: 0.8rem;
  font-weight: 600;
  cursor: pointer;
}

.exam-shell__button--ghost {
  background: transparent;
}

.exam-shell__button--ghost:hover:not(:disabled) {
  background: var(--color-exam-divider);
}

.exam-shell__button--primary {
  background: var(--color-primary);
  border-color: var(--color-primary);
}

.exam-shell__button--primary:hover:not(:disabled) {
  background: var(--color-primary-hover);
}

.exam-shell__button:disabled,
.exam-shell__audio-play:disabled,
.exam-shell__audio-rate:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}

.exam-shell__font {
  display: inline-flex;
  gap: 0.25rem;
  align-items: center;
}

.exam-shell__font-btn {
  min-width: 2.2rem;
  padding: 0.3rem 0.35rem;
  font-size: 0.8rem;
}

.exam-shell__audio {
  display: flex;
  flex: 0 0 auto;
  flex-wrap: wrap;
  gap: 0.45rem 0.65rem;
  align-items: center;
  padding: 0.45rem clamp(0.65rem, 2vw, 1.25rem);
  background: var(--color-exam-bar);
  border-top: 1px solid var(--color-exam-divider);
  color: var(--color-exam-bar-text);
}

.exam-shell__audio-el {
  display: none;
}

.exam-shell__audio-play {
  background: var(--color-exam-divider);
}

.exam-shell__audio-progress {
  flex: 1 1 6rem;
  min-width: 4rem;
  accent-color: var(--color-primary);
}

.exam-shell__audio-time {
  color: var(--color-exam-bar-muted);
  font-size: 0.78rem;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.exam-shell__audio-rates {
  display: flex;
  gap: 0.25rem;
}

.exam-shell__audio-rate {
  padding: 0.22rem 0.45rem;
  background: transparent;
  font-size: 0.74rem;
}

.exam-shell__audio-rate--active {
  background: var(--color-primary);
  border-color: var(--color-primary);
}

.exam-shell__audio-error {
  flex: 1 1 100%;
  margin: 0;
  color: var(--color-exam-bar-text);
  font-size: 0.8rem;
}

.exam-shell__main {
  position: relative;
  display: flex;
  flex: 1 1 auto;
  flex-direction: column;
  min-height: 0;
}

.exam-shell__tabs {
  display: none;
  flex: 0 0 auto;
  gap: 0.35rem;
  padding: 0.45rem 0.75rem;
  background: var(--color-surface);
  border-bottom: 1px solid var(--color-border);
}

.exam-shell__tab {
  flex: 1 1 0;
  padding: 0.4rem 0.6rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  color: var(--color-text-muted);
  font-size: 0.84rem;
  font-weight: 600;
  cursor: pointer;
}

.exam-shell__tab--active {
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
  color: var(--color-primary);
}

.exam-shell__body {
  display: grid;
  flex: 1 1 auto;
  grid-template-columns: 52% 48%;
  grid-template-rows: minmax(0, 1fr);
  min-height: 0;
}

.exam-shell__body--single {
  grid-template-columns: minmax(0, 1fr);
}

.exam-shell__pane {
  min-width: 0;
  min-height: 0;
  overflow-y: auto;
  overscroll-behavior: contain;
  scrollbar-gutter: stable;
}

.exam-shell__pane--material {
  border-right: 1px solid var(--color-border);
}

.exam-shell__body--single .exam-shell__pane--material {
  border-right: 0;
  border-bottom: 1px solid var(--color-border);
}

.exam-shell__footer {
  flex: 0 0 auto;
  min-width: 0;
  background: var(--color-surface);
  border-top: 1px solid var(--color-border);
  box-shadow: 0 -4px 14px rgba(15, 23, 42, 0.06);
}

.exam-shell__pause {
  position: absolute;
  inset: 0;
  z-index: 60;
  display: grid;
  place-items: center;
  width: 100%;
  padding: 1rem;
  background: var(--color-pause-overlay);
  border: 0;
  color: var(--color-exam-bar-text);
  font-size: 1.05rem;
  font-weight: 700;
  cursor: pointer;
}

.exam-shell__body[inert],
.exam-shell__footer[inert] {
  pointer-events: none;
  user-select: none;
}

.exam-shell__help-backdrop {
  position: fixed;
  inset: 0;
  z-index: 90;
  display: grid;
  place-items: center;
  padding: 1.25rem;
  background: var(--color-backdrop);
}

.exam-shell__help {
  width: min(100%, 30rem);
  overflow: hidden;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: 0 12px 34px rgba(15, 23, 42, 0.22);
}

.exam-shell__help-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0.85rem 1rem;
  border-bottom: 1px solid var(--color-border);
}

.exam-shell__help-title {
  margin: 0;
  font-size: 1rem;
}

.exam-shell__help-close {
  width: 1.9rem;
  height: 1.9rem;
  background: transparent;
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-text-muted);
  font-size: 1.1rem;
  cursor: pointer;
}

.exam-shell__help-body {
  display: grid;
  gap: 0.55rem;
  padding: 0.95rem 1rem 1.1rem;
}

.exam-shell__help-line {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.88rem;
  line-height: 1.7;
}

@media (max-width: 899px) {
  .exam-shell {
    height: auto;
    min-height: 100vh;
    min-height: 100dvh;
    overflow: visible;
  }

  .exam-shell__header {
    flex: 0 0 auto;
    flex-wrap: wrap;
    gap: 0.35rem 0.4rem;
    height: auto;
    min-height: 56px;
    padding: 0.35rem 0.55rem;
  }

  .exam-shell__subtitle {
    display: none;
  }

  .exam-shell__timer {
    min-width: 4.7rem;
    font-size: 0.86rem;
  }

  .exam-shell__tabs {
    position: sticky;
    top: 0;
    z-index: 20;
    display: flex;
  }

  .exam-shell__body {
    flex: 0 0 auto;
    grid-template-columns: minmax(0, 1fr);
  }

  .exam-shell__pane {
    overflow: visible;
  }

  .exam-shell__pane--material {
    border-right: 0;
    border-bottom: 1px solid var(--color-border);
  }

  .exam-shell__footer {
    position: sticky;
    bottom: 0;
    z-index: 25;
  }
}
</style>
