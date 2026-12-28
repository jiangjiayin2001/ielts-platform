package com.ielts.platform.business.admin.practice.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonSetter;

/**
 * Request body of {@code PATCH /api/v1/admin/question-sets/{id}}.
 *
 * <p>Original fields: {@code title}, {@code scene}, {@code difficulty}, {@code published},
 * {@code sortOrder} - absent or null keeps the stored value; a blank string clears scene /
 * difficulty to null (both columns allow NULL).
 *
 * <p>T45 extensions: {@code partLabel} (<=32), {@code instructions} (<=1000),
 * {@code passageText} (<=20000), {@code sourceLabel} (<=64), {@code audioUrl} (<=512) and
 * {@code level} (must be A1-C2 and can never be blanked). Absent fields keep the stored value.
 * When present: null or a blank string clears the four clearable text fields
 * ({@code instructions}, {@code passageText}, {@code sourceLabel}, {@code audioUrl});
 * {@code partLabel} keeps its stored value on null and is cleared by a blank string;
 * {@code level} rejects null or blank with VALIDATION_ERROR. Unknown properties are rejected.
 *
 * <p>Presence tracking lives in setter flags because Jackson maps both an omitted property and an
 * explicit JSON {@code null} to a Java {@code null}; the programmatic constructors mark the T45
 * fields as present so service-level callers keep the same clearing semantics as an API call.
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public class PatchAdminQuestionSetRequest {

    private String title;
    private String scene;
    private String difficulty;
    private Boolean published;
    private Integer sortOrder;
    private String partLabel;
    private String instructions;
    private String passageText;
    private String sourceLabel;
    private String audioUrl;
    private String level;
    private boolean partLabelPresent;
    private boolean instructionsPresent;
    private boolean passageTextPresent;
    private boolean sourceLabelPresent;
    private boolean audioUrlPresent;
    private boolean levelPresent;

    public PatchAdminQuestionSetRequest() {
    }

    public PatchAdminQuestionSetRequest(
            String title,
            String scene,
            String difficulty,
            Boolean published,
            Integer sortOrder
    ) {
        this(title, scene, difficulty, published, sortOrder, null, null, null, null, null, null);
        this.partLabelPresent = false;
        this.instructionsPresent = false;
        this.passageTextPresent = false;
        this.sourceLabelPresent = false;
        this.audioUrlPresent = false;
        this.levelPresent = false;
    }

    public PatchAdminQuestionSetRequest(
            String title,
            String scene,
            String difficulty,
            Boolean published,
            Integer sortOrder,
            String partLabel,
            String instructions,
            String passageText,
            String sourceLabel,
            String audioUrl,
            String level
    ) {
        this.title = title;
        this.scene = scene;
        this.difficulty = difficulty;
        this.published = published;
        this.sortOrder = sortOrder;
        this.partLabel = partLabel;
        this.instructions = instructions;
        this.passageText = passageText;
        this.sourceLabel = sourceLabel;
        this.audioUrl = audioUrl;
        this.level = level;
        this.partLabelPresent = true;
        this.instructionsPresent = true;
        this.passageTextPresent = true;
        this.sourceLabelPresent = true;
        this.audioUrlPresent = true;
        this.levelPresent = true;
    }

    @JsonSetter("title")
    public void setTitle(String title) {
        this.title = title;
    }

    @JsonSetter("scene")
    public void setScene(String scene) {
        this.scene = scene;
    }

    @JsonSetter("difficulty")
    public void setDifficulty(String difficulty) {
        this.difficulty = difficulty;
    }

    @JsonSetter("published")
    public void setPublished(Boolean published) {
        this.published = published;
    }

    @JsonSetter("sortOrder")
    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }

    @JsonSetter("partLabel")
    public void setPartLabel(String partLabel) {
        this.partLabel = partLabel;
        this.partLabelPresent = true;
    }

    @JsonSetter("instructions")
    public void setInstructions(String instructions) {
        this.instructions = instructions;
        this.instructionsPresent = true;
    }

    @JsonSetter("passageText")
    public void setPassageText(String passageText) {
        this.passageText = passageText;
        this.passageTextPresent = true;
    }

    @JsonSetter("sourceLabel")
    public void setSourceLabel(String sourceLabel) {
        this.sourceLabel = sourceLabel;
        this.sourceLabelPresent = true;
    }

    @JsonSetter("audioUrl")
    public void setAudioUrl(String audioUrl) {
        this.audioUrl = audioUrl;
        this.audioUrlPresent = true;
    }

    @JsonSetter("level")
    public void setLevel(String level) {
        this.level = level;
        this.levelPresent = true;
    }

    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }

    public String title() {
        return title;
    }

    public String scene() {
        return scene;
    }

    public String difficulty() {
        return difficulty;
    }

    public Boolean published() {
        return published;
    }

    public Integer sortOrder() {
        return sortOrder;
    }

    public String partLabel() {
        return partLabel;
    }

    public String instructions() {
        return instructions;
    }

    public String passageText() {
        return passageText;
    }

    public String sourceLabel() {
        return sourceLabel;
    }

    public String audioUrl() {
        return audioUrl;
    }

    public String level() {
        return level;
    }

    public boolean hasPartLabel() {
        return partLabelPresent;
    }

    public boolean hasInstructions() {
        return instructionsPresent;
    }

    public boolean hasPassageText() {
        return passageTextPresent;
    }

    public boolean hasSourceLabel() {
        return sourceLabelPresent;
    }

    public boolean hasAudioUrl() {
        return audioUrlPresent;
    }

    public boolean hasLevel() {
        return levelPresent;
    }
}
