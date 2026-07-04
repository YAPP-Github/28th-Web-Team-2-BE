package com.looky.result.persistence;

import com.looky.result.domain.ResultQuadrantType;
import com.looky.result.domain.QuadrantWorkStatus;
import com.looky.result.application.ResultQuadrantImage;
import com.looky.result.application.ResultQuadrantRecord;
import com.looky.result.application.ResultNarrative;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.List;

@Entity
@Table(name = "result_quadrants", uniqueConstraints = {
        @UniqueConstraint(name = "uk_result_quadrants_result_type", columnNames = {"result_id", "quadrant_type"})
})
public class ResultQuadrantJpaEntity {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "result_id", nullable = false)
    private ResultJpaEntity result;

    @Enumerated(EnumType.STRING)
    @Column(name = "quadrant_type", nullable = false, length = 32)
    private ResultQuadrantType quadrantType;

    @Column(name = "image_url", length = 2048)
    private String imageUrl;

    @Column(name = "interpretation", columnDefinition = "text")
    private String interpretation;

    @Column(name = "definition_keyword", length = 120)
    private String definitionKeyword;
    @Column(name = "one_line_definition", length = 255)
    private String oneLineDefinition;
    @Column(name = "adjective_keywords_json", columnDefinition = "text")
    private String adjectiveKeywordsJson;
    /**
     * 2단계 이미지 생성 프롬프트 변수(ResultQuadrantImage) 6개를 JSON으로 직렬화해 보관한다.
     * (구 image_prompt 영어 단문 컬럼을 대체)
     */
    @Column(name = "image_json", columnDefinition = "text")
    private String imageJson;

    @Column(name = "s3_object_key", length = 1024)
    private String s3ObjectKey;

    @Column(name = "selected_variant_key", length = 120)
    private String selectedVariantKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "work_status", nullable = false, length = 32)
    private QuadrantWorkStatus workStatus;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "failure_reason", columnDefinition = "text")
    private String failureReason;

    protected ResultQuadrantJpaEntity() {
    }

    public ResultQuadrantJpaEntity(ResultJpaEntity result, ResultQuadrantType quadrantType, String imageUrl) {
        this.result = result;
        this.quadrantType = quadrantType;
        this.imageUrl = imageUrl;
        this.workStatus = QuadrantWorkStatus.IMAGE_READY;
    }

    public ResultQuadrantJpaEntity(ResultJpaEntity result, ResultQuadrantType type, ResultNarrative.QuadrantNarrative narrative) {
        this.result = result;
        this.quadrantType = type;
        this.interpretation = narrative.interpretation();
        this.definitionKeyword = narrative.definitionKeyword();
        this.oneLineDefinition = narrative.oneLineDefinition();
        this.adjectiveKeywordsJson = writeJson(narrative.adjectiveKeywords(), "adjective keywords");
        this.imageJson = writeJson(narrative.image(), "image prompt");
        this.workStatus = QuadrantWorkStatus.NARRATIVE_READY;
    }

    public ResultQuadrantJpaEntity(ResultJpaEntity result, ResultQuadrantRecord quadrant) {
        this(result, quadrant.quadrantType(), quadrant.imageUrl());
        this.interpretation = quadrant.interpretation();
        this.s3ObjectKey = quadrant.s3ObjectKey();
        this.selectedVariantKey = quadrant.selectedVariantKey();
    }

    public ResultQuadrantType getQuadrantType() {
        return quadrantType;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public String getInterpretation() { return interpretation; }
    public String getDefinitionKeyword() { return definitionKeyword; }
    public String getOneLineDefinition() { return oneLineDefinition; }
    public List<String> getAdjectiveKeywords() {
        if (adjectiveKeywordsJson == null) return List.of();
        try { return List.of(OBJECT_MAPPER.readValue(adjectiveKeywordsJson, String[].class)); }
        catch (Exception exception) { throw new IllegalStateException("Unable to read adjective keywords", exception); }
    }
    public ResultQuadrantImage getImage() {
        if (imageJson == null) return null;
        try { return OBJECT_MAPPER.readValue(imageJson, ResultQuadrantImage.class); }
        catch (Exception exception) { throw new IllegalStateException("Unable to read image prompt", exception); }
    }
    public String getS3ObjectKey() { return s3ObjectKey; }
    public String getSelectedVariantKey() { return selectedVariantKey; }
    public QuadrantWorkStatus getWorkStatus() { return workStatus; }
    public int getAttemptCount() { return attemptCount; }
    public String getFailureReason() { return failureReason; }

    public void completeImage(String imageUrl, String s3ObjectKey, String selectedVariantKey) {
        this.imageUrl = imageUrl;
        this.s3ObjectKey = s3ObjectKey;
        this.selectedVariantKey = selectedVariantKey;
        this.workStatus = QuadrantWorkStatus.IMAGE_READY;
        this.failureReason = null;
    }

    public void failImage(String failureReason) {
        this.workStatus = QuadrantWorkStatus.FAILED;
        this.attemptCount++;
        this.failureReason = failureReason;
    }

    private static String writeJson(Object value, String label) {
        try { return OBJECT_MAPPER.writeValueAsString(value); }
        catch (Exception exception) { throw new IllegalArgumentException("Unable to serialize " + label, exception); }
    }
}
