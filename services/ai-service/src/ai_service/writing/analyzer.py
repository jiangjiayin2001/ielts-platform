"""Deterministic writing-review heuristics for the AI service (T85).

This module is a deliberately small, dependency-free scorer used by the
`POST /v1/writing/review` endpoint. It mirrors the *shape* of the business API's
`WritingReportDto` so the Java side can map it field by field, but it is an
independent heuristic: scores are NOT guaranteed to match the Java rule engine
value for value. Callers must keep `confidenceOrLimitations` in the report.
"""

from __future__ import annotations

import re
from dataclasses import dataclass
from typing import Final, Literal

TaskType = Literal["TASK1", "TASK2"]

CRITERION_TASK_ACHIEVEMENT: Final = "TASK_ACHIEVEMENT"
CRITERION_COHERENCE_COHESION: Final = "COHERENCE_COHESION"
CRITERION_LEXICAL_RESOURCE: Final = "LEXICAL_RESOURCE"
CRITERION_GRAMMATICAL_RANGE_ACCURACY: Final = "GRAMMATICAL_RANGE_ACCURACY"

LIMITATIONS_NOTE: Final = (
    "ai-service 启发式估算，非官方雅思分数；与 business-api 的规则引擎为两套独立实现，"
    "同文可能得到不同分值。"
)

_CONNECTORS: Final = (
    "however",
    "moreover",
    "furthermore",
    "therefore",
    "thus",
    "whereas",
    "although",
    "because",
    "consequently",
    "in addition",
    "for instance",
    "for example",
    "on the other hand",
    "in conclusion",
    "to sum up",
    "nevertheless",
    "meanwhile",
    "besides",
)

_INTRO_MARKERS: Final = ("nowadays", "in recent years", "it is often", "there is", "there are")
_CONCLUSION_MARKERS: Final = ("in conclusion", "to conclude", "to sum up", "overall")

_COMMON_ERRORS: Final = (
    "alot",
    "peoples",
    "informations",
    "advices",
    "discuss about",
    "more better",
    "most easiest",
)

_WORD_RE: Final = re.compile(r"[A-Za-z][A-Za-z']*")


@dataclass(frozen=True)
class Criterion:
    criterion: str
    label: str
    estimate: float
    comment: str


@dataclass(frozen=True)
class Issue:
    criterion: str
    message: str
    evidence: str


@dataclass(frozen=True)
class LanguageExample:
    original: str
    suggestion: str
    reason: str


@dataclass(frozen=True)
class Report:
    overall_estimate: float
    confidence_or_limitations: str
    word_count: int
    paragraph_count: int
    criteria: tuple[Criterion, ...]
    strengths: tuple[str, ...]
    issues: tuple[Issue, ...]
    actionable_suggestions: tuple[str, ...]
    language_examples: tuple[LanguageExample, ...]


def recommended_words(task_type: TaskType) -> int:
    return 150 if task_type == "TASK1" else 250


def _clamp(value: float) -> float:
    """Round to the nearest 0.5 band and clamp into the supported 3.0-8.0 window."""

    rounded = round(value * 2) / 2
    return max(3.0, min(8.0, rounded))


def _paragraphs(text: str) -> list[str]:
    blocks = re.split(r"\n\s*\n", text.strip())
    return [block.strip() for block in blocks if block.strip()]


def _sentences(text: str) -> list[str]:
    return [part.strip() for part in re.split(r"(?<=[.!?])\s+", text.strip()) if part.strip()]


def _words(text: str) -> list[str]:
    return _WORD_RE.findall(text)


def analyze(task_type: TaskType, essay_text: str) -> Report:
    """Score ``essay_text`` against the four IELTS writing criteria."""

    words = _words(essay_text)
    word_count = len(words)
    paragraphs = _paragraphs(essay_text)
    sentences = _sentences(essay_text)
    lowered = essay_text.lower()
    recommended = recommended_words(task_type)

    issues: list[Issue] = []
    strengths: list[str] = []
    suggestions: list[str] = []

    # --- Task achievement -------------------------------------------------
    task_score = 6.0
    if word_count < recommended:
        task_score = 5.0 if word_count >= recommended / 2 else 4.5
        issues.append(
            Issue(
                criterion=CRITERION_TASK_ACHIEVEMENT,
                message=f"字数 {word_count} 低于建议的 {recommended} 词。",
                evidence=essay_text.strip()[:80],
            )
        )
        suggestions.append(f"把正文补到至少 {recommended} 词，并保留一段明确的结论。")
    if (
        len(paragraphs) >= 4
        and any(m in lowered for m in _INTRO_MARKERS)
        and any(m in lowered for m in _CONCLUSION_MARKERS)
    ):
        task_score = min(8.0, task_score + 0.5)
        strengths.append("段落结构完整，有引入与结论。")

    # --- Coherence and cohesion -------------------------------------------
    connector_hits = sum(1 for term in _CONNECTORS if term in lowered)
    coherence_score = 5.0
    if connector_hits >= 6:
        coherence_score = 6.5
        strengths.append(f"使用了 {connector_hits} 类衔接表达。")
    elif connector_hits <= 1:
        coherence_score = 4.5
        issues.append(
            Issue(
                criterion=CRITERION_COHERENCE_COHESION,
                message="衔接表达过少，段落之间缺少过渡。",
                evidence="; ".join(sentences[:2]),
            )
        )
        suggestions.append("在段落开头补 however / therefore / for instance 这类过渡词。")
    if len(paragraphs) >= 4:
        coherence_score = min(8.0, coherence_score + 0.5)

    # --- Lexical resource -------------------------------------------------
    unique = {w.lower() for w in words}
    ttr = (len(unique) / word_count) if word_count else 0.0
    lexical_score = 6.5 if ttr >= 0.55 else 5.5
    if ttr < 0.45 and word_count >= 30:
        issues.append(
            Issue(
                criterion=CRITERION_LEXICAL_RESOURCE,
                message=f"词汇重复度偏高（type-token ratio {ttr:.2f}）。",
                evidence=essay_text.strip()[:80],
            )
        )
        suggestions.append("用同义替换重复出现的高频实词。")

    # --- Grammatical range and accuracy -----------------------------------
    grammar_score = 6.5
    hits = [term for term in _COMMON_ERRORS if term in lowered]
    if hits:
        grammar_score = max(3.0, grammar_score - 0.5 * len(hits))
        issues.append(
            Issue(
                criterion=CRITERION_GRAMMATICAL_RANGE_ACCURACY,
                message="命中常见错误：" + "、".join(hits),
                evidence="、".join(hits),
            )
        )
        suggestions.append("先清掉常见错误清单里的固定搭配。")

    criteria = (
        Criterion(
            CRITERION_TASK_ACHIEVEMENT,
            "任务完成度",
            _clamp(task_score),
            f"{word_count} 词 / {len(paragraphs)} 段（建议 {recommended} 词）。",
        ),
        Criterion(
            CRITERION_COHERENCE_COHESION,
            "连贯与衔接",
            _clamp(coherence_score),
            f"命中 {connector_hits} 类衔接表达。",
        ),
        Criterion(
            CRITERION_LEXICAL_RESOURCE,
            "词汇丰富度",
            _clamp(lexical_score),
            f"type-token ratio {ttr:.2f}。",
        ),
        Criterion(
            CRITERION_GRAMMATICAL_RANGE_ACCURACY,
            "语法多样性与准确性",
            _clamp(grammar_score),
            "按常见错误表扣分。" if hits else "未命中常见错误表。",
        ),
    )

    overall = round(sum(c.estimate for c in criteria) / len(criteria) * 2) / 2
    if word_count < recommended:
        overall = min(overall, 5.0)
    overall = min(8.0, overall)

    longest = max(sentences, key=len) if sentences else ""
    examples: tuple[LanguageExample, ...] = ()
    if longest:
        examples = (
            LanguageExample(
                original=longest,
                suggestion=longest,
                reason=(
                    "ai-service 未做改写，仅回填原句用于展示；改写建议由规则引擎或模型版本提供。"
                ),
            ),
        )

    return Report(
        overall_estimate=overall,
        confidence_or_limitations=LIMITATIONS_NOTE,
        word_count=word_count,
        paragraph_count=len(paragraphs),
        criteria=criteria,
        strengths=tuple(strengths),
        issues=tuple(issues),
        actionable_suggestions=tuple(suggestions),
        language_examples=examples,
    )
