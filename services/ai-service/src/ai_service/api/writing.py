"""`POST /v1/writing/review` — deterministic writing review used by business-api (T85).

The response body mirrors `WritingReportDto` in
`services/java/business-api/.../writing/dto/WritingReportDto.java` field by field
(camelCase), so the Java provider can deserialize it without a translation layer.
"""

from __future__ import annotations

from fastapi import APIRouter, HTTPException, status
from pydantic import BaseModel, Field

from ai_service.writing.analyzer import TaskType, analyze

router = APIRouter(prefix="/v1/writing", tags=["writing"])

#: Hard cap on one submission. An IELTS essay is ~400 words at most; anything far beyond that is a
#: client bug or abuse, and refusing it keeps the pure-Python scorer bounded (no model cost, but the
#: worker thread and the request body are still finite resources).
MAX_ESSAY_CHARS = 20_000


class WritingReviewRequest(BaseModel):
    taskType: TaskType = Field(description="TASK1 (report/letter) or TASK2 (essay)")
    promptText: str = Field(default="", description="The IELTS prompt the student answered")
    essayText: str = Field(
        min_length=1, max_length=MAX_ESSAY_CHARS, description="The submitted essay"
    )


class WritingCriterion(BaseModel):
    criterion: str
    label: str
    estimate: float
    comment: str


class WritingIssue(BaseModel):
    criterion: str
    message: str
    evidence: str


class WritingLanguageExample(BaseModel):
    original: str
    suggestion: str
    reason: str


class WritingReport(BaseModel):
    overallEstimate: float
    confidenceOrLimitations: str
    wordCount: int
    paragraphCount: int
    criteria: list[WritingCriterion]
    strengths: list[str]
    issues: list[WritingIssue]
    actionableSuggestions: list[str]
    languageExamples: list[WritingLanguageExample]


@router.post(
    "/review",
    response_model=WritingReport,
    summary="Deterministic writing review (heuristic, not an official band score)",
)
def review(request: WritingReviewRequest) -> WritingReport:
    if not request.essayText.strip():
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY, detail="essayText must not be blank"
        )
    task_type: TaskType = request.taskType if request.taskType in ("TASK1", "TASK2") else "TASK2"
    report = analyze(task_type, request.essayText)
    return WritingReport(
        overallEstimate=report.overall_estimate,
        confidenceOrLimitations=report.confidence_or_limitations,
        wordCount=report.word_count,
        paragraphCount=report.paragraph_count,
        criteria=[
            WritingCriterion(
                criterion=c.criterion, label=c.label, estimate=c.estimate, comment=c.comment
            )
            for c in report.criteria
        ],
        strengths=list(report.strengths),
        issues=[
            WritingIssue(criterion=i.criterion, message=i.message, evidence=i.evidence)
            for i in report.issues
        ],
        actionableSuggestions=list(report.actionable_suggestions),
        languageExamples=[
            WritingLanguageExample(original=e.original, suggestion=e.suggestion, reason=e.reason)
            for e in report.language_examples
        ],
    )
