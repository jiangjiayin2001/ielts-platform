package com.ielts.platform.business.vocabulary.api;

import com.ielts.platform.business.vocabulary.dto.VocabularyAnswerDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyAnswerRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularyCatalogItemDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyCustomBookRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularyCustomBookWordsDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyCustomBookWordsRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularyEntryDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyFavoriteDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyFavoriteFolderDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyFavoriteFolderRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularyFavoriteListDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyFavoriteRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularyFolderDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyFolderListDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyFolderRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularyLibraryDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyNotebookDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyProgressDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyQueueDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyReviewQueueDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyReviewDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyReviewRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularySelectionRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularySettingsDto;
import com.ielts.platform.business.vocabulary.dto.VocabularySettingsRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularyStatsDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyTagListDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyTodayDataDto;
import com.ielts.platform.business.vocabulary.service.VocabularyCatalogService;
import com.ielts.platform.business.vocabulary.service.VocabularyCustomBookService;
import com.ielts.platform.business.vocabulary.service.VocabularyService;
import com.ielts.platform.business.vocabulary.service.VocabularyStudyService;
import com.ielts.platform.business.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Student vocabulary endpoints (T33). Access is restricted to ROLE_STUDENT by
 * {@code SecurityPaths.VOCABULARY_PREFIX} and again in {@link VocabularyService} (defense in
 * depth). No endpoint accepts a learner id: ownership always comes from the access token.
 */
@RestController
@RequestMapping("/api/v1/vocabulary")
public class VocabularyController {

    private final VocabularyService vocabularyService;
    private final VocabularyStudyService vocabularyStudyService;
    private final VocabularyCatalogService vocabularyCatalogService;
    private final VocabularyCustomBookService vocabularyCustomBookService;

    public VocabularyController(
            VocabularyService vocabularyService,
            VocabularyStudyService vocabularyStudyService,
            VocabularyCatalogService vocabularyCatalogService,
            VocabularyCustomBookService vocabularyCustomBookService
    ) {
        this.vocabularyService = vocabularyService;
        this.vocabularyStudyService = vocabularyStudyService;
        this.vocabularyCatalogService = vocabularyCatalogService;
        this.vocabularyCustomBookService = vocabularyCustomBookService;
    }

    @GetMapping("/today")
    public ResponseEntity<ApiResponse<VocabularyTodayDataDto>> getToday(
            @RequestParam(name = "limit", required = false) String limit
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyService.getToday(limit)));
    }

    @PostMapping("/{wordId}/review")
    public ResponseEntity<ApiResponse<VocabularyReviewDataDto>> reviewWord(
            @PathVariable("wordId") String wordId,
            @Valid @RequestBody VocabularyReviewRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyService.reviewWord(wordId, request)));
    }

    @GetMapping("/progress")
    public ResponseEntity<ApiResponse<VocabularyProgressDataDto>> getProgress() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyService.getProgress()));
    }

    @PostMapping("/favorites")
    public ResponseEntity<ApiResponse<VocabularyFavoriteDto>> addFavorite(
            @Valid @RequestBody VocabularyFavoriteRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyService.addFavorite(request)));
    }

    @DeleteMapping("/favorites/{wordId}")
    public ResponseEntity<Void> removeFavorite(@PathVariable("wordId") String wordId) {
        vocabularyService.removeFavorite(wordId);
        return ResponseEntity.noContent()
                .cacheControl(CacheControl.noStore())
                .build();
    }

    @GetMapping("/favorites")
    public ResponseEntity<ApiResponse<VocabularyFavoriteListDataDto>> listFavorites(
            @RequestParam(name = "limit", required = false) String limit
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyService.getFavorites(limit)));
    }

    @GetMapping("/notebook")
    public ResponseEntity<ApiResponse<VocabularyNotebookDataDto>> getNotebook(
            @RequestParam(name = "limit", required = false) String limit,
            @RequestParam(name = "folderId", required = false) String folderId
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyService.getNotebook(limit, folderId)));
    }

    /** 生词本分类：学员自己建，用来给收藏的词分组。 */
    @GetMapping("/folders")
    public ResponseEntity<ApiResponse<VocabularyFolderListDataDto>> listFolders() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyService.getFolders()));
    }

    @PostMapping("/folders")
    public ResponseEntity<ApiResponse<VocabularyFolderDataDto>> createFolder(
            @Valid @RequestBody VocabularyFolderRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyService.createFolder(request)));
    }

    @PatchMapping("/folders/{folderId}")
    public ResponseEntity<ApiResponse<VocabularyFolderDataDto>> renameFolder(
            @PathVariable("folderId") String folderId,
            @Valid @RequestBody VocabularyFolderRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyService.renameFolder(folderId, request)));
    }

    @DeleteMapping("/folders/{folderId}")
    public ResponseEntity<Void> deleteFolder(@PathVariable("folderId") String folderId) {
        vocabularyService.deleteFolder(folderId);
        return ResponseEntity.noContent()
                .cacheControl(CacheControl.noStore())
                .build();
    }

    /** 把收藏词放进分类，folderId 传 null 表示移回未分类。 */
    @PutMapping("/favorites/{wordId}/folder")
    public ResponseEntity<ApiResponse<VocabularyFavoriteFolderDataDto>> moveFavoriteToFolder(
            @PathVariable("wordId") String wordId,
            @Valid @RequestBody VocabularyFavoriteFolderRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyService.setFavoriteFolder(wordId, request)));
    }

    @GetMapping("/study/queue")
    public ResponseEntity<ApiResponse<VocabularyQueueDataDto>> getStudyQueue(
            @RequestParam(name = "limit", required = false) String limit,
            @RequestParam(name = "mode", required = false) String mode
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyStudyService.getQueue(limit, mode)));
    }

    @GetMapping("/study/review/queue")
    public ResponseEntity<ApiResponse<VocabularyReviewQueueDataDto>> getReviewQueue(
            @RequestParam(name = "limit", required = false) String limit
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyStudyService.getReviewQueue(limit)));
    }

    @PostMapping("/study/answer")
    public ResponseEntity<ApiResponse<VocabularyAnswerDataDto>> answerStudyWord(
            @RequestBody VocabularyAnswerRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyStudyService.answer(request)));
    }

    @GetMapping("/stats")
    public ResponseEntity<ApiResponse<VocabularyStatsDataDto>> getStudyStats() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyStudyService.getStats()));
    }

    @GetMapping("/settings")
    public ResponseEntity<ApiResponse<VocabularySettingsDto>> getStudySettings() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyStudyService.getSettings()));
    }

    @PutMapping("/settings")
    public ResponseEntity<ApiResponse<VocabularySettingsDto>> updateStudySettings(
            @RequestBody VocabularySettingsRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyStudyService.updateSettings(request)));
    }

    @GetMapping("/library")
    public ResponseEntity<ApiResponse<VocabularyLibraryDataDto>> getLibrary(
            @RequestParam(name = "tag", required = false) String tag,
            @RequestParam(name = "cefr", required = false) String cefr,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "page", required = false) Integer page,
            @RequestParam(name = "size", required = false) Integer size
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(
                        vocabularyStudyService.getLibrary(tag, cefr, keyword, page, size)));
    }

    /** 标签字典：管理员可增删改，学员端用来渲染卡片标签和词库筛选。 */
    @GetMapping("/tags")
    public ResponseEntity<ApiResponse<VocabularyTagListDataDto>> listTags() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyCatalogService.getTags()));
    }

    /**
     * 词汇模块入口状态：NO_BOOK / BOOK_EMPTY / READY / ALL_DONE。
     *
     * <p>前端进入词汇模块必须先调这个接口；{@code NO_BOOK} 时不得开始背单词，直接跳词书选择页。
     */
    @GetMapping("/entry")
    public ResponseEntity<ApiResponse<VocabularyEntryDataDto>> entry() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyCatalogService.getEntry()));
    }

    /** 词书目录（词书选择页）：真实词数 + 我的进度 + 我的计划；支持考试类型与关键词筛选。 */
    @GetMapping("/books")
    public ResponseEntity<ApiResponse<VocabularyCatalogItemDto.Data>> listBooks(
            @RequestParam(value = "examType", required = false) String examType,
            @RequestParam(value = "keyword", required = false) String keyword
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyCatalogService.getCatalog(examType, keyword)));
    }

    /** 一次性提交词书选择（幂等覆盖，可多选）。 */
    @PutMapping("/books")
    public ResponseEntity<ApiResponse<VocabularyCatalogItemDto.Data>> selectBooks(
            @RequestBody VocabularySelectionRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyCatalogService.selectBooks(request)));
    }

    /** 添加词书并设置学习计划，同时设为当前学习词书。 */
    @PostMapping("/books/{bookId}")
    public ResponseEntity<ApiResponse<VocabularyCatalogItemDto.Data>> addBook(
            @PathVariable("bookId") String bookId,
            @RequestBody(required = false) VocabularySettingsRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyCatalogService.addBook(bookId, request)));
    }

    /** 切换当前学习的词书（必须是已加入的词书）。 */
    @PutMapping("/books/{bookId}")
    public ResponseEntity<ApiResponse<VocabularyCatalogItemDto.Data>> activateBook(
            @PathVariable("bookId") String bookId
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyCatalogService.activateBook(bookId)));
    }

    /** 修改一本已加入词书的学习计划（部分字段更新）。 */
    @PutMapping("/books/{bookId}/settings")
    public ResponseEntity<ApiResponse<VocabularySettingsDto>> updateBookPlan(
            @PathVariable("bookId") String bookId,
            @RequestBody VocabularySettingsRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyCatalogService.updateBookPlan(bookId, request)));
    }

    /** 取消选择一本词书（不删除历史学习记录）。 */
    @DeleteMapping("/books/{bookId}")
    public ResponseEntity<ApiResponse<VocabularyCatalogItemDto.Data>> removeBook(
            @PathVariable("bookId") String bookId
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyCatalogService.removeBook(bookId)));
    }

    // ---- 学员自建词书（T71）：从平台词库挑词，组装成自己的词书。 ----

    /** 建一本自建词书；返回最新目录，前端直接替换整页数据。 */
    @PostMapping("/custom-books")
    public ResponseEntity<ApiResponse<VocabularyCatalogItemDto.Data>> createCustomBook(
            @RequestBody VocabularyCustomBookRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyCustomBookService.createBook(request)));
    }

    /** 改自建词书的书名/简介/难度/考试类型；不是自己建的书返回 404。 */
    @PatchMapping("/custom-books/{bookId}")
    public ResponseEntity<ApiResponse<VocabularyCatalogItemDto.Data>> updateCustomBook(
            @PathVariable("bookId") String bookId,
            @RequestBody VocabularyCustomBookRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyCustomBookService.updateBook(bookId, request)));
    }

    /** 删自建词书（连带清理计划行；平台词书与学习流水不受影响）。 */
    @DeleteMapping("/custom-books/{bookId}")
    public ResponseEntity<ApiResponse<VocabularyCatalogItemDto.Data>> deleteCustomBook(
            @PathVariable("bookId") String bookId
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyCustomBookService.deleteBook(bookId)));
    }

    /** 书内单词列表：按加入顺序分页浏览，供「我的词书」抽屉展示与移词。 */
    @GetMapping("/custom-books/{bookId}/words")
    public ResponseEntity<ApiResponse<VocabularyCustomBookWordsDto>> listCustomBookWords(
            @PathVariable("bookId") String bookId,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "limit", required = false) Integer limit
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyCustomBookService.listWords(bookId, keyword, limit)));
    }

    /** 往自建词书里批量加词（最多 200 个/次；重复与无效 id 忽略）。 */
    @PostMapping("/custom-books/{bookId}/words")
    public ResponseEntity<ApiResponse<VocabularyCatalogItemDto.Data>> addCustomBookWords(
            @PathVariable("bookId") String bookId,
            @RequestBody VocabularyCustomBookWordsRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyCustomBookService.addWords(bookId, request)));
    }

    /** 从自建词书里移出一个词（幂等）。 */
    @DeleteMapping("/custom-books/{bookId}/words/{wordId}")
    public ResponseEntity<ApiResponse<VocabularyCatalogItemDto.Data>> removeCustomBookWord(
            @PathVariable("bookId") String bookId,
            @PathVariable("wordId") String wordId
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyCustomBookService.removeWord(bookId, wordId)));
    }
}
