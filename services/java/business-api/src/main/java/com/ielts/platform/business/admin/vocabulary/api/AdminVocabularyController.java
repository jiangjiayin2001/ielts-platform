package com.ielts.platform.business.admin.vocabulary.api;

import com.ielts.platform.business.admin.vocabulary.dto.AdminBookDeletedDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminBookDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminBookListDataDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminBookRequest;
import com.ielts.platform.business.admin.vocabulary.dto.AdminTagDeletedDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminTagDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminTagListDataDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminTagRequest;
import com.ielts.platform.business.admin.vocabulary.dto.AdminVocabularyDeletedDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminVocabularyListDataDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminVocabularyWordDto;
import com.ielts.platform.business.admin.vocabulary.dto.CreateVocabularyWordRequest;
import com.ielts.platform.business.admin.vocabulary.dto.ImportVocabularyRequest;
import com.ielts.platform.business.admin.vocabulary.dto.ImportVocabularyResultDto;
import com.ielts.platform.business.admin.vocabulary.dto.UpdateVocabularyWordRequest;
import com.ielts.platform.business.admin.vocabulary.service.AdminVocabularyService;
import com.ielts.platform.business.identity.api.ClientAddress;
import com.ielts.platform.business.web.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Administrator vocabulary management endpoints (T33). Access is restricted to ROLE_ADMIN by
 * {@code SecurityPaths.ADMIN_VOCABULARY} and again in {@link AdminVocabularyService}.
 */
@RestController
@RequestMapping("/api/v1/admin/vocabulary")
public class AdminVocabularyController {

    private static final String WORD_PATH = "/api/v1/admin/vocabulary/";
    private static final String BOOKS_PATH = "/api/v1/admin/vocabulary/books/";

    private final AdminVocabularyService adminVocabularyService;

    public AdminVocabularyController(AdminVocabularyService adminVocabularyService) {
        this.adminVocabularyService = adminVocabularyService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<AdminVocabularyListDataDto>> listWords(
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "level", required = false) String level,
            @RequestParam(name = "bookId", required = false) String bookId,
            @RequestParam(name = "page", required = false) Integer page,
            @RequestParam(name = "pageSize", required = false) Integer pageSize
    ) {
        AdminVocabularyListDataDto data = adminVocabularyService.listWords(
                keyword, level, bookId, page, pageSize);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<AdminVocabularyWordDto>> createWord(
            @Valid @RequestBody CreateVocabularyWordRequest request,
            HttpServletRequest httpRequest
    ) {
        AdminVocabularyWordDto data = adminVocabularyService.createWord(
                request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.LOCATION, WORD_PATH + data.wordId())
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PatchMapping("/{wordId}")
    public ResponseEntity<ApiResponse<AdminVocabularyWordDto>> patchWord(
            @PathVariable("wordId") String wordId,
            @Valid @RequestBody UpdateVocabularyWordRequest request,
            HttpServletRequest httpRequest
    ) {
        AdminVocabularyWordDto data = adminVocabularyService.patchWord(
                wordId, request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @DeleteMapping("/{wordId}")
    public ResponseEntity<ApiResponse<AdminVocabularyDeletedDto>> deleteWord(
            @PathVariable("wordId") String wordId,
            HttpServletRequest httpRequest
    ) {
        AdminVocabularyDeletedDto data = adminVocabularyService.deleteWord(
                wordId, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PostMapping("/import")
    public ResponseEntity<ApiResponse<ImportVocabularyResultDto>> importWords(
            @Valid @RequestBody ImportVocabularyRequest request,
            HttpServletRequest httpRequest
    ) {
        ImportVocabularyResultDto data = adminVocabularyService.importWords(
                request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    /** 标签字典：管理员可新建，学员端标签与词库筛选都读这里。 */
    @GetMapping("/tags")
    public ResponseEntity<ApiResponse<AdminTagListDataDto>> listTags() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(adminVocabularyService.listTags()));
    }

    @PostMapping("/tags")
    public ResponseEntity<ApiResponse<AdminTagDto>> createTag(
            @Valid @RequestBody AdminTagRequest request,
            HttpServletRequest httpRequest
    ) {
        AdminTagDto data = adminVocabularyService.createTag(
                request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PatchMapping("/tags/{tagId}")
    public ResponseEntity<ApiResponse<AdminTagDto>> renameTag(
            @PathVariable("tagId") String tagId,
            @Valid @RequestBody AdminTagRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(adminVocabularyService.renameTag(
                        tagId, request, ClientAddress.resolve(httpRequest))));
    }

    @DeleteMapping("/tags/{tagId}")
    public ResponseEntity<ApiResponse<AdminTagDeletedDto>> deleteTag(
            @PathVariable("tagId") String tagId,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(adminVocabularyService.deleteTag(
                        tagId, ClientAddress.resolve(httpRequest))));
    }

    /** 词书列表（含每本词数）。 */
    @GetMapping("/books")
    public ResponseEntity<ApiResponse<AdminBookListDataDto>> listBooks() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(adminVocabularyService.listBooks()));
    }

    /** 新建词书。 */
    @PostMapping("/books")
    public ResponseEntity<ApiResponse<AdminBookDto>> createBook(
            @Valid @RequestBody AdminBookRequest request,
            HttpServletRequest httpRequest
    ) {
        AdminBookDto data = adminVocabularyService.createBook(
                request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.LOCATION, BOOKS_PATH + data.bookId())
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    /** 编辑词书（名称、简介、难度、来源、排序）。 */
    @PatchMapping("/books/{bookId}")
    public ResponseEntity<ApiResponse<AdminBookDto>> updateBook(
            @PathVariable("bookId") String bookId,
            @Valid @RequestBody AdminBookRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(adminVocabularyService.updateBook(
                        bookId, request, ClientAddress.resolve(httpRequest))));
    }

    /** 删除词书（至少保留一本；学员若正选中该词书会回到默认词书）。 */
    @DeleteMapping("/books/{bookId}")
    public ResponseEntity<ApiResponse<AdminBookDeletedDto>> deleteBook(
            @PathVariable("bookId") String bookId,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(adminVocabularyService.deleteBook(
                        bookId, ClientAddress.resolve(httpRequest))));
    }
}
