package com.ielts.platform.business.vocabulary.api;

import com.ielts.platform.business.admin.dto.AdminErrorCodes;
import com.ielts.platform.business.admin.vocabulary.repository.AdminVocabularyRepository;
import com.ielts.platform.business.identity.api.InMemoryIdentityRepositories;
import com.ielts.platform.business.identity.domain.AuthErrorCodes;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.identity.service.AccessTokenService;
import com.ielts.platform.business.vocabulary.domain.VocabularyAnswerLogRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyBookDetailRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyBookRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyBookStatRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyCustomBookWordRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyErrorCodes;
import com.ielts.platform.business.vocabulary.domain.VocabularyDistractorRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyFavoriteItemRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyFavoriteRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyFolderRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyFolderSummaryRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyNotebookRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyProgressRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyReviewRow;
import com.ielts.platform.business.vocabulary.domain.VocabularySettingsRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyStateCountRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyStudyWordRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyTagRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyTodayRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyTopicStatRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWordBookRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWordRow;
import com.ielts.platform.business.vocabulary.repository.VocabularyRepository;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HTTP-level authorization and contract tests of the vocabulary slice: real security filter
 * chain, method security, MockMvc and in-memory repositories (no database or Redis connection).
 */
@SpringBootTest(properties = {
        "spring.datasource.password=test-only-password",
        "spring.data.redis.password=test-only-password",
        "app.redis.monitor.enabled=false",
        "spring.config.import=optional:configtree:/run/secrets/"
})
@AutoConfigureMockMvc
@Import(VocabularyAuthorizationTest.FakeVocabularyConfiguration.class)
class VocabularyAuthorizationTest {

    private static final String CLIENT_IP = "203.0.113.88";
    private static final UUID ADMIN_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID STUDENT_ID = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID OTHER_STUDENT_ID = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final UUID WORD_ONE_ID = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private static final UUID WORD_TWO_ID = UUID.fromString("55555555-5555-4555-8555-555555555555");
    private static final UUID WORD_THREE_ID = UUID.fromString("66666666-6666-4666-8666-666666666666");
    private static final UUID UNKNOWN_WORD_ID = UUID.fromString("99999999-9999-4999-8999-999999999999");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccessTokenService accessTokenService;

    @Autowired
    private InMemoryVocabularyStore fakeVocabulary;

    @BeforeEach
    void resetState() {
        fakeVocabulary.clear();
    }

    @Test
    void anonymousGetTodayReturns401Unauthorized() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/vocabulary/today")
                        .header("X-Forwarded-For", CLIENT_IP))
                .andExpect(status().isUnauthorized())
                .andReturn();

        assertErrorEnvelope(result, AuthErrorCodes.UNAUTHORIZED, 401);
        assertNoStore(result);
    }

    @Test
    void adminTokenGetTodayReturns403Forbidden() throws Exception {
        MvcResult result = mockMvc.perform(
                        authenticatedGet("/api/v1/vocabulary/today", ADMIN_ID, UserRole.ADMIN))
                .andExpect(status().isForbidden())
                .andReturn();

        assertErrorEnvelope(result, AdminErrorCodes.FORBIDDEN, 403);
        assertNoStore(result);
    }

    @Test
    void studentGetTodayReturnsSeededWordsWithNoStore() throws Exception {
        fakeVocabulary.seedWord(word(WORD_ONE_ID, "benefit"));
        fakeVocabulary.seedWord(word(WORD_TWO_ID, "climate"));

        MvcResult result = mockMvc.perform(
                        authenticatedGet("/api/v1/vocabulary/today?limit=5", STUDENT_ID, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();

        assertNoStore(result);
        DocumentContext json = JsonPath.parse(result.getResponse().getContentAsString());
        assertThat(json.read("$.data.items", List.class)).hasSize(2);
        assertThat((String) json.read("$.data.items[0].word")).isEqualTo("benefit");
        assertThat((Integer) json.read("$.data.dueCount")).isZero();
        assertThat((Integer) json.read("$.data.newCount")).isEqualTo(2);
        assertThat((Integer) json.read("$.data.learnedCount")).isZero();
        assertThat((Boolean) json.read("$.data.items[0].dueNow")).isFalse();
        assertThat((Boolean) json.read("$.data.items[0].favorited")).isFalse();
    }

    @Test
    void studentReviewAdvancesStageAndProgressReflectsIt() throws Exception {
        fakeVocabulary.seedWord(word(WORD_ONE_ID, "benefit"));
        fakeVocabulary.seedWord(word(WORD_TWO_ID, "climate"));

        MvcResult review = mockMvc.perform(authenticatedPost(
                        "/api/v1/vocabulary/" + WORD_ONE_ID + "/review",
                        STUDENT_ID, UserRole.STUDENT, "{\"result\":\"KNOWN\"}"))
                .andExpect(status().isOk())
                .andReturn();
        assertNoStore(review);
        DocumentContext reviewJson = JsonPath.parse(review.getResponse().getContentAsString());
        assertThat((String) reviewJson.read("$.data.wordId")).isEqualTo(WORD_ONE_ID.toString());
        assertThat((Integer) reviewJson.read("$.data.stage")).isEqualTo(1);
        assertThat((Integer) reviewJson.read("$.data.correctCount")).isEqualTo(1);
        assertThat((Integer) reviewJson.read("$.data.wrongCount")).isZero();
        assertThat((String) reviewJson.read("$.data.nextReviewAt")).endsWith("Z");

        MvcResult progress = mockMvc.perform(
                        authenticatedGet("/api/v1/vocabulary/progress", STUDENT_ID, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();
        assertNoStore(progress);
        DocumentContext progressJson = JsonPath.parse(progress.getResponse().getContentAsString());
        assertThat((Integer) progressJson.read("$.data.totalWords")).isEqualTo(2);
        assertThat((Integer) progressJson.read("$.data.learningCount")).isEqualTo(1);
        assertThat((Integer) progressJson.read("$.data.masteredCount")).isZero();
        assertThat((Integer) progressJson.read("$.data.todayReviewedCount")).isEqualTo(1);
    }

    @Test
    void studentReviewOfUnknownWordReturns404() throws Exception {
        MvcResult result = mockMvc.perform(authenticatedPost(
                        "/api/v1/vocabulary/" + UNKNOWN_WORD_ID + "/review",
                        STUDENT_ID, UserRole.STUDENT, "{\"result\":\"KNOWN\"}"))
                .andExpect(status().isNotFound())
                .andReturn();

        assertErrorEnvelope(result, VocabularyErrorCodes.WORD_NOT_FOUND, 404);
        assertNoStore(result);
    }

    @Test
    void adminVocabularyManagementRequiresAdminRole() throws Exception {
        fakeVocabulary.seedWord(word(WORD_ONE_ID, "benefit"));

        mockMvc.perform(authenticatedGet("/api/v1/admin/vocabulary", STUDENT_ID, UserRole.STUDENT))
                .andExpect(status().isForbidden());

        MvcResult anonymous = mockMvc.perform(get("/api/v1/admin/vocabulary"))
                .andExpect(status().isUnauthorized())
                .andReturn();
        assertErrorEnvelope(anonymous, AuthErrorCodes.UNAUTHORIZED, 401);

        MvcResult admin = mockMvc.perform(
                        authenticatedGet("/api/v1/admin/vocabulary?keyword=ben&page=0&pageSize=10",
                                ADMIN_ID, UserRole.ADMIN))
                .andExpect(status().isOk())
                .andReturn();
        assertNoStore(admin);
        DocumentContext json = JsonPath.parse(admin.getResponse().getContentAsString());
        assertThat(json.read("$.data.items", List.class)).hasSize(1);
        assertThat((String) json.read("$.data.items[0].word")).isEqualTo("benefit");
        assertThat((Integer) json.read("$.data.page.page")).isZero();
    }

    @Test
    void adminCreateWordSucceedsAndDuplicateReturns409() throws Exception {
        String body = "{\"word\":\"benefit\",\"phonetic\":\"/ˈbenɪfɪt/\",\"partOfSpeech\":\"n.\","
                + "\"meaningCn\":\"益处\",\"meaningEn\":\"an advantage\","
                + "\"exampleSentence\":\"Exercise has many benefits.\","
                + "\"exampleTranslation\":\"运动有很多益处。\",\"tags\":\"health\",\"level\":\"B2\"}";

        MvcResult created = mockMvc.perform(authenticatedPost(
                        "/api/v1/admin/vocabulary", ADMIN_ID, UserRole.ADMIN, body))
                .andExpect(status().isCreated())
                .andReturn();
        assertNoStore(created);
        DocumentContext createdJson = JsonPath.parse(created.getResponse().getContentAsString());
        String wordId = createdJson.read("$.data.wordId");
        assertThat(wordId).isNotBlank();
        assertThat(created.getResponse().getHeader(HttpHeaders.LOCATION))
                .isEqualTo("/api/v1/admin/vocabulary/" + wordId);
        assertThat((String) createdJson.read("$.data.level")).isEqualTo("B2");

        MvcResult duplicate = mockMvc.perform(authenticatedPost(
                        "/api/v1/admin/vocabulary", ADMIN_ID, UserRole.ADMIN, body))
                .andExpect(status().isConflict())
                .andReturn();
        assertErrorEnvelope(duplicate, VocabularyErrorCodes.ADMIN_WORD_EXISTS, 409);
        assertNoStore(duplicate);
    }

    @Test
    void customBookEndpointsAreStudentOwnedAndRejectDuplicateNames() throws Exception {
        String body = "{\"name\":\"我的冲刺词书\",\"description\":\"只收真题高频\",\"level\":\"B2\"}";

        MvcResult created = mockMvc.perform(authenticatedPost(
                        "/api/v1/vocabulary/custom-books", STUDENT_ID, UserRole.STUDENT, body))
                .andExpect(status().isOk())
                .andReturn();
        assertNoStore(created);
        assertThat(fakeVocabulary.countOwnedBooks(STUDENT_ID)).isEqualTo(1);

        MvcResult duplicate = mockMvc.perform(authenticatedPost(
                        "/api/v1/vocabulary/custom-books", STUDENT_ID, UserRole.STUDENT, body))
                .andExpect(status().isConflict())
                .andReturn();
        assertErrorEnvelope(duplicate, VocabularyErrorCodes.CUSTOM_BOOK_NAME_TAKEN, 409);

        // 管理员角色没有学员词汇端点权限，自建书同理。
        mockMvc.perform(authenticatedPost(
                        "/api/v1/vocabulary/custom-books", ADMIN_ID, UserRole.ADMIN, body))
                .andExpect(status().isForbidden());

        // 不是自己建的书：按 404 处理，避免泄露别人有哪些自建书。
        UUID foreignBook = UUID.fromString("c2000000-0000-4000-8000-000000000002");
        fakeVocabulary.createCustomBook(
                foreignBook, "foreign-book", "别人的书", null, "B1", "IELTS", 10, ADMIN_ID);
        MvcResult foreign = mockMvc.perform(authenticatedDelete(
                        "/api/v1/vocabulary/custom-books/" + foreignBook,
                        STUDENT_ID, UserRole.STUDENT))
                .andExpect(status().isNotFound())
                .andReturn();
        assertErrorEnvelope(foreign, VocabularyErrorCodes.CUSTOM_BOOK_NOT_FOUND, 404);
    }

    @Test
    void adminPatchAndDeleteWordUpdateTheStore() throws Exception {        fakeVocabulary.seedWord(word(WORD_ONE_ID, "benefit"));

        MvcResult patched = mockMvc.perform(authenticatedPatch(
                        "/api/v1/admin/vocabulary/" + WORD_ONE_ID,
                        ADMIN_ID, UserRole.ADMIN, "{\"meaningCn\":\"好处\"}"))
                .andExpect(status().isOk())
                .andReturn();
        DocumentContext patchedJson = JsonPath.parse(patched.getResponse().getContentAsString());
        assertThat((String) patchedJson.read("$.data.meaningCn")).isEqualTo("好处");
        assertThat((String) patchedJson.read("$.data.word")).isEqualTo("benefit");

        MvcResult deleted = mockMvc.perform(authenticatedDelete(
                        "/api/v1/admin/vocabulary/" + WORD_ONE_ID, ADMIN_ID, UserRole.ADMIN))
                .andExpect(status().isOk())
                .andReturn();
        DocumentContext deletedJson = JsonPath.parse(deleted.getResponse().getContentAsString());
        assertThat((String) deletedJson.read("$.data.wordId")).isEqualTo(WORD_ONE_ID.toString());

        MvcResult missing = mockMvc.perform(authenticatedDelete(
                        "/api/v1/admin/vocabulary/" + WORD_ONE_ID, ADMIN_ID, UserRole.ADMIN))
                .andExpect(status().isNotFound())
                .andReturn();
        assertErrorEnvelope(missing, VocabularyErrorCodes.ADMIN_WORD_NOT_FOUND, 404);
    }

    @Test
    void adminImportSkipsExistingWords() throws Exception {
        fakeVocabulary.seedWord(word(WORD_ONE_ID, "benefit"));
        String body = "{\"words\":["
                + "{\"word\":\"benefit\",\"meaningCn\":\"益处\"},"
                + "{\"word\":\"climate\",\"meaningCn\":\"气候\"},"
                + "{\"word\":\"Climate\",\"meaningCn\":\"气候\"}"
                + "]}";

        MvcResult result = mockMvc.perform(authenticatedPost(
                        "/api/v1/admin/vocabulary/import", ADMIN_ID, UserRole.ADMIN, body))
                .andExpect(status().isOk())
                .andReturn();

        DocumentContext json = JsonPath.parse(result.getResponse().getContentAsString());
        assertThat((Integer) json.read("$.data.imported")).isEqualTo(1);
        assertThat((Integer) json.read("$.data.skipped")).isEqualTo(2);
        assertThat(fakeVocabulary.storedWords()).hasSize(2);
    }

    @Test
    void studentFavoriteIsIdempotentAndUnknownWordReturns404() throws Exception {
        fakeVocabulary.seedWord(word(WORD_ONE_ID, "benefit"));

        MvcResult first = mockMvc.perform(authenticatedPost(
                        "/api/v1/vocabulary/favorites",
                        STUDENT_ID, UserRole.STUDENT,
                        "{\"wordId\":\"" + WORD_ONE_ID + "\",\"note\":\"重点复习\"}"))
                .andExpect(status().isOk())
                .andReturn();
        assertNoStore(first);
        DocumentContext firstJson = JsonPath.parse(first.getResponse().getContentAsString());
        String favoriteId = firstJson.read("$.data.id");
        String createdAt = firstJson.read("$.data.createdAt");
        assertThat(favoriteId).isNotBlank();
        assertThat((String) firstJson.read("$.data.wordId")).isEqualTo(WORD_ONE_ID.toString());
        assertThat((String) firstJson.read("$.data.note")).isEqualTo("重点复习");
        assertThat(createdAt).endsWith("Z");

        MvcResult second = mockMvc.perform(authenticatedPost(
                        "/api/v1/vocabulary/favorites",
                        STUDENT_ID, UserRole.STUDENT,
                        "{\"wordId\":\"" + WORD_ONE_ID + "\",\"note\":\"新的备注\"}"))
                .andExpect(status().isOk())
                .andReturn();
        assertNoStore(second);
        DocumentContext secondJson = JsonPath.parse(second.getResponse().getContentAsString());
        assertThat((String) secondJson.read("$.data.id")).isEqualTo(favoriteId);
        assertThat((String) secondJson.read("$.data.note")).isEqualTo("重点复习");
        assertThat((String) secondJson.read("$.data.createdAt")).isEqualTo(createdAt);

        MvcResult unknown = mockMvc.perform(authenticatedPost(
                        "/api/v1/vocabulary/favorites",
                        STUDENT_ID, UserRole.STUDENT,
                        "{\"wordId\":\"" + UNKNOWN_WORD_ID + "\"}"))
                .andExpect(status().isNotFound())
                .andReturn();
        assertErrorEnvelope(unknown, VocabularyErrorCodes.WORD_NOT_FOUND, 404);
        assertNoStore(unknown);
    }

    @Test
    void studentDeleteFavoriteIs204EvenWhenNotFavorited() throws Exception {
        fakeVocabulary.seedWord(word(WORD_ONE_ID, "benefit"));

        MvcResult missing = mockMvc.perform(authenticatedDelete(
                        "/api/v1/vocabulary/favorites/" + WORD_ONE_ID, STUDENT_ID, UserRole.STUDENT))
                .andExpect(status().isNoContent())
                .andReturn();
        assertNoStore(missing);

        mockMvc.perform(authenticatedPost(
                        "/api/v1/vocabulary/favorites",
                        STUDENT_ID, UserRole.STUDENT,
                        "{\"wordId\":\"" + WORD_ONE_ID + "\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(authenticatedDelete(
                        "/api/v1/vocabulary/favorites/" + WORD_ONE_ID, STUDENT_ID, UserRole.STUDENT))
                .andExpect(status().isNoContent());
        mockMvc.perform(authenticatedDelete(
                        "/api/v1/vocabulary/favorites/" + WORD_ONE_ID, STUDENT_ID, UserRole.STUDENT))
                .andExpect(status().isNoContent());

        MvcResult list = mockMvc.perform(
                        authenticatedGet("/api/v1/vocabulary/favorites", STUDENT_ID, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();
        assertNoStore(list);
        DocumentContext json = JsonPath.parse(list.getResponse().getContentAsString());
        assertThat(json.read("$.data.items", List.class)).isEmpty();
        assertThat((Integer) json.read("$.data.total")).isZero();
    }

    @Test
    void studentFavoritesListRespectsLimitAndTotal() throws Exception {
        fakeVocabulary.seedWord(word(WORD_ONE_ID, "benefit"));
        fakeVocabulary.seedWord(word(WORD_TWO_ID, "climate"));
        fakeVocabulary.seedWord(word(WORD_THREE_ID, "sustainable"));
        favorite(WORD_ONE_ID, STUDENT_ID, null);
        favorite(WORD_TWO_ID, STUDENT_ID, null);
        favorite(WORD_THREE_ID, STUDENT_ID, "写作");

        MvcResult limited = mockMvc.perform(
                        authenticatedGet("/api/v1/vocabulary/favorites?limit=1",
                                STUDENT_ID, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();
        assertNoStore(limited);
        DocumentContext json = JsonPath.parse(limited.getResponse().getContentAsString());
        assertThat(json.read("$.data.items", List.class)).hasSize(1);
        assertThat((Integer) json.read("$.data.total")).isEqualTo(3);
        assertThat((String) json.read("$.data.items[0].word")).isNotBlank();
        assertThat((String) json.read("$.data.items[0].meaningZh")).isNotBlank();

        MvcResult clamped = mockMvc.perform(
                        authenticatedGet("/api/v1/vocabulary/favorites?limit=500",
                                STUDENT_ID, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();
        DocumentContext clampedJson = JsonPath.parse(clamped.getResponse().getContentAsString());
        assertThat(clampedJson.read("$.data.items", List.class)).hasSize(3);

        mockMvc.perform(authenticatedGet("/api/v1/vocabulary/favorites?limit=0",
                        STUDENT_ID, UserRole.STUDENT))
                .andExpect(status().isBadRequest());
    }

    @Test
    void studentNotebookOnlyListsFavorites() throws Exception {
        fakeVocabulary.seedWord(word(WORD_ONE_ID, "benefit"));
        fakeVocabulary.seedWord(word(WORD_TWO_ID, "climate"));
        fakeVocabulary.seedWord(word(WORD_THREE_ID, "sustainable"));
        favorite(WORD_ONE_ID, STUDENT_ID, "笔记");
        favorite(WORD_TWO_ID, STUDENT_ID, null);
        review(WORD_ONE_ID, STUDENT_ID, "FORGOT");
        review(WORD_THREE_ID, STUDENT_ID, "FORGOT");

        MvcResult result = mockMvc.perform(
                        authenticatedGet("/api/v1/vocabulary/notebook", STUDENT_ID, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();
        assertNoStore(result);
        DocumentContext json = JsonPath.parse(result.getResponse().getContentAsString());
        List<Map<String, Object>> items = json.read("$.data.items");
        assertThat(items).hasSize(2);
        assertThat((Integer) json.read("$.data.total")).isEqualTo(2);
        Map<String, String> sourceByWordId = new LinkedHashMap<>();
        for (Map<String, Object> item : items) {
            sourceByWordId.put((String) item.get("wordId"), (String) item.get("source"));
            assertThat((String) item.get("meaningZh")).isNotBlank();
            assertThat((String) item.get("lastReviewedAt")).endsWith("Z");
            // 生词本要能直接看到「怎么用」：英文释义、搭配、例句与例句翻译都要带出来。
            assertThat((String) item.get("meaningEn")).isNotBlank();
            assertThat((String) item.get("collocation")).startsWith("collocation-");
            assertThat((String) item.get("exampleSentence")).contains("benefits");
            assertThat((String) item.get("exampleTranslation")).isNotBlank();
        }
        assertThat(sourceByWordId.get(WORD_ONE_ID.toString())).isEqualTo("FAVORITE");
        assertThat(sourceByWordId.get(WORD_TWO_ID.toString())).isEqualTo("FAVORITE");
        assertThat(sourceByWordId).doesNotContainKey(WORD_THREE_ID.toString());

        MvcResult clamped = mockMvc.perform(
                        authenticatedGet("/api/v1/vocabulary/notebook?limit=500",
                                STUDENT_ID, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();
        DocumentContext clampedJson = JsonPath.parse(clamped.getResponse().getContentAsString());
        assertThat(clampedJson.read("$.data.items", List.class)).hasSize(2);
    }

    @Test
    void studentReviewQueueSamplesLearnedWords() throws Exception {
        fakeVocabulary.selectTestBook(STUDENT_ID);
        fakeVocabulary.seedWord(word(WORD_ONE_ID, "benefit"));
        fakeVocabulary.seedWord(word(WORD_TWO_ID, "climate"));
        fakeVocabulary.seedWord(word(WORD_THREE_ID, "sustainable"));
        review(WORD_ONE_ID, STUDENT_ID, "KNOWN");
        review(WORD_TWO_ID, STUDENT_ID, "FORGOT");
        studyAnswer(WORD_ONE_ID, "GOOD");
        studyAnswer(WORD_TWO_ID, "AGAIN");

        MvcResult result = mockMvc.perform(
                        authenticatedGet("/api/v1/vocabulary/study/review/queue?limit=10",
                                STUDENT_ID, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();
        assertNoStore(result);
        DocumentContext json = JsonPath.parse(result.getResponse().getContentAsString());
        List<Map<String, Object>> items = json.read("$.data.items");
        assertThat(items).hasSize(2);
        assertThat((Integer) json.read("$.data.learnedCount")).isEqualTo(2);
        Set<String> words = new java.util.HashSet<>();
        for (Map<String, Object> item : items) {
            words.add((String) item.get("word"));
            assertThat((List<?>) item.get("distractors")).isNotNull();
        }
        assertThat(words).containsExactlyInAnyOrder("benefit", "climate");

        mockMvc.perform(authenticatedGet("/api/v1/vocabulary/study/review/queue?limit=abc",
                        STUDENT_ID, UserRole.STUDENT))
                .andExpect(status().isBadRequest());
    }

    /** 答错过的词（wrong_count>0）即使今天不到期，也要排在没答错过的词前面，限量抽样时优先被抽到。 */
    @Test
    void reviewQueuePutsForgottenWordsFirst() throws Exception {
        fakeVocabulary.selectTestBook(STUDENT_ID);
        fakeVocabulary.seedWord(word(WORD_ONE_ID, "benefit"));
        fakeVocabulary.seedWord(word(WORD_TWO_ID, "climate"));
        fakeVocabulary.seedWord(word(WORD_THREE_ID, "sustainable"));
        studyAnswer(WORD_ONE_ID, "GOOD");
        studyAnswer(WORD_THREE_ID, "GOOD");
        // climate 先错两次，再答对一次：wrong_count 累积到 2（FSRS lapses 只到 1），下次到期在未来。
        studyAnswer(WORD_TWO_ID, "AGAIN");
        studyAnswer(WORD_TWO_ID, "AGAIN");
        studyAnswer(WORD_TWO_ID, "GOOD");

        MvcResult limited = mockMvc.perform(
                        authenticatedGet("/api/v1/vocabulary/study/review/queue?limit=1",
                                STUDENT_ID, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();
        DocumentContext limitedJson = JsonPath.parse(limited.getResponse().getContentAsString());
        List<Map<String, Object>> limitedItems = limitedJson.read("$.data.items");
        assertThat(limitedItems).hasSize(1);
        assertThat(limitedItems.get(0).get("word")).isEqualTo("climate");

        MvcResult full = mockMvc.perform(
                        authenticatedGet("/api/v1/vocabulary/study/review/queue?limit=10",
                                STUDENT_ID, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();
        DocumentContext fullJson = JsonPath.parse(full.getResponse().getContentAsString());
        List<Map<String, Object>> fullItems = fullJson.read("$.data.items");
        assertThat(fullItems).hasSize(3);
        assertThat(fullItems.get(0).get("word")).isEqualTo("climate");
        assertThat((Integer) fullJson.read("$.data.learnedCount")).isEqualTo(3);
    }

    /** 新词第一次答错（FSRS lapses 仍为 0）也要算「错过一次」，复习时排在没错过的词前面。 */
    @Test
    void reviewQueueCountsSingleMistakeOnNewWord() throws Exception {
        fakeVocabulary.selectTestBook(STUDENT_ID);
        fakeVocabulary.seedWord(word(WORD_ONE_ID, "benefit"));
        fakeVocabulary.seedWord(word(WORD_TWO_ID, "climate"));
        fakeVocabulary.seedWord(word(WORD_THREE_ID, "sustainable"));
        studyAnswer(WORD_ONE_ID, "GOOD");
        studyAnswer(WORD_THREE_ID, "GOOD");
        // climate 是全新词，只错了一次就答对：lapses 还是 0，但 wrong_count = 1；下次到期在未来。
        studyAnswer(WORD_TWO_ID, "AGAIN");
        studyAnswer(WORD_TWO_ID, "GOOD");

        MvcResult limited = mockMvc.perform(
                        authenticatedGet("/api/v1/vocabulary/study/review/queue?limit=1",
                                STUDENT_ID, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();
        DocumentContext limitedJson = JsonPath.parse(limited.getResponse().getContentAsString());
        List<Map<String, Object>> limitedItems = limitedJson.read("$.data.items");
        assertThat(limitedItems).hasSize(1);
        assertThat(limitedItems.get(0).get("word")).isEqualTo("climate");
    }

    @Test
    void studentTodayMarksFavoritedWords() throws Exception {
        fakeVocabulary.seedWord(word(WORD_ONE_ID, "benefit"));
        fakeVocabulary.seedWord(word(WORD_TWO_ID, "climate"));
        favorite(WORD_ONE_ID, STUDENT_ID, null);

        MvcResult result = mockMvc.perform(
                        authenticatedGet("/api/v1/vocabulary/today?limit=5",
                                STUDENT_ID, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();
        DocumentContext json = JsonPath.parse(result.getResponse().getContentAsString());
        List<Map<String, Object>> items = json.read("$.data.items");
        assertThat(items).hasSize(2);
        Map<String, Boolean> favoritedByWord = new LinkedHashMap<>();
        for (Map<String, Object> item : items) {
            favoritedByWord.put((String) item.get("word"), (Boolean) item.get("favorited"));
            assertThat((Integer) item.get("stage")).isNotNull();
        }
        assertThat(favoritedByWord.get("benefit")).isTrue();
        assertThat(favoritedByWord.get("climate")).isFalse();
    }

    @Test
    void studentFavoritesAndNotebookAreInvisibleToOtherLearners() throws Exception {
        fakeVocabulary.seedWord(word(WORD_ONE_ID, "benefit"));
        favorite(WORD_ONE_ID, STUDENT_ID, "私密");
        review(WORD_ONE_ID, STUDENT_ID, "FORGOT");

        MvcResult otherFavorites = mockMvc.perform(
                        authenticatedGet("/api/v1/vocabulary/favorites",
                                OTHER_STUDENT_ID, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();
        DocumentContext favoritesJson = JsonPath.parse(otherFavorites.getResponse().getContentAsString());
        assertThat(favoritesJson.read("$.data.items", List.class)).isEmpty();
        assertThat((Integer) favoritesJson.read("$.data.total")).isZero();

        MvcResult otherNotebook = mockMvc.perform(
                        authenticatedGet("/api/v1/vocabulary/notebook",
                                OTHER_STUDENT_ID, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();
        DocumentContext notebookJson = JsonPath.parse(otherNotebook.getResponse().getContentAsString());
        assertThat(notebookJson.read("$.data.items", List.class)).isEmpty();
        assertThat((Integer) notebookJson.read("$.data.total")).isZero();

        mockMvc.perform(authenticatedDelete(
                        "/api/v1/vocabulary/favorites/" + WORD_ONE_ID,
                        OTHER_STUDENT_ID, UserRole.STUDENT))
                .andExpect(status().isNoContent());

        MvcResult ownerFavorites = mockMvc.perform(
                        authenticatedGet("/api/v1/vocabulary/favorites",
                                STUDENT_ID, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();
        DocumentContext ownerJson = JsonPath.parse(ownerFavorites.getResponse().getContentAsString());
        assertThat((Integer) ownerJson.read("$.data.total")).isEqualTo(1);
    }

    @Test
    void adminCannotUseStudentFavoriteOrNotebookEndpoints() throws Exception {
        fakeVocabulary.seedWord(word(WORD_ONE_ID, "benefit"));

        mockMvc.perform(authenticatedGet(
                        "/api/v1/vocabulary/favorites", ADMIN_ID, UserRole.ADMIN))
                .andExpect(status().isForbidden());
        mockMvc.perform(authenticatedPost(
                        "/api/v1/vocabulary/favorites", ADMIN_ID, UserRole.ADMIN,
                        "{\"wordId\":\"" + WORD_ONE_ID + "\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(authenticatedDelete(
                        "/api/v1/vocabulary/favorites/" + WORD_ONE_ID, ADMIN_ID, UserRole.ADMIN))
                .andExpect(status().isForbidden());
        mockMvc.perform(authenticatedGet(
                        "/api/v1/vocabulary/notebook", ADMIN_ID, UserRole.ADMIN))
                .andExpect(status().isForbidden());
        // V33 insight endpoints share the same student-only prefix
        mockMvc.perform(authenticatedGet(
                        "/api/v1/vocabulary/notebook/mistakes", ADMIN_ID, UserRole.ADMIN))
                .andExpect(status().isForbidden());
        mockMvc.perform(authenticatedGet(
                        "/api/v1/vocabulary/notebook/mistakes/queue", ADMIN_ID, UserRole.ADMIN))
                .andExpect(status().isForbidden());
        mockMvc.perform(authenticatedGet(
                        "/api/v1/vocabulary/notebook/diagnosis", ADMIN_ID, UserRole.ADMIN))
                .andExpect(status().isForbidden());
        mockMvc.perform(authenticatedGet(
                        "/api/v1/vocabulary/report", ADMIN_ID, UserRole.ADMIN))
                .andExpect(status().isForbidden());
    }

    // --- helpers ---

    private void favorite(UUID wordId, UUID userId, String note) throws Exception {
        String body = note == null
                ? "{\"wordId\":\"" + wordId + "\"}"
                : "{\"wordId\":\"" + wordId + "\",\"note\":\"" + note + "\"}";
        mockMvc.perform(authenticatedPost(
                        "/api/v1/vocabulary/favorites", userId, UserRole.STUDENT, body))
                .andExpect(status().isOk());
    }

    private void review(UUID wordId, UUID userId, String result) throws Exception {
        mockMvc.perform(authenticatedPost(
                        "/api/v1/vocabulary/" + wordId + "/review",
                        userId, UserRole.STUDENT, "{\"result\":\"" + result + "\"}"))
                .andExpect(status().isOk());
    }

    /** 走一次 FSRS 学习提交，把词写进「学过的词」池子（复习队列只从这里抽词）。 */
    private void studyAnswer(UUID wordId, String rating) throws Exception {
        mockMvc.perform(authenticatedPost(
                        "/api/v1/vocabulary/study/answer",
                        STUDENT_ID, UserRole.STUDENT,
                        "{\"wordId\":\"" + wordId + "\",\"rating\":\"" + rating
                                + "\",\"mode\":\"MEANING_CHOICE\"}"))
                .andExpect(status().isOk());
    }

    private static VocabularyWordRow word(UUID id, String spelling) {
        return new VocabularyWordRow(
                id,
                spelling,
                "/ˈbenɪfɪt/",
                "n.",
                "益处",
                "an advantage or profit",
                "Regular exercise has many benefits.",
                "规律运动有很多益处。",
                "health",
                "B2",
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-01T00:00:00Z"));
    }

    private MockHttpServletRequestBuilder authenticatedGet(String path, UUID userId, UserRole role) {
        return get(path)
                .header(HttpHeaders.AUTHORIZATION, bearer(userId, role))
                .header("X-Forwarded-For", CLIENT_IP);
    }

    private MockHttpServletRequestBuilder authenticatedPost(String path, UUID userId, UserRole role, String body) {
        return post(path)
                .header(HttpHeaders.AUTHORIZATION, bearer(userId, role))
                .header("X-Forwarded-For", CLIENT_IP)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private MockHttpServletRequestBuilder authenticatedPatch(String path, UUID userId, UserRole role, String body) {
        return patch(path)
                .header(HttpHeaders.AUTHORIZATION, bearer(userId, role))
                .header("X-Forwarded-For", CLIENT_IP)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private MockHttpServletRequestBuilder authenticatedDelete(String path, UUID userId, UserRole role) {
        return delete(path)
                .header(HttpHeaders.AUTHORIZATION, bearer(userId, role))
                .header("X-Forwarded-For", CLIENT_IP);
    }

    private String bearer(UUID userId, UserRole role) {
        return "Bearer " + accessTokenService.issue(userId, role, Instant.now());
    }

    private static DocumentContext assertErrorEnvelope(MvcResult result, String expectedCode, int expectedStatus)
            throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(expectedStatus);
        DocumentContext json = JsonPath.parse(result.getResponse().getContentAsString());
        Map<String, Object> root = json.read("$");
        assertThat(root.keySet()).containsExactly("error");
        assertThat((String) json.read("$.error.code")).isEqualTo(expectedCode);
        assertThat((String) json.read("$.error.message")).isNotBlank();
        assertThat((String) json.read("$.error.traceId"))
                .isNotBlank()
                .isEqualTo(result.getResponse().getHeader("X-Trace-Id"));
        return json;
    }

    private static void assertNoStore(MvcResult result) {
        assertThat(result.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).isEqualTo("no-store");
    }

    /**
     * In-memory double backing both the student and the admin vocabulary ports, emulating the
     * orderings, ownership scoping and uniqueness of the SQL mappers.
     */
    static final class InMemoryVocabularyStore implements VocabularyRepository, AdminVocabularyRepository {

        static final UUID BOOK_ID = UUID.fromString("c1000000-0000-4000-8000-000000000001");

        private final ConcurrentHashMap<UUID, VocabularyWordRow> words = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<String, VocabularyProgressRow> progress = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<String, VocabularyFavoriteRow> favorites = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<String, VocabularyReviewRow> reviews = new ConcurrentHashMap<>();
        private final List<VocabularyAnswerLogRow> answerLogs = new java.util.concurrent.CopyOnWriteArrayList<>();
        private final ConcurrentHashMap<UUID, VocabularySettingsRow> settings = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<UUID, VocabularyFolderRow> folders = new ConcurrentHashMap<>();
        /** (userId|wordId) -> folderId，模拟 vocab_favorites.folder_id。 */
        private final ConcurrentHashMap<String, UUID> favoriteFolders = new ConcurrentHashMap<>();
        /** 词书（V33 管理端可增删改）；为空时 findBooks 退回默认的测试词书。 */
        private final ConcurrentHashMap<UUID, VocabularyBookDetailRow> books = new ConcurrentHashMap<>();
        /** bookId -> (wordId -> seq)，模拟 vocab_book_words。 */
        private final ConcurrentHashMap<UUID, LinkedHashMap<UUID, Integer>> bookWords = new ConcurrentHashMap<>();
        /** 学员自建词书（T71）：bookId -> 词书行（owner 为建书学员）。 */
        private final ConcurrentHashMap<UUID, VocabularyBookRow> customBooks = new ConcurrentHashMap<>();
        /** customBook 的 sort_order，用来自增新书顺序。 */
        private final ConcurrentHashMap<UUID, Integer> customBookOrder = new ConcurrentHashMap<>();
        /** customBook 的词汇关联（复制自 vocab_book_words 的语义，单独存放避免污染管理端词书）。 */
        private final ConcurrentHashMap<UUID, List<UUID>> customBookWords = new ConcurrentHashMap<>();

        void clear() {
            words.clear();
            progress.clear();
            favorites.clear();
            reviews.clear();
            answerLogs.clear();
            settings.clear();
            folders.clear();
            favoriteFolders.clear();
            books.clear();
            bookWords.clear();
        }

        void seedWord(VocabularyWordRow word) {
            words.put(word.id(), word);
        }

        List<VocabularyWordRow> storedWords() {
            return List.copyOf(words.values());
        }

        @Override
        public List<VocabularyTodayRow> findDueWords(UUID userId, Instant now, int limit) {
            return progress.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .filter(row -> !row.nextReviewAt().isAfter(now))
                    .filter(row -> words.containsKey(row.wordId()))
                    .sorted(Comparator
                            .comparing(VocabularyProgressRow::nextReviewAt)
                            .thenComparing(row -> words.get(row.wordId()).word()))
                    .limit(limit)
                    .map(row -> toToday(
                            words.get(row.wordId()),
                            row.stage(),
                            row.nextReviewAt(),
                            isFavorited(userId, row.wordId())))
                    .toList();
        }

        @Override
        public List<VocabularyTodayRow> findNewWords(UUID userId, int limit) {
            return words.values().stream()
                    .filter(word -> findProgress(userId, word.id()).isEmpty())
                    .sorted(Comparator.comparing(VocabularyWordRow::word).thenComparing(VocabularyWordRow::id))
                    .limit(limit)
                    .map(word -> toToday(word, 0, null, isFavorited(userId, word.id())))
                    .toList();
        }

        @Override
        public Optional<VocabularyWordRow> findWord(UUID wordId) {
            return Optional.ofNullable(words.get(wordId));
        }

        @Override
        public Optional<VocabularyProgressRow> findProgress(UUID userId, UUID wordId) {
            return Optional.ofNullable(progress.get(key(userId, wordId)));
        }

        @Override
        public void upsertProgress(VocabularyProgressRow row) {
            progress.put(key(row.userId(), row.wordId()), row);
        }

        @Override
        public int countTotalWords() {
            return words.size();
        }

        @Override
        public int countDue(UUID userId, Instant now) {
            return (int) progress.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .filter(row -> !row.nextReviewAt().isAfter(now))
                    .count();
        }

        @Override
        public int countNew(UUID userId) {
            return (int) words.keySet().stream()
                    .filter(wordId -> findProgress(userId, wordId).isEmpty())
                    .count();
        }

        @Override
        public int countStarted(UUID userId) {
            return (int) progress.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .count();
        }

        @Override
        public int countLearning(UUID userId) {
            return (int) progress.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .filter(row -> row.stage() < 5)
                    .count();
        }

        @Override
        public int countMastered(UUID userId) {
            return (int) progress.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .filter(row -> row.stage() >= 5)
                    .count();
        }

        @Override
        public int countTodayReviewed(UUID userId, Instant startOfDay, Instant endOfDay) {
            return (int) progress.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .filter(row -> !row.updatedAt().isBefore(startOfDay) && row.updatedAt().isBefore(endOfDay))
                    .count();
        }

        @Override
        public Optional<VocabularyFavoriteRow> findFavorite(UUID userId, UUID wordId) {
            return Optional.ofNullable(favorites.get(key(userId, wordId)));
        }

        @Override
        public void insertFavoriteIfAbsent(VocabularyFavoriteRow favorite) {
            if (!words.containsKey(favorite.wordId())) {
                return;
            }
            favorites.putIfAbsent(key(favorite.userId(), favorite.wordId()), favorite);
        }

        @Override
        public int deleteFavorite(UUID userId, UUID wordId) {
            return favorites.remove(key(userId, wordId)) == null ? 0 : 1;
        }

        @Override
        public List<VocabularyFavoriteItemRow> findFavorites(UUID userId, int limit) {
            return favorites.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .filter(row -> words.containsKey(row.wordId()))
                    .sorted(Comparator
                            .comparing(VocabularyFavoriteRow::createdAt)
                            .reversed()
                            .thenComparing(row -> row.wordId().toString()))
                    .limit(limit)
                    .map(row -> {
                        VocabularyWordRow word = words.get(row.wordId());
                        return new VocabularyFavoriteItemRow(
                                word.id(),
                                word.word(),
                                word.phonetic(),
                                word.meaningCn(),
                                word.meaningEn(),
                                row.note(),
                                row.createdAt());
                    })
                    .toList();
        }

        @Override
        public int countFavorites(UUID userId) {
            return (int) favorites.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .filter(row -> words.containsKey(row.wordId()))
                    .count();
        }

        @Override
        public List<VocabularyNotebookRow> findNotebook(
                UUID userId,
                int limit,
                UUID folderId,
                boolean unfiledOnly
        ) {
            return filterNotebook(buildNotebookEntries(userId), userId, folderId, unfiledOnly)
                    .stream()
                    .limit(limit)
                    .map(entry -> new VocabularyNotebookRow(
                            entry.wordId(),
                            entry.word(),
                            entry.phonetic(),
                            entry.meaningZh(),
                            entry.meaningEn(),
                            entry.collocation(),
                            entry.exampleSentence(),
                            entry.exampleTranslation(),
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            entry.source(),
                            entry.stage(),
                            entry.lastReviewedAt(),
                            entry.lastReviewedAt(),
                            null,
                            null,
                            favoriteFolders.get(key(userId, entry.wordId())),
                            folderNameOf(userId, favoriteFolders.get(key(userId, entry.wordId())))))
                    .toList();
        }

        @Override
        public int countNotebook(UUID userId, UUID folderId, boolean unfiledOnly) {
            return filterNotebook(buildNotebookEntries(userId), userId, folderId, unfiledOnly).size();
        }

        private List<NotebookEntry> filterNotebook(
                List<NotebookEntry> entries,
                UUID userId,
                UUID folderId,
                boolean unfiledOnly
        ) {
            if (folderId != null) {
                return entries.stream()
                        .filter(entry -> folderId.equals(
                                favoriteFolders.get(key(userId, entry.wordId()))))
                        .toList();
            }
            if (unfiledOnly) {
                return entries.stream()
                        .filter(entry -> favoriteFolders.get(key(userId, entry.wordId())) == null)
                        .toList();
            }
            return entries;
        }

        private String folderNameOf(UUID userId, UUID folderId) {
            if (folderId == null) {
                return null;
            }
            VocabularyFolderRow row = folders.get(folderId);
            return row == null || !row.userId().equals(userId) ? null : row.name();
        }

        @Override
        public List<VocabularyFolderSummaryRow> findFolderSummaries(UUID userId) {
            return folders.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .sorted(Comparator
                            .comparingInt(VocabularyFolderRow::sortOrder)
                            .thenComparing(VocabularyFolderRow::createdAt))
                    .map(row -> new VocabularyFolderSummaryRow(
                            row.id(),
                            row.name(),
                            (int) favoriteFolders.values().stream()
                                    .filter(row.id()::equals)
                                    .count()))
                    .toList();
        }

        @Override
        public Optional<VocabularyFolderRow> findFolder(UUID userId, UUID folderId) {
            VocabularyFolderRow row = folders.get(folderId);
            return row != null && row.userId().equals(userId) ? Optional.of(row) : Optional.empty();
        }

        @Override
        public boolean folderNameExists(UUID userId, String name, UUID excludeFolderId) {
            return folders.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .filter(row -> !row.id().equals(excludeFolderId))
                    .anyMatch(row -> row.name().equalsIgnoreCase(name));
        }

        @Override
        public int nextFolderSortOrder(UUID userId) {
            return folders.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .mapToInt(VocabularyFolderRow::sortOrder)
                    .max()
                    .orElse(0) + 1;
        }

        @Override
        public void insertFolder(VocabularyFolderRow folder) {
            folders.put(folder.id(), folder);
        }

        @Override
        public int updateFolderName(UUID userId, UUID folderId, String name) {
            VocabularyFolderRow row = folders.get(folderId);
            if (row == null || !row.userId().equals(userId)) {
                return 0;
            }
            folders.put(folderId, new VocabularyFolderRow(
                    row.id(), row.userId(), name, row.sortOrder(), row.createdAt()));
            return 1;
        }

        @Override
        public int deleteFolder(UUID userId, UUID folderId) {
            VocabularyFolderRow row = folders.get(folderId);
            if (row == null || !row.userId().equals(userId)) {
                return 0;
            }
            folders.remove(folderId);
            favoriteFolders.values().removeIf(folderId::equals);
            return 1;
        }

        @Override
        public int updateFavoriteFolder(UUID userId, UUID wordId, UUID folderId) {
            String favoriteKey = key(userId, wordId);
            if (!favorites.containsKey(favoriteKey)) {
                return 0;
            }
            if (folderId == null) {
                favoriteFolders.remove(favoriteKey);
            } else {
                favoriteFolders.put(favoriteKey, folderId);
            }
            return 1;
        }

        @Override
        public Set<UUID> findFavoritedWordIds(UUID userId, List<UUID> wordIds) {
            return wordIds.stream()
                    .filter(wordId -> isFavorited(userId, wordId))
                    .collect(java.util.stream.Collectors.toSet());
        }

        private List<NotebookEntry> buildNotebookEntries(UUID userId) {
            // 生词本口径：只收「收藏」的词，忘了的词不进生词本（交给复习队列）。
            Map<UUID, NotebookEntry> merged = new ConcurrentHashMap<>();
            for (VocabularyFavoriteRow row : favorites.values()) {
                if (!row.userId().equals(userId)) {
                    continue;
                }
                VocabularyWordRow word = words.get(row.wordId());
                if (word == null) {
                    continue;
                }
                VocabularyProgressRow progressRow = findProgress(userId, row.wordId()).orElse(null);
                int stage = progressRow == null ? 0 : progressRow.stage();
                merged.put(row.wordId(), new NotebookEntry(
                        word.id(),
                        word.word(),
                        word.phonetic(),
                        word.meaningCn(),
                        word.meaningEn(),
                        "collocation-" + word.word(),
                        word.exampleSentence(),
                        word.exampleTranslation(),
                        "FAVORITE",
                        stage,
                        row.createdAt()));
            }
            return merged.values().stream()
                    .sorted(Comparator
                            .comparing(NotebookEntry::lastReviewedAt)
                            .reversed()
                            .thenComparing(NotebookEntry::word)
                            .thenComparing(entry -> entry.wordId().toString()))
                    .toList();
        }

        private boolean isFavorited(UUID userId, UUID wordId) {
            return favorites.containsKey(key(userId, wordId));
        }

        @Override
        public List<VocabularyWordRow> findWords(String pattern, String level, UUID bookId, int limit, long offset) {
            return filter(pattern, level, bookId).stream()
                    .sorted(Comparator.comparing(VocabularyWordRow::word).thenComparing(VocabularyWordRow::id))
                    .skip(offset)
                    .limit(limit)
                    .toList();
        }

        @Override
        public long countWords(String pattern, String level, UUID bookId) {
            return filter(pattern, level, bookId).size();
        }

        @Override
        public Optional<VocabularyWordRow> findWordByText(String word) {
            String key = word.toLowerCase(Locale.ROOT);
            return words.values().stream()
                    .filter(row -> row.word().toLowerCase(Locale.ROOT).equals(key))
                    .findFirst();
        }

        @Override
        public void createWord(VocabularyWordRow word) {
            words.put(word.id(), word);
        }

        @Override
        public int updateWord(VocabularyWordRow word) {
            if (!words.containsKey(word.id())) {
                return 0;
            }
            words.put(word.id(), word);
            return 1;
        }

        @Override
        public int deleteWord(UUID wordId) {
            return words.remove(wordId) == null ? 0 : 1;
        }

        // --- 管理端词书（V33） ---

        @Override
        public List<VocabularyWordBookRow> findBooksByWordIds(List<UUID> wordIds) {
            List<VocabularyWordBookRow> result = new ArrayList<>();
            for (VocabularyBookDetailRow book : findBookDetails()) {
                LinkedHashMap<UUID, Integer> members = bookWords.get(book.id());
                if (members == null) {
                    continue;
                }
                for (UUID wordId : wordIds) {
                    if (members.containsKey(wordId)) {
                        result.add(new VocabularyWordBookRow(wordId, book.id(), book.name()));
                    }
                }
            }
            return result;
        }

        @Override
        public List<UUID> findBookIdsByWordId(UUID wordId) {
            return bookWords.entrySet().stream()
                    .filter(entry -> entry.getValue().containsKey(wordId))
                    .map(Map.Entry::getKey)
                    .toList();
        }

        @Override
        public void replaceWordBooks(UUID wordId, List<UUID> bookIds, Instant now) {
            for (LinkedHashMap<UUID, Integer> members : bookWords.values()) {
                members.remove(wordId);
            }
            if (bookIds == null) {
                return;
            }
            for (UUID bookId : bookIds) {
                LinkedHashMap<UUID, Integer> members =
                        bookWords.computeIfAbsent(bookId, key -> new LinkedHashMap<>());
                members.putIfAbsent(wordId, members.size() + 1);
            }
        }

        @Override
        public List<VocabularyBookDetailRow> findAllBooks() {
            return findBookDetails();
        }

        private List<VocabularyBookDetailRow> findBookDetails() {
            if (books.isEmpty()) {
                return List.of(new VocabularyBookDetailRow(
                        BOOK_ID, "test-book", "测试词书", "内存词书", "IELTS", "B1", null, 10, true,
                        words.size(), Instant.EPOCH, Instant.EPOCH));
            }
            return books.values().stream()
                    .sorted(Comparator.comparingInt(VocabularyBookDetailRow::sortOrder)
                            .thenComparing(VocabularyBookDetailRow::name))
                    .map(this::withWordCount)
                    .toList();
        }

        @Override
        public Optional<VocabularyBookDetailRow> findBook(UUID bookId) {
            VocabularyBookDetailRow book = books.get(bookId);
            if (book != null) {
                return Optional.of(withWordCount(book));
            }
            if (books.isEmpty() && BOOK_ID.equals(bookId)) {
                return Optional.of(findBookDetails().get(0));
            }
            return Optional.empty();
        }

        @Override
        public boolean bookSlugExists(String slug) {
            return books.values().stream().anyMatch(book -> book.slug().equals(slug));
        }

        @Override
        public long countBooks() {
            return books.isEmpty() ? 1 : books.size();
        }

        @Override
        public Optional<Integer> findMaxSortOrder() {
            return books.values().stream()
                    .map(VocabularyBookDetailRow::sortOrder)
                    .max(Integer::compareTo);
        }

        @Override
        public void createBook(VocabularyBookDetailRow book) {
            books.put(book.id(), book);
        }

        @Override
        public int updateBook(VocabularyBookDetailRow book) {
            if (!books.containsKey(book.id())) {
                return 0;
            }
            books.put(book.id(), book);
            return 1;
        }

        @Override
        public int clearBookSelection(UUID bookId) {
            return 0;
        }

        @Override
        public int deleteBook(UUID bookId) {
            bookWords.remove(bookId);
            return books.remove(bookId) == null ? 0 : 1;
        }

        private VocabularyBookDetailRow withWordCount(VocabularyBookDetailRow book) {
            LinkedHashMap<UUID, Integer> members = bookWords.get(book.id());
            int count = members == null ? 0 : members.size();
            return new VocabularyBookDetailRow(
                    book.id(), book.slug(), book.name(), book.description(), book.examType(), book.level(),
                    book.source(), book.sortOrder(), book.builtIn(), count,
                    book.createdAt(), book.updatedAt());
        }

        @Override
        public Optional<VocabularyReviewRow> findReview(UUID userId, UUID wordId) {
            return Optional.ofNullable(reviews.get(key(userId, wordId)));
        }

        @Override
        public void upsertReview(VocabularyReviewRow review) {
            reviews.put(key(review.userId(), review.wordId()), review);
        }

        @Override
        public void insertAnswerLog(VocabularyAnswerLogRow log) {
            answerLogs.add(log);
        }

        @Override
        public Optional<VocabularySettingsRow> findSettings(UUID userId) {
            return Optional.ofNullable(settings.get(userId));
        }

        @Override
        public Optional<VocabularySettingsRow> findBookSettings(UUID userId, UUID bookId) {
            VocabularySettingsRow row = settings.get(userId);
            return row != null && bookId.equals(row.bookId()) ? Optional.of(row) : Optional.empty();
        }

        @Override
        public List<VocabularySettingsRow> findUserSettings(UUID userId) {
            VocabularySettingsRow row = settings.get(userId);
            return row == null ? List.of() : List.of(row);
        }
        /** 测试用：把测试词书选中并设为 active，学习类接口才有有效词书可出题。 */
        void selectTestBook(UUID userId) {
            Instant now = Instant.now();
            settings.put(userId, new VocabularySettingsRow(
                    userId, BOOK_ID, 20, 200, 0.9, true, true,
                    VocabularySettingsRow.SCOPE_ALL, true, now, now, now));
        }

        @Override
        public void upsertSettings(VocabularySettingsRow row) {
            settings.put(row.userId(), row);
        }

        @Override
        public int removeBook(UUID userId, UUID bookId) {
            return settings.remove(userId) == null ? 0 : 1;
        }

        @Override
        public List<VocabularyStudyWordRow> findDueReviewWords(UUID userId, Instant now, int limit) {
            return reviews.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .filter(row -> !row.dueAt().isAfter(now))
                    .filter(row -> words.containsKey(row.wordId()))
                    .sorted(Comparator
                            .comparing(VocabularyReviewRow::dueAt)
                            .thenComparing(row -> words.get(row.wordId()).word()))
                    .limit(limit)
                    .map(row -> toStudyWord(words.get(row.wordId()), row))
                    .toList();
        }

        @Override
        public List<VocabularyStudyWordRow> findNewStudyWords(UUID userId, int limit, UUID bookId) {
            return words.values().stream()
                    .filter(word -> findReview(userId, word.id()).isEmpty())
                    .sorted(Comparator.comparing(VocabularyWordRow::word)
                            .thenComparing(VocabularyWordRow::id))
                    .limit(limit)
                    .map(word -> toStudyWord(word, null))
                    .toList();
        }

        @Override
        public List<VocabularyStudyWordRow> findReviewWords(
                UUID userId, List<UUID> bookIds, Instant now, long seed, int limit) {
            Set<UUID> members = membersOf(bookIds);
            return reviews.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .filter(row -> members.contains(row.wordId()))
                    .filter(row -> words.containsKey(row.wordId()))
                    .sorted(Comparator
                            .comparing((VocabularyReviewRow row) -> row.dueAt().isAfter(now))
                            .thenComparingInt(row -> row.wrongCount() >= 2 ? 0 : row.wrongCount() == 1 ? 1 : 2)
                            .thenComparing(row -> words.get(row.wordId()).word()))
                    .limit(limit)
                    .map(row -> toStudyWord(words.get(row.wordId()), row))
                    .toList();
        }

        @Override
        public List<VocabularyDistractorRow> findDistractors(
                UUID wordId,
                String topic,
                List<UUID> excludeWordIds,
                int limit
        ) {
            return words.values().stream()
                    .filter(word -> !word.id().equals(wordId))
                    .filter(word -> excludeWordIds == null || !excludeWordIds.contains(word.id()))
                    .sorted(Comparator.comparing(VocabularyWordRow::word))
                    .limit(limit)
                    .map(word -> new VocabularyDistractorRow(
                            word.id(), word.word(), word.meaningCn()))
                    .toList();
        }

        @Override
        public int countReviews(UUID userId) {
            return (int) reviews.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .count();
        }

        @Override
        public int countMasteredReviews(UUID userId) {
            return (int) reviews.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .filter(row -> "REVIEW".equals(row.state()) && row.stability() >= 21.0)
                    .count();
        }

        @Override
        public int countDueReviews(UUID userId, Instant now) {
            return (int) reviews.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .filter(row -> !row.dueAt().isAfter(now))
                    .count();
        }

        @Override
        public int countReviewsCreatedBetween(UUID userId, Instant start, Instant end) {
            return (int) reviews.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .filter(row -> !row.createdAt().isBefore(start) && row.createdAt().isBefore(end))
                    .count();
        }

        @Override
        public List<VocabularyStateCountRow> countReviewsByState(UUID userId, List<UUID> bookIds) {
            Map<String, Integer> counts = new LinkedHashMap<>();
            Set<UUID> members = membersOf(bookIds);
            for (VocabularyReviewRow row : reviews.values()) {
                if (row.userId().equals(userId) && members.contains(row.wordId())) {
                    counts.merge(row.state(), 1, Integer::sum);
                }
            }
            return counts.entrySet().stream()
                    .map(entry -> new VocabularyStateCountRow(entry.getKey(), entry.getValue()))
                    .toList();
        }

        @Override
        public List<VocabularyTopicStatRow> countTopicStats(UUID userId, List<UUID> bookIds) {
            return List.of();
        }

        @Override
        public List<Instant> findLastReviewTimes(UUID userId) {
            return reviews.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .map(VocabularyReviewRow::lastReviewAt)
                    .filter(java.util.Objects::nonNull)
                    .toList();
        }

        @Override
        public String findUserTimezone(UUID userId) {
            return "Asia/Shanghai";
        }

        @Override
        public List<VocabularyStudyWordRow> findLibraryWords(
                String pattern,
                String tag,
                String cefr,
                UUID userId,
                UUID bookId,
                int limit,
                long offset
        ) {
            return words.values().stream()
                    .sorted(Comparator.comparing(VocabularyWordRow::word)
                            .thenComparing(VocabularyWordRow::id))
                    .skip(offset)
                    .limit(limit)
                    .map(word -> toStudyWord(word, findReview(userId, word.id()).orElse(null)))
                    .toList();
        }

        @Override
        public long countLibraryWords(String pattern, String tag, String cefr, UUID bookId) {
            return words.size();
        }

        // --- V31 动态标签与词书（内存替身：标签字典为空，词书固定一本） ---

        @Override
        public List<VocabularyTagRow> findTags() {
            return List.of();
        }

        @Override
        public java.util.Optional<VocabularyTagRow> findTag(UUID tagId) {
            return java.util.Optional.empty();
        }

        @Override
        public java.util.Optional<UUID> findTagIdByName(String name) {
            return java.util.Optional.empty();
        }

        @Override
        public void insertTag(UUID tagId, String name, int sortOrder) {
        }

        @Override
        public int nextTagSortOrder() {
            return 10;
        }

        @Override
        public int updateTagName(UUID tagId, String name) {
            return 0;
        }

        @Override
        public int deleteTag(UUID tagId) {
            return 0;
        }

        @Override
        public java.util.Map<UUID, List<String>> findTagNamesByWordIds(
                java.util.Collection<UUID> wordIds) {
            return java.util.Map.of();
        }

        @Override
        public void replaceWordTags(UUID wordId, List<String> tagNames) {
        }

        @Override
        public List<VocabularyBookRow> findBooks() {
            return List.of(new VocabularyBookRow(
                    BOOK_ID, "测试词书", "内存词书", "B1", "IELTS", null, true, words.size()));
        }

        @Override
        public java.util.Optional<UUID> findBookId(UUID bookId) {
            return BOOK_ID.equals(bookId) ? java.util.Optional.of(BOOK_ID) : java.util.Optional.empty();
        }

        @Override
        public java.util.Optional<UUID> findActiveBookId(UUID userId) {
            VocabularySettingsRow row = settings.get(userId);
            return row == null || row.bookId() == null
                    ? java.util.Optional.empty()
                    : java.util.Optional.of(row.bookId());
        }

        @Override
        public java.util.Optional<UUID> findEffectiveBookId(UUID userId) {
            // 与生产实现一致：只认已选且 active 的书，不回落默认词书。
            return findActiveBookId(userId);
        }

        @Override
        public List<UUID> findSelectedBookIds(UUID userId) {
            List<UUID> ids = new ArrayList<>();
            for (VocabularySettingsRow row : findUserSettings(userId)) {
                ids.add(row.bookId());
            }
            return ids;
        }

        @Override
        public List<VocabularyBookStatRow> findBookStats(
                UUID userId, Instant now, double masteryStability) {
            List<VocabularyBookStatRow> out = new ArrayList<>();
            for (VocabularyBookRow book : findBooks()) {
                Set<UUID> members = membersOf(book.id());
                int learned = 0;
                int mastered = 0;
                int due = 0;
                for (VocabularyReviewRow row : reviews.values()) {
                    if (!row.userId().equals(userId) || !members.contains(row.wordId())) {
                        continue;
                    }
                    learned++;
                    if ("REVIEW".equals(row.state()) && row.stability() >= masteryStability) {
                        mastered++;
                    }
                    if (!row.dueAt().isAfter(now)) {
                        due++;
                    }
                }
                out.add(new VocabularyBookStatRow(
                        book.id(),
                        book.name(),
                        book.description(),
                        book.level(),
                        book.examType(),
                        book.builtIn(),
                        book.ownerUserId(),
                        members.size(),
                        learned,
                        mastered,
                        due));
            }
            return out;
        }

        @Override
        public int countBookDayProgress(
                UUID userId, UUID bookId, String kind, Instant dayStart, Instant dayEnd) {
            Set<UUID> members = membersOf(bookId);
            int count = 0;
            for (VocabularyReviewRow row : reviews.values()) {
                if (!row.userId().equals(userId) || !members.contains(row.wordId())) {
                    continue;
                }
                Instant stamp = "NEW".equals(kind) ? row.createdAt() : row.lastReviewAt();
                if (stamp == null) {
                    continue;
                }
                if ("REVIEW".equals(kind) && !row.createdAt().isBefore(dayStart)) {
                    // 今天才第一次学的词不算「复习」
                    continue;
                }
                if (!stamp.isBefore(dayStart) && stamp.isBefore(dayEnd)) {
                    count++;
                }
            }
            return count;
        }

        @Override
        public List<VocabularyStudyWordRow> findDueReviewWordsInBooks(
                UUID userId, List<UUID> bookIds, Instant now, int limit, boolean masteredOnly) {
            Set<UUID> members = membersOf(bookIds);
            return reviews.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .filter(row -> members.contains(row.wordId()))
                    .filter(row -> !row.dueAt().isAfter(now))
                    .filter(row -> !masteredOnly
                            || ("REVIEW".equals(row.state()) && row.stability() >= 21.0))
                    .sorted(Comparator.comparing(VocabularyReviewRow::dueAt))
                    .limit(limit)
                    .map(row -> toStudyWord(words.get(row.wordId()), row))
                    .toList();
        }

        @Override
        public List<VocabularyStudyWordRow> findNewStudyWordsInBooks(
                UUID userId, List<UUID> bookIds, int limit, String scope) {
            Set<UUID> members = membersOf(bookIds);
            return words.values().stream()
                    .filter(word -> members.contains(word.id()))
                    .filter(word -> findReview(userId, word.id()).isEmpty())
                    .filter(word -> !"FAVORITES".equals(scope)
                            || favorites.contains(userId + ":" + word.id()))
                    .sorted(Comparator.comparing(VocabularyWordRow::word)
                            .thenComparing(VocabularyWordRow::id))
                    .limit(limit)
                    .map(word -> toStudyWord(word, null))
                    .toList();
        }

        @Override
        public List<VocabularyStudyWordRow> findMistakeWordsInBooks(
                UUID userId, List<UUID> bookIds, Instant now, int limit) {
            Set<UUID> members = membersOf(bookIds);
            return reviews.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .filter(row -> members.contains(row.wordId()))
                    .filter(row -> row.wrongCount() > 0)
                    .filter(row -> row.dueAt().isAfter(now))
                    .sorted(Comparator.comparingInt(VocabularyReviewRow::wrongCount).reversed())
                    .limit(limit)
                    .map(row -> toStudyWord(words.get(row.wordId()), row))
                    .toList();
        }

        @Override
        public int countNewStudyWordsInBooks(UUID userId, List<UUID> bookIds, String scope) {
            return findNewStudyWordsInBooks(userId, bookIds, Integer.MAX_VALUE, scope).size();
        }

        @Override
        public int countDueReviewsInBooks(UUID userId, List<UUID> bookIds, Instant now) {
            return findDueReviewWordsInBooks(
                    userId, bookIds, now, Integer.MAX_VALUE, false).size();
        }

        @Override
        public int countMistakeWordsInBooks(UUID userId, List<UUID> bookIds) {
            Set<UUID> members = membersOf(bookIds);
            return (int) reviews.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .filter(row -> members.contains(row.wordId()))
                    .filter(row -> row.wrongCount() > 0)
                    .count();
        }

        @Override
        public int countWordsInBooks(List<UUID> bookIds) {
            return membersOf(bookIds).size();
        }

        @Override
        public int countLearnedInBooks(UUID userId, List<UUID> bookIds) {
            Set<UUID> members = membersOf(bookIds);
            return (int) reviews.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .filter(row -> members.contains(row.wordId()))
                    .count();
        }

        @Override
        public int countMasteredInBooks(UUID userId, List<UUID> bookIds) {
            Set<UUID> members = membersOf(bookIds);
            return (int) reviews.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .filter(row -> members.contains(row.wordId()))
                    .filter(row -> "REVIEW".equals(row.state()) && row.stability() >= 21.0)
                    .count();
        }

        @Override
        public int countLearnedBetween(
                UUID userId, List<UUID> bookIds, Instant start, Instant end) {
            Set<UUID> members = membersOf(bookIds);
            return (int) reviews.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .filter(row -> members.contains(row.wordId()))
                    .filter(row -> !row.createdAt().isBefore(start) && row.createdAt().isBefore(end))
                    .count();
        }

        @Override
        public int deselectBooksExcept(UUID userId, List<UUID> bookIds) {
            VocabularySettingsRow row = settings.get(userId);
            if (row == null) {
                return 0;
            }
            if (bookIds != null && bookIds.contains(row.bookId())) {
                return 0;
            }
            settings.remove(userId);
            return 1;
        }

        /** 词书成员；内存里只登记了一本测试词书，未登记的按「全部词」处理。 */
        private Set<UUID> membersOf(UUID bookId) {
            LinkedHashMap<UUID, Integer> members = bookWords.get(bookId);
            return members == null ? words.keySet() : members.keySet();
        }

        private Set<UUID> membersOf(List<UUID> bookIds) {
            Set<UUID> out = new LinkedHashSet<>();
            for (UUID bookId : bookIds) {
                out.addAll(membersOf(bookId));
            }
            return out;
        }

        @Override
        public int activateBook(UUID userId, UUID bookId) {
            VocabularySettingsRow row = settings.get(userId);
            if (row == null) {
                return 0;
            }
            settings.put(userId, new VocabularySettingsRow(
                    row.userId(),
                    bookId,
                    row.newPerDay(),
                    row.reviewPerDay(),
                    row.targetRetention(),
                    row.listenEnabled(),
                    row.spellingEnabled(),
                    row.studyScope(),
                    true,
                    row.selectedAt(),
                    row.createdAt(),
                    row.updatedAt()));
            return 1;
        }

        // ---- 学员自建词书（T71）：鉴权测试只关心「调不到/能调到」，这里给最小可用实现。 ----

        @Override
        public Optional<VocabularyBookRow> findBookById(UUID bookId) {
            return Optional.ofNullable(customBooks.get(bookId));
        }

        @Override
        public int createCustomBook(
                UUID bookId, String slug, String name, String description,
                String level, String examType, int sortOrder, UUID ownerUserId) {
            customBooks.put(bookId, new VocabularyBookRow(
                    bookId, name, description, level, examType, ownerUserId, false, 0));
            customBookOrder.put(bookId, sortOrder);
            return 1;
        }

        @Override
        public int countOwnedBooks(UUID ownerUserId) {
            int count = 0;
            for (VocabularyBookRow row : customBooks.values()) {
                if (ownerUserId.equals(row.ownerUserId())) {
                    count++;
                }
            }
            return count;
        }

        @Override
        public int countOwnedBookName(UUID ownerUserId, String name) {
            int count = 0;
            for (VocabularyBookRow row : customBooks.values()) {
                if (ownerUserId.equals(row.ownerUserId())
                        && row.name().equalsIgnoreCase(name)) {
                    count++;
                }
            }
            return count;
        }

        @Override
        public int nextBookSortOrder() {
            int max = 0;
            for (int value : customBookOrder.values()) {
                max = Math.max(max, value);
            }
            return max + 10;
        }

        @Override
        public int updateCustomBook(
                UUID bookId, UUID ownerUserId, String name, String description,
                String level, String examType) {
            VocabularyBookRow row = customBooks.get(bookId);
            if (row == null || row.builtIn() || !ownerUserId.equals(row.ownerUserId())) {
                return 0;
            }
            customBooks.put(bookId, new VocabularyBookRow(
                    bookId, name, description, level, examType, ownerUserId, false, row.wordCount()));
            return 1;
        }

        @Override
        public int deleteSettingsForBook(UUID bookId) {
            int removed = 0;
            for (UUID userId : new ArrayList<>(settings.keySet())) {
                VocabularySettingsRow row = settings.get(userId);
                if (row != null && bookId.equals(row.bookId())) {
                    settings.remove(userId);
                    removed++;
                }
            }
            return removed;
        }

        @Override
        public int deleteCustomBook(UUID bookId, UUID ownerUserId) {
            VocabularyBookRow row = customBooks.get(bookId);
            if (row == null || row.builtIn() || !ownerUserId.equals(row.ownerUserId())) {
                return 0;
            }
            customBooks.remove(bookId);
            customBookOrder.remove(bookId);
            customBookWords.remove(bookId);
            return 1;
        }

        @Override
        public int addWordToBook(UUID bookId, UUID wordId, int seq) {
            List<UUID> words = customBookWords.computeIfAbsent(
                    bookId, key -> new java.util.concurrent.CopyOnWriteArrayList<>());
            if (words.contains(wordId)) {
                return 0;
            }
            words.add(wordId);
            return 1;
        }

        @Override
        public int removeWordFromBook(UUID bookId, UUID wordId) {
            List<UUID> words = customBookWords.get(bookId);
            return words != null && words.remove(wordId) ? 1 : 0;
        }

        @Override
        public int countBookWords(UUID bookId) {
            List<UUID> words = customBookWords.get(bookId);
            return words == null ? 0 : words.size();
        }

        @Override
        public int maxBookWordSeq(UUID bookId) {
            List<UUID> words = customBookWords.get(bookId);
            return words == null ? 0 : words.size();
        }

        @Override
        public List<UUID> findExistingWordIds(List<UUID> wordIds) {
            List<UUID> existing = new ArrayList<>();
            for (UUID wordId : wordIds) {
                if (words.containsKey(wordId)) {
                    existing.add(wordId);
                }
            }
            return existing;
        }

        @Override
        public List<VocabularyCustomBookWordRow> findCustomBookWords(
                UUID bookId, String keyword, int limit) {
            List<VocabularyCustomBookWordRow> out = new ArrayList<>();
            List<UUID> ids = customBookWords.get(bookId);
            if (ids == null) {
                return out;
            }
            String needle = keyword == null ? null : keyword.toLowerCase();
            for (UUID id : ids) {
                VocabularyWordRow word = words.get(id);
                if (word == null) {
                    continue;
                }
                if (needle != null && !word.word().toLowerCase().contains(needle)) {
                    continue;
                }
                out.add(new VocabularyCustomBookWordRow(
                        id, word.word(), word.partOfSpeech(), word.meaningCn()));
                if (out.size() >= limit) {
                    break;
                }
            }
            return out;
        }

        private static VocabularyStudyWordRow toStudyWord(
                VocabularyWordRow word,
                VocabularyReviewRow review
        ) {
            return new VocabularyStudyWordRow(
                    word.id(),
                    word.word(),
                    word.phonetic(),
                    word.phonetic(),
                    word.partOfSpeech(),
                    word.meaningCn(),
                    word.meaningEn(),
                    word.exampleSentence(),
                    word.exampleTranslation(),
                    null,
                    word.level(),
                    null,
                    null,
                    null,
                    null,
                    review == null ? null : review.state(),
                    review == null ? null : review.stability(),
                    review == null ? null : review.dueAt());
        }

        private List<VocabularyWordRow> filter(String pattern, String level, UUID bookId) {
            String needle = pattern == null
                    ? null
                    : pattern.replace("!", "").replace("%", "").toLowerCase(Locale.ROOT);
            LinkedHashMap<UUID, Integer> members = bookId == null ? null : bookWords.get(bookId);
            return words.values().stream()
                    .filter(row -> members == null || members.containsKey(row.id()))
                    .filter(row -> level == null || level.equals(row.level()))
                    .filter(row -> needle == null
                            || row.word().toLowerCase(Locale.ROOT).contains(needle)
                            || row.meaningCn().toLowerCase(Locale.ROOT).contains(needle))
                    .toList();
        }

        private static String key(UUID userId, UUID wordId) {
            return userId + ":" + wordId;
        }

        private static VocabularyTodayRow toToday(
                VocabularyWordRow word,
                int stage,
                Instant nextReviewAt,
                boolean favorited
        ) {
            return new VocabularyTodayRow(
                    word.id(),
                    word.word(),
                    word.phonetic(),
                    word.partOfSpeech(),
                    word.meaningCn(),
                    word.meaningEn(),
                    word.exampleSentence(),
                    word.exampleTranslation(),
                    word.tags(),
                    word.level(),
                    stage,
                    nextReviewAt,
                    favorited);
        }

        private record NotebookEntry(
                UUID wordId,
                String word,
                String phonetic,
                String meaningZh,
                String meaningEn,
                String collocation,
                String exampleSentence,
                String exampleTranslation,
                String source,
                int stage,
                Instant lastReviewedAt
        ) {
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeVocabularyConfiguration {

        @Bean
        @Primary
        InMemoryVocabularyStore inMemoryVocabularyStore() {
            return new InMemoryVocabularyStore();
        }

        @Bean
        @Primary
        InMemoryIdentityRepositories.FakeIdentityUserRepository fakeIdentityUserRepository() {
            return new InMemoryIdentityRepositories.FakeIdentityUserRepository();
        }

        @Bean
        @Primary
        InMemoryIdentityRepositories.FakeRefreshTokenRepository fakeRefreshTokenRepository() {
            return new InMemoryIdentityRepositories.FakeRefreshTokenRepository();
        }

        @Bean
        @Primary
        InMemoryIdentityRepositories.FakeAuditLogRepository fakeAuditLogRepository() {
            return new InMemoryIdentityRepositories.FakeAuditLogRepository();
        }

        /** Avoids opening a real JDBC connection when the repositories are in-memory doubles. */
        @Bean
        @Primary
        PlatformTransactionManager noOpTransactionManager() {
            return new AbstractPlatformTransactionManager() {
                @Override
                protected Object doGetTransaction() {
                    return new Object();
                }

                @Override
                protected void doBegin(Object transaction, TransactionDefinition definition) {
                }

                @Override
                protected void doCommit(DefaultTransactionStatus status) {
                }

                @Override
                protected void doRollback(DefaultTransactionStatus status) {
                }
            };
        }
    }
}
