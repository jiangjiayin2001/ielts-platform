"""Tests for the deterministic writing review endpoint (T85)."""

from fastapi.testclient import TestClient

from ai_service.main import create_app

CLIENT = TestClient(create_app())

SHORT_ESSAY = "Some people think study abroad is good. I agree."

STRUCTURED_ESSAY = (
    "Nowadays, whether students should study abroad is often debated. Some people believe it "
    "broadens their horizons, for instance by exposing them to different teaching styles and "
    "assessment methods. However, others argue that the financial cost is too high for an "
    "ordinary family.\n\n"
    "On the one hand, international study clearly improves language proficiency, because daily "
    "life forces students to negotiate in a second language. Moreover, scholarship schemes have "
    "expanded in recent years, and many universities offer teaching assistantships that offset "
    "tuition. For example, several European institutions waive fees for graduate researchers who "
    "supervise undergraduate tutorials. Furthermore, part-time internships and campus jobs can "
    "cover living costs if students plan their timetable carefully. Finally, language exchange "
    "programmes pair newcomers with local students at almost no extra cost.\n\n"
    "On the other hand, staying local keeps family support close and reduces the risk of culture "
    "shock. Nevertheless, employers increasingly value cross-cultural experience, especially in "
    "consulting, trade and research. Although language barriers exist at first, most campuses "
    "provide preparatory courses and writing centres. Consequently, careful preparation matters "
    "more than the destination itself. Meanwhile, local universities also run exchange semesters, "
    "which give students a shorter and cheaper taste of study abroad.\n\n"
    "In conclusion, studying abroad is worthwhile when funding and preparation are in place. "
    "Therefore, students should compare tuition, living costs and scholarship chances before "
    "committing, and they should build academic language skills in advance. Overall, the "
    "decision is less about prestige and more about a realistic plan. Applicants should also "
    "check visa rules, health insurance and graduation timelines before they accept an offer.\n"
)


def test_short_essay_is_capped_by_word_count() -> None:
    response = CLIENT.post(
        "/v1/writing/review",
        json={"taskType": "TASK2", "promptText": "Discuss both views.", "essayText": SHORT_ESSAY},
    )
    assert response.status_code == 200
    body = response.json()
    assert body["wordCount"] < 250
    assert body["overallEstimate"] <= 5.0
    assert body["confidenceOrLimitations"]
    assert len(body["criteria"]) == 4
    assert {c["criterion"] for c in body["criteria"]} == {
        "TASK_ACHIEVEMENT",
        "COHERENCE_COHESION",
        "LEXICAL_RESOURCE",
        "GRAMMATICAL_RANGE_ACCURACY",
    }


def test_structured_essay_reaches_recommended_length_and_scores_higher() -> None:
    response = CLIENT.post(
        "/v1/writing/review",
        json={
            "taskType": "TASK2",
            "promptText": "Discuss both views.",
            "essayText": STRUCTURED_ESSAY,
        },
    )
    assert response.status_code == 200
    body = response.json()
    assert body["wordCount"] >= 250
    assert body["paragraphCount"] == 4
    assert body["overallEstimate"] >= 6.0
    assert any("衔接" in s for s in body["strengths"])


def test_common_errors_deduct_grammar_and_appear_as_issue() -> None:
    response = CLIENT.post(
        "/v1/writing/review",
        json={
            "taskType": "TASK1",
            "promptText": "Describe the chart.",
            "essayText": "The chart shows alot of peoples and informations. It is more better.",
        },
    )
    assert response.status_code == 200
    body = response.json()
    criteria = {c["criterion"]: c["estimate"] for c in body["criteria"]}
    assert criteria["GRAMMATICAL_RANGE_ACCURACY"] < 6.5
    assert any(i["criterion"] == "GRAMMATICAL_RANGE_ACCURACY" for i in body["issues"])


def test_blank_essay_is_rejected() -> None:
    response = CLIENT.post(
        "/v1/writing/review",
        json={"taskType": "TASK2", "promptText": "Discuss.", "essayText": "   "},
    )
    assert response.status_code == 422


def test_oversized_essay_is_rejected_before_scoring() -> None:
    """A body far beyond any real essay is refused, not silently scored (T88 hardening)."""

    essay = "word " * 5_000  # 25k chars, above MAX_ESSAY_CHARS
    response = CLIENT.post(
        "/v1/writing/review",
        json={"taskType": "TASK2", "promptText": "Discuss.", "essayText": essay},
    )
    assert response.status_code == 422


def test_essay_at_the_limit_is_still_accepted() -> None:
    from ai_service.api.writing import MAX_ESSAY_CHARS

    essay = "a " * (MAX_ESSAY_CHARS // 2)
    response = CLIENT.post(
        "/v1/writing/review",
        json={"taskType": "TASK2", "promptText": "Discuss.", "essayText": essay},
    )
    assert response.status_code == 200
    assert response.json()["wordCount"] > 0
