<script lang="ts">
/** 详情抽屉要吃的数据：只列真实存在的字段，缺什么就不显示什么，不编造派生词或词根。 */
export interface WordDetailData {
  word: string
  phoneticUk?: string | null
  phoneticUs?: string | null
  partOfSpeech?: string | null
  meaningCn?: string | null
  meaningEn?: string | null
  exampleSentence?: string | null
  exampleTranslation?: string | null
  collocation?: string | null
  tags?: string[]
  cefr?: string | null
  topicLabel?: string | null
  mastered?: boolean | null
  /** 词库插图（Twemoji 图标）；没有就不渲染，绝不拿字母或占位图凑数。 */
  illustrationUrl?: string | null
}
</script>

<script setup lang="ts">
import { onBeforeUnmount, onMounted } from 'vue'

withDefaults(
  defineProps<{
    detail: WordDetailData
    favorited?: boolean
    busy?: boolean
    hasPrev?: boolean
    hasNext?: boolean
    /** 学习状态文案，例如「学习中 · 第 2 阶段」；没有就不显示。 */
    stageLabel?: string
  }>(),
  { favorited: false, busy: false, hasPrev: false, hasNext: false, stageLabel: '' },
)

const emit = defineEmits<{
  close: []
  speak: [accent: 'word' | 'uk' | 'us']
  favorite: []
  prev: []
  next: []
}>()

function onKeydown(event: KeyboardEvent): void {
  if (event.key === 'Escape') emit('close')
}

onMounted(() => window.addEventListener('keydown', onKeydown))
onBeforeUnmount(() => window.removeEventListener('keydown', onKeydown))
</script>

<template>
  <div
    class="detail"
    role="dialog"
    aria-modal="true"
    aria-label="单词详情"
    data-testid="word-detail"
  >
    <div class="detail__backdrop" @click="emit('close')"></div>
    <aside class="detail__panel">
      <header class="detail__bar">
        <p class="detail__eyebrow">单词详情</p>
        <button
          type="button"
          class="detail__close"
          aria-label="关闭"
          data-testid="word-detail-close"
          @click="emit('close')"
        >
          ✕
        </button>
      </header>

      <div class="detail__body">
        <img
          v-if="detail.illustrationUrl"
          :src="detail.illustrationUrl"
          alt=""
          class="detail__illustration"
          data-testid="word-detail-illustration"
        />
        <div class="detail__word-line">
          <h2 class="detail__word" data-testid="word-detail-word">{{ detail.word }}</h2>
          <button
            type="button"
            class="detail__speak"
            aria-label="播放单词发音"
            data-testid="word-detail-speak"
            @click="emit('speak', 'word')"
          >
            <span aria-hidden="true">🔊</span>
          </button>
        </div>

        <div class="detail__meta">
          <button
            v-if="detail.phoneticUk"
            type="button"
            class="detail__accent"
            aria-label="播放英式发音"
            data-testid="word-detail-speak-uk"
            @click="emit('speak', 'uk')"
          >
            <span class="detail__accent-tag">英</span>{{ detail.phoneticUk }}
          </button>
          <button
            v-if="detail.phoneticUs"
            type="button"
            class="detail__accent"
            aria-label="播放美式发音"
            data-testid="word-detail-speak-us"
            @click="emit('speak', 'us')"
          >
            <span class="detail__accent-tag">美</span>{{ detail.phoneticUs }}
          </button>
          <span v-if="detail.partOfSpeech" class="detail__pos">{{ detail.partOfSpeech }}</span>
        </div>

        <ul v-if="detail.cefr || stageLabel || (detail.tags ?? []).length" class="detail__chips">
          <li v-if="stageLabel" class="detail__chip detail__chip--stage">{{ stageLabel }}</li>
          <li v-if="detail.cefr" class="detail__chip">CEFR {{ detail.cefr }}</li>
          <li v-if="detail.topicLabel" class="detail__chip">{{ detail.topicLabel }}</li>
          <li v-for="tag in detail.tags ?? []" :key="tag" class="detail__chip">{{ tag }}</li>
        </ul>

        <section class="detail__block">
          <h3 class="detail__title">释义</h3>
          <p v-if="detail.meaningCn" class="detail__meaning" data-testid="word-detail-meaning">
            {{ detail.meaningCn }}
          </p>
          <p v-if="detail.meaningEn" class="detail__en" data-testid="word-detail-en">
            {{ detail.meaningEn }}
          </p>
          <p v-if="!detail.meaningCn && !detail.meaningEn" class="detail__empty">
            这个词还没有释义
          </p>
        </section>

        <section v-if="detail.exampleSentence" class="detail__block">
          <h3 class="detail__title">例句</h3>
          <p class="detail__example" data-testid="word-detail-example">
            {{ detail.exampleSentence }}
          </p>
          <p v-if="detail.exampleTranslation" class="detail__example-cn">
            {{ detail.exampleTranslation }}
          </p>
        </section>

        <section v-if="detail.collocation" class="detail__block">
          <h3 class="detail__title">常见搭配</h3>
          <p class="detail__collocation" data-testid="word-detail-collocation">
            {{ detail.collocation }}
          </p>
        </section>

        <!-- 调用方要插的附加内容（比如词库页的「收藏到哪个分类」面板）。 -->
        <slot name="extra" />
      </div>

      <footer class="detail__foot">
        <button
          type="button"
          class="detail__favorite"
          :class="{ 'detail__favorite--on': favorited }"
          :disabled="busy"
          :aria-pressed="favorited ? 'true' : 'false'"
          data-testid="word-detail-favorite"
          @click="emit('favorite')"
        >
          <span aria-hidden="true">{{ favorited ? '★' : '☆' }}</span>
          {{ favorited ? '已收藏' : '加入生词本' }}
        </button>
        <div v-if="hasPrev || hasNext" class="detail__nav">
          <button
            type="button"
            class="detail__nav-button"
            :disabled="!hasPrev"
            data-testid="word-detail-prev"
            @click="emit('prev')"
          >
            上一个
          </button>
          <button
            type="button"
            class="detail__nav-button"
            :disabled="!hasNext"
            data-testid="word-detail-next"
            @click="emit('next')"
          >
            下一个
          </button>
        </div>
      </footer>
    </aside>
  </div>
</template>

<style scoped>
.detail {
  position: fixed;
  inset: 0;
  z-index: 90;
  display: flex;
  justify-content: flex-end;
}

.detail__backdrop {
  position: absolute;
  inset: 0;
  background: var(--color-backdrop);
}

.detail__panel {
  position: relative;
  display: grid;
  grid-template-rows: auto minmax(0, 1fr) auto;
  width: min(100%, 26rem);
  height: 100%;
  background: var(--color-surface);
  box-shadow: -0.5rem 0 2rem rgba(15, 23, 42, 0.16);
  animation: drawer-in 0.18s ease-out;
}

.detail__bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--space-4) var(--space-5);
  border-bottom: 1px solid var(--color-border);
}

.detail__eyebrow {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.8rem;
  font-weight: 600;
}

.detail__close {
  padding: 0.2rem 0.45rem;
  color: var(--color-text-muted);
  background: transparent;
  border: none;
  border-radius: var(--radius-sm);
  font-size: 0.95rem;
  cursor: pointer;
}

.detail__close:hover {
  color: var(--color-text);
  background: var(--color-surface-muted);
}

.detail__body {
  display: grid;
  gap: var(--space-4);
  align-content: start;
  padding: var(--space-5);
  overflow-y: auto;
}

.detail__illustration {
  width: 5rem;
  height: 5rem;
  padding: 0.2rem;
  background: #f8f4ea;
  border-radius: 16px;
  object-fit: contain;
}

.detail__word-line {
  display: flex;
  gap: var(--space-2);
  align-items: baseline;
}

.detail__word {
  margin: 0;
  font-size: 1.9rem;
  font-weight: 700;
  letter-spacing: -0.02em;
}

.detail__speak {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 1.75rem;
  height: 1.75rem;
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border: none;
  border-radius: 999px;
  font-size: 0.9rem;
  cursor: pointer;
}

.detail__meta {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: center;
}

.detail__accent {
  display: inline-flex;
  gap: 0.3rem;
  align-items: center;
  padding: 0.1rem 0.35rem;
  color: var(--color-text-muted);
  background: transparent;
  border: none;
  border-radius: var(--radius-sm);
  font-family: inherit;
  font-size: 0.88rem;
  cursor: pointer;
}

.detail__accent:hover {
  color: var(--color-primary);
}

.detail__accent-tag {
  padding: 0.02rem 0.28rem;
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-radius: 4px;
  font-size: 0.7rem;
  font-weight: 700;
}

.detail__pos {
  color: var(--color-text-subtle);
  font-size: 0.85rem;
  font-style: italic;
}

.detail__chips {
  display: flex;
  flex-wrap: wrap;
  gap: 0.35rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.detail__chip {
  padding: 0.1rem 0.5rem;
  color: var(--color-text-muted);
  background: var(--color-surface-muted);
  border-radius: 999px;
  font-size: 0.75rem;
}

.detail__chip--stage {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  font-weight: 600;
}

.detail__block {
  display: grid;
  gap: var(--space-2);
  padding-top: var(--space-3);
  border-top: 1px solid var(--color-border);
}

.detail__title {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.78rem;
  font-weight: 700;
  letter-spacing: 0.04em;
}

.detail__meaning {
  margin: 0;
  font-size: 1.05rem;
  font-weight: 600;
  line-height: 1.5;
}

.detail__en {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.9rem;
  line-height: 1.6;
}

.detail__example {
  margin: 0;
  font-size: 0.92rem;
  line-height: 1.7;
}

.detail__example-cn {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.86rem;
  line-height: 1.6;
}

.detail__collocation {
  margin: 0;
  color: var(--color-text);
  font-size: 0.88rem;
  font-weight: 500;
  line-height: 1.6;
}

.detail__empty {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.86rem;
}

.detail__foot {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
  justify-content: space-between;
  padding: var(--space-3) var(--space-5);
  border-top: 1px solid var(--color-border);
}

.detail__favorite {
  display: inline-flex;
  gap: 0.3rem;
  align-items: center;
  padding: 0.45rem 1rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  font-family: inherit;
  font-size: 0.85rem;
  font-weight: 600;
  cursor: pointer;
}

.detail__favorite--on {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
}

.detail__favorite:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.detail__nav {
  display: flex;
  gap: var(--space-2);
}

.detail__nav-button {
  padding: 0.4rem 0.8rem;
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-family: inherit;
  font-size: 0.82rem;
  font-weight: 600;
  cursor: pointer;
}

.detail__nav-button:hover:not(:disabled) {
  color: var(--color-primary);
  border-color: var(--color-primary);
}

.detail__nav-button:disabled {
  cursor: not-allowed;
  opacity: 0.45;
}

@keyframes drawer-in {
  from {
    transform: translateX(16px);
    opacity: 0;
  }

  to {
    transform: none;
    opacity: 1;
  }
}

@media (prefers-reduced-motion: reduce) {
  .detail__panel {
    animation: none;
  }
}

@media (max-width: 720px) {
  .detail {
    align-items: flex-end;
  }

  .detail__panel {
    width: 100%;
    height: min(88%, 40rem);
    border-radius: var(--radius-lg) var(--radius-lg) 0 0;
  }

  .detail__body {
    padding: var(--space-4);
  }
}
</style>
