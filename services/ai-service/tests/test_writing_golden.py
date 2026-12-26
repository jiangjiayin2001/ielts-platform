"""Golden-corpus regression for the AI-service writing heuristic (T85).

The corpus in ``tests/golden/writing`` exists so that replacing the heuristic with a real
model has a baseline to compare against: whatever engine sits behind
``POST /v1/writing/review``, a weaker essay must never outscore a stronger one, the four
criteria must always be present, and every report must carry the non-official note.

These assertions describe *this* heuristic's documented bands (see
``docs/modules/writing.md`` §6); a future model is expected to keep the ordering and shape,
not the exact numbers.
"""

from __future__ import annotations

from pathlib import Path

from ai_service.writing.analyzer import (
    CRITERION_GRAMMATICAL_RANGE_ACCURACY,
    LIMITATIONS_NOTE,
    analyze,
)

GOLDEN_DIR = Path(__file__).parent / "golden" / "writing"


def _essay(name: str) -> str:
    return (GOLDEN_DIR / name).read_text(encoding="utf-8")


def test_weak_short_essay_is_capped_by_word_count() -> None:
    report = analyze("TASK2", _essay("weak_short.md"))

    assert report.word_count < 250
    assert report.overall_estimate <= 5.0
    assert len(report.criteria) == 4


def test_structured_essay_reaches_the_documented_band() -> None:
    report = analyze("TASK2", _essay("band6_structured.md"))

    assert report.word_count >= 250
    assert report.paragraph_count >= 4
    assert report.overall_estimate >= 6.0
    assert report.overall_estimate <= 8.0


def test_stronger_essay_never_scores_below_weaker_one() -> None:
    weak = analyze("TASK2", _essay("weak_short.md")).overall_estimate
    strong = analyze("TASK2", _essay("band6_structured.md")).overall_estimate

    assert strong > weak


def test_common_errors_lower_the_grammar_criterion() -> None:
    clean = analyze("TASK2", _essay("band6_structured.md"))
    flawed = analyze("TASK2", _essay("error_prone.md"))

    def grammar_score(report) -> float:
        for criterion in report.criteria:
            if criterion.criterion == CRITERION_GRAMMATICAL_RANGE_ACCURACY:
                return criterion.estimate
        raise AssertionError("grammar criterion missing")

    assert grammar_score(clean) > grammar_score(flawed)
    assert any(issue.criterion == CRITERION_GRAMMATICAL_RANGE_ACCURACY for issue in flawed.issues)


def test_task1_chart_essay_scores_in_band() -> None:
    report = analyze("TASK1", _essay("task1_chart.md"))

    assert report.word_count >= 150
    assert report.overall_estimate >= 5.5


def test_every_golden_report_declares_non_official_and_four_criteria() -> None:
    for essay in ("weak_short.md", "band6_structured.md", "error_prone.md", "task1_chart.md"):
        report = analyze("TASK2", _essay(essay))
        assert report.confidence_or_limitations == LIMITATIONS_NOTE
        assert [c.criterion for c in report.criteria] == [
            "TASK_ACHIEVEMENT",
            "COHERENCE_COHESION",
            "LEXICAL_RESOURCE",
            "GRAMMATICAL_RANGE_ACCURACY",
        ]
        assert 3.0 <= report.overall_estimate <= 8.0
