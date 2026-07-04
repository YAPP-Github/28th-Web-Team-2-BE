package com.looky.characterpack.application;

import com.looky.result.domain.ResultQuadrantType;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CharacterPackRepository {
    Optional<CharacterPackSnapshot> findActiveSnapshot();

    Optional<CharacterPackVariantRecord> findPrimaryVariant(String packKey, String packVersion, ResultQuadrantType quadrantType);

    default List<CharacterPackVariantRecord> findReferenceVariants(String packKey, String packVersion) {
        throw new UnsupportedOperationException("Reference variant lookup is not implemented");
    }

    /**
     * 원본(base) 캐릭터 에셋 키. 사분면 variant와 무관하게 캐릭터팩 버전에 귀속된다.
     * 2단계 이미지 생성 시 유일한 참조 이미지로 사용된다.
     */
    default Optional<String> findBaseAssetKey(String packKey, String packVersion) {
        throw new UnsupportedOperationException("Base asset lookup is not implemented");
    }
}
